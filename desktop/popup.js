const D = { mode: 'free', app: 'chatgpt', apiKey: '', model: 'claude-opus-5-5', visible: true };
const $ = (s) => document.querySelector(s);
if (location.search.includes('tab=1') || location.search.includes('welcome=1')) document.body.classList.add('tab');

chrome.storage.local.get(Object.keys(D)).then((v) => {
  const s = { ...D, ...v };
  $('#visible').checked = s.visible;
  $('#apiKey').value = s.apiKey;
  $('#model').value = s.model;
  render(s);

  $('#visible').onchange = (e) => chrome.storage.local.set({ visible: e.target.checked });
  $('#mode-free').onclick = (e) => { if (e.target.tagName !== 'BUTTON') set({ mode: 'free' }); };
  $('#mode-api').onclick = (e) => { if (!/INPUT|SELECT|OPTION/.test(e.target.tagName)) set({ mode: 'api' }); };
  document.querySelectorAll('.apps button').forEach((b) => (b.onclick = (e) => { e.preventDefault(); set({ mode: 'free', app: b.dataset.app }); }));
  $('#apiKey').oninput = (e) => { set({ apiKey: e.target.value.trim(), mode: e.target.value.trim() ? 'api' : s.mode }); flash(); };
  $('#model').onchange = (e) => { set({ model: e.target.value, mode: 'api' }); flash(); };

  function set(p) { Object.assign(s, p); chrome.storage.local.set(p); render(s); }
});

function render(s) {
  $('#mode-free').classList.toggle('on', s.mode === 'free');
  $('#mode-api').classList.toggle('on', s.mode === 'api');
  document.querySelectorAll('.apps button').forEach((b) => b.classList.toggle('on', s.mode === 'free' && b.dataset.app === s.app));
}

let t = 0;
function flash() { $('#saved').style.opacity = 1; clearTimeout(t); t = setTimeout(() => ($('#saved').style.opacity = 0), 1200); }
