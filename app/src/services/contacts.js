/**
 * 手机联系人读取与解析服务：
 * - Android / iOS App（APP-PLUS）：动态申请 READ_CONTACTS 权限，通过 plus.contacts 读取系统通讯录
 * - 移动端 H5：支持 W3C Contact Picker API（navigator.contacts.select）
 * - 桌面端 / 通用降级：支持导入手机导出的 .vcf (vCard) / .csv / 文本批量解析
 * 隐私原则：仅在用户主动触发读取后，向后端提交姓名与清洗后的手机号用于即时好友匹配，服务端不存储通讯录原文。
 */

/** 清洗并校验 11 位中国大陆手机号 */
export function normalizePhone(raw) {
  if (!raw) return '';
  let digits = String(raw).replace(/\D/g, '');
  if (digits.startsWith('0086') && digits.length === 15) {
    digits = digits.slice(4);
  } else if (digits.startsWith('86') && digits.length === 13) {
    digits = digits.slice(2);
  }
  return /^1[3-9]\d{9}$/.test(digits) ? digits : '';
}

/** 去重并过滤合法手机号 */
export function deduplicateContacts(items) {
  const map = new Map();
  (items || []).forEach((item) => {
    if (!item) return;
    const phone = normalizePhone(item.phone);
    if (!phone) return;
    const name = String(item.name || '').trim() || phone;
    if (!map.has(phone)) {
      map.set(phone, { name, phone });
    }
  });
  return Array.from(map.values());
}

/** 检测当前运行环境支持的联系人读取能力 */
export function getContactCapability() {
  // #ifdef APP-PLUS
  return {
    mode: 'native',
    label: '原生系统通讯录（Android / iOS）'
  };
  // #endif
  // #ifdef H5
  if (
    typeof navigator !== 'undefined' &&
    'contacts' in navigator &&
    navigator.contacts &&
    typeof navigator.contacts.select === 'function'
  ) {
    return {
      mode: 'web-picker',
      label: '浏览器系统通讯录选择器'
    };
  }
  return {
    mode: 'import',
    label: '导入通讯录文件 (.vcf / .csv) 或手机号匹配'
  };
  // #endif
  // #ifndef APP-PLUS || H5
  return { mode: 'import', label: '手动匹配' };
  // #endif
}

/**
 * 读取手机通讯录联系人
 * 返回：{ mode, contacts: [{ name, phone }], message? }
 */
export async function readPhoneContacts() {
  // #ifdef APP-PLUS
  return readNativeContacts();
  // #endif

  // #ifdef H5
  if (
    typeof navigator !== 'undefined' &&
    'contacts' in navigator &&
    navigator.contacts &&
    typeof navigator.contacts.select === 'function'
  ) {
    try {
      const picked = await navigator.contacts.select(['name', 'tel'], {
        multiple: true
      });
      const list = [];
      (picked || []).forEach((entry) => {
        const displayName =
          Array.isArray(entry.name) && entry.name[0] ? entry.name[0] : '';
        const tels = Array.isArray(entry.tel) ? entry.tel : [];
        tels.forEach((tel) => {
          const phone = normalizePhone(tel);
          if (phone) {
            list.push({ name: displayName || phone, phone });
          }
        });
      });
      return {
        mode: 'web-picker',
        contacts: deduplicateContacts(list)
      };
    } catch (e) {
      throw new Error('未选择联系人或浏览器取消了通讯录访问');
    }
  }
  return {
    mode: 'fallback',
    contacts: [],
    message: '当前浏览器不支持直接读取手机通讯录，请使用 Android App、导入 .vcf 文件或输入手机号匹配'
  };
  // #endif

  // #ifndef APP-PLUS || H5
  return { mode: 'fallback', contacts: [] };
  // #endif
}

// #ifdef APP-PLUS
function requestAndroidContactsPermission() {
  return new Promise((resolve) => {
    try {
      if (typeof plus === 'undefined' || plus.os.name !== 'Android') {
        resolve(true);
        return;
      }
      plus.android.requestPermissions(
        ['android.permission.READ_CONTACTS'],
        (result) => {
          const granted =
            result &&
            Array.isArray(result.granted) &&
            result.granted.includes('android.permission.READ_CONTACTS');
          resolve(granted);
        },
        () => resolve(false)
      );
    } catch (e) {
      resolve(true);
    }
  });
}

async function readNativeContacts() {
  const granted = await requestAndroidContactsPermission();
  if (!granted) {
    throw new Error('未获得读取手机通讯录权限，请在系统设置中开启后重试');
  }
  return new Promise((resolve, reject) => {
    if (typeof plus === 'undefined' || !plus.contacts) {
      reject(new Error('当前运行基座未包含通讯录模块'));
      return;
    }
    plus.contacts.getAddressBook(
      plus.contacts.ADDRESSBOOK_PHONE,
      (addressbook) => {
        addressbook.find(
          ['displayName', 'phoneNumbers'],
          (contacts) => {
            const list = [];
            (contacts || []).forEach((c) => {
              const name = (c.displayName || '').trim();
              (c.phoneNumbers || []).forEach((p) => {
                const phone = normalizePhone(p && p.value);
                if (phone) {
                  list.push({ name: name || phone, phone });
                }
              });
            });
            resolve({
              mode: 'native',
              contacts: deduplicateContacts(list)
            });
          },
          (err) => {
            reject(
              new Error(
                (err && err.message) || '读取手机通讯录失败，请检查权限设置'
              )
            );
          },
          { multiple: true }
        );
      },
      (err) => {
        reject(
          new Error(
            (err && err.message) || '无法打开手机通讯录，请检查系统权限'
          )
        );
      }
    );
  });
}
// #endif

/** 解码 vCard 中的 QUOTED-PRINTABLE UTF-8 姓名 */
function decodeQuotedPrintableUtf8(str) {
  try {
    const cleaned = str.replace(/=\r?\n/g, '');
    const bytes = [];
    for (let i = 0; i < cleaned.length; i++) {
      if (
        cleaned[i] === '=' &&
        /^[0-9A-Fa-f]{2}$/.test(cleaned.slice(i + 1, i + 3))
      ) {
        bytes.push(parseInt(cleaned.slice(i + 1, i + 3), 16));
        i += 2;
      } else {
        bytes.push(cleaned.charCodeAt(i));
      }
    }
    if (typeof TextDecoder !== 'undefined') {
      return new TextDecoder('utf-8').decode(new Uint8Array(bytes));
    }
    return str;
  } catch (e) {
    return str;
  }
}

/** 解析手机导出的 .vcf (vCard) 通讯录文本 */
export function parseVCard(text) {
  const blocks = String(text || '').split(/BEGIN:VCARD/i);
  const results = [];
  blocks.forEach((block) => {
    if (!block.trim()) return;
    // 合并折行（RFC 2425 / 6350）
    const unfolded = block.replace(/\r?\n[ \t]/g, '').replace(/=\r?\n/g, '');
    const lines = unfolded.split(/\r?\n/);
    let name = '';
    const phones = [];
    lines.forEach((line) => {
      if (/^FN[;:]/i.test(line)) {
        const idx = line.indexOf(':');
        if (idx > 0) {
          const meta = line.slice(0, idx).toUpperCase();
          let value = line.slice(idx + 1).trim();
          if (meta.includes('QUOTED-PRINTABLE')) {
            value = decodeQuotedPrintableUtf8(value);
          }
          if (value) name = value;
        }
      } else if (/^TEL[;:]/i.test(line)) {
        const idx = line.indexOf(':');
        if (idx > 0) {
          const phone = normalizePhone(line.slice(idx + 1));
          if (phone) phones.push(phone);
        }
      }
    });
    phones.forEach((phone) => {
      results.push({ name: name || phone, phone });
    });
  });
  return deduplicateContacts(results);
}

/** 解析手动粘贴的联系人文本（支持 "张三 13800138000"、"张三,138..." 或纯手机号列表） */
export function parseContactText(text) {
  const content = String(text || '');
  if (/BEGIN:VCARD/i.test(content)) {
    return parseVCard(content);
  }
  const results = [];
  content.split(/[\r\n;；]+/).forEach((line) => {
    const trimmed = line.trim();
    if (!trimmed) return;
    const match = trimmed.match(/(?:\+?86[\s-]?)?1[3-9]\d[\s-]?\d{4}[\s-]?\d{4}/);
    if (!match) return;
    const phone = normalizePhone(match[0]);
    if (!phone) return;
    const namePart = trimmed
      .replace(match[0], '')
      .replace(/[,，:\t-]+/g, ' ')
      .trim();
    results.push({ name: namePart || phone, phone });
  });
  return deduplicateContacts(results);
}
