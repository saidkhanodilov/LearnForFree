import { h, icon, percent, progressBar, formatDuration, ring } from './core.js';

function initials(title) {
  return title.split(/\s+/).filter(Boolean).slice(0, 2).map((w) => w[0].toUpperCase()).join('');
}

/** A course tile: colourful art panel in the course's accent colour, then the details. */
export function skillCard(s) {
  const done = percent(s.completedLessons, s.lessonCount);
  return h('a', { class: 'card skill-card card-interactive', href: `/skill?s=${encodeURIComponent(s.slug)}`, css: { '--skill': s.accent } },
    h('div', { class: 'art' },
      h('div', { class: 'skill-dot', 'aria-hidden': 'true' }, initials(s.title)),
      s.completedLessons > 0 ? ring(done, `${done}%`, { small: true }) : h('span', { class: 'badge' }, s.level)),
    h('div', { class: 'body' },
      h('h3', {}, s.title),
      h('p', {}, s.summary || ' '),
      s.completedLessons > 0 ? progressBar(s.completedLessons, s.lessonCount) : null,
      h('div', { class: 'meta' },
        h('span', {}, `${s.unitCount} unit${s.unitCount === 1 ? '' : 's'}`),
        h('span', {}, `${s.lessonCount} lesson${s.lessonCount === 1 ? '' : 's'}`),
        s.totalMinutes ? h('span', {}, formatDuration(s.totalMinutes * 60)) : null)));
}

/** A small illustrated card for "why LearnForFree" style sections. */
export function featureTile({ iconName, tone, title, text }) {
  return h('div', { class: 'card feature' },
    h('div', { class: `feature-icon ${tone}` }, icon(iconName)),
    h('h3', {}, title),
    h('p', {}, text));
}
