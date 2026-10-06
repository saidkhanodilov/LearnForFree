import { h, progressBar, formatDuration } from './core.js';

function initials(title) {
  return title.split(/\s+/).filter(Boolean).slice(0, 2).map((w) => w[0].toUpperCase()).join('');
}

export function skillCard(s) {
  return h('a', { class: 'card skill-card', href: `/skill?s=${encodeURIComponent(s.slug)}`, css: { '--skill': s.accent } },
    h('div', { class: 'row' },
      h('div', { class: 'skill-dot', 'aria-hidden': 'true' }, initials(s.title)),
      h('span', { class: 'spacer' }),
      h('span', { class: 'badge' }, s.level)),
    h('h3', {}, s.title),
    h('p', {}, s.summary || ' '),
    s.completedLessons > 0 ? progressBar(s.completedLessons, s.lessonCount) : null,
    h('div', { class: 'meta' },
      h('span', {}, `${s.unitCount} unit${s.unitCount === 1 ? '' : 's'}`),
      h('span', {}, `${s.lessonCount} lesson${s.lessonCount === 1 ? '' : 's'}`),
      s.totalMinutes ? h('span', {}, formatDuration(s.totalMinutes * 60)) : null));
}
