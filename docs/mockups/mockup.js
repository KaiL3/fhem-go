/*
 * Shared helpers for the FHEM Android app mockups:
 * icons, system bars, navigation, deterministic demo data and SVG charts.
 */

// Material icon paths (24x24 viewBox) plus a few simple custom glyphs.
const ICONS = {
  home: '<path d="M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"/>',
  rooms: '<path d="M3 13h8V3H3v10zm0 8h8v-6H3v6zm10 0h8V11h-8v10zm0-18v6h8V3h-8z"/>',
  chart: '<path d="M3.5 18.49l6-6.01 4 4L22 6.92l-1.41-1.41-7.09 7.97-4-4L2 16.99z"/>',
  bolt: '<path d="M7 2v11h3v9l7-12h-4l4-8z"/>',
  search: '<path d="M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"/>',
  more: '<path d="M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z"/>',
  back: '<path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z"/>',
  add: '<path d="M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z"/>',
  remove: '<path d="M19 13H5v-2h14v2z"/>',
  check: '<path d="M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z"/>',
  close: '<path d="M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"/>',
  power: '<path d="M13 3h-2v10h2V3zm4.83 2.17l-1.42 1.42A6.92 6.92 0 0 1 19 12c0 3.87-3.13 7-7 7s-7-3.13-7-7c0-2.19 1.01-4.14 2.58-5.42L6.17 5.17A8.93 8.93 0 0 0 3 12a9 9 0 0 0 18 0c0-2.74-1.23-5.18-3.17-6.83z"/>',
  bulb: '<path d="M9 21c0 .55.45 1 1 1h4c.55 0 1-.45 1-1v-1H9v1zm3-19C8.14 2 5 5.14 5 9c0 2.38 1.19 4.47 3 5.74V17c0 .55.45 1 1 1h6c.55 0 1-.45 1-1v-2.26c1.81-1.27 3-3.36 3-5.74 0-3.86-3.14-7-7-7z"/>',
  thermo: '<path d="M15 13V5c0-1.66-1.34-3-3-3S9 3.34 9 5v8a5 5 0 1 0 6 0zm-4-8c0-.55.45-1 1-1s1 .45 1 1h-1v1h1v2h-1v1h1v2h-2V5z"/>',
  lock: '<path d="M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z"/>',
  tv: '<path d="M21 3H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h5v2h8v-2h5c1.1 0 1.99-.9 1.99-2L23 5c0-1.1-.9-2-2-2zm0 14H3V5h18v12z"/>',
  drop: '<path d="M12 2c-5.33 4.55-8 8.48-8 11.8 0 4.98 3.8 8.2 8 8.2s8-3.22 8-8.2c0-3.32-2.67-7.25-8-11.8z"/>',
  up: '<path d="M7.41 15.41L12 10.83l4.59 4.58L18 14l-6-6-6 6z"/>',
  down: '<path d="M7.41 8.59L12 13.17l4.59-4.58L18 10l-6 6-6-6z"/>',
  stop: '<path d="M7 7h10v10H7z"/>',
  left: '<path d="M15.41 7.41L14 6l-6 6 6 6 1.41-1.41L10.83 12z"/>',
  right: '<path d="M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z"/>',
  expand: '<path d="M16.59 8.59L12 13.17 7.41 8.59 6 10l6 6 6-6z"/>',
  collapse: '<path d="M12 8l-6 6 1.41 1.41L12 10.83l4.59 4.58L18 14z"/>',
  dropdown: '<path d="M7 10l5 5 5-5z"/>',
  pause: '<path d="M6 19h4V5H6v14zm8-14v14h4V5h-4z"/>',
  warning: '<path d="M1 21h22L12 2 1 21zm12-3h-2v-2h2v2zm0-4h-2v-4h2v4z"/>',
  fullscreen: '<path d="M7 14H5v5h5v-2H7v-3zm-2-4h2V7h3V5H5v5zm12 7h-3v2h5v-5h-2v3zM14 5v2h3v3h2V5h-5z"/>',
  star: '<path d="M22 9.24l-7.19-.62L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21 12 17.27 18.18 21l-1.63-7.03L22 9.24zM12 15.4l-3.76 2.27 1-4.28-3.32-2.88 4.38-.38L12 6.1l1.71 4.04 4.38.38-3.32 2.88 1 4.28L12 15.4z"/>',
  settings: '<path d="M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.49.49 0 0 0-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54a.48.48 0 0 0-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96a.49.49 0 0 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6A3.6 3.6 0 1 1 12 8.4a3.6 3.6 0 0 1 0 7.2z"/>',
  checkCircle: '<path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-2 15l-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z"/>',
  copy: '<path d="M16 1H4c-1.1 0-2 .9-2 2v14h2V3h12V1zm3 4H8c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h11c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm0 16H8V7h11v14z"/>',
  filter: '<path d="M10 18h4v-2h-4v2zM3 6v2h18V6H3zm3 7h12v-2H6v2z"/>',
  moon: '<path d="M12.34 2.02C6.59 1.82 2 6.42 2 12c0 5.52 4.48 10 10 10 3.71 0 6.93-2.02 8.66-5.02-7.51-.25-12.09-8.43-8.32-14.96z"/>',
  timer: '<path d="M15 1H9v2h6V1zm-4 13h2V8h-2v6zm8.03-6.61 1.42-1.42c-.43-.51-.9-.99-1.41-1.41l-1.42 1.42A8.96 8.96 0 0 0 12 4c-4.97 0-9 4.03-9 9s4.02 9 9 9 9-4.03 9-9c0-2.12-.74-4.07-1.97-5.61zM12 20c-3.87 0-7-3.13-7-7s3.13-7 7-7 7 3.13 7 7-3.13 7-7 7z"/>',
  walk: '<path d="M13.5 5.5c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zM9.8 8.9 7 23h2.1l1.8-8 2.1 2v6h2v-7.5l-2.1-2 .6-3A7.3 7.3 0 0 0 19 13v-2c-1.9 0-3.5-1-4.3-2.4l-1-1.6c-.4-.6-1-1-1.7-1-.3 0-.5.1-.8.1L6 8.3V13h2V9.6l1.8-.7"/>',
  touch: '<path d="M9 11.24V7.5a2.5 2.5 0 0 1 5 0v3.74c1.21-.81 2-2.18 2-3.74C16 5.01 13.99 3 11.5 3S7 5.01 7 7.5c0 1.56.79 2.93 2 3.74zm9.84 4.63-4.54-2.26c-.17-.07-.35-.11-.54-.11H13v-6c0-.83-.67-1.5-1.5-1.5S10 6.67 10 7.5v10.74l-3.43-.72c-.08-.01-.15-.03-.24-.03-.31 0-.59.13-.79.33l-.79.8 4.94 4.94c.27.27.65.44 1.06.44h6.79c.75 0 1.33-.55 1.44-1.28l.75-5.27c.01-.07.02-.14.02-.2 0-.62-.38-1.16-.91-1.38z"/>',
  clock: '<path d="M11.99 2C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12S17.52 2 11.99 2zM12 20c-4.42 0-8-3.58-8-8s3.58-8 8-8 8 3.58 8 8-3.58 8-8 8zm.5-13H11v6l5.25 3.15.75-1.23-4.5-2.67z"/>',
  tune: '<path d="M3 17v2h6v-2H3zM3 5v2h10V5H3zm10 16v-2h8v-2h-8v-2h-2v6h2zM7 9v2H3v2h4v2h2V9H7zm14 4v-2H11v2h10zm-6-4h2V7h4V5h-4V3h-2v6z"/>',
  window: '<path d="M4 3h16a1 1 0 0 1 1 1v16a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1zm1 2v6h6V5H5zm8 0v6h6V5h-6zM5 13v6h6v-6H5zm8 0v6h6v-6h-6z"/>',
  blinds: '<path d="M3 3h18v2h-1v12h-7v1.27a2 2 0 1 1-2 0V17H4V5H3V3zm3 2v2h12V5H6zm0 4v2h12V9H6zm0 4v2h12v-2H6z"/>',
  door: '<path d="M19 19V5c0-1.1-.9-2-2-2H7c-1.1 0-2 .9-2 2v14H3v2h18v-2h-2zm-3-6h-2v-2h2v2z"/>',
  palette: '<path d="M12 3a9 9 0 0 0 0 18c.83 0 1.5-.67 1.5-1.5 0-.39-.15-.74-.39-1.01-.23-.26-.38-.61-.38-.99 0-.83.67-1.5 1.5-1.5H16c2.76 0 5-2.24 5-5 0-4.42-4.03-8-9-8zm-5.5 9a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3zm3-4a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3zm5 0a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3zm3 4a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3z"/>',
  signal: '<path d="M2 22h20V2z"/>',
  wifi: '<path d="M1 9l2 2c4.97-4.97 13.03-4.97 18 0l2-2C16.93 2.93 7.08 2.93 1 9zm8 8l3 3 3-3a4.24 4.24 0 0 0-6 0zm-4-4l2 2a7.07 7.07 0 0 1 10 0l2-2C15.14 9.14 8.87 9.14 5 13z"/>',
  battery: '<path d="M15.67 4H14V2h-4v2H8.33C7.6 4 7 4.6 7 5.33v15.33C7 21.4 7.6 22 8.33 22h7.33c.74 0 1.34-.6 1.34-1.33V5.33C17 4.6 16.4 4 15.67 4z"/>',
  shield: '<path d="M12 1L3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4zm1 16h-2v-2h2v2zm0-4h-2V7h2v6z"/>',
  sync: '<path d="M12 4V1L8 5l4 4V6c3.31 0 6 2.69 6 6 0 1.01-.25 1.97-.7 2.8l1.46 1.46A7.93 7.93 0 0 0 20 12c0-4.42-3.58-8-8-8zm0 14c-3.31 0-6-2.69-6-6 0-1.01.25-1.97.7-2.8L5.24 7.74A7.93 7.93 0 0 0 4 12c0 4.42 3.58 8 8 8v3l4-4-4-4v3z"/>',
};

function icon(name, size = 24, extra = "") {
  return `<svg class="icon" viewBox="0 0 24 24" width="${size}" height="${size}" ${extra} aria-hidden="true">${ICONS[name] || ""}</svg>`;
}

// ---------- Deterministic demo data ----------

// Cosine interpolation between [hour, value] keyframes plus seeded noise.
function series(keyframes, stepMinutes, noise, seed) {
  let s = seed >>> 0;
  const rnd = () => {
    s = (s + 0x6d2b79f5) >>> 0;
    let t = s;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
  const out = [];
  let drift = 0;
  for (let m = 0; m <= 24 * 60; m += stepMinutes) {
    const h = m / 60;
    let i = 0;
    while (i < keyframes.length - 2 && keyframes[i + 1][0] < h) i++;
    const [h0, v0] = keyframes[i];
    const [h1, v1] = keyframes[i + 1];
    const f = (1 - Math.cos(Math.PI * Math.min(1, Math.max(0, (h - h0) / (h1 - h0))))) / 2;
    drift = drift * 0.7 + (rnd() - 0.5) * noise;
    out.push({ t: h, v: v0 + (v1 - v0) * f + drift });
  }
  return out;
}

const TEMP_DAY = series(
  [[0, 20.9], [3, 20.5], [5.5, 20.3], [6.5, 21.4], [8, 22.1], [10, 21.7], [12, 21.5], [14, 22.3],
   [15.5, 22.8], [17, 22.1], [18.5, 21.6], [20, 22.0], [22, 21.6], [24, 21.0]], 10, 0.12, 7);
const HUM_DAY = series(
  [[0, 47], [5, 48], [7, 53], [8, 50], [11, 46], [14, 43], [16, 42], [18.5, 48], [19.5, 51],
   [21, 48], [24, 46]], 10, 0.9, 11);

const fmt = (v, d = 1) => v.toFixed(d);

// ---------- Charts (single axis per panel, see dataviz rules) ----------

function lineChart(o) {
  const { w, h, data, yMin, yMax, yStep, color, decimals = 0, crosshair, fill = true, xTicks = [0, 6, 12, 18, 24] } = o;
  const m = { l: 34, r: 10, t: 8, b: 22 };
  const pw = w - m.l - m.r, ph = h - m.t - m.b;
  const x = (t) => m.l + (t / 24) * pw;
  const y = (v) => m.t + (1 - (v - yMin) / (yMax - yMin)) * ph;
  let g = "";
  for (let v = yMin; v <= yMax + 1e-9; v += yStep) {
    g += `<line x1="${m.l}" x2="${w - m.r}" y1="${y(v)}" y2="${y(v)}" stroke="var(--grid)" stroke-width="1"/>`;
    g += `<text x="${m.l - 6}" y="${y(v) + 4}" text-anchor="end" font-size="11" fill="var(--ink-2)" style="font-variant-numeric:tabular-nums">${fmt(v, decimals)}</text>`;
  }
  g += `<line x1="${m.l}" x2="${w - m.r}" y1="${m.t + ph}" y2="${m.t + ph}" stroke="var(--axis)" stroke-width="1"/>`;
  for (const t of xTicks) {
    // Skip a tick label that would collide with the crosshair time pill
    if (crosshair !== undefined && Math.abs(x(t) - x(crosshair)) < 44) continue;
    const anchor = t === 0 ? "start" : t === 24 ? "end" : "middle";
    g += `<text x="${x(t)}" y="${h - 6}" text-anchor="${anchor}" font-size="11" fill="var(--ink-2)">${String(t).padStart(2, "0")}:00</text>`;
  }
  const pts = data.map((p) => `${x(p.t).toFixed(1)},${y(p.v).toFixed(1)}`);
  const line = `M${pts.join("L")}`;
  if (fill) {
    g += `<path d="${line}L${x(data[data.length - 1].t)},${m.t + ph}L${x(data[0].t)},${m.t + ph}Z" fill="${color}" opacity="0.10"/>`;
  }
  g += `<path d="${line}" fill="none" stroke="${color}" stroke-width="2" stroke-linejoin="round" stroke-linecap="round"/>`;
  if (crosshair !== undefined) {
    const p = data.reduce((a, b) => (Math.abs(b.t - crosshair) < Math.abs(a.t - crosshair) ? b : a));
    g += `<line x1="${x(p.t)}" x2="${x(p.t)}" y1="${m.t}" y2="${m.t + ph}" stroke="var(--on-surface-variant)" stroke-width="1"/>`;
    g += `<circle cx="${x(p.t)}" cy="${y(p.v)}" r="5" fill="${color}" stroke="var(--chart-surface)" stroke-width="2"/>`;
    const hh = Math.floor(p.t), mm = Math.round((p.t - hh) * 60);
    const label = `${String(hh).padStart(2, "0")}:${String(mm).padStart(2, "0")}`;
    g += `<rect x="${x(p.t) - 22}" y="${h - 19}" width="44" height="18" rx="9" fill="var(--inverse-surface)"/>`;
    g += `<text x="${x(p.t)}" y="${h - 6}" text-anchor="middle" font-size="11" font-weight="600" fill="var(--inverse-on-surface)">${label}</text>`;
  }
  return `<svg width="${w}" height="${h}" viewBox="0 0 ${w} ${h}">${g}</svg>`;
}

function sparkline(o) {
  const { w, h, data, color } = o;
  const vs = data.map((p) => p.v);
  const lo = Math.min(...vs), hi = Math.max(...vs);
  const x = (t) => 2 + (t / 24) * (w - 4);
  const y = (v) => 4 + (1 - (v - lo) / (hi - lo)) * (h - 8);
  const line = `M${data.map((p) => `${x(p.t).toFixed(1)},${y(p.v).toFixed(1)}`).join("L")}`;
  const last = data[data.length - 1];
  return `<svg width="${w}" height="${h}" viewBox="0 0 ${w} ${h}">
    <path d="${line}L${x(last.t)},${h}L${x(0)},${h}Z" fill="${color}" opacity="0.10"/>
    <path d="${line}" fill="none" stroke="${color}" stroke-width="2" stroke-linejoin="round" stroke-linecap="round"/>
    <circle cx="${x(last.t)}" cy="${y(last.v)}" r="4" fill="${color}" stroke="var(--chart-surface)" stroke-width="2"/>
  </svg>`;
}

// Circular dial (thermostat / knob): 270 degree arc, value handle, optional "current" marker.
function dial(o) {
  const { size = 280, min = 5, max = 30, value, current, stroke = 20, unit = "°", label = "Target", sub = "" } = o;
  const c = size / 2, r = c - stroke - 14;
  const ang = (v) => 135 + (270 * (v - min)) / (max - min);
  const pt = (a, rad = r) => [c + rad * Math.cos((a * Math.PI) / 180), c + rad * Math.sin((a * Math.PI) / 180)];
  const arc = (a0, a1) => {
    const [x0, y0] = pt(a0), [x1, y1] = pt(a1);
    return `M${x0.toFixed(1)},${y0.toFixed(1)} A${r},${r} 0 ${a1 - a0 > 180 ? 1 : 0} 1 ${x1.toFixed(1)},${y1.toFixed(1)}`;
  };
  const [hx, hy] = pt(ang(value));
  let g = `<path d="${arc(135, 405)}" fill="none" stroke="var(--secondary-container)" stroke-width="${stroke}" stroke-linecap="round"/>`;
  g += `<path d="${arc(135, ang(value))}" fill="none" stroke="var(--primary)" stroke-width="${stroke}" stroke-linecap="round"/>`;
  if (current !== undefined) {
    // "Current value" tick sits outside the handle so both stay readable
    const [ix, iy] = pt(ang(current), r + stroke / 2 + 8);
    const [ox, oy] = pt(ang(current), r + stroke / 2 + 16);
    g += `<line x1="${ix}" y1="${iy}" x2="${ox}" y2="${oy}" stroke="var(--on-surface)" stroke-width="3" stroke-linecap="round"/>`;
  }
  g += `<circle cx="${hx}" cy="${hy}" r="${stroke / 2 + 4}" fill="var(--primary)" stroke="var(--surface-lowest)" stroke-width="4"/>`;
  const [sx, sy] = pt(135, r + stroke + 2), [ex, ey] = pt(405, r + stroke + 2);
  g += `<text x="${sx + 8}" y="${sy + 10}" font-size="12" fill="var(--on-surface-variant)" text-anchor="middle">${min}${unit}</text>`;
  g += `<text x="${ex - 8}" y="${ey + 10}" font-size="12" fill="var(--on-surface-variant)" text-anchor="middle">${max}${unit}</text>`;
  g += `<text x="${c}" y="${c - size * 0.13}" font-size="${size * 0.05}" fill="var(--on-surface-variant)" text-anchor="middle">${label}</text>`;
  g += `<text x="${c}" y="${c + size * 0.07}" font-size="${size * 0.2}" font-weight="600" fill="var(--on-surface)" text-anchor="middle">${fmt(value)}${unit}</text>`;
  if (sub) g += `<text x="${c}" y="${c + size * 0.19}" font-size="${size * 0.05}" fill="var(--on-surface-variant)" text-anchor="middle">${sub}</text>`;
  return `<svg width="${size}" height="${size}" viewBox="0 0 ${size} ${size}">${g}</svg>`;
}

function stats(data) {
  const vs = data.map((p) => p.v);
  return {
    min: Math.min(...vs),
    max: Math.max(...vs),
    avg: vs.reduce((a, b) => a + b, 0) / vs.length,
    cur: vs[vs.length - 1],
  };
}

function valueAt(data, t) {
  return data.reduce((a, b) => (Math.abs(b.t - t) < Math.abs(a.t - t) ? b : a)).v;
}

// ---------- Page assembly ----------

const NAV = [
  ["start", "home", "Home"],
  ["rooms", "rooms", "Rooms"],
  ["charts", "chart", "Charts"],
  ["events", "bolt", "Events"],
];

function navItems(active) {
  return NAV.map(([id, ic, label]) =>
    `<div class="nav-item ${id === active ? "active" : ""}"><span class="pill">${icon(ic)}</span>${label}</div>`).join("");
}

document.addEventListener("DOMContentLoaded", () => {
  const theme = new URLSearchParams(location.search).get("theme");
  if (theme) document.body.dataset.theme = theme;

  document.querySelectorAll("[data-statusbar]").forEach((el) => {
    el.outerHTML = `<div class="statusbar"><span>15:30</span><span class="sb-icons">${icon("wifi", 17)}${icon("signal", 15)}${icon("battery", 17)}</span></div>`;
  });
  document.querySelectorAll("[data-gesturebar]").forEach((el) => { el.outerHTML = '<div class="gesturebar"></div>'; });
  document.querySelectorAll("nav.navbar").forEach((el) => { el.innerHTML = navItems(el.dataset.active); });
  document.querySelectorAll("nav.rail").forEach((el) => { el.insertAdjacentHTML("beforeend", navItems(el.dataset.active)); });
  document.querySelectorAll("i[data-icon]").forEach((el) => {
    el.outerHTML = icon(el.dataset.icon, Number(el.dataset.size || 24));
  });
  if (typeof render === "function") render();
});
