const D = { mode: 'free', app: 'chatgpt', apiKey: '', model: 'claude-opus-5-5', visible: true, hero: 'mam', tab: 'home', lang: 'auto', myAsks: [], openFold: '' };
const $ = (s) => document.querySelector(s);
const isTab = location.search.includes('tab=1') || location.search.includes('welcome=1');
if (isTab) document.body.classList.add('tab');

const MODEL_NAME = { 'claude-opus-5-5': 'Opus 5.5', 'claude-sonnet-5-5': 'Sonnet 5.5', 'claude-haiku-5-5': 'Haiku 5.5' };
const APP_NAME = { chatgpt: 'ChatGPT', claude: 'Claude', gemini: 'Gemini' };

mamLangInit().then(() => chrome.storage.local.get(Object.keys(D))).then((v) => {
  const s = { ...D, ...v };
  translateDom();
  const homeA = mamAnimate($('#homeSpr'), 72, () => s.hero);
  const selA = mamAnimate($('#selSpr'), 80, () => s.hero);

  // thanh dưới: 3 thẻ như app điện thoại
  function go(p) {
    document.querySelectorAll('nav button').forEach((b) => b.classList.toggle('on', b.dataset.p === p));
    document.querySelectorAll('.page').forEach((x) => x.classList.toggle('on', x.id === 'p-' + p));
    chrome.storage.local.set({ tab: p });
  }
  document.querySelectorAll('nav button').forEach((b) => (b.onclick = () => go(b.dataset.p)));
  go(isTab && !s.openFold ? 'home' : s.tab);

  // lưới nhân vật
  const grid = $('#grid');
  for (const h of MAM_HEROES) {
    const t = document.createElement('div');
    t.className = 'tile'; t.dataset.id = h.id;
    t.innerHTML = `<img src="sprites/${h.id}.png" alt=""><b>${tr(h.name)}</b><small></small>`;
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

  // câu hỏi của bạn
  const addMine = () => { const v = $('#mineIn').value.trim(); if (!v) return; set({ myAsks: [...s.myAsks.filter((x) => x !== v), v] }); $('#mineIn').value = ''; };
  $('#mineAdd').onclick = addMine;
  $('#mineIn').onkeydown = (e) => { if (e.key === 'Enter') addMine(); };
  // ngôn ngữ: đổi xong tải lại bảng
  document.querySelectorAll('.lbtn').forEach((b) => (b.onclick = async () => {
    if (b.dataset.lang === s.lang) return;
    await chrome.storage.local.set({ lang: b.dataset.lang, tab: 'ai', openFold: 'lang' });
    location.reload();
  }));
  if (s.openFold) { const f = $('#f-' + s.openFold); if (f) f.open = true; chrome.storage.local.set({ openFold: '' }); }

  function set(p) { Object.assign(s, p); chrome.storage.local.set(p); render(s); }
});

// Mở mục này thì mục kia tự gập.
document.querySelectorAll('details').forEach((d) => d.addEventListener('toggle', () => {
  if (d.open) document.querySelectorAll('details').forEach((o) => { if (o !== d) o.open = false; });
}));

function render(s) {
  const h = mamHero(s.hero), name = tr(h.name);
  const list = $('#mineList'); list.innerHTML = '';
  s.myAsks.forEach((q) => {
    const d = document.createElement('div'); d.innerHTML = '<span></span><b title="' + tr('Xoá') + '">✕</b>';
    d.querySelector('span').textContent = '⭐ ' + q;
    d.querySelector('b').onclick = () => { s.myAsks = s.myAsks.filter((x) => x !== q); chrome.storage.local.set({ myAsks: s.myAsks }); render(s); };
    list.appendChild(d);
  });
  $('#mineSum').textContent = s.myAsks.length ? trf('{0} câu', s.myAsks.length) : tr('Chưa có câu nào');
  $('#langSum').textContent = s.lang === 'vi' ? 'Tiếng Việt' : s.lang === 'en' ? 'English' : tr('Tự động') + ' · ' + (MAM_LANG === 'vi' ? 'Tiếng Việt' : 'English');
  document.querySelectorAll('.lbtn').forEach((b) => b.classList.toggle('on', b.dataset.lang === s.lang));
  $('#helloName').textContent = trf('Hi, mình là {0} 👋', name);
  $('#selName').textContent = `${h.emoji} ${name}`;
  $('#selSkill').textContent = tr(h.skill);
  document.querySelectorAll('.tile').forEach((t) => {
    const on = t.dataset.id === h.id;
    t.classList.toggle('on', on);
    t.querySelector('small').textContent = on ? tr('✓ Đang dùng') : '';
  });
  $('#modeSum').textContent = s.mode === 'api'
    ? `⚡ Claude API · ${MODEL_NAME[s.model] || s.model}${s.apiKey ? '' : ' · ' + tr('chưa có key')}`
    : `🆓 ${tr('Miễn phí')} · ${APP_NAME[s.app] || s.app}`;
  $('#visTxt').textContent = s.visible ? trf('{0} đang hiện · Alt + M', name) : trf('{0} đang ẩn – bật để gọi ra', name);
  $('#mode-free').classList.toggle('on', s.mode === 'free');
  $('#mode-api').classList.toggle('on', s.mode === 'api');
  document.querySelectorAll('.apps button').forEach((b) => b.classList.toggle('on', s.mode === 'free' && b.dataset.app === s.app));
}

let t = 0;
function flash() { $('#saved').style.opacity = 1; clearTimeout(t); t = setTimeout(() => ($('#saved').style.opacity = 0), 1200); }

// Kiểm tra trang đang mở: Măm có hiện ở đây không?
(async () => {
  await mamLangInit();
  if (isTab) {
    $('#here').style.display = '';
    $('#hereMsg').innerHTML = tr('🎉 Cài xong rồi! Măm <b>không hiện trên trang này</b> (trang cài đặt của tiện ích). Mở <b>Facebook</b>, báo hay trang web bất kỳ là thấy Măm ở <b>mép phải</b> màn hình.<br><br>📌 Biểu tượng Măm trên thanh công cụ: bấm <b>🧩</b> (góc phải trên) → bấm <b>ghim 📌</b> cạnh "Măm".');
    $('#callMam').style.display = '';
    $('#callMam').textContent = tr('🌐 Mở thử trang web có Măm');
    $('#callMam').onclick = () => chrome.tabs.create({ url: MAM_LANG === 'en' ? 'https://www.bbc.com/news' : 'https://vnexpress.net' });
    return;
  }
  const [t] = await chrome.tabs.query({ active: true, currentWindow: true });
  if (!t) return;
  const show = (msg, btn) => { $('#here').style.display = ''; $('#hereMsg').innerHTML = msg; $('#callMam').style.display = btn ? '' : 'none'; };
  if (!/^https?:/.test(t.url || '')) {
    show(tr('Măm không vào được trang này (trang tab mới, trang cài đặt, cửa hàng tiện ích…). Anh mở <b>Facebook</b>, <b>Threads</b> hay một trang web bất kỳ là thấy Măm ở <b>mép phải</b> màn hình nha.'));
    return;
  }
  let here = false;
  try {
    const [r] = await chrome.scripting.executeScript({ target: { tabId: t.id }, func: () => !!document.getElementById('mam-ext-root') });
    here = r?.result;
  } catch (e) {}
  if (here) return;
  show(tr('Trang này chưa có Măm (thường do trang mở từ trước khi cài).'), true);
  $('#callMam').onclick = async () => {
    chrome.storage.local.set({ visible: true });
    const r = await chrome.runtime.sendMessage({ type: 'inject', tabId: t.id });
    if (r?.ok) window.close(); else show(tr('Không gọi được Măm ở trang này. Anh thử bấm <b>F5</b> tải lại trang nha.'));
  };
})();

// Dịch chữ cố định trong bảng: phần tử có data-h dịch cả HTML bên trong; còn lại dịch từng đoạn chữ.
function translateDom() {
  if (MAM_LANG !== 'en') return;
  document.documentElement.lang = 'en';
  document.querySelectorAll('[data-h]').forEach((e) => { e.innerHTML = tr(e.innerHTML.trim()); });
  const w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  const nodes = [];
  while (w.nextNode()) nodes.push(w.currentNode);
  for (const n of nodes) {
    if (n.parentElement.closest('[data-h],script,style')) continue;
    const t = n.nodeValue.trim(); if (!t) continue;
    const e = tr(t); if (e !== t) n.nodeValue = n.nodeValue.replace(t, e);
  }
  document.querySelectorAll('[placeholder],[title]').forEach((e) => {
    if (e.placeholder) e.placeholder = tr(e.placeholder);
    if (e.title) e.title = tr(e.title);
  });
}
