/**
 * 三级级联语音识别服务（彻底解决 UTS 回调释放 Bug + 国内 ROM 无系统语音服务 + H5 Chrome 连不上 Google）：
 * - Tier 1：原生实时语音（Android 非 Google 优先 RecognitionService 队列 -> 端侧离线；H5 Web Speech API）
 * - Tier 2：通用录音转写（Android 原生 16kHz WAV AudioRecord / uni.getRecorderManager AAC 兜底；H5 MediaRecorder）
 *           -> 上传至 POST /api/ai/speech-to-text
 * - Tier 3：系统语音弹窗（RecognizerIntent）/ 系统语音设置引导 / 手机输入法键盘语音
 */
import { aiApi } from '@/api/ai';

// #ifdef APP-PLUS
import {
  cancelNativeAudioRecord,
  cancelNativeSpeech,
  inspectNativeSpeech,
  onNativeSpeechEvent,
  openVoiceSettings,
  startNativeAudioRecord,
  startNativeSpeech,
  startNativeSpeechIntent,
  stopNativeAudioRecord,
  stopNativeSpeech
} from '@/uni_modules/ss-native-speech';
// #endif

const DEFAULT_PROMPT = '请说出一条或多条日程（如：明天9点开会，下午3点讨论）';

let activeCb = null;
let bridgeRegistered = false;
let currentMode = 'none'; // none | native-speech | native-intent | native-record | uni-record | web-speech | web-record
let allowAutoAsrFallback = false;
let lastNativeErrorMsg = '';
let h5Session = null;
let h5Recorder = null;
let uniRecorder = null;

function normalizeCallbacks(callbacks = {}) {
  return {
    onStateChange: callbacks.onStateChange || (() => {}),
    onPartial: callbacks.onPartial || (() => {}),
    onFinal: callbacks.onFinal || (() => {}),
    onVolume: callbacks.onVolume || (() => {}),
    onError: callbacks.onError || (() => {})
  };
}

/** 读取当前设备原生语音识别能力信息（用于诊断与引导） */
export function getNativeSpeechInfo() {
  // #ifdef APP-PLUS
  try {
    const raw = inspectNativeSpeech();
    return raw ? JSON.parse(raw) : null;
  } catch (e) {
    return null;
  }
  // #endif
  // #ifdef H5
  return {
    sdkInt: 0,
    brand: 'Web',
    model: 'Browser',
    hasPermission: true,
    recognitionAvailable:
      typeof window !== 'undefined' &&
      Boolean(window.SpeechRecognition || window.webkitSpeechRecognition),
    onDeviceAvailable: false,
    realServices: [],
    nonGoogleServices: [],
    allServices: [],
    hasIntentActivity: false
  };
  // #endif
}

/** 打开系统语音输入设置页（Android 原生跳转） */
export function openNativeVoiceSettings() {
  // #ifdef APP-PLUS
  try {
    return Boolean(openVoiceSettings());
  } catch (e) {
    uni.showToast({
      title: '请前往手机「设置 → 系统 → 语言与输入法」查看语音服务',
      icon: 'none'
    });
    return false;
  }
  // #endif
  // #ifndef APP-PLUS
  uni.showToast({ title: '请在浏览器地址栏允许麦克风权限', icon: 'none' });
  return false;
  // #endif
}

/* ==================== APP-PLUS 单一 keepAlive 事件桥 ==================== */

// #ifdef APP-PLUS
function ensureNativeBridge() {
  if (bridgeRegistered) return;
  try {
    onNativeSpeechEvent(handleNativeEvent);
    bridgeRegistered = true;
  } catch (e) {
    bridgeRegistered = false;
  }
}

function handleNativeEvent(rawJson) {
  let evt = null;
  try {
    evt = typeof rawJson === 'string' ? JSON.parse(rawJson) : rawJson;
  } catch (e) {
    return;
  }
  if (!evt || !evt.type) return;
  const cb = activeCb;
  if (!cb) return;

  if (evt.type === 'state') {
    if (evt.state === 'idle' && allowAutoAsrFallback && currentMode === 'native-speech') {
      // 等待可能紧随的 fallback 逻辑接管，不先闪回 idle
      return;
    }
    cb.onStateChange(evt.state || 'idle', evt.label || '');
    return;
  }
  if (evt.type === 'partial') {
    cb.onPartial(evt.text || '');
    return;
  }
  if (evt.type === 'final') {
    allowAutoAsrFallback = false;
    cb.onFinal(evt.text || '');
    return;
  }
  if (evt.type === 'volume') {
    cb.onVolume(Number(evt.level || 0));
    return;
  }
  if (evt.type === 'record_start') {
    currentMode = 'native-record';
    cb.onStateChange('listening', evt.label || '录音转写模式 · 请说话');
    return;
  }
  if (evt.type === 'record_done') {
    const filePath = evt.filePath || '';
    uploadRecordedAudio(filePath, 'voice.wav', cb);
    return;
  }
  if (evt.type === 'record_error') {
    cb.onError(evt.message || '原生录音失败');
    cb.onStateChange('idle', '');
    currentMode = 'none';
    return;
  }
  if (evt.type === 'error') {
    lastNativeErrorMsg = evt.message || '原生语音识别失败';
    if (evt.fallbackSuggested && allowAutoAsrFallback && currentMode === 'native-speech') {
      allowAutoAsrFallback = false;
      cb.onStateChange('listening', '系统语音不可用，已切换录音转写...');
      startNativeRecordInternal(cb);
      return;
    }
    allowAutoAsrFallback = false;
    cb.onError(lastNativeErrorMsg);
    cb.onStateChange('idle', '');
  }
}

function startNativeRecordInternal(cb) {
  currentMode = 'native-record';
  activeCb = cb;
  ensureNativeBridge();
  try {
    startNativeAudioRecord();
    return { mode: 'native-record' };
  } catch (e) {
    return startUniRecorderFallback(cb);
  }
}

function startUniRecorderFallback(cb) {
  try {
    const rm = uniRecorder || uni.getRecorderManager();
    uniRecorder = rm;
    currentMode = 'uni-record';
    rm.onStart(() => {
      if (activeCb === cb) {
        cb.onStateChange('listening', '录音转写模式 · 请说话，说完点停止');
      }
    });
    rm.onError((err) => {
      if (activeCb === cb) {
        const prefix = lastNativeErrorMsg ? `${lastNativeErrorMsg}；` : '';
        cb.onError(`${prefix}录音失败：${(err && err.errMsg) || '请检查麦克风权限'}`);
        cb.onStateChange('idle', '');
      }
      currentMode = 'none';
    });
    rm.onStop((res) => {
      if (activeCb === cb && res && res.tempFilePath) {
        uploadRecordedAudio(res.tempFilePath, 'voice.aac', cb);
      } else if (activeCb === cb) {
        cb.onStateChange('idle', '');
      }
      currentMode = 'none';
    });
    rm.start({
      duration: 60000,
      sampleRate: 16000,
      numberOfChannels: 1,
      format: 'aac'
    });
    return { mode: 'uni-record' };
  } catch (e) {
    cb.onError('当前安装包不支持录音，请点击「键盘语音」使用输入法麦克风');
    cb.onStateChange('idle', '');
    currentMode = 'none';
    return { mode: 'none' };
  }
}
// #endif

async function uploadRecordedAudio(filePathOrBlob, fileName, cb) {
  if (!filePathOrBlob) {
    cb.onError('未录到有效音频，请重试');
    cb.onStateChange('idle', '');
    return;
  }
  cb.onStateChange('processing', '正在上传并转写语音...');
  try {
    const text = await aiApi.speechToText(filePathOrBlob, fileName);
    const cleaned = String(text || '').trim();
    if (!cleaned) {
      cb.onError('未识别到清晰语音，请靠近麦克风重试');
    } else {
      cb.onFinal(cleaned);
    }
  } catch (e) {
    const rawMsg = (e && e.message) || '云端语音转写暂不可用';
    const hint = lastNativeErrorMsg
      ? `${rawMsg}（原生识别：${lastNativeErrorMsg}）。可点「系统语音」或「键盘语音」输入`
      : `${rawMsg}。可点「系统语音」或「键盘语音」输入`;
    cb.onError(hint);
  } finally {
    lastNativeErrorMsg = '';
    currentMode = 'none';
    cb.onStateChange('idle', '');
  }
}

/* ==================== 对外 API ==================== */

/** 启动智能语音识别（Tier 1 实时 -> 自动降级 Tier 2 录音转写） */
export async function startVoiceSession(callbacks = {}) {
  stopVoiceSession(true);
  const cb = normalizeCallbacks(callbacks);
  activeCb = cb;
  lastNativeErrorMsg = '';

  // #ifdef H5
  return startH5Voice(cb, true);
  // #endif

  // #ifdef APP-PLUS
  ensureNativeBridge();
  allowAutoAsrFallback = true;
  currentMode = 'native-speech';
  try {
    startNativeSpeech('zh-CN', DEFAULT_PROMPT);
    return { mode: 'uts-native-speech' };
  } catch (e) {
    allowAutoAsrFallback = false;
    return startUniRecorderFallback(cb);
  }
  // #endif

  cb.onError('当前运行环境暂不支持语音识别');
  cb.onStateChange('idle', '');
  return { mode: 'none' };
}

/** 直接启动录音转写模式（Tier 2：Android 原生 16kHz WAV / H5 MediaRecorder -> 后端 ASR） */
export async function startAudioRecordSession(callbacks = {}) {
  stopVoiceSession(true);
  const cb = normalizeCallbacks(callbacks);
  activeCb = cb;
  allowAutoAsrFallback = false;
  lastNativeErrorMsg = '';

  // #ifdef APP-PLUS
  return startNativeRecordInternal(cb);
  // #endif

  // #ifdef H5
  return startH5RecordAsr(cb);
  // #endif

  cb.onError('当前运行环境暂不支持录音转写');
  cb.onStateChange('idle', '');
  return { mode: 'none' };
}

/** 上传用户选取的本地音频文件至后端离线 ASR 转写 */
export async function transcribeAudioFile(picked, callbacks = {}) {
  stopVoiceSession(true);
  const cb = normalizeCallbacks(callbacks);
  activeCb = cb;
  allowAutoAsrFallback = false;
  lastNativeErrorMsg = '';

  const payload = picked && (picked.mode === 'h5' ? picked.file : picked.filePath);
  const fileName = (picked && picked.name) || 'voice.wav';
  if (!payload) {
    cb.onError('未选择有效音频文件，请重试');
    cb.onStateChange('idle', '');
    return false;
  }

  const shortName = fileName.length > 22 ? `${fileName.slice(0, 19)}...` : fileName;
  cb.onStateChange('processing', `正在上传并转写：${shortName}`);
  try {
    const text = await aiApi.speechToText(payload, fileName);
    const cleaned = String(text || '').trim();
    if (!cleaned) {
      cb.onError('未在音频中识别到清晰语音内容，请确认文件有清晰人声');
      return false;
    }
    cb.onFinal(cleaned);
    return true;
  } catch (e) {
    cb.onError((e && e.message) || '音频文件转写失败，请重试');
    return false;
  } finally {
    currentMode = 'none';
    cb.onStateChange('idle', '');
  }
}

/** 直接拉起 Android 系统原生语音识别弹窗（RecognizerIntent） */
export async function startSystemSpeechIntent(callbacks = {}) {
  stopVoiceSession(true);
  const cb = normalizeCallbacks(callbacks);
  activeCb = cb;
  allowAutoAsrFallback = false;
  lastNativeErrorMsg = '';

  // #ifdef APP-PLUS
  ensureNativeBridge();
  currentMode = 'native-intent';
  try {
    startNativeSpeechIntent('zh-CN', DEFAULT_PROMPT);
    return { mode: 'uts-native-intent' };
  } catch (e) {
    cb.onError('当前安装包尚未包含原生语音模块，请升级至最新版本 APK');
    cb.onStateChange('idle', '');
    currentMode = 'none';
    return { mode: 'none' };
  }
  // #endif

  // #ifdef H5
  return startH5Voice(cb, true);
  // #endif

  cb.onError('当前环境不支持系统语音识别');
  return { mode: 'none' };
}

/** 停止当前语音识别或录音 */
export function stopVoiceSession(cancel = false) {
  if (cancel) {
    allowAutoAsrFallback = false;
    activeCb = null;
  }

  // #ifdef APP-PLUS
  const prevMode = currentMode;
  if (prevMode === 'native-record') {
    try {
      if (cancel) cancelNativeAudioRecord();
      else stopNativeAudioRecord();
    } catch (e) {
      // ignore
    }
  } else if (prevMode === 'uni-record' && uniRecorder) {
    try {
      if (cancel) activeCb = null;
      uniRecorder.stop();
    } catch (e) {
      // ignore
    }
  } else {
    try {
      if (cancel) cancelNativeSpeech();
      else stopNativeSpeech();
    } catch (e) {
      // ignore
    }
  }
  if (cancel) currentMode = 'none';
  // #endif

  // #ifdef H5
  const session = h5Session;
  h5Session = null;
  if (session) {
    try {
      if (cancel) session.cancel();
      else session.stop();
    } catch (e) {
      // ignore
    }
  }
  const rec = h5Recorder;
  h5Recorder = null;
  if (rec) {
    try {
      if (cancel) rec.cancel();
      else rec.stop();
    } catch (e) {
      // ignore
    }
  }
  if (cancel) currentMode = 'none';
  // #endif
}

/* ==================== H5 浏览器原生 Web Speech API + MediaRecorder 降级 ==================== */

function startH5Voice(cb, allowFallback) {
  const SR =
    typeof window !== 'undefined' &&
    (window.SpeechRecognition || window.webkitSpeechRecognition);
  if (!SR) {
    if (allowFallback) {
      return startH5RecordAsr(cb);
    }
    cb.onError('当前浏览器不支持原生 Web Speech 语音识别');
    cb.onStateChange('idle', '');
    return { mode: 'none' };
  }

  try {
    currentMode = 'web-speech';
    const rec = new SR();
    rec.lang = 'zh-CN';
    rec.continuous = true;
    rec.interimResults = true;
    let finalAccum = '';
    let lastText = '';
    let stoppedManually = false;
    let switchingToRecord = false;

    cb.onStateChange('listening', '浏览器原生实时语音 · 请说话');

    rec.onresult = (event) => {
      let interim = '';
      for (let i = event.resultIndex; i < event.results.length; i += 1) {
        const item = event.results[i];
        const t = (item[0] && item[0].transcript) || '';
        if (item.isFinal) finalAccum += t;
        else interim += t;
      }
      lastText = `${finalAccum}${interim}`.trim();
      if (lastText) cb.onPartial(lastText);
    };

    rec.onerror = (evt) => {
      const err = (evt && evt.error) || '';
      if (err === 'no-speech') {
        cb.onError('未检测到语音，请靠近麦克风说话');
      } else if (err === 'not-allowed') {
        cb.onError('浏览器未允许使用麦克风，请在地址栏授权');
      } else if (
        (err === 'network' || err === 'service-not-allowed') &&
        allowFallback &&
        !lastText
      ) {
        switchingToRecord = true;
        lastNativeErrorMsg = '浏览器原生语音服务不可达';
        try {
          rec.abort();
        } catch (e) {
          // ignore
        }
        startH5RecordAsr(cb);
      } else if (err !== 'aborted') {
        cb.onError(`语音识别失败：${err || '请重试'}`);
      }
    };

    rec.onend = () => {
      if (h5Session && h5Session.rec === rec) {
        h5Session = null;
      }
      if (switchingToRecord) return;
      if (stoppedManually && lastText) {
        cb.onFinal(lastText);
      } else if (finalAccum.trim()) {
        cb.onFinal(finalAccum.trim());
      }
      currentMode = 'none';
      cb.onStateChange('idle', '');
    };

    rec.start();
    h5Session = {
      rec,
      stop: () => {
        stoppedManually = true;
        rec.stop();
      },
      cancel: () => {
        stoppedManually = false;
        rec.abort();
      }
    };
    return { mode: 'web-speech' };
  } catch (e) {
    if (allowFallback) return startH5RecordAsr(cb);
    cb.onError('无法启动浏览器语音识别，请检查麦克风权限');
    cb.onStateChange('idle', '');
    currentMode = 'none';
    return { mode: 'none' };
  }
}

async function startH5RecordAsr(cb) {
  if (
    typeof navigator === 'undefined' ||
    !navigator.mediaDevices ||
    !navigator.mediaDevices.getUserMedia ||
    typeof MediaRecorder === 'undefined'
  ) {
    cb.onError('当前浏览器不支持录音转写，请使用手机键盘语音或 Android App 端');
    cb.onStateChange('idle', '');
    currentMode = 'none';
    return { mode: 'none' };
  }

  currentMode = 'web-record';
  let stream = null;
  let rafId = null;
  let audioCtx = null;
  try {
    stream = await navigator.mediaDevices.getUserMedia({ audio: true });
    const mimeType = MediaRecorder.isTypeSupported('audio/webm;codecs=opus')
      ? 'audio/webm;codecs=opus'
      : MediaRecorder.isTypeSupported('audio/webm')
        ? 'audio/webm'
        : MediaRecorder.isTypeSupported('audio/mp4')
          ? 'audio/mp4'
          : '';
    const recorder = mimeType
      ? new MediaRecorder(stream, { mimeType })
      : new MediaRecorder(stream);
    const chunks = [];
    let canceled = false;

    const cleanup = () => {
      if (rafId) cancelAnimationFrame(rafId);
      rafId = null;
      if (audioCtx) {
        try {
          audioCtx.close();
        } catch (e) {
          // ignore
        }
        audioCtx = null;
      }
      if (stream) {
        stream.getTracks().forEach((t) => t.stop());
        stream = null;
      }
    };

    try {
      const AC = window.AudioContext || window.webkitAudioContext;
      if (AC) {
        audioCtx = new AC();
        const source = audioCtx.createMediaStreamSource(stream);
        const analyser = audioCtx.createAnalyser();
        analyser.fftSize = 256;
        source.connect(analyser);
        const data = new Uint8Array(analyser.frequencyBinCount);
        const tick = () => {
          if (!h5Recorder) return;
          analyser.getByteFrequencyData(data);
          let sum = 0;
          for (let i = 0; i < data.length; i += 1) sum += data[i];
          const avg = sum / data.length;
          cb.onVolume(Math.max(10, Math.min(100, Math.round(avg * 1.4))));
          rafId = requestAnimationFrame(tick);
        };
        tick();
      }
    } catch (e) {
      // volume visualization optional
    }

    recorder.ondataavailable = (evt) => {
      if (evt.data && evt.data.size > 0) chunks.push(evt.data);
    };
    recorder.onstop = () => {
      cleanup();
      h5Recorder = null;
      cb.onVolume(0);
      if (canceled) {
        currentMode = 'none';
        cb.onStateChange('idle', '');
        return;
      }
      const actualMime = recorder.mimeType || mimeType || 'audio/webm';
      const ext = actualMime.includes('mp4') ? 'mp4' : 'webm';
      const blob = new Blob(chunks, { type: actualMime });
      if (blob.size < 200) {
        cb.onError('录音时间过短，请再试一次');
        currentMode = 'none';
        cb.onStateChange('idle', '');
        return;
      }
      uploadRecordedAudio(blob, `voice.${ext}`, cb);
    };

    h5Recorder = {
      stop: () => {
        if (recorder.state !== 'inactive') recorder.stop();
      },
      cancel: () => {
        canceled = true;
        if (recorder.state !== 'inactive') recorder.stop();
        else cleanup();
      }
    };

    recorder.start();
    cb.onStateChange('listening', '录音转写模式 · 请说话，说完点「停止并识别」');
    return { mode: 'web-record' };
  } catch (e) {
    if (stream) stream.getTracks().forEach((t) => t.stop());
    cb.onError('无法访问麦克风，请在浏览器地址栏允许麦克风权限');
    cb.onStateChange('idle', '');
    currentMode = 'none';
    return { mode: 'none' };
  }
}
