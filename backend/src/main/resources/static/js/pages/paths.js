import { api, h, layout, $, ring, icon } from '../core.js';

/** The public list of learning paths, with the signed-in learner's progress on each one. */
function pathCard(p) {
  const percent = p.totalLessons ? Math.round((p.completedLessons / p.totalLessons) * 100) : 0;
  return h('a', { class: 'card path-card card-interactive', href: `/path?p=${encodeURIComponent(p.slug)}` },
    h('div', { class: 'row' }, ring(percent, `${percent}%`, { small: true }),
      h('div', { class: 'grow' },
        h('h3', { class: 'm0' }, p.title),
        h('div', { class: 'small muted' }, `${p.courseCount} course${p.courseCount === 1 ? '' : 's'} · ${p.totalLessons} lesson${p.totalLessons === 1 ? '' : 's'}`))),
    p.summary ? h('p', { class: 'muted m0' }, p.summary) : null,
    h('span', { class: 'row small faint' }, icon('next'), percent === 100 ? 'Path complete' : percent > 0 ? 'Keep going' : 'Start this path'));
}

async function main() {
  await layout();
  const grid = $('#path-grid');
  try {
    const paths = await api('/api/paths');
    grid.replaceChildren(...(paths.length
      ? paths.map(pathCard)
      : [h('div', { class: 'empty' }, 'No learning paths yet. Courses are available on the home page.')]));
  } catch {
    grid.replaceChildren(h('div', { class: 'empty' }, 'Could not load learning paths right now.'));
  }
  grid.removeAttribute('aria-busy');
}

main();
