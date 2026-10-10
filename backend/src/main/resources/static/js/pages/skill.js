import { api, h, layout, $, progressBar, percent, formatDuration, kindIcon, icon, ring } from '../core.js';

function lessonRow(l) {
  return h('a', { class: 'lesson-row', href: `/lesson?id=${l.id}` },
    h('span', { class: 'kind', 'aria-hidden': 'true' }, kindIcon(l.kind)),
    h('span', { class: 'title' }, l.title,
      h('span', { class: 'sr-only' }, l.completed ? ' (completed)' : '')),
    l.durationSeconds ? h('span', { class: 'dur' }, formatDuration(l.durationSeconds)) : null,
    h('span', { class: l.completed ? 'check done' : 'check', 'aria-hidden': 'true' }, icon('check')));
}

function quizRow(unit) {
  const q = unit.quiz;
  const status = q.passed
    ? h('span', { class: 'badge badge-accent' }, `Passed · ${q.bestPercent}%`)
    : q.bestPercent != null ? h('span', { class: 'badge badge-warn' }, `Best ${q.bestPercent}% · need ${q.passPercent}%`)
      : h('span', { class: 'dur' }, `${q.questionCount} question${q.questionCount === 1 ? '' : 's'} · pass ${q.passPercent}%`);
  return h('a', { class: 'lesson-row quiz-row', href: `/quiz?unit=${unit.id}` },
    h('span', { class: 'kind', 'aria-hidden': 'true' }, icon('quiz')),
    h('span', { class: 'title' }, h('strong', {}, 'Unit quiz'),
      h('span', { class: 'sr-only' }, q.passed ? ' (passed)' : '')),
    status,
    h('span', { class: q.passed ? 'check done' : 'check', 'aria-hidden': 'true' }, icon('check')));
}

/** What this course teaches. Each objective ticks off once every lesson that teaches it is complete. */
function objectivesCard(s) {
  return h('section', { class: 'card card-pad objective-card', 'aria-labelledby': 'objectives-title' },
    h('h2', { id: 'objectives-title' }, 'What you will be able to do'),
    h('ul', { class: 'checklist' }, s.objectives.map((o) => h('li', { class: o.achieved ? 'is-done' : '' },
      icon(o.achieved ? 'check_circle' : 'target'),
      h('span', {}, o.text),
      h('span', { class: 'sr-only' }, o.achieved ? ' (achieved)' : '')))));
}

async function main() {
  const slug = new URLSearchParams(location.search).get('s');
  const session = await layout();
  const root = $('#content');
  let s;
  try {
    s = await api(`/api/skills/${encodeURIComponent(slug || '')}`);
  } catch (e) {
    root.replaceChildren(h('div', { class: 'container pad-top' }, h('div', { class: 'empty' },
      e.status === 404 ? 'This skill does not exist or is not published yet.' : e.message)));
    return;
  }
  document.title = `${s.title} — LearnForFree`;
  root.style.setProperty('--skill', s.accent);

  const pct = percent(s.completedLessons, s.totalLessons);
  const cta = !session
    ? h('a', { class: 'btn btn-primary btn-lg', href: `/signup` }, 'Sign up free to start')
    : s.nextLessonId
      ? h('a', { class: 'btn btn-primary btn-lg', href: `/lesson?id=${s.nextLessonId}` },
        s.completedLessons ? 'Continue learning' : 'Start the first lesson', icon('next'))
      : s.totalLessons ? h('span', { class: 'badge badge-accent' }, 'Course completed') : null;

  const hero = h('section', { class: 'skill-hero' }, h('div', { class: 'container' },
    h('div', { class: 'crumbs' }, h('a', { href: '/#skills' }, 'Skills'), ' / ', s.title),
    !s.published ? h('span', { class: 'badge badge-warn' }, 'Draft — only admins can see this') : null,
    h('h1', {}, s.title),
    h('p', { class: 'muted lead-sm' }, s.summary),
    h('div', { class: 'mastery' },
      cta,
      session && s.totalLessons ? h('div', { class: 'row' },
        ring(pct, `${pct}%`, { onBrand: true }),
        h('div', { class: 'grow-sm' },
          h('div', { class: 'small' }, `${s.completedLessons} of ${s.totalLessons} lessons completed`),
          h('div', { class: 'small' }, 'One lesson at a time.'))) : null,
      h('span', { class: 'badge' }, s.level))));

  const nav = h('aside', { class: 'course-nav' },
    h('h4', {}, 'Course outline'),
    s.units.map((u, i) => h('a', { href: `#unit-${i + 1}` },
      h('span', { class: 'n' }, `Unit ${i + 1}`),
      h('span', {}, u.title))));

  const units = h('div', {},
    s.descriptionHtml ? h('div', { class: 'card card-pad prose mb' , trustedHtml: s.descriptionHtml }) : null,
    s.objectives?.length ? objectivesCard(s) : null,
    s.units.length ? null : h('div', { class: 'empty' }, 'Lessons for this skill are coming soon.'),
    s.units.map((u, i) => h('section', { class: 'card unit', id: `unit-${i + 1}` },
      h('div', { class: 'unit-head' },
        h('div', { class: 'label' }, `Unit ${i + 1}`),
        h('h2', {}, u.title),
        u.summary ? h('p', { class: 'muted m0' }, u.summary) : null,
        session && u.lessons.length ? h('div', { class: 'row' }, progressBar(u.completedLessons, u.lessons.length),
          h('span', { class: 'small muted' }, `${u.completedLessons}/${u.lessons.length} complete`)) : null),
      u.lessons.length ? u.lessons.map(lessonRow) : h('div', { class: 'lesson-row muted' }, 'No lessons yet'),
      u.quiz ? quizRow(u) : null)));

  root.replaceChildren(hero, h('div', { class: 'container course' }, nav, units));
}

main();
