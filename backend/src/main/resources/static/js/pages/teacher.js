import { api, h, layout, requireUser, $, icon, percent } from '../core.js';
import { courseManager, pathManager, classReport } from '../manage.js';

const SECTIONS = {
  overview: { title: 'Overview', sub: 'Your courses and learners at a glance.' },
  courses: { title: 'Courses', sub: 'Write lessons, quizzes and the objectives learners should reach.' },
  paths: { title: 'Learning paths', sub: 'Put your courses in order, so learners follow a clear journey.' },
  classes: { title: 'Classes', sub: 'See who is studying each course and what they have achieved.' },
};

const managers = {};
const loaded = {};
let pendingClass = null; // a course chosen from Overview, shown once Classes has loaded

/** Switches the visible section and loads it the first time it is opened. */
function showSection(name) {
  for (const btn of document.querySelectorAll('[data-section]')) {
    if (btn.dataset.section === name) btn.setAttribute('aria-current', 'page');
    else btn.removeAttribute('aria-current');
  }
  for (const id of Object.keys(SECTIONS)) $(`#section-${id}`).hidden = id !== name;
  $('#console-title').textContent = SECTIONS[name].title;
  $('#console-sub').textContent = SECTIONS[name].sub;
  document.title = `${SECTIONS[name].title} — Teach · LearnForFree`;
  if (!loaded[name]) {
    loaded[name] = true;
    ({ overview: loadOverview, courses: loadCourses, paths: loadPaths, classes: loadClasses })[name]();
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
  return h('div', { class: 'bars', role: 'img', 'aria-label': `${total} lessons completed in your courses in the last ${days.length} days` },
    days.map((d) => {
      const height = d.count ? Math.max(6, Math.round((d.count / max) * 100)) : 4;
      const label = new Date(`${d.day}T00:00:00Z`).toLocaleDateString(undefined, { day: 'numeric', month: 'short', timeZone: 'UTC' });
      return h('div', { class: 'col', title: `${label}: ${d.count}` },
        h('span', { class: 'val' }, d.count ? String(d.count) : ''),
        h('div', { class: `bar${d.count ? '' : ' is-zero'}`, css: { height: `${height}%` } }),
        h('span', { class: 'day' }, label));
    }));
}

/** Simple next steps for a teacher, based on what they have built so far. */
function nextSteps(o) {
  const steps = [];
  if (!o.courses.length) steps.push('Create your first course. Start with one unit and two short lessons.');
  const drafts = o.courses.filter((c) => !c.published);
  if (drafts.length) steps.push(`${drafts.length} course${drafts.length === 1 ? ' is' : 's are'} still a draft. Publish when a lesson is ready for learners.`);
  if (o.courses.length && o.courses.every((c) => c.lessonCount === 0)) steps.push('Add lessons to your courses so learners have something to study.');
  if (o.courses.length >= 2) steps.push('Group your courses into a learning path, so learners follow them in order.');
  return steps;
}

async function loadOverview() {
  const o = await api('/api/manage/overview');
  const toClass = (id) => {
    pendingClass = id;
    showSection('classes');
    if (loaded.classes && managers.classes) managers.classes.refresh(id);
  };
  const courseRows = o.courses.length
    ? h('div', { class: 'table-wrap' }, h('table', { class: 'table' },
      h('thead', {}, h('tr', {}, ['Course', 'Status', 'Learners', 'Average progress', ''].map((t) => h('th', {}, t)))),
      h('tbody', {}, o.courses.map((c) => h('tr', {},
        h('td', {}, h('span', { class: 'row' }, h('span', { class: 'swatch', css: { '--skill': c.accent } }), h('strong', {}, c.title))),
        h('td', {}, c.published ? h('span', { class: 'badge badge-success' }, 'Published') : h('span', { class: 'badge badge-warn' }, 'Draft')),
        h('td', {}, String(c.learnerCount)),
        h('td', {}, `${c.averagePercent}%`),
        h('td', {}, h('button', { class: 'btn btn-sm', type: 'button', onclick: () => toClass(c.id) }, 'See class')))))))
    : h('div', { class: 'empty' }, 'No courses yet. Create one in Courses. It takes about ten minutes to get a first lesson up.');
  const steps = nextSteps(o);

  $('#section-overview').replaceChildren(
    h('div', { class: 'kpis' },
      kpi('layers', 'tone-indigo', String(o.courseCount), 'Your courses', null),
      kpi('users', 'tone-flame', String(o.learnerCount), 'Learners', 'studying your courses'),
      kpi('check_circle', 'tone-success', `${o.averagePercent}%`, 'Average progress', 'across your learners'),
      kpi('bolt', 'tone-xp', String(o.completionsLast14Days), 'Lessons completed', 'in the last 14 days')),
    h('div', { class: 'panels' },
      h('section', { class: 'card panel', 'aria-labelledby': 'teach-chart' },
        h('div', { class: 'panel-head' }, h('h2', { id: 'teach-chart' }, 'Lessons completed'), h('span', { class: 'spacer' }), h('span', { class: 'small faint' }, 'Last 14 days, UTC')),
        completionChart(o.completionsByDay)),
      h('section', { class: 'card panel', 'aria-labelledby': 'next-steps' },
        h('div', { class: 'panel-head' }, h('h2', { id: 'next-steps' }, 'Next steps')),
        steps.length
          ? h('ul', { class: 'list' }, steps.map((s) => h('li', {}, icon('sparkle'), h('span', {}, s))))
          : h('p', { class: 'muted m0' }, 'Everything is in order. Keep an eye on your learners in Classes.'),
        h('div', { class: 'row section-gap-sm' },
          h('button', { class: 'btn btn-primary', type: 'button', onclick: () => { showSection('courses'); managers.courses.newCourse(); } }, icon('plus'), 'New course'),
          h('button', { class: 'btn', type: 'button', onclick: () => showSection('paths') }, 'Build a path')))),
    h('section', { class: 'card panel section-gap-sm', 'aria-labelledby': 'your-courses' },
      h('div', { class: 'panel-head' }, h('h2', { id: 'your-courses' }, 'Your courses'), h('span', { class: 'spacer' }),
        h('span', { class: 'small faint' }, `${percent(o.courses.filter((c) => c.published).length, o.courses.length || 1)}% published`)),
      courseRows));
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

async function main() {
  await requireUser({ teacher: true });
  await layout();
  for (const btn of document.querySelectorAll('[data-section]')) {
    btn.prepend(icon(btn.dataset.section === 'overview' ? 'chart' : btn.dataset.section === 'courses' ? 'layers'
      : btn.dataset.section === 'paths' ? 'learn' : 'users'));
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
