export function onNativeSpeechEvent() {}

export function offNativeSpeechEvent() {}

export function inspectNativeSpeech() {
  return JSON.stringify({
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
  });
}

export function openVoiceSettings() {
  return false;
}

export function startNativeSpeech() {}

export function startNativeSpeechIntent() {}

export function stopNativeSpeech() {}

export function cancelNativeSpeech() {}

export function startNativeAudioRecord() {}

export function stopNativeAudioRecord() {}

export function cancelNativeAudioRecord() {}

export function onNativeFileEvent() {}

export function offNativeFileEvent() {}

export function pickNativeFile() {}
