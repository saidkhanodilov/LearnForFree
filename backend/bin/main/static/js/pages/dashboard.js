import { api, h, layout, requireUser, $, progressBar, percent, timeAgo, icon, toast } from '../core.js';
import { skillCard } from '../components.js';

function greeting(name) {
  const hour = new Date().getHours();
  const part = hour < 5 ? 'Good night' : hour < 12 ? 'Good morning' : hour < 18 ? 'Good afternoon' : 'Good evening';
  const first = (name || '').split(' ')[0];
  return first ? `${part}, ${first}` : part;
}

function stat(num, label) {
  return h('div', { class: 'card stat' }, h('div', { class: 'num' }, String(num)), h('div', { class: 'label' }, label));
}

function continueCard(c) {
  const done = !c.nextLessonId;
  return h('div', { class: 'card continue', css: { '--skill': c.accent } },
    h('div', { class: 'top' },
      h('a', { href: `/skill?s=${encodeURIComponent(c.slug)}` }, h('h3', { class: 'm0' }, c.title)),
      h('span', { class: 'spacer' }),
      h('span', { class: done ? 'badge badge-accent' : 'badge' }, done ? 'Completed' : `${percent(c.completedLessons, c.totalLessons)}%`)),
    progressBar(c.completedLessons, c.totalLessons),
    h('div', { class: 'row' },
      h('span', { class: 'next' }, done ? `All ${c.totalLessons} lessons done — nice work!` : `Up next: ${c.nextLessonTitle}`),
      h('span', { class: 'spacer' }),
      done
        ? h('a', { class: 'btn btn-sm', href: `/skill?s=${encodeURIComponent(c.slug)}` }, 'Review')
        : h('a', { class: 'btn btn-primary btn-sm', href: `/lesson?id=${c.nextLessonId}` }, 'Continue', icon('next'))));
}

async function main() {
  await requireUser();
  layout();
  let d;
  try {
    d = await api('/api/me/dashboard');
  } catch (e) {
    toast(e.message, 'error');
    return;
  }
  $('#greeting').textContent = greeting(d.me.fullName);
  $('#subtitle').textContent = d.stats.lessonsCompleted
    ? 'Keep the momentum going — small steps add up.'
    : 'Pick a skill below and complete your first lesson.';

  const content = [
    h('div', { class: 'stats' },
      stat(d.stats.lessonsCompleted, 'Lessons completed'),
      stat(d.stats.skillsStarted, 'Skills in progress'),
      stat(d.stats.skillsCompleted, 'Skills completed'),
      stat(d.stats.quizzesPassed, 'Unit quizzes passed'),
      stat(d.stats.minutesLearned, 'Minutes of video watched')),
  ];

  const main = h('div', {},
    h('div', { class: 'section-head section-gap' }, h('h2', {}, 'Continue learning')),
    d.continueLearning.length
      ? h('div', { class: 'stack' }, d.continueLearning.map(continueCard))
      : h('div', { class: 'empty' }, 'You haven’t started a skill yet. Choose one from the list below.'));

  const side = h('div', {},
    h('div', { class: 'section-head section-gap' }, h('h2', {}, 'Recent activity')),
    h('div', { class: 'card card-pad' },
      d.recent.length
        ? h('ul', { class: 'list' }, d.recent.map((r) => h('li', {},
          h('span', { class: 'check done' }, icon('check')),
          h('div', { class: 'grow' },
            h('a', { href: `/lesson?id=${r.lessonId}` }, r.lessonTitle),
            h('div', { class: 'small faint' }, `${r.skillTitle} · ${timeAgo(r.completedAt)}`)))))
        : h('p', { class: 'muted m0' }, 'Completed lessons will appear here.')));

  content.push(h('div', { class: 'two-col' }, main, side));

  if (d.explore.length) {
    content.push(
      h('div', { class: 'section-head section-gap' }, h('h2', {}, d.continueLearning.length ? 'Explore more skills' : 'Start a skill')),
      h('div', { class: 'grid' }, d.explore.map(skillCard)));
  }
  $('#content').replaceChildren(...content);
}

main();
