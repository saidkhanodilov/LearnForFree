// Shared helpers for every page: Supabase client, API calls, the app shell (header, phone tab bar,
// streak and XP chips) and small UI helpers.

let clientPromise;

let configPromise;

/** Public settings from the server: Supabase URL and key, and the push (VAPID) key when reminders are on. */
export function appConfig() {
  if (!configPromise) {
    configPromise = fetch('/api/config').then((r) => r.json());
  }
  return configPromise;
}

/** The Supabase browser client (auth only; all data goes through our Java API). */
export function supabase() {
  if (!clientPromise) {
    clientPromise = appConfig().then((c) =>
      window.supabase.createClient(c.supabaseUrl, c.supabaseKey, {
        auth: { persistSession: true, autoRefreshToken: true, detectSessionInUrl: true, flowType: 'implicit' },
      }));
  }
  return clientPromise;
}

export async function getSession() {
  const sb = await supabase();
  const { data } = await sb.auth.getSession();
  return data.session;
}

export class ApiError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

/** XP rewards. These mirror Gamification.java on the server, which is the source of truth for totals. */
export const XP = { lesson: 10, quiz: 30 };

/** The learner's time zone, so "today" and reminder times follow their clock. */
export function timeZone() {
  try {
    return Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC';
  } catch {
    return 'UTC';
  }
}

/**
 * Calls the Java API with the current access token.
 * body: plain object (sent as JSON) or FormData.
 */
export async function api(path, { method = 'GET', body } = {}) {
  const session = await getSession();
  const headers = { Accept: 'application/json' };
  if (session) headers.Authorization = `Bearer ${session.access_token}`;
  let payload;
  if (body instanceof FormData) payload = body;
  else if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
    payload = JSON.stringify(body);
  }
  const res = await fetch(path, { method, headers, body: payload });
  if (res.status === 204) return null;
  const data = await res.json().catch(() => null);
  if (!res.ok) {
    if (res.status === 401 && session) {
      // Token was rejected (expired, revoked, or user deleted): start over.
      const sb = await supabase();
      await sb.auth.signOut({ scope: 'local' });
      goToLogin();
    }
    throw new ApiError(res.status, data?.detail || 'Request failed. Please try again.');
  }
  return data;
}

/** Upload with progress (fetch cannot report upload progress). */
export async function upload(path, formData, onProgress) {
  const session = await getSession();
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open('POST', path);
    xhr.setRequestHeader('Authorization', `Bearer ${session.access_token}`);
    xhr.setRequestHeader('Accept', 'application/json');
    xhr.upload.onprogress = (e) => e.lengthComputable && onProgress?.(e.loaded / e.total);
    xhr.onload = () => {
      let data = null;
      try { data = JSON.parse(xhr.responseText); } catch { /* empty body */ }
      if (xhr.status >= 200 && xhr.status < 300) resolve(data);
      else reject(new ApiError(xhr.status, data?.detail || 'Upload failed'));
    };
    xhr.onerror = () => reject(new ApiError(0, 'Network error during upload'));
    xhr.send(formData);
  });
}

/** Only same-site paths are allowed as redirect targets (prevents open redirects). */
export function safeNext(value, fallback = '/dashboard') {
  if (typeof value === 'string' && value.startsWith('/') && !value.startsWith('//') && !value.startsWith('/\\')) {
    return value;
  }
  return fallback;
}

export function goToLogin() {
  const next = location.pathname + location.search;
  location.replace(`/login?next=${encodeURIComponent(next)}`);
}

/** Redirects to /login unless signed in. With admin: true, also requires the admin role. */
export async function requireUser({ admin = false, teacher = false } = {}) {
  const session = await getSession();
  if (!session) {
    goToLogin();
    return new Promise(() => {}); // never resolves; page is navigating away
  }
  if (admin || teacher) {
    const check = await api('/api/session/check', { method: 'POST' });
    const allowed = admin ? check.admin : (check.teacher || check.admin);
    if (!allowed) {
      // The dashboard explains why the page was not opened.
      location.replace(`/dashboard?access=${admin ? 'admin' : 'teacher'}`);
      return new Promise(() => {});
    }
  }
  return session;
}

// ---------- DOM helpers ----------

/** Tiny element builder. Strings are always inserted as text (never HTML). */
export function h(tag, props, ...children) {
  const el = document.createElement(tag);
  for (const [key, value] of Object.entries(props || {})) {
    if (value == null || value === false) continue;
    if (key === 'class') el.className = value;
    else if (key === 'css') for (const [p, v] of Object.entries(value)) el.style.setProperty(p, v);
    else if (key === 'value') el.value = value;
    else if (key === 'trustedHtml') el.innerHTML = value; // only for server-sanitised Markdown
    else if (key.startsWith('on') && typeof value === 'function') el.addEventListener(key.slice(2).toLowerCase(), value);
    else if (key in el && typeof value !== 'string') el[key] = value;
    else el.setAttribute(key, value === true ? '' : value);
  }
  for (const child of children.flat(Infinity)) {
    if (child == null || child === false) continue;
    el.append(child instanceof Node ? child : String(child));
  }
  return el;
}

export const $ = (sel, root = document) => root.querySelector(sel);

// Stroke icons on a 24px grid. Names are stable: pages refer to them by name.
const ICONS = {
  play: '<path d="M8 5.5v13l10-6.5z" fill="currentColor" stroke="none"/>',
  article: '<path d="M6 3h9l4 4v14H6z"/><path d="M15 3v4h4M9 12h7M9 16h7"/>',
  files: '<path d="M4 7a2 2 0 0 1 2-2h4l2 2h6a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z"/>',
  check: '<path d="M5 12.5l4.5 4.5L19 7.5" stroke-width="3"/>',
  download: '<path d="M12 4v11M7 10.5l5 5 5-5M5 20h14"/>',
  back: '<path d="M15 5l-7 7 7 7"/>',
  next: '<path d="M9 5l7 7-7 7"/>',
  up: '<path d="M6 15l6-6 6 6"/>',
  down: '<path d="M6 9l6 6 6-6"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  edit: '<path d="M4 20h4L19 9l-4-4L4 16z"/>',
  trash: '<path d="M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13"/>',
  clock: '<circle cx="12" cy="12" r="8.5"/><path d="M12 7.5V12l3 2"/>',
  menu: '<path d="M4 7h16M4 12h16M4 17h16"/>',
  close: '<path d="M6 6l12 12M18 6L6 18"/>',
  upload: '<path d="M12 20V9M7 13.5l5-5 5 5M5 4h14"/>',
  quiz: '<path d="M9 6h11M9 12h11M9 18h11"/><path d="M3.5 6l1.5 1.5L7.5 5M3.5 12l1.5 1.5L7.5 11M3.5 18l1.5 1.5L7.5 17"/>',
  eye: '<path d="M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z"/><circle cx="12" cy="12" r="2.8"/>',
  home: '<path d="M4 11l8-7 8 7"/><path d="M6 10v10h4v-6h4v6h4V10"/>',
  learn: '<path d="M4 5.5A2.5 2.5 0 0 1 6.5 3H20v15H6.5A2.5 2.5 0 0 0 4 20.5z"/><path d="M4 20.5A2.5 2.5 0 0 0 6.5 23H20v-5"/>',
  user: '<circle cx="12" cy="8.5" r="4"/><path d="M4.5 21c1-4 4-6 7.5-6s6.5 2 7.5 6"/>',
  shield: '<path d="M12 3l8 3v6c0 4.5-3.4 8-8 9-4.6-1-8-4.5-8-9V6z"/><path d="M9 12l2 2 4-4"/>',
  flame: '<path d="M12 3c.5 3.2 4.5 5.4 4.5 10a4.5 4.5 0 0 1-9 0c0-2 1-3.4 2-4.5.3 1.6 1 2.5 2 3C11.2 8.6 11.3 5.8 12 3z" fill="currentColor" stroke="none"/>',
  bolt: '<path d="M13 2.5L4.5 13.5H11L10 21.5l8.5-11H12z" fill="currentColor" stroke="none"/>',
  bell: '<path d="M6 16V11a6 6 0 1 1 12 0v5l1.5 2h-15z"/><path d="M10 20.5a2 2 0 0 0 4 0"/>',
  search: '<circle cx="11" cy="11" r="6.5"/><path d="M20 20l-4.2-4.2"/>',
  chart: '<path d="M4 20V4M4 20h16"/><path d="M8 16v-4M12 16V8M16 16v-6"/>',
  users: '<circle cx="9" cy="8.5" r="3.5"/><path d="M2.5 20c.6-3.4 3.2-5.5 6.5-5.5s5.9 2.1 6.5 5.5"/><path d="M16 5.2a3.5 3.5 0 0 1 0 6.6M18.5 14.8c1.6.7 2.6 2.5 3 5.2"/>',
  layers: '<path d="M12 3l9 5-9 5-9-5z"/><path d="M3 13l9 5 9-5"/>',
  logout: '<path d="M14 4h4a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-4"/><path d="M10 16l-4-4 4-4M6 12h11"/>',
  target: '<circle cx="12" cy="12" r="8.5"/><circle cx="12" cy="12" r="4.5"/><circle cx="12" cy="12" r="1" fill="currentColor"/>',
  check_circle: '<circle cx="12" cy="12" r="9"/><path d="M8 12.5l2.7 2.7L16 9.5"/>',
  sparkle: '<path d="M12 3v4M12 17v4M3 12h4M17 12h4M6 6l2.5 2.5M15.5 15.5L18 18M6 18l2.5-2.5M15.5 8.5L18 6"/>',
  send: '<path d="M4 12l16-8-6 16-2.5-6.5z"/><path d="M11.5 13.5L20 4"/>',
  settings: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/>',
  external: '<path d="M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5"/>',
  lock: '<rect x="5" y="11" width="14" height="10" rx="2"/><path d="M8 11V8a4 4 0 0 1 8 0v3"/>',
  mail: '<rect x="3" y="5" width="18" height="14" rx="2"/><path d="M3.5 6.5L12 13l8.5-6.5"/>',
  phone: '<rect x="7" y="2.5" width="10" height="19" rx="2.5"/><path d="M11 18.5h2"/>',
};

export function icon(name) {
  const span = document.createElement('span');
  span.innerHTML = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${ICONS[name] || ''}</svg>`;
  return span.firstChild;
}

export function kindIcon(kind) {
  return icon(kind === 'VIDEO' ? 'play' : kind === 'ARTICLE' ? 'article' : 'files');
}

export function toast(message, type = 'info') {
  let box = $('.toasts');
  if (!box) {
    box = h('div', { class: 'toasts', role: 'status', 'aria-live': 'polite' });
    document.body.append(box);
  }
  const t = h('div', { class: `toast ${type === 'error' ? 'error' : ''}` }, message);
  box.append(t);
  setTimeout(() => t.remove(), type === 'error' ? 6000 : 3500);
}

/** A short "+10 XP" burst that rewards a completed lesson or quiz. Purely decorative: screen readers get the toast text. */
export function celebrate(message, xp) {
  const burst = h('div', { class: 'xp-burst', 'aria-hidden': 'true' }, icon('bolt'), xp ? `+${xp} XP` : message);
  document.body.append(burst);
  setTimeout(() => burst.remove(), 1700);
}

export function showAlert(el, message, type = 'error') {
  el.className = `alert alert-${type}`;
  el.textContent = message;
  el.classList.remove('hidden');
}

export function formatDuration(seconds) {
  if (!seconds) return '';
  const m = Math.round(seconds / 60);
  if (m < 60) return `${Math.max(m, 1)} min`;
  return `${Math.floor(m / 60)} h ${m % 60 ? `${m % 60} min` : ''}`.trim();
}

export function formatBytes(n) {
  if (n < 1024) return `${n} B`;
  if (n < 1024 ** 2) return `${(n / 1024).toFixed(0)} KB`;
  if (n < 1024 ** 3) return `${(n / 1024 ** 2).toFixed(1)} MB`;
  return `${(n / 1024 ** 3).toFixed(2)} GB`;
}

export function timeAgo(iso) {
  const s = (Date.now() - new Date(iso).getTime()) / 1000;
  if (s < 60) return 'just now';
  if (s < 3600) return `${Math.floor(s / 60)} min ago`;
  if (s < 86400) return `${Math.floor(s / 3600)} h ago`;
  if (s < 86400 * 30) return `${Math.floor(s / 86400)} d ago`;
  return new Date(iso).toLocaleDateString();
}

export function percent(done, total) {
  return total ? Math.round((done / total) * 100) : 0;
}

export function progressBar(done, total) {
  return h('div', { class: 'progress', role: 'progressbar', 'aria-valuemin': '0', 'aria-valuemax': '100', 'aria-valuenow': String(percent(done, total)) },
    h('span', { css: { width: `${percent(done, total)}%` } }));
}

/** A round progress ring. Pass the percentage 0-100 and the text to show inside it. */
export function ring(pct, label, { small = false, onBrand = false } = {}) {
  const cls = ['ring', small ? 'is-small' : '', onBrand ? 'on-brand' : ''].filter(Boolean).join(' ');
  return h('div', { class: cls, css: { '--p': String(Math.max(0, Math.min(100, pct))) }, role: 'img', 'aria-label': `${Math.round(pct)}%` },
    h('span', {}, label));
}

export function passwordScore(pw) {
  let score = 0;
  if (pw.length >= 8) score++;
  if (pw.length >= 12) score++;
  if (/[a-z]/.test(pw) && /[A-Z]/.test(pw)) score++;
  if (/\d/.test(pw) && /[^A-Za-z0-9]/.test(pw)) score++;
  return pw ? Math.max(score, 1) : 0;
}

export function initials(name, email) {
  const source = (name || email || '?').trim();
  const parts = source.split(/[\s@._-]+/).filter(Boolean);
  return (parts[0]?.[0] || '?').toUpperCase() + (parts.length > 1 ? parts[1][0].toUpperCase() : '');
}

// ---------- app shell: header, phone tab bar, streak and XP ----------

const LOGO = '/img/logo-mark.svg?v=2';
let shellSummary = null;

/** The latest summary from the server (streak, XP, today, reminders). Null when signed out. */
export function summary() {
  return shellSummary;
}

/** Fetches the summary again and refreshes the header chips. Pages call this after learning something. */
export async function refreshSummary() {
  try {
    shellSummary = await api(`/api/me/summary?tz=${encodeURIComponent(timeZone())}`);
    paintChips();
  } catch {
    // The chips are decoration; a failed refresh leaves the last known values in place.
  }
  return shellSummary;
}

function paintChips() {
  const streak = $('#chip-streak');
  const xp = $('#chip-xp');
  if (!shellSummary) return;
  if (streak) {
    const days = shellSummary.streakDays;
    streak.classList.toggle('is-idle', days === 0);
    streak.setAttribute('aria-label', days ? `${days}-day streak` : 'No streak yet');
    streak.replaceChildren(icon('flame'), String(days));
  }
  if (xp) {
    xp.setAttribute('aria-label', `${shellSummary.xp} XP`);
    xp.replaceChildren(icon('bolt'), String(shellSummary.xp));
  }
}

function tabItem(href, label, iconName) {
  const a = h('a', { href }, h('span', { class: 'tab-pill' }, icon(iconName)), h('span', {}, label));
  if (location.pathname === href) a.setAttribute('aria-current', 'page');
  return a;
}

function navLink(href, text) {
  const a = h('a', { class: 'link', href }, text);
  const path = href.split('#')[0];
  // The Discover link stays highlighted on the course pages it leads to.
  const onCourse = href === '/#skills' && ['/skill', '/lesson', '/quiz'].includes(location.pathname);
  if (path === location.pathname || onCourse) a.setAttribute('aria-current', 'page');
  return a;
}

/** Renders the header (and, for learners, the phone tab bar). Call once per page. */
export async function layout() {
  // Keyboard users can jump past the header straight to the page content.
  const main = $('main');
  if (main && !main.id) main.id = 'main-content';
  if (main && !$('.skip-link')) {
    document.body.prepend(h('a', { class: 'skip-link', href: `#${main.id}` }, 'Skip to content'));
  }

  const header = $('#site-header');
  header.className = 'site-header';

  let session = null;
  try { session = await getSession(); } catch { /* config unavailable */ }

  if (!session) {
    header.replaceChildren(h('div', { class: 'container' },
      h('a', { class: 'brand', href: '/' }, h('img', { src: LOGO, alt: '' }), h('span', {}, 'Learn', h('b', {}, 'ForFree'))),
      h('nav', { class: 'nav', 'aria-label': 'Main' }, navLink('/#skills', 'Discover'), navLink('/paths', 'Paths'), navLink('/about', 'About')),
      h('div', { class: 'header-actions' },
        h('a', { class: 'btn btn-ghost btn-sm', href: '/login' }, 'Log in'),
        h('a', { class: 'btn btn-primary btn-sm', href: '/signup' }, 'Sign up free'))));
    footer();
    return null;
  }

  document.body.classList.add('has-tabbar');
  const streak = h('a', { id: 'chip-streak', class: 'chip-stat chip-streak', href: '/dashboard' });
  const xp = h('a', { id: 'chip-xp', class: 'chip-stat chip-xp', href: '/dashboard' });

  // Announcements: a bell with an unread count, and a panel with the latest messages.
  const bellCount = h('span', { id: 'bell-count', class: 'bell-count', hidden: true }, '0');
  const bell = h('button', { id: 'bell', class: 'chip-stat chip-bell', type: 'button', 'aria-label': 'Announcements', 'aria-expanded': 'false', 'aria-controls': 'announce-menu' }, icon('bell'), bellCount);
  const announce = h('div', { class: 'menu announce-menu', id: 'announce-menu', hidden: true });
  const bellWrap = h('div', { class: 'menu-wrap' }, bell, announce);

  const menu = h('div', { class: 'menu', id: 'user-menu', role: 'menu', hidden: true });
  const avatar = h('button', { class: 'avatar', type: 'button', 'aria-haspopup': 'menu', 'aria-expanded': 'false', 'aria-controls': 'user-menu', 'aria-label': 'Account menu' }, '…');
  const menuWrap = h('div', { class: 'menu-wrap' }, avatar, menu);

  const toggle = (panel, trigger, open) => { panel.hidden = !open; trigger.setAttribute('aria-expanded', String(open)); };
  const closeAll = () => { toggle(menu, avatar, false); toggle(announce, bell, false); };
  avatar.addEventListener('click', (e) => {
    e.stopPropagation();
    const open = menu.hidden;
    closeAll();
    toggle(menu, avatar, open);
    if (open) menu.querySelector('a, button')?.focus();
  });
  bell.addEventListener('click', async (e) => {
    e.stopPropagation();
    const open = announce.hidden;
    closeAll();
    toggle(announce, bell, open);
    if (open) await openAnnouncements(announce, bellCount);
  });
  document.addEventListener('click', (e) => { if (!menuWrap.contains(e.target) && !bellWrap.contains(e.target)) closeAll(); });
  document.addEventListener('keydown', (e) => { if (e.key === 'Escape') { closeAll(); avatar.focus(); } });

  const teachLink = h('a', { class: 'link', href: '/teacher' }, 'Teach');
  const adminLink = h('a', { class: 'link', href: '/admin' }, 'Admin');
  teachLink.hidden = true;
  adminLink.hidden = true;
  header.replaceChildren(h('div', { class: 'container' },
    h('a', { class: 'brand', href: '/' }, h('img', { src: LOGO, alt: '' }), h('span', {}, 'Learn', h('b', {}, 'ForFree'))),
    h('nav', { class: 'nav', 'aria-label': 'Main' },
      navLink('/#skills', 'Discover'), navLink('/paths', 'Paths'), navLink('/dashboard', 'Learn'), teachLink, adminLink),
    h('div', { class: 'header-stats' }, streak, xp, bellWrap),
    menuWrap));

  const tabs = [tabItem('/', 'Discover', 'home'), tabItem('/dashboard', 'Learn', 'learn'), tabItem('/teacher', 'Teach', 'edit'),
    tabItem('/account', 'Profile', 'user'), tabItem('/admin', 'Admin', 'shield')];
  tabs[2].hidden = true;
  tabs[4].hidden = true;
  const tabbar = h('nav', { class: 'tabbar', 'aria-label': 'Sections', css: { '--tabs': String(tabs.length) } }, ...tabs);
  document.body.append(tabbar);

  menu.append(h('div', { class: 'who' }, h('b', { id: 'menu-name' }, ' ')),
    h('a', { href: '/dashboard', role: 'menuitem' }, icon('learn'), 'Dashboard'),
    h('a', { href: '/paths', role: 'menuitem' }, icon('target'), 'Learning paths'),
    h('a', { href: '/teacher', role: 'menuitem', id: 'menu-teacher', hidden: true }, icon('edit'), 'Teach'),
    h('a', { href: '/account', role: 'menuitem' }, icon('user'), 'Account'),
    h('a', { href: '/admin', role: 'menuitem', id: 'menu-admin', hidden: true }, icon('shield'), 'Admin'),
    h('button', { type: 'button', role: 'menuitem', onclick: logout }, icon('logout'), 'Log out'));

  footer();
  await refreshSummary();
  if (shellSummary) {
    avatar.textContent = initials(shellSummary.fullName, session.user?.email);
    $('#menu-name').textContent = shellSummary.fullName || session.user?.email || 'Learner';
    const canTeach = Boolean(shellSummary.teacher || shellSummary.admin);
    teachLink.hidden = !canTeach;
    tabs[2].hidden = !canTeach;
    $('#menu-teacher').hidden = !canTeach;
    adminLink.hidden = !shellSummary.admin;
    tabs[4].hidden = !shellSummary.admin;
    $('#menu-admin').hidden = !shellSummary.admin;
    tabbar.style.setProperty('--tabs', String(tabs.filter((t) => !t.hidden).length));
  }
  api('/api/me/announcements').then((feed) => setBellCount(bellCount, feed.unread)).catch(() => {});

  // The service worker only exists to show reminders, so it is registered only when reminders are on offer.
  if ('serviceWorker' in navigator && shellSummary?.reminders?.available) {
    navigator.serviceWorker.register('/sw.js').catch(() => {});
  }
  return session;
}

function setBellCount(el, unread) {
  el.textContent = String(unread);
  el.hidden = unread === 0;
  el.parentElement?.setAttribute('aria-label', unread ? `Announcements, ${unread} unread` : 'Announcements');
}

/** Loads the recent announcements into the bell panel and marks them as seen. */
async function openAnnouncements(panel, bellCount) {
  panel.replaceChildren(h('div', { class: 'announce-head' }, h('strong', {}, 'Announcements')), h('div', { class: 'skeleton' }));
  try {
    const feed = await api('/api/me/announcements');
    panel.replaceChildren(
      h('div', { class: 'announce-head' }, h('strong', {}, 'Announcements')),
      feed.items.length
        ? h('div', { class: 'announce-list' }, feed.items.map(announcementItem))
        : h('p', { class: 'muted small m0' }, 'Nothing new right now.'));
    if (feed.unread > 0) await api('/api/me/announcements/seen', { method: 'POST' });
    setBellCount(bellCount, 0);
  } catch {
    panel.replaceChildren(h('p', { class: 'muted small m0' }, 'Could not load announcements.'));
  }
}

function announcementItem(a) {
  return h('article', { class: `announce-item${a.unread ? ' is-unread' : ''}` },
    h('strong', {}, a.title),
    h('p', { class: 'small m0' }, a.body),
    h('div', { class: 'small faint' }, new Date(a.createdAt).toLocaleDateString()),
    a.link ? h('a', { class: 'small', href: a.link }, 'Open') : null);
}

function footer() {
  const footerEl = $('#site-footer');
  if (!footerEl) return;
  footerEl.className = 'site-footer';
  footerEl.replaceChildren(h('div', { class: 'container' },
    h('span', {}, `© ${new Date().getFullYear()} LearnForFree — knowledge should be free.`),
    h('nav', {}, h('a', { href: '/#skills' }, 'Discover'), h('a', { href: '/about' }, 'About'))));
}

export async function logout() {
  const sb = await supabase();
  await sb.auth.signOut();
  location.href = '/';
}
