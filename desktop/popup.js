const D = { mode: 'free', app: 'chatgpt', apiKey: '', model: 'claude-opus-5-5', visible: true };
const $ = (s) => document.querySelector(s);
if (location.search.includes('tab=1') || location.search.includes('welcome=1')) document.body.classList.add('tab');

chrome.storage.local.get(Object.keys(D)).then((v) => {
  const s = { ...D, ...v };
  $('#visible').checked = s.visible;
  $('#apiKey').value = s.apiKey;
  $('#model').value = s.model;
  render(s);

  $('#visible').onchange = (e) => set({ visible: e.target.checked });
  if (document.body.classList.contains('tab')) $('#f-how').open = true;
  $('#mode-free').onclick = (e) => { if (e.target.tagName !== 'BUTTON') set({ mode: 'free' }); };
  $('#mode-api').onclick = (e) => { if (!/INPUT|SELECT|OPTION/.test(e.target.tagName)) set({ mode: 'api' }); };
  document.querySelectorAll('.apps button').forEach((b) => (b.onclick = (e) => { e.preventDefault(); set({ mode: 'free', app: b.dataset.app }); }));
  $('#apiKey').oninput = (e) => { set({ apiKey: e.target.value.trim(), mode: e.target.value.trim() ? 'api' : s.mode }); flash(); };
  $('#model').onchange = (e) => { set({ model: e.target.value, mode: 'api' }); flash(); };

  function set(p) { Object.assign(s, p); chrome.storage.local.set(p); render(s); }
});

const MODEL_NAME = { 'claude-opus-5-5': 'Opus 5.5', 'claude-sonnet-5-5': 'Sonnet 5.5', 'claude-haiku-5-5': 'Haiku 5.5' };
const APP_NAME = { chatgpt: 'ChatGPT', claude: 'Claude', gemini: 'Gemini' };
// Mở mục này thì mục kia tự gập.
document.querySelectorAll('details').forEach((d) => d.addEventListener('toggle', () => {
  if (d.open) document.querySelectorAll('details').forEach((o) => { if (o !== d) o.open = false; });
}));

function render(s) {
  $('#modeSum').textContent = s.mode === 'api'
    ? `⚡ Claude API · ${MODEL_NAME[s.model] || s.model}${s.apiKey ? '' : ' · chưa có key'}`
    : `🆓 Miễn phí · ${APP_NAME[s.app] || s.app}`;
  $('#visTxt').textContent = s.visible ? 'Đang hiện · Alt + M để ẩn/hiện' : 'Đang ẩn · bật công tắc để gọi Măm';
  $('#mode-free').classList.toggle('on', s.mode === 'free');
  $('#mode-api').classList.toggle('on', s.mode === 'api');
  document.querySelectorAll('.apps button').forEach((b) => b.classList.toggle('on', s.mode === 'free' && b.dataset.app === s.app));
}

let t = 0;
function flash() { $('#saved').style.opacity = 1; clearTimeout(t); t = setTimeout(() => ($('#saved').style.opacity = 0), 1200); }

// Kiểm tra trang đang mở: Măm có hiện ở đây không?
(async () => {
  if (document.body.classList.contains('tab')) return;
  const [t] = await chrome.tabs.query({ active: true, currentWindow: true });
  if (!t) return;
  const show = (msg, btn) => { $('#here').style.display = ''; $('#hereMsg').innerHTML = msg; $('#callMam').style.display = btn ? '' : 'none'; };
  if (!/^https?:/.test(t.url || '')) {
    show('Măm không vào được trang này (trang tab mới, trang cài đặt, cửa hàng tiện ích…). Anh mở <b>Facebook</b>, <b>Threads</b> hay một trang web bất kỳ là thấy Măm ở <b>mép phải</b> màn hình nha.');
    return;
  }
  let here = false;
  try {
    const [r] = await chrome.scripting.executeScript({ target: { tabId: t.id }, func: () => !!document.getElementById('mam-ext-root') });
    here = r?.result;
  } catch (e) {}
  if (here) return;
  show('Trang này chưa có Măm (thường do trang mở từ trước khi cài).', true);
  $('#callMam').onclick = async () => {
    chrome.storage.local.set({ visible: true });
    const r = await chrome.runtime.sendMessage({ type: 'inject', tabId: t.id });
    if (r?.ok) window.close(); else show('Không gọi được Măm ở trang này. Anh thử bấm <b>F5</b> tải lại trang nha.');
  };
})();
