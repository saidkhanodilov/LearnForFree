import {
  api, h, layout, requireUser, $, icon, toast, timeAgo, initials,
} from '../core.js';
import { courseManager, pathManager, classReport } from '../manage.js';

const SECTIONS = {
  overview: { title: 'Overview', sub: 'How learners are doing, at a glance.' },
  courses: { title: 'Courses', sub: 'Every course on the site. Teachers own theirs; you can edit any of them.' },
  paths: { title: 'Learning paths', sub: 'Journeys that put courses in order for learners.' },
  classes: { title: 'Classes', sub: 'Learners, progress and objectives for any course.' },
  learners: { title: 'Learners', sub: 'Find people, check their progress and manage roles.' },
  announcements: { title: 'Announcements', sub: 'Send a message to students, teachers or everyone. It also goes out as a notification.' },
};
const PAGE_SIZE = 25;

const managers = {};
const loaded = {};
const users = { q: '', page: 0 };
let me = null;
let pendingClass = null;

// ---------------------------------------------------------------- sections

function showSection(name) {
  for (const btn of document.querySelectorAll('[data-section]')) {
    if (btn.dataset.section === name) btn.setAttribute('aria-current', 'page');
    else btn.removeAttribute('aria-current');
  }
  for (const id of Object.keys(SECTIONS)) $(`#section-${id}`).hidden = id !== name;
  $('#console-title').textContent = SECTIONS[name].title;
  $('#console-sub').textContent = SECTIONS[name].sub;
  document.title = `${SECTIONS[name].title} — Admin · LearnForFree`;
  if (!loaded[name]) {
    loaded[name] = true;
    ({
      overview: loadOverview, courses: loadCourses, paths: loadPaths, classes: loadClasses,
      learners: loadLearners, announcements: loadAnnouncements,
    })[name]();
  }
  history.replaceState(null, '', `#${name}`);
}

function kpi(iconName, tone, value, label, sub) {
  return h('div', { class: 'card kpi' },
    h('div', { class: 'top' }, h('span', { class: `kpi-icon ${tone}`, 'aria-hidden': 'true' }, icon(iconName))),
    h('div', {}, h('div', { class: 'num' }, value), h('div', { class: 'label' }, label), sub ? h('div', { class: 'sub' }, sub) : null));
}

function completionChart(days) {
  const max = Math.max(1, ...days.map((d) => d.count));
  const total = days.reduce((sum, d) => sum + d.count, 0);
  return h('div', { class: 'bars', role: 'img', 'aria-label': `${total} lessons completed in the last ${days.length} days` },
    days.map((d) => {
      const height = d.count ? Math.max(6, Math.round((d.count / max) * 100)) : 4;
      const label = new Date(`${d.day}T00:00:00Z`).toLocaleDateString(undefined, { day: 'numeric', month: 'short', timeZone: 'UTC' });
      return h('div', { class: 'col', title: `${label}: ${d.count}` },
        h('span', { class: 'val' }, d.count ? String(d.count) : ''),
        h('div', { class: `bar${d.count ? '' : ' is-zero'}`, css: { height: `${height}%` } }),
        h('span', { class: 'day' }, label));
    }));
}

async function loadOverview() {
  const [o, courses] = await Promise.all([api('/api/admin/overview'), api('/api/manage/skills')]);
  const passRate = o.quizAttempts ? Math.round((o.quizPasses / o.quizAttempts) * 100) : null;
  const drafts = courses.filter((s) => !s.published);
  const empty = courses.filter((s) => s.lessonCount === 0);
  const attention = [];
  if (!o.uploadsEnabled) attention.push({ tone: 'var(--warn-ink)', text: 'Video and file uploads are off. Build the C++ inspector (./gradlew buildNative) and restart.' });
  if (drafts.length) attention.push({ tone: 'var(--sky-ink)', text: `${drafts.length} course${drafts.length === 1 ? ' is' : 's are'} still a draft, visible only to the people who can edit it.` });
  if (empty.length) attention.push({ tone: 'var(--danger-ink)', text: `${empty.length} course${empty.length === 1 ? ' has' : 's have'} no lessons yet.` });

  $('#section-overview').replaceChildren(
    h('div', { class: 'kpis' },
      kpi('users', 'tone-indigo', String(o.learners), 'Learners', `${o.admins} admin${o.admins === 1 ? '' : 's'} · ${o.teachers} teacher${o.teachers === 1 ? '' : 's'}`),
      kpi('bolt', 'tone-flame', String(o.activeLearners7d), 'Active in the last 7 days', o.learners ? `${Math.round((o.activeLearners7d / o.learners) * 100)}% of learners` : null),
      kpi('check_circle', 'tone-success', String(o.completions), 'Lessons completed', `${o.lessons} lessons · ${o.paths} learning path${o.paths === 1 ? '' : 's'}`),
      kpi('quiz', 'tone-xp', passRate == null ? '—' : `${passRate}%`, 'Quiz pass rate', `${o.quizAttempts} attempt${o.quizAttempts === 1 ? '' : 's'}`)),
    h('div', { class: 'panels' },
      h('section', { class: 'card panel', 'aria-labelledby': 'chart-title' },
        h('div', { class: 'panel-head' }, h('h2', { id: 'chart-title' }, 'Lessons completed'), h('span', { class: 'spacer' }), h('span', { class: 'small faint' }, 'Last 14 days, UTC')),
        completionChart(o.completionsByDay)),
      h('section', { class: 'card panel', 'aria-labelledby': 'health-title' },
        h('div', { class: 'panel-head' }, h('h2', { id: 'health-title' }, 'Needs attention')),
        attention.length
          ? h('div', { class: 'health' }, attention.map((a) => h('div', { class: 'health-row' },
            h('span', { class: 'dot', css: { background: a.tone }, 'aria-hidden': 'true' }),
            h('span', { class: 'grow' }, a.text))))
          : h('p', { class: 'muted m0' }, 'Nothing needs attention right now.'),
        h('div', { class: 'row section-gap-sm' },
          h('button', { class: 'btn btn-primary', type: 'button', onclick: () => { showSection('announcements'); } }, icon('send'), 'Send an announcement'),
          h('button', { class: 'btn', type: 'button', onclick: () => showSection('learners') }, 'View learners')))));
}

async function loadCourses() {
  managers.courses = courseManager($('#section-courses'), { base: '/api/manage' });
  await managers.courses.refresh();
}

async function loadPaths() {
  managers.paths = pathManager($('#section-paths'), { base: '/api/manage' });
  await managers.paths.refresh();
}

async function loadClasses() {
  managers.classes = classReport($('#section-classes'), { base: '/api/manage' });
  await managers.classes.refresh(pendingClass);
  pendingClass = null;
}

// ---------------------------------------------------------------- learners

async function loadLearners() {
  $('#section-learners').replaceChildren(
    h('div', { class: 'card panel' },
      h('div', { class: 'toolbar-admin' },
        h('div', { class: 'search-wrap' }, icon('search'),
          h('label', { class: 'sr-only', for: 'learner-search' }, 'Search learners by name or email'),
          h('input', { class: 'input', id: 'learner-search', type: 'search', placeholder: 'Search by name or email', autocomplete: 'off' })),
        h('span', { class: 'spacer' }),
        h('span', { class: 'small faint', id: 'learner-count', 'aria-live': 'polite' })),
      h('div', { id: 'learner-table' }),
      h('div', { class: 'pager', id: 'learner-pager' })));
  let timer;
  $('#learner-search').addEventListener('input', (e) => {
    clearTimeout(timer);
    timer = setTimeout(() => { users.q = e.target.value.trim(); users.page = 0; fetchLearners(); }, 250);
  });
  await fetchLearners();
}

async function fetchLearners() {
  $('#learner-table').replaceChildren(h('div', { class: 'skeleton' }));
  const result = await api(`/api/admin/users?q=${encodeURIComponent(users.q)}&page=${users.page}&size=${PAGE_SIZE}`);
  renderLearners(result);
}

function roleSelect(u) {
  return h('select', { class: 'input input-sm', 'aria-label': `Role of ${u.email}`, disabled: u.id === me.id,
    onchange: async (e) => {
      const role = e.target.value;
      if (role === 'admin' && !confirm(`Give ${u.email} full admin access? Admins can see and change everything.`)) {
        e.target.value = u.role;
        return;
      }
      if (role === 'teacher' && !confirm(`Make ${u.email} a teacher? Teachers can create and manage their own courses.`)) {
        e.target.value = u.role;
        return;
      }
      try {
        await api(`/api/admin/users/${u.id}/role`, { method: 'PUT', body: { role } });
        toast('Role updated');
        u.role = role;
      } catch (err) {
        toast(err.message, 'error');
        e.target.value = u.role;
      }
    } },
  h('option', { value: 'student', selected: u.role === 'student' }, 'Learner'),
  h('option', { value: 'teacher', selected: u.role === 'teacher' }, 'Teacher'),
  h('option', { value: 'admin', selected: u.role === 'admin' }, 'Admin'));
}

function renderLearners(result) {
  const { items, total, page } = result;
  const pages = Math.max(1, Math.ceil(total / PAGE_SIZE));
  $('#learner-count').textContent = `${total} ${total === 1 ? 'person' : 'people'}`;
  const rows = items.map((u) => h('tr', {},
    h('td', {}, h('div', { class: 'person' },
      h('span', { class: 'avatar is-soft', 'aria-hidden': 'true' }, initials(u.fullName, u.email)),
      h('div', {}, h('div', { class: 'name' }, u.fullName || '—'), h('div', { class: 'email' }, u.email)))),
    h('td', {}, roleSelect(u)),
    h('td', {}, String(u.lessonsCompleted)),
    h('td', {}, new Date(u.createdAt).toLocaleDateString()),
    h('td', {}, timeAgo(u.lastSeenAt))));
  $('#learner-table').replaceChildren(h('div', { class: 'table-wrap' }, h('table', { class: 'table' },
    h('thead', {}, h('tr', {}, ['Person', 'Role', 'Lessons done', 'Joined', 'Last seen'].map((t) => h('th', {}, t)))),
    h('tbody', {}, rows.length ? rows : h('tr', {}, h('td', { colspan: '5', class: 'muted' }, users.q ? 'No one matches that search.' : 'No one yet.'))))));
  $('#learner-pager').replaceChildren(
    h('span', { class: 'small muted' }, `Page ${page + 1} of ${pages}`),
    h('button', { class: 'btn btn-sm', type: 'button', disabled: page === 0, onclick: () => { users.page -= 1; fetchLearners(); } }, 'Previous'),
    h('button', { class: 'btn btn-sm', type: 'button', disabled: page + 1 >= pages, onclick: () => { users.page += 1; fetchLearners(); } }, 'Next'));
}

// ---------------------------------------------------------------- announcements

const AUDIENCES = { all: 'Everyone', students: 'Students', teachers: 'Teachers' };

async function loadAnnouncements() {
  const title = h('input', { class: 'input', id: 'a-title', maxlength: '120', required: true, placeholder: 'e.g. New: learning paths are here' });
  const body = h('textarea', { class: 'input', id: 'a-body', rows: '4', maxlength: '1000', required: true, placeholder: 'Plain text. Keep it short; the notification shows the first 140 characters.' });
  const link = h('input', { class: 'input', id: 'a-link', maxlength: '300', placeholder: '/paths (optional, a page on this site)' });
  const audience = h('select', { class: 'input', id: 'a-audience' }, Object.entries(AUDIENCES).map(([v, label]) => h('option', { value: v }, label)));
  const history = h('div', { class: 'stack' });

  const form = h('form', { class: 'card card-pad form-grid', onsubmit: async (e) => {
    e.preventDefault();
    const submit = e.submitter;
    submit.disabled = true;
    try {
      await api('/api/admin/announcements', { method: 'POST', body: {
        title: title.value.trim(), body: body.value.trim(), link: link.value.trim(), audience: audience.value,
      } });
      toast('Announcement sent. Notifications are on their way.');
      form.reset();
      await refreshHistory(history);
    } catch (err) {
      toast(err.message, 'error');
    } finally {
      submit.disabled = false;
    }
  } },
  h('div', { class: 'full' }, field('Title', title)),
  h('div', { class: 'full' }, field('Message', body)),
  field('Who should see it', audience),
  field('Link (optional)', link, 'Only pages on this site, such as /dashboard or /paths.'),
  h('div', { class: 'row full' }, h('button', { class: 'btn btn-primary', type: 'submit' }, icon('send'), 'Send announcement')));

  $('#section-announcements').replaceChildren(form, h('section', { class: 'card panel section-gap-sm', 'aria-labelledby': 'history-title' },
    h('div', { class: 'panel-head' }, h('h2', { id: 'history-title' }, 'Sent'), h('span', { class: 'spacer' })), history));
  await refreshHistory(history);
}

async function refreshHistory(container) {
  const items = await api('/api/admin/announcements');
  container.replaceChildren(items.length
    ? h('ul', { class: 'list' }, items.map((a) => h('li', {},
      h('div', { class: 'grow' },
        h('strong', {}, a.title),
        h('p', { class: 'small m0' }, a.body),
        h('div', { class: 'small faint' }, `${AUDIENCES[a.audience] || a.audience} · ${timeAgo(a.createdAt)}${a.link ? ` · ${a.link}` : ''}`)))))
    : h('p', { class: 'muted m0' }, 'Nothing sent yet.'));
}

function field(label, input, hint) {
  return h('div', { class: 'field' }, h('label', { for: input.id }, label), input, hint ? h('span', { class: 'hint' }, hint) : null);
}

// ---------------------------------------------------------------- init

async function main() {
  await requireUser({ admin: true });
  await layout();
  me = await api('/api/me');
  for (const btn of document.querySelectorAll('[data-section]')) {
    btn.prepend(icon(btn.dataset.section === 'overview' ? 'chart' : btn.dataset.section === 'courses' ? 'layers'
      : btn.dataset.section === 'paths' ? 'learn' : btn.dataset.section === 'classes' ? 'quiz'
        : btn.dataset.section === 'learners' ? 'users' : 'send'));
    btn.addEventListener('click', () => showSection(btn.dataset.section));
  }
  const initial = location.hash.slice(1);
  showSection(Object.keys(SECTIONS).includes(initial) ? initial : 'overview');
  window.addEventListener('hashchange', () => {
    const next = location.hash.slice(1);
    if (SECTIONS[next]) showSection(next);
  });
}

main();
