const D = { mode: 'free', app: 'chatgpt', apiKey: '', model: 'claude-opus-5-5', visible: true, hero: 'mam', tab: 'home' };
const $ = (s) => document.querySelector(s);
const isTab = location.search.includes('tab=1') || location.search.includes('welcome=1');
if (isTab) document.body.classList.add('tab');

const MODEL_NAME = { 'claude-opus-5-5': 'Opus 5.5', 'claude-sonnet-5-5': 'Sonnet 5.5', 'claude-haiku-5-5': 'Haiku 5.5' };
const APP_NAME = { chatgpt: 'ChatGPT', claude: 'Claude', gemini: 'Gemini' };

chrome.storage.local.get(Object.keys(D)).then((v) => {
  const s = { ...D, ...v };
  const homeA = mamAnimate($('#homeSpr'), 72, () => s.hero);
  const selA = mamAnimate($('#selSpr'), 80, () => s.hero);

  // thanh dưới: 3 thẻ như app điện thoại
  function go(p) {
    document.querySelectorAll('nav button').forEach((b) => b.classList.toggle('on', b.dataset.p === p));
    document.querySelectorAll('.page').forEach((x) => x.classList.toggle('on', x.id === 'p-' + p));
    chrome.storage.local.set({ tab: p });
  }
  document.querySelectorAll('nav button').forEach((b) => (b.onclick = () => go(b.dataset.p)));
  go(isTab ? 'home' : s.tab);

  // lưới nhân vật
  const grid = $('#grid');
  for (const h of MAM_HEROES) {
    const t = document.createElement('div');
    t.className = 'tile'; t.dataset.id = h.id;
    t.innerHTML = `<img src="sprites/${h.id}.png" alt=""><b>${h.name}</b><small></small>`;
    t.onclick = () => { set({ hero: h.id }); homeA.set('chomp'); selA.set('chomp'); };
    grid.appendChild(t);
  }

  $('#visible').checked = s.visible;
  $('#apiKey').value = s.apiKey;
  $('#model').value = s.model;
  render(s);
  if (isTab) $('#f-how').open = true;

  $('#visible').onchange = (e) => set({ visible: e.target.checked });
  $('#mode-free').onclick = (e) => { if (e.target.tagName !== 'BUTTON') set({ mode: 'free' }); };
  $('#mode-api').onclick = (e) => { if (!/INPUT|SELECT|OPTION/.test(e.target.tagName)) set({ mode: 'api' }); };
  document.querySelectorAll('.apps button').forEach((b) => (b.onclick = (e) => { e.preventDefault(); set({ mode: 'free', app: b.dataset.app }); }));
  $('#apiKey').oninput = (e) => { set({ apiKey: e.target.value.trim(), mode: e.target.value.trim() ? 'api' : s.mode }); flash(); };
  $('#model').onchange = (e) => { set({ model: e.target.value, mode: 'api' }); flash(); };

  function set(p) { Object.assign(s, p); chrome.storage.local.set(p); render(s); }
});

// Mở mục này thì mục kia tự gập.
document.querySelectorAll('details').forEach((d) => d.addEventListener('toggle', () => {
  if (d.open) document.querySelectorAll('details').forEach((o) => { if (o !== d) o.open = false; });
}));

function render(s) {
  const h = mamHero(s.hero);
  $('#helloName').textContent = `Hi, mình là ${h.name} 👋`;
  $('#selName').textContent = `${h.emoji} ${h.name}`;
  $('#selSkill').textContent = h.skill;
  document.querySelectorAll('.tile').forEach((t) => {
    const on = t.dataset.id === h.id;
    t.classList.toggle('on', on);
    t.querySelector('small').textContent = on ? '✓ Đang dùng' : '';
  });
  $('#modeSum').textContent = s.mode === 'api'
    ? `⚡ Claude API · ${MODEL_NAME[s.model] || s.model}${s.apiKey ? '' : ' · chưa có key'}`
    : `🆓 Miễn phí · ${APP_NAME[s.app] || s.app}`;
  $('#visTxt').textContent = s.visible ? `${h.name} đang hiện · Alt + M` : `${h.name} đang ẩn – bật để gọi ra`;
  $('#mode-free').classList.toggle('on', s.mode === 'free');
  $('#mode-api').classList.toggle('on', s.mode === 'api');
  document.querySelectorAll('.apps button').forEach((b) => b.classList.toggle('on', s.mode === 'free' && b.dataset.app === s.app));
}

let t = 0;
function flash() { $('#saved').style.opacity = 1; clearTimeout(t); t = setTimeout(() => ($('#saved').style.opacity = 0), 1200); }

// Kiểm tra trang đang mở: Măm có hiện ở đây không?
(async () => {
  if (isTab) {
    $('#here').style.display = '';
    $('#hereMsg').innerHTML = '🎉 Cài xong rồi! Măm <b>không hiện trên trang này</b> (trang cài đặt của tiện ích). Mở <b>Facebook</b>, báo hay trang web bất kỳ là thấy Măm ở <b>mép phải</b> màn hình.<br><br>📌 Biểu tượng Măm trên thanh công cụ: bấm <b>🧩</b> (góc phải trên) → bấm <b>ghim 📌</b> cạnh "Măm".';
    $('#callMam').style.display = '';
    $('#callMam').textContent = '🌐 Mở thử trang web có Măm';
    $('#callMam').onclick = () => chrome.tabs.create({ url: 'https://vnexpress.net' });
    return;
  }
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
