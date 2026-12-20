// Ngôn ngữ: chữ trong code viết tiếng Việt, bọc bằng tr('…') / trf('… {0}', x); bản tiếng Anh tra trong en.js.
// Cài đặt 'lang' trong chrome.storage: 'auto' (theo trình duyệt: vi → Việt, còn lại → English), 'vi', 'en'.
var MAM_LANG = 'vi';
function mamPickLang(s) {
  if (s === 'vi' || s === 'en') return s;
  return /^vi/i.test(navigator.language || '') ? 'vi' : 'en';
}
async function mamLangInit() {
  const v = await chrome.storage.local.get('lang');
  MAM_LANG = mamPickLang(v.lang);
  return MAM_LANG;
}
function tr(vi) { return MAM_LANG === 'en' && typeof MAM_EN !== 'undefined' && MAM_EN[vi] != null ? MAM_EN[vi] : vi; }
function trf(vi, ...a) { return tr(vi).replace(/\{(\d)\}/g, (m, i) => (a[i] == null ? '' : a[i])); }
