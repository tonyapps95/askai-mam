// Nhân vật của Măm (giống app điện thoại). Hình lấy từ sprites/<id>.webp:
// 4 hàng khung 128px: nghỉ (30 khung), đói/há miệng (8), đớp (10), vui (1).
var MAM_HEROES = [
  { id: 'mam', emoji: '😋', name: 'Măm', skill: 'Đớp từng món' },
  { id: 'granny', emoji: '👵', name: 'Bà Tư cầm vợt', skill: 'Vợt nhanh từng món' },
  { id: 'grandpa', emoji: '👴', name: 'Ông Ba quăng lưới', skill: 'Vẽ vòng quây lưới' },
  { id: 'chubby', emoji: '🧸', name: 'Bé Mũm ôm chữ', skill: 'Ôm trọn cả bài' },
  { id: 'gravity', emoji: '🌀', name: 'Hắc Tinh', skill: 'Hố đen hút cả màn hình' },
  { id: 'zap', emoji: '⚡', name: 'Lôi Cầu', skill: 'Sét giật dây chuyền' },
  { id: 'water', emoji: '🌊', name: 'Thuỷ Cầu', skill: 'Lốc xoáy nước' },
  { id: 'fire', emoji: '🔥', name: 'Hoả Cầu', skill: 'Thiêu thành tro' },
  { id: 'wind', emoji: '🌪️', name: 'Phong Cầu', skill: 'Gió lốc cuốn lên' },
  { id: 'earth', emoji: '🪨', name: 'Thổ Cầu', skill: 'Hoá đá vỡ vụn' },
  { id: 'light', emoji: '☀️', name: 'Quang Cầu', skill: 'Tan thành ánh sáng' },
  { id: 'dark', emoji: '🌑', name: 'Ám Cầu', skill: 'Bóng tối nuốt chửng' },
];
var MAM_ROWS = { idle: [0, 30, 130], hungry: [1, 8, 60], chomp: [2, 10, 50], happy: [3, 1, 200] };
function mamHero(id) { return MAM_HEROES.find((h) => h.id === id) || MAM_HEROES[0]; }

// Hoạt ảnh nhân vật trên một phần tử (nền là tấm sprite). Trả về hàm đổi tâm trạng.
function mamAnimate(el, size, getHero, getFlip) {
  let mood = 'idle', at = performance.now(), timer = 0, src = '';
  function frame() {
    const h = getHero();
    const url = chrome.runtime.getURL('sprites/' + h + '.webp');
    if (url !== src) { src = url; el.style.backgroundImage = `url("${url}")`; el.style.backgroundSize = `${size * 30}px ${size * 4}px`; }
    let row = mood, t = performance.now() - at;
    if (mood === 'chomp' && t > 500) { row = 'chew'; }
    if (mood === 'chew' || row === 'chew') {
      // nhai: lặp các khung cuối của cú đớp, ~1.4 giây rồi vui
      if (t > (mood === 'chomp' ? 1900 : 1400)) { set('happy'); return; }
      const k = 6 + Math.floor(t / 70) % 4;
      return draw(2, k, 70);
    }
    if (mood === 'happy' && t > 900) { set('idle'); return; }
    const [r, n, dt] = MAM_ROWS[row] || MAM_ROWS.idle;
    const k = mood === 'chomp' ? Math.min(n - 1, Math.floor(t / dt)) : Math.floor(t / dt) % n;
    draw(r, k, dt);
  }
  function draw(r, k, dt) {
    el.style.backgroundPosition = `${-k * size}px ${-r * size}px`;
    el.style.transform = getFlip && getFlip() ? 'scaleX(-1)' : '';
    timer = setTimeout(frame, dt);
  }
  function set(m) { mood = m; at = performance.now(); clearTimeout(timer); frame(); }
  set('idle');
  return { set, get mood() { return mood; }, refresh: () => { clearTimeout(timer); frame(); } };
}
