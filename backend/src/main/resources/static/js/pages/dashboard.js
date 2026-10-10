import {
  api, h, layout, requireUser, $, progressBar, percent, timeAgo, icon, toast, ring, appConfig, summary, timeZone,
  refreshSummary,
} from '../core.js';
import { skillCard } from '../components.js';
import { reminderSupport, enableReminders } from '../push.js';

function greeting(name) {
  const hour = new Date().getHours();
  const part = hour < 5 ? 'Good night' : hour < 12 ? 'Good morning' : hour < 18 ? 'Good afternoon' : 'Good evening';
  const first = (name || '').split(' ')[0];
  return first ? `${part}, ${first}` : part;
}

function stat(iconName, tone, num, label) {
  return h('div', { class: 'card stat' },
    h('span', { class: `stat-icon ${tone}`, 'aria-hidden': 'true' }, icon(iconName)),
    h('div', {}, h('div', { class: 'num' }, String(num)), h('div', { class: 'label' }, label)));
}

/** The daily goal, the streak and XP, in one card. This is what brings people back each day. */
function todayCard(d, nextLesson) {
  const goal = d.stats.dailyGoal;
  const done = Math.min(d.stats.lessonsToday, goal);
  const met = d.stats.lessonsToday >= goal;
  const pct = percent(done, goal);
  return h('section', { class: 'card today', 'aria-labelledby': 'today-title' },
    ring(pct, met ? 'Done' : `${done}/${goal}`, { onBrand: true }),
    h('div', {},
      h('h2', { id: 'today-title' }, met ? 'Goal reached. Great work today!' : `Finish ${goal} lesson${goal === 1 ? '' : 's'} today`),
      h('p', {}, d.stats.streakDays
        ? `Your ${d.stats.streakDays}-day streak is alive. Keep it going.`
        : 'Start a streak today. One lesson is enough.'),
      h('div', { class: 'today-stats' },
        h('span', { class: 'today-stat' }, icon('flame'), `${d.stats.streakDays} day${d.stats.streakDays === 1 ? '' : 's'}`),
        h('span', { class: 'today-stat' }, icon('bolt'), `${d.stats.xp} XP`))),
    nextLesson
      ? h('a', { class: 'btn btn-light btn-lg', href: `/lesson?id=${nextLesson.id}` }, 'Continue', icon('next'))
      : h('a', { class: 'btn btn-light btn-lg', href: '/#skills' }, 'Pick a course', icon('next')));
}

function continueCard(c) {
  const done = !c.nextLessonId;
  const pct = percent(c.completedLessons, c.totalLessons);
  return h('div', { class: 'card continue', css: { '--skill': c.accent } },
    h('div', { class: 'top' },
      ring(pct, `${pct}%`, { small: true }),
      h('div', { class: 'grow' },
        h('a', { href: `/skill?s=${encodeURIComponent(c.slug)}` }, h('h3', { class: 'm0' }, c.title)),
        h('div', { class: 'small muted' }, `${c.completedLessons} of ${c.totalLessons} lessons`))),
    progressBar(c.completedLessons, c.totalLessons),
    h('div', { class: 'row' },
      h('span', { class: 'next' }, done ? 'Course complete. Nice work!' : `Up next: ${c.nextLessonTitle}`),
      h('span', { class: 'spacer' }),
      done
        ? h('a', { class: 'btn btn-sm', href: `/skill?s=${encodeURIComponent(c.slug)}` }, 'Review')
        : h('a', { class: 'btn btn-primary btn-sm', href: `/lesson?id=${c.nextLessonId}` }, 'Continue', icon('next'))));
}

/** The reminder call to action. Hidden when the server has no push keys configured. */
function reminderCard(reminders, hour, config) {
  const support = reminderSupport();
  const body = [];
  if (!support.supported || support.needsInstall) {
    body.push(h('p', {}, support.needsInstall
      ? 'On iPhone and iPad, add LearnForFree to your Home Screen first (Share, then Add to Home Screen). Then come back here to turn on reminders.'
      : 'Your browser does not support notifications. Try Chrome, Edge, Safari or Firefox.'));
  } else if (support.blocked) {
    body.push(h('p', {}, 'Notifications are blocked for this site. Allow them in your browser settings to get reminders.'));
  } else if (reminders.enabled) {
    body.push(h('p', {}, `Reminders are on. We will remind you at ${String(reminders.hour).padStart(2, '0')}:00 if you have not learned yet today.`));
  } else {
    body.push(h('p', {}, 'Get one gentle reminder a day, so your streak never slips by accident.'));
  }

  const action = !reminders.enabled && support.supported && !support.needsInstall && !support.blocked
    ? h('button', { class: 'btn btn-primary', type: 'button', onclick: async (e) => {
      e.currentTarget.disabled = true;
      try {
        await enableReminders({ vapidPublicKey: config.vapidPublicKey, hour: hour ?? 19 });
        toast('Reminders are on. See you tomorrow!');
        await refreshSummary();
        await render();
      } catch (err) {
        toast(err.message, 'error');
        e.currentTarget.disabled = false;
      }
    } }, icon('bell'), 'Turn on reminders')
    : (reminders.enabled ? h('a', { class: 'btn', href: '/account#reminders' }, 'Manage') : null);

  return h('section', { class: 'card reminder', 'aria-labelledby': 'reminder-title' },
    h('span', { class: 'icon-bubble', 'aria-hidden': 'true' }, icon('bell')),
    h('div', { class: 'grow' }, h('h3', { id: 'reminder-title' }, 'Daily reminders'), ...body),
    action);
}

/** Learning paths the learner has started. Each one shows how far through it they are. */
function pathsSection(paths) {
  return h('section', { class: 'section-gap', 'aria-labelledby': 'paths-title' },
    h('div', { class: 'section-head' }, h('h2', { id: 'paths-title' }, 'Your learning paths'), h('span', { class: 'spacer' }),
      h('a', { href: '/paths', class: 'small bold' }, 'All paths →')),
    h('div', { class: 'grid' }, paths.map((p) => h('a', { class: 'card path-card card-interactive', href: `/path?p=${encodeURIComponent(p.slug)}` },
      h('div', { class: 'row' }, ring(p.percent, `${p.percent}%`, { small: true }),
        h('div', { class: 'grow' }, h('h3', { class: 'm0' }, p.title), h('div', { class: 'small muted' }, `${p.completedLessons} of ${p.totalLessons} lessons`))),
      progressBar(p.completedLessons, p.totalLessons)))));
}

let dashboard;

async function render() {
  const [d, config] = await Promise.all([
    api(`/api/me/dashboard?tz=${encodeURIComponent(timeZone())}`),
    appConfig(),
  ]);
  dashboard = d;
  $('#greeting').textContent = greeting(d.me.fullName);
  $('#subtitle').textContent = d.stats.lessonsCompleted
    ? 'Keep the momentum going. Small steps add up.'
    : 'Pick a course and finish your first lesson today.';

  const nextLesson = d.continueLearning.find((c) => c.nextLessonId);
  const reminderState = summary()?.reminders;
  const content = [
    todayCard(d, nextLesson ? { id: nextLesson.nextLessonId } : null),
    h('div', { class: 'stats' },
      stat('check_circle', 'tone-success', d.stats.lessonsCompleted, 'Lessons completed'),
      stat('layers', 'tone-indigo', d.stats.skillsStarted, 'Courses in progress'),
      stat('quiz', 'tone-xp', d.stats.quizzesPassed, 'Quizzes passed'),
      stat('clock', 'tone-sky', d.stats.minutesLearned, 'Minutes watched')),
  ];
  if (reminderState?.available) content.push(reminderCard(reminderState, reminderState.hour, config));

  const main = h('div', {},
    h('div', { class: 'section-head section-gap' }, h('h2', {}, 'Continue learning')),
    d.continueLearning.length
      ? h('div', { class: 'stack-cards' }, d.continueLearning.map(continueCard))
      : h('div', { class: 'empty' }, 'You have not started a course yet. Choose one from the list below.'));

  const side = h('div', {},
    h('div', { class: 'section-head section-gap' }, h('h2', {}, 'Recent activity')),
    h('div', { class: 'card card-pad' },
      d.recent.length
        ? h('ul', { class: 'list' }, d.recent.map((r) => h('li', {},
          h('span', { class: 'check done' }, icon('check')),
          h('div', { class: 'grow' },
            h('a', { href: `/lesson?id=${r.lessonId}` }, r.lessonTitle),
            h('div', { class: 'small faint' }, `${r.skillTitle} · ${timeAgo(r.completedAt)}`)))))
        : h('p', { class: 'muted m0' }, 'Lessons you complete will show up here.')));

  content.push(h('div', { class: 'two-col' }, main, side));

  if (d.paths?.length) content.push(pathsSection(d.paths));

  if (d.explore.length) {
    content.push(
      h('div', { class: 'section-head section-gap' }, h('h2', {}, d.continueLearning.length ? 'Explore more courses' : 'Start a course')),
      h('div', { class: 'grid' }, d.explore.map(skillCard)));
  }
  $('#content').replaceChildren(...content);
}

async function main() {
  await requireUser();
  await layout();
  const denied = new URLSearchParams(location.search).get('access');
  if (denied) toast(denied === 'admin' ? 'That page is for admins.' : 'Teaching tools need a teacher account. Ask an admin to grant access.', 'error');
  try {
    await render();
  } catch (e) {
    toast(e.message, 'error');
  }
}

main();
