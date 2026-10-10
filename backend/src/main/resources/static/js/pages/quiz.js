import { api, h, layout, requireUser, $, icon, toast, celebrate, refreshSummary, XP } from '../core.js';

let quiz;

function header() {
  const s = quiz.status;
  return h('div', { class: 'quiz-head' },
    h('div', { class: 'crumbs' },
      h('a', { href: `/skill?s=${encodeURIComponent(quiz.skill.slug)}` }, quiz.skill.title), ` · Unit ${quiz.unitNumber}`),
    h('h1', {}, `Unit quiz: ${quiz.unitTitle}`),
    h('div', { class: 'row small muted' },
      h('span', {}, `${quiz.questions.length} question${quiz.questions.length === 1 ? '' : 's'}`),
      h('span', {}, '·'),
      h('span', {}, `Score ${quiz.passPercent}% or more to pass`),
      s.passed ? h('span', { class: 'badge badge-accent' }, icon('check'), `Passed · best ${s.bestPercent}%`)
        : s.bestPercent != null ? h('span', { class: 'badge badge-warn' }, `Best so far ${s.bestPercent}%`) : null));
}

function questionCard(q, i) {
  return h('fieldset', { class: 'card quiz-q', 'data-q': q.id },
    h('legend', { class: 'sr-only' }, `Question ${i + 1}`),
    h('div', { class: 'q-num' }, `Question ${i + 1} of ${quiz.questions.length}`),
    h('p', { class: 'q-prompt' }, q.prompt),
    h('div', { class: 'options' }, q.options.map((opt, j) => h('label', { class: 'option' },
      h('input', { type: 'radio', name: `q-${q.id}`, value: String(j) }),
      h('span', {}, opt)))),
    h('div', { class: 'q-feedback hidden' }));
}

function renderQuiz() {
  const form = h('form', { class: 'stack', id: 'quiz-form', onsubmit: submit },
    quiz.questions.map(questionCard),
    h('div', { class: 'row quiz-actions' },
      h('button', { class: 'btn btn-primary btn-lg', type: 'submit' }, 'Submit answers'),
      h('span', { class: 'small muted', id: 'answered' }, `0 of ${quiz.questions.length} answered`)));
  form.addEventListener('change', () => {
    $('#answered').textContent = `${Object.keys(collect()).length} of ${quiz.questions.length} answered`;
  });
  $('#content').replaceChildren(h('div', { class: 'container narrow quiz' }, header(), h('div', { id: 'result' }), form));
}

function collect() {
  const answers = {};
  for (const q of quiz.questions) {
    const picked = document.querySelector(`input[name="q-${q.id}"]:checked`);
    if (picked) answers[q.id] = Number(picked.value);
  }
  return answers;
}

async function submit(e) {
  e.preventDefault();
  const answers = collect();
  const missing = quiz.questions.length - Object.keys(answers).length;
  if (missing && !confirm(`You left ${missing} question${missing > 1 ? 's' : ''} unanswered. They will count as wrong. Submit anyway?`)) return;
  const btn = e.submitter;
  btn.disabled = true;
  let result;
  try {
    result = await api(`/api/units/${quiz.unitId}/quiz/attempts`, { method: 'POST', body: { answers } });
  } catch (err) {
    btn.disabled = false;
    return toast(err.message, 'error');
  }
  showResult(result);
}

function showResult(r) {
  for (const res of r.results) {
    const card = document.querySelector(`[data-q="${res.questionId}"]`);
    card.classList.add(res.correct ? 'is-correct' : 'is-wrong');
    card.querySelectorAll('.option').forEach((label, j) => {
      label.querySelector('input').disabled = true;
      if (j === res.correctIndex) label.classList.add('correct');
      else if (j === res.selectedIndex) label.classList.add('wrong');
    });
    const fb = card.querySelector('.q-feedback');
    fb.replaceChildren(
      h('strong', {}, res.correct ? 'Correct' : res.selectedIndex == null ? 'Not answered' : 'Not quite'),
      res.explanation ? h('span', {}, ` — ${res.explanation}`) : null);
    fb.classList.remove('hidden');
  }

  const banner = h('div', { class: `card card-pad quiz-result ${r.passed ? 'passed' : 'failed'}`, role: 'status' },
    h('div', { class: 'score' }, `${r.percent}%`),
    h('div', { class: 'grow' },
      h('h2', {}, r.passed ? 'You passed this unit!' : 'Not quite there yet'),
      h('p', { class: 'muted m0' }, `${r.score} of ${r.total} correct. ${r.passed
        ? 'Great work — you can move on.'
        : `You need ${r.passPercent}% to pass. Review the answers below and try again.`}`)),
    h('div', { class: 'row' },
      h('button', { class: r.passed ? 'btn' : 'btn btn-primary', type: 'button', onclick: () => { renderQuiz(); scrollTo(0, 0); } }, 'Try again'),
      r.passed && quiz.nextLessonId
        ? h('a', { class: 'btn btn-primary', href: `/lesson?id=${quiz.nextLessonId}` }, 'Next unit', icon('next'))
        : h('a', { class: 'btn', href: `/skill?s=${encodeURIComponent(quiz.skill.slug)}` }, 'Back to skill')));
  $('#result').replaceChildren(banner);
  $('.quiz-actions').classList.add('hidden');
  if (r.passed) {
    quiz.status = { ...quiz.status, passed: true, bestPercent: Math.max(quiz.status.bestPercent ?? 0, r.percent) };
    celebrate('', XP.quiz);
    refreshSummary();
  }
  banner.scrollIntoView({ behavior: 'smooth', block: 'start' });
}

async function main() {
  await requireUser();
  layout();
  const unit = new URLSearchParams(location.search).get('unit');
  try {
    quiz = await api(`/api/units/${encodeURIComponent(unit || '')}/quiz`);
  } catch (e) {
    $('#content').replaceChildren(h('div', { class: 'container pad-top' }, h('div', { class: 'empty' },
      e.status === 404 || e.status === 400 ? 'This quiz could not be found.' : e.message)));
    return;
  }
  document.title = `Unit ${quiz.unitNumber} quiz — LearnForFree`;
  $('#content').style.setProperty('--skill', quiz.skill.accent);
  renderQuiz();
}

main();
