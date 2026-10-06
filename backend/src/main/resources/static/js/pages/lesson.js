import { api, h, layout, requireUser, $, formatBytes, formatDuration, icon, toast } from '../core.js';

let lesson;

function sidebar(l) {
  return h('aside', { class: 'lesson-side' },
    h('a', { class: 'back', href: `/skill?s=${encodeURIComponent(l.skill.slug)}` }, icon('back'), l.skill.title),
    h('div', { class: 'unit-label' }, `Unit ${l.unit.number}`),
    h('h3', {}, l.unit.title),
    h('nav', { 'aria-label': 'Lessons in this unit' }, l.unitLessons.map((x) => h('a', {
      href: `/lesson?id=${x.id}`,
      'aria-current': x.id === l.id ? 'page' : null,
      'data-lesson': x.id,
    }, h('span', { class: x.completed ? 'check done' : 'check', 'aria-hidden': 'true' }, icon('check')), x.title)),
    l.unitQuiz ? h('a', { class: 'quiz-link', href: `/quiz?unit=${l.unit.id}` },
      h('span', { class: l.unitQuiz.passed ? 'check done' : 'check', 'aria-hidden': 'true' }, icon('check')),
      h('strong', {}, 'Unit quiz')) : null));
}

function player(video) {
  if (!video) return null;
  if (video.type === 'embed') {
    return h('div', { class: 'player' }, h('iframe', {
      src: video.url, title: lesson.title, loading: 'lazy', referrerpolicy: 'strict-origin-when-cross-origin',
      allow: 'accelerometer; encrypted-media; gyroscope; picture-in-picture; fullscreen', allowfullscreen: true,
    }));
  }
  const v = h('video', { controls: true, preload: 'metadata', playsinline: true, controlslist: 'nodownload' },
    h('source', { src: video.url, type: video.mime || 'video/mp4' }),
    'Your browser cannot play this video.');
  v.addEventListener('ended', () => { if (!lesson.completed) setCompleted(true); });
  return h('div', { class: 'player' }, v);
}

function resources(files) {
  if (!files.length) return null;
  return h('section', { class: 'section-gap' },
    h('h2', {}, 'Resources'),
    h('div', { class: 'card' }, files.map((f) => h('div', { class: 'file-row' },
      h('span', { class: 'ico', 'aria-hidden': 'true' }, icon('files')),
      h('div', { class: 'name' }, h('div', {}, f.title), h('div', { class: 'small faint' }, `${f.fileName} · ${formatBytes(f.sizeBytes)}`)),
      h('button', { class: 'btn btn-sm', onclick: (e) => download(f, e.currentTarget) }, icon('download'), 'Download')))));
}

async function download(file, btn) {
  btn.disabled = true;
  try {
    const { url } = await api(`/api/resources/${file.id}/download`);
    location.href = url; // short-lived signed link with download disposition
  } catch (e) {
    toast(e.message, 'error');
  } finally {
    setTimeout(() => { btn.disabled = false; }, 1500);
  }
}

async function setCompleted(completed) {
  const btn = $('#complete');
  btn.disabled = true;
  try {
    await api(`/api/lessons/${lesson.id}/completion`, { method: 'PUT', body: { completed } });
    lesson.completed = completed;
    renderCompleteButton();
    const mark = document.querySelector(`[data-lesson="${lesson.id}"] .check`);
    if (mark) mark.className = completed ? 'check done' : 'check';
    if (completed) toast(lesson.nextLessonId ? 'Lesson complete — on to the next one!' : 'Lesson complete! 🎉');
  } catch (e) {
    toast(e.message, 'error');
  } finally {
    btn.disabled = false;
  }
}

function renderCompleteButton() {
  const btn = $('#complete');
  btn.className = lesson.completed ? 'btn' : 'btn btn-primary';
  btn.replaceChildren(icon('check'), lesson.completed ? 'Completed — undo' : 'Mark as complete');
}

function isLastInUnit() {
  const list = lesson.unitLessons;
  return list.length > 0 && list[list.length - 1].id === lesson.id;
}

async function main() {
  await requireUser();
  layout();
  const id = new URLSearchParams(location.search).get('id');
  const root = $('#content');
  try {
    lesson = await api(`/api/lessons/${encodeURIComponent(id || '')}`);
  } catch (e) {
    root.replaceChildren(h('div', { class: 'container pad-top' }, h('div', { class: 'empty' },
      e.status === 404 || e.status === 400 ? 'This lesson could not be found.' : e.message)));
    return;
  }
  document.title = `${lesson.title} — LearnForFree`;
  root.style.setProperty('--skill', lesson.skill.accent);

  const completeBtn = h('button', { class: 'btn', id: 'complete', onclick: () => setCompleted(!lesson.completed) });
  const main = h('div', { class: 'lesson-main' }, h('div', { class: 'inner' },
    h('div', { class: 'crumbs' }, `${lesson.skill.title} · Unit ${lesson.unit.number}`),
    h('h1', {}, lesson.title),
    lesson.durationSeconds ? h('div', { class: 'row small muted' }, icon('clock'), formatDuration(lesson.durationSeconds)) : null,
    player(lesson.video),
    lesson.bodyHtml ? h('article', { class: 'prose', trustedHtml: lesson.bodyHtml }) : null,
    resources(lesson.resources),
    h('div', { class: 'lesson-bar' },
      completeBtn,
      h('span', { class: 'spacer' }),
      lesson.prevLessonId ? h('a', { class: 'btn', href: `/lesson?id=${lesson.prevLessonId}` }, icon('back'), 'Previous') : null,
      isLastInUnit() && lesson.unitQuiz && !lesson.unitQuiz.passed
        ? h('a', { class: 'btn btn-primary', href: `/quiz?unit=${lesson.unit.id}` }, icon('quiz'), 'Take the unit quiz')
        : lesson.nextLessonId
        ? h('a', { class: 'btn btn-primary', href: `/lesson?id=${lesson.nextLessonId}` }, 'Next lesson', icon('next'))
        : h('a', { class: 'btn', href: `/skill?s=${encodeURIComponent(lesson.skill.slug)}` }, 'Back to skill'))));

  root.replaceChildren(h('div', { class: 'lesson-layout' }, sidebar(lesson), main));
  renderCompleteButton();
}

main();
