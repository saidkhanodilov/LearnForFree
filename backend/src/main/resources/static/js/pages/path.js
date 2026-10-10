import { api, h, layout, $, icon, ring, progressBar } from '../core.js';

/** One learning path: its courses in order, with progress through each and the next course to study. */
async function main() {
  const session = await layout();
  const root = $('#content');
  const slug = new URLSearchParams(location.search).get('p') || '';
  let p;
  try {
    p = await api(`/api/paths/${encodeURIComponent(slug)}`);
  } catch (e) {
    root.replaceChildren(h('div', { class: 'container pad-top' }, h('div', { class: 'empty' },
      e.status === 404 ? 'This learning path does not exist or is not published yet.' : e.message)));
    return;
  }
  document.title = `${p.title} — LearnForFree`;

  const next = p.courses.find((c) => !c.completed);
  const hero = h('section', { class: 'skill-hero path-hero' }, h('div', { class: 'container' },
    h('div', { class: 'crumbs' }, h('a', { href: '/paths' }, 'Learning paths'), ' / ', p.title),
    h('h1', {}, p.title),
    p.summary ? h('p', { class: 'lead-sm' }, p.summary) : null,
    h('div', { class: 'mastery' },
      ring(p.percent, `${p.percent}%`, { onBrand: true }),
      h('div', { class: 'grow-sm' },
        h('div', { class: 'small' }, `${p.completedLessons} of ${p.totalLessons} lessons completed`),
        progressBar(p.completedLessons, p.totalLessons)),
      session && next ? h('a', { class: 'btn btn-light btn-lg', href: `/skill?s=${encodeURIComponent(next.slug)}` }, 'Continue', icon('next'))
        : session && p.percent === 100 ? h('span', { class: 'badge badge-success' }, 'Path complete') : null)));

  const courses = h('ol', { class: 'path-steps' }, p.courses.map((c, i) => h('li', { class: `path-step-card${c.completed ? ' is-done' : ''}`, css: { '--skill': c.accent } },
    h('span', { class: 'path-num', 'aria-hidden': 'true' }, String(i + 1)),
    h('div', { class: 'grow' },
      h('a', { href: `/skill?s=${encodeURIComponent(c.slug)}`, class: 'path-title-link' }, h('strong', {}, c.title)),
      c.summary ? h('p', { class: 'small muted m0' }, c.summary) : null,
      h('div', { class: 'small faint' }, `${c.completedLessons} of ${c.totalLessons} lessons`)),
    ring(c.percent, c.completed ? '✓' : `${c.percent}%`, { small: true }))));

  root.replaceChildren(hero, h('div', { class: 'container course-path' }, h('h2', {}, 'Courses in order'), courses));
}

main();
