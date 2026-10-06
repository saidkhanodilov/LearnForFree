// Shared helpers for every page: Supabase client, API calls, header, toasts.

let clientPromise;

/** The Supabase browser client (auth only; all data goes through our Java API). */
export function supabase() {
  if (!clientPromise) {
    clientPromise = fetch('/api/config')
      .then((r) => r.json())
      .then((c) =>
        window.supabase.createClient(c.supabaseUrl, c.supabaseKey, {
          auth: { persistSession: true, autoRefreshToken: true, detectSessionInUrl: true, flowType: 'implicit' },
        }),
      );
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
export async function requireUser({ admin = false } = {}) {
  const session = await getSession();
  if (!session) {
    goToLogin();
    return new Promise(() => {}); // never resolves; page is navigating away
  }
  if (admin) {
    const check = await api('/api/session/check', { method: 'POST' });
    if (!check.admin) {
      location.replace('/dashboard');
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

const ICONS = {
  play: '<path d="M7 4.5v15l12-7.5z" fill="currentColor" stroke="none"/>',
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

export function passwordScore(pw) {
  let score = 0;
  if (pw.length >= 8) score++;
  if (pw.length >= 12) score++;
  if (/[a-z]/.test(pw) && /[A-Z]/.test(pw)) score++;
  if (/\d/.test(pw) && /[^A-Za-z0-9]/.test(pw)) score++;
  return pw ? Math.max(score, 1) : 0;
}

// ---------- layout ----------

const LOGO = '/img/logo-mark.svg';

/** Renders header and footer. Call once per page. */
export async function layout() {
  const header = $('#site-header');
  const nav = h('nav', { class: 'nav', id: 'nav', 'aria-label': 'Main' });
  const toggle = h('button', {
    class: 'btn btn-ghost icon-btn menu-toggle', 'aria-label': 'Menu', 'aria-controls': 'nav', 'aria-expanded': 'false',
    onclick: () => {
      const open = nav.classList.toggle('open');
      toggle.setAttribute('aria-expanded', String(open));
    },
  }, icon('menu'));
  header.className = 'site-header';
  header.replaceChildren(h('div', { class: 'container' },
    h('a', { class: 'brand', href: '/' }, h('img', { src: LOGO, alt: '' }), h('span', {}, 'Learn', h('b', {}, 'ForFree'))),
    toggle, nav));

  const footer = $('#site-footer');
  if (footer) {
    footer.className = 'site-footer';
    footer.replaceChildren(h('div', { class: 'container' },
      h('span', {}, `© ${new Date().getFullYear()} LearnForFree — knowledge should be free.`),
      h('nav', {}, h('a', { href: '/#skills' }, 'Skills'), h('a', { href: '/about' }, 'About'))));
  }

  const link = (href, text) => {
    const a = h('a', { class: 'link', href }, text);
    if (location.pathname === href) a.setAttribute('aria-current', 'page');
    return a;
  };

  let session = null;
  try { session = await getSession(); } catch { /* config unavailable */ }
  if (!session) {
    nav.replaceChildren(link('/#skills', 'Skills'), link('/about', 'About'), link('/login', 'Log in'),
      h('a', { class: 'btn btn-primary btn-sm', href: '/signup' }, 'Sign up free'));
    return null;
  }

  const items = [link('/#skills', 'Skills'), link('/dashboard', 'Dashboard')];
  const adminLink = link('/admin', 'Admin');
  adminLink.classList.add('hidden');
  items.push(adminLink, link('/account', 'Account'));
  items.push(h('button', { class: 'btn btn-sm', onclick: logout }, 'Log out'));
  nav.replaceChildren(...items);

  api('/api/session/check', { method: 'POST' })
    .then((r) => r.admin && adminLink.classList.remove('hidden'))
    .catch(() => {});
  return session;
}

export async function logout() {
  const sb = await supabase();
  await sb.auth.signOut();
  location.href = '/';
}
