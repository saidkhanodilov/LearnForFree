import {
  api, upload, h, layout, requireUser, $, icon, kindIcon, toast, formatBytes, formatDuration, timeAgo, initials,
} from '../core.js';

const state = { me: null, skills: [], skill: null, loaded: {}, section: 'overview', users: { q: '', page: 0, size: 25, total: 0 } };
const KINDS = { VIDEO: 'Video', ARTICLE: 'Article', RESOURCES: 'Resources' };
const SECTIONS = {
  overview: { title: 'Overview', sub: 'How learners are doing, at a glance.' },
  courses: { title: 'Courses', sub: 'Build courses from units, lessons and quizzes.' },
  learners: { title: 'Learners', sub: 'Find people, check their progress and manage admin access.' },
};

// ---------------------------------------------------------------- sections

function showSection(name) {
  state.section = name;
  for (const btn of document.querySelectorAll('[data-section]')) {
    if (btn.dataset.section === name) btn.setAttribute('aria-current', 'page');
    else btn.removeAttribute('aria-current');
  }
  for (const id of Object.keys(SECTIONS)) $(`#section-${id}`).hidden = id !== name;
  $('#console-title').textContent = SECTIONS[name].title;
  $('#console-sub').textContent = SECTIONS[name].sub;
  document.title = `${SECTIONS[name].title} — Admin · LearnForFree`;
  if (!state.loaded[name]) {
    state.loaded[name] = true;
    ({ overview: loadOverview, courses: loadCourses, learners: loadLearners })[name]();
  }
  history.replaceState(null, '', `#${name}`);
}

// ---------------------------------------------------------------- overview

function kpi(iconName, tone, value, label, sub) {
  return h('div', { class: 'card kpi' },
    h('div', { class: 'top' }, h('span', { class: `kpi-icon ${tone}`, 'aria-hidden': 'true' }, icon(iconName))),
    h('div', {}, h('div', { class: 'num' }, value), h('div', { class: 'label' }, label), sub ? h('div', { class: 'sub' }, sub) : null));
}

function completionChart(days) {
  const max = Math.max(1, ...days.map((d) => d.count));
  const total = days.reduce((sum, d) => sum + d.count, 0);
  return h('div', { class: 'bars', role: 'img', 'aria-label': `${total} lessons completed in the last ${days.length} days` },
    days.map((d) => {
      const height = d.count ? Math.max(6, Math.round((d.count / max) * 100)) : 4;
      const label = new Date(`${d.day}T00:00:00Z`).toLocaleDateString(undefined, { day: 'numeric', month: 'short', timeZone: 'UTC' });
      return h('div', { class: 'col', title: `${label}: ${d.count}` },
        h('span', { class: 'val' }, d.count ? String(d.count) : ''),
        h('div', { class: `bar${d.count ? '' : ' is-zero'}`, css: { height: `${height}%` } }),
        h('span', { class: 'day' }, label));
    }));
}

async function loadOverview() {
  const [o, skills] = await Promise.all([api('/api/admin/overview'), api('/api/admin/skills')]);
  const passRate = o.quizAttempts ? Math.round((o.quizPasses / o.quizAttempts) * 100) : null;
  const drafts = skills.filter((s) => !s.published);
  const emptyCourses = skills.filter((s) => s.lessonCount === 0);
  const attention = [];
  if (!o.uploadsEnabled) attention.push({ tone: 'var(--warn-ink)', text: 'Video and file uploads are off. Build the C++ inspector (./gradlew buildNative) and restart.' });
  if (drafts.length) attention.push({ tone: 'var(--sky-ink)', text: `${drafts.length} course${drafts.length === 1 ? ' is' : 's are'} still a draft, visible only to admins.` });
  if (emptyCourses.length) attention.push({ tone: 'var(--danger-ink)', text: `${emptyCourses.length} course${emptyCourses.length === 1 ? ' has' : 's have'} no lessons yet.` });

  $('#section-overview').replaceChildren(
    h('div', { class: 'kpis' },
      kpi('users', 'tone-indigo', String(o.learners), 'Learners', `${o.admins} admin${o.admins === 1 ? '' : 's'}`),
      kpi('bolt', 'tone-flame', String(o.activeLearners7d), 'Active in the last 7 days', o.learners ? `${Math.round((o.activeLearners7d / o.learners) * 100)}% of learners` : null),
      kpi('check_circle', 'tone-success', String(o.completions), 'Lessons completed', `${o.lessons} lessons in total`),
      kpi('quiz', 'tone-xp', passRate == null ? '—' : `${passRate}%`, 'Quiz pass rate', `${o.quizAttempts} attempt${o.quizAttempts === 1 ? '' : 's'}`)),
    h('div', { class: 'panels' },
      h('section', { class: 'card panel', 'aria-labelledby': 'chart-title' },
        h('div', { class: 'panel-head' }, h('h2', { id: 'chart-title' }, 'Lessons completed'), h('span', { class: 'spacer' }),
          h('span', { class: 'small faint' }, 'Last 14 days, UTC')),
        completionChart(o.completionsByDay)),
      h('section', { class: 'card panel', 'aria-labelledby': 'health-title' },
        h('div', { class: 'panel-head' }, h('h2', { id: 'health-title' }, 'Needs your attention')),
        attention.length
          ? h('div', { class: 'health' }, attention.map((a) => h('div', { class: 'health-row' },
            h('span', { class: 'dot', css: { background: a.tone }, 'aria-hidden': 'true' }),
            h('span', { class: 'grow' }, a.text))))
          : h('p', { class: 'muted m0' }, 'Nothing needs attention right now.'),
        h('div', { class: 'row section-gap-sm' },
          h('button', { class: 'btn btn-primary', type: 'button', onclick: () => { showSection('courses'); newSkill(); } }, icon('plus'), 'New course'),
          h('button', { class: 'btn', type: 'button', onclick: () => showSection('learners') }, 'View learners')))),
    h('section', { class: 'card panel section-gap-sm', 'aria-labelledby': 'courses-title' },
      h('div', { class: 'panel-head' }, h('h2', { id: 'courses-title' }, 'Courses'), h('span', { class: 'spacer' }),
        h('span', { class: 'small faint' }, `${skills.filter((s) => s.published).length} published · ${drafts.length} draft`)),
      skills.length
        ? h('div', { class: 'table-wrap' }, h('table', { class: 'table' },
          h('thead', {}, h('tr', {}, ['Course', 'Status', 'Units', 'Lessons'].map((t) => h('th', {}, t)))),
          h('tbody', {}, skills.slice(0, 8).map((s) => h('tr', {},
            h('td', {}, h('span', { class: 'row' }, h('span', { class: 'swatch', css: { '--skill': s.accent } }), h('strong', {}, s.title))),
            h('td', {}, s.published ? h('span', { class: 'badge badge-success' }, 'Published') : h('span', { class: 'badge badge-warn' }, 'Draft')),
            h('td', {}, String(s.unitCount)),
            h('td', {}, String(s.lessonCount)))))))
        : h('p', { class: 'muted m0' }, 'No courses yet.')));
}

// ---------------------------------------------------------------- courses

async function loadCourses() {
  $('#section-courses').replaceChildren(h('div', { class: 'admin-layout' },
    h('aside', { class: 'card panel' },
      h('div', { class: 'toolbar-admin' },
        h('div', { class: 'search-wrap grow' },
          icon('search'),
          h('label', { class: 'sr-only', for: 'course-filter' }, 'Filter courses'),
          h('input', { class: 'input', id: 'course-filter', type: 'search', placeholder: 'Filter courses', autocomplete: 'off' }))),
      h('div', { class: 'course-list', id: 'skill-list' }),
      h('button', { class: 'btn btn-primary btn-block section-gap-sm', type: 'button', onclick: newSkill }, icon('plus'), 'New course')),
    h('div', { id: 'editor' }, h('div', { class: 'empty' }, 'Select a course to edit, or create a new one.'))));
  $('#course-filter').addEventListener('input', () => renderSkillList());
  await refreshSkillList();
  const first = state.skills[0];
  if (first) await openSkill(first.id);
}

async function refreshSkillList() {
  state.skills = await api('/api/admin/skills');
  renderSkillList();
}

function renderSkillList() {
  const list = $('#skill-list');
  const filter = ($('#course-filter')?.value || '').trim().toLowerCase();
  if (!state.skills.length) {
    list.replaceChildren(h('p', { class: 'muted small pad-sm' }, 'No courses yet.'));
    return;
  }
  const visible = state.skills.filter((s) => !filter || s.title.toLowerCase().includes(filter));
  if (!visible.length) {
    list.replaceChildren(h('p', { class: 'muted small pad-sm' }, 'No course matches that filter.'));
    return;
  }
  list.replaceChildren(...visible.map((s) => {
    const index = state.skills.indexOf(s);
    return h('div', {
      class: 'course-item', css: { '--skill': s.accent }, 'aria-current': String(state.skill?.id === s.id),
      role: 'button', tabindex: '0',
      onclick: () => openSkill(s.id),
      onkeydown: (e) => { if (e.key === 'Enter') openSkill(s.id); },
    },
    h('span', { class: 'swatch', css: { '--skill': s.accent } }, initials(s.title)),
    h('span', { class: 'grow' },
      h('span', { class: 't' }, s.title),
      h('span', { class: 'sub' }, `${s.published ? 'Published' : 'Draft'} · ${s.unitCount} unit${s.unitCount === 1 ? '' : 's'} · ${s.lessonCount} lesson${s.lessonCount === 1 ? '' : 's'}`)),
    h('span', { class: 'move' },
      h('button', { class: 'btn btn-ghost btn-sm icon-btn', type: 'button', title: 'Move up', 'aria-label': `Move ${s.title} up`, disabled: index === 0,
        onclick: (e) => { e.stopPropagation(); moveSkill(s.id, 'up'); } }, icon('up')),
      h('button', { class: 'btn btn-ghost btn-sm icon-btn', type: 'button', title: 'Move down', 'aria-label': `Move ${s.title} down`, disabled: index === state.skills.length - 1,
        onclick: (e) => { e.stopPropagation(); moveSkill(s.id, 'down'); } }, icon('down'))));
  }));
}

async function moveSkill(id, direction) {
  await run(() => api(`/api/admin/skills/${id}/move`, { method: 'POST', body: { direction } }));
  await refreshSkillList();
}

async function openSkill(id) {
  state.skill = await api(`/api/admin/skills/${id}`);
  renderEditor();
  renderSkillList();
}

function newSkill() {
  state.skill = null;
  renderEditor();
  renderSkillList();
  $('#f-title')?.focus();
}

function field(label, input, hint) {
  return h('div', { class: 'field' }, h('label', { for: input.id }, label), input, hint ? h('span', { class: 'hint' }, hint) : null);
}

function renderEditor() {
  const s = state.skill;
  const form = h('form', { class: 'form-grid', onsubmit: saveSkill },
    field('Title', h('input', { class: 'input', id: 'f-title', required: true, maxlength: '120', value: s?.title || '' })),
    field('URL slug', h('input', { class: 'input', id: 'f-slug', maxlength: '60', value: s?.slug || '', placeholder: 'auto from title' }),
      'Lowercase letters, digits and dashes.'),
    h('div', { class: 'full' }, field('Summary', h('input', { class: 'input', id: 'f-summary', maxlength: '300', value: s?.summary || '' }),
      'One sentence shown on the course card.')),
    field('Level', h('select', { class: 'input', id: 'f-level' },
      ['Beginner', 'Intermediate', 'Advanced'].map((l) => h('option', { value: l, selected: (s?.level || 'Beginner') === l }, l)))),
    field('Accent colour', h('input', { class: 'input', id: 'f-accent', type: 'color', value: s?.accent || '#4F46E5' }),
      'Colours the course card and its lessons.'),
    h('div', { class: 'full' }, field('Description (Markdown)',
      h('textarea', { class: 'input code', id: 'f-desc', rows: '5', maxlength: '10000', value: s?.description || '' }),
      'Shown at the top of the course page. Supports **bold**, lists, links, `code` and tables.')),
    h('label', { class: 'checkbox full' }, h('input', { type: 'checkbox', id: 'f-published', checked: !!s?.published }),
      'Published: visible to everyone'),
    h('div', { class: 'row full' },
      h('button', { class: 'btn btn-primary', type: 'submit' }, s ? 'Save course' : 'Create course'),
      s ? h('a', { class: 'btn', href: `/skill?s=${encodeURIComponent(s.slug)}`, target: '_blank', rel: 'noopener' }, icon('eye'), 'Preview') : null,
      h('span', { class: 'spacer' }),
      s ? h('button', { class: 'btn btn-danger', type: 'button', onclick: deleteSkill }, icon('trash'), 'Delete course') : null));

  const status = s ? (s.published ? h('span', { class: 'badge badge-success' }, 'Published') : h('span', { class: 'badge badge-warn' }, 'Draft')) : null;
  const parts = [
    h('section', { class: 'card card-pad' },
      h('div', { class: 'editor-head' },
        h('div', { class: 'grow' },
          h('div', { class: 'row' }, h('h2', {}, s ? s.title : 'New course'), status),
          h('p', { class: 'muted small m0' }, s ? `${s.units.length} unit${s.units.length === 1 ? '' : 's'} · ${s.units.reduce((n, u) => n + u.lessons.length, 0)} lessons` : 'Give your course a name to get started.'))),
      form),
  ];

  if (s) {
    parts.push(
      h('div', { class: 'section-head section-gap' },
        h('h2', {}, 'Units and lessons'), h('span', { class: 'spacer' }),
        h('button', { class: 'btn btn-primary', type: 'button', onclick: () => editUnit() }, icon('plus'), 'Add unit')),
      s.units.length ? null : h('div', { class: 'empty' }, 'No units yet. A unit is a chapter, like “Variables and types”.'),
      ...s.units.map((u, i) => unitCard(u, i, s.units.length)));
  }
  $('#editor').replaceChildren(...parts);
}

function unitCard(u, i, count) {
  return h('article', { class: 'card admin-unit', css: { '--skill': state.skill.accent }, 'aria-label': `Unit ${i + 1}: ${u.title}` },
    h('div', { class: 'head' },
      h('span', { class: 'badge badge-accent' }, `Unit ${i + 1}`),
      h('span', { class: 't' }, u.title),
      iconBtn('up', 'Move unit up', i === 0, () => mutate(`/api/admin/units/${u.id}/move`, 'POST', { direction: 'up' })),
      iconBtn('down', 'Move unit down', i === count - 1, () => mutate(`/api/admin/units/${u.id}/move`, 'POST', { direction: 'down' })),
      iconBtn('edit', 'Edit unit', false, () => editUnit(u)),
      iconBtn('trash', 'Delete unit', false, () => {
        if (confirm(`Delete unit “${u.title}” and all ${u.lessons.length} lessons in it? Uploaded files are deleted too.`)) {
          mutate(`/api/admin/units/${u.id}`, 'DELETE');
        }
      })),
    u.lessons.map((l, j) => h('div', { class: 'admin-lesson' },
      h('span', { class: 'kind faint', 'aria-hidden': 'true' }, kindIcon(l.kind)),
      h('span', { class: 't' }, l.title),
      l.hasVideoFile ? h('span', { class: 'badge badge-success' }, 'Video file')
        : l.videoLink ? h('span', { class: 'badge badge-accent' }, 'Embedded video')
          : l.kind === 'VIDEO' ? h('span', { class: 'badge badge-warn' }, 'No video yet') : null,
      l.resources.length ? h('span', { class: 'badge' }, `${l.resources.length} file${l.resources.length > 1 ? 's' : ''}`) : null,
      l.durationSeconds ? h('span', { class: 'small faint' }, formatDuration(l.durationSeconds)) : null,
      iconBtn('up', 'Move lesson up', j === 0, () => mutate(`/api/admin/lessons/${l.id}/move`, 'POST', { direction: 'up' })),
      iconBtn('down', 'Move lesson down', j === u.lessons.length - 1, () => mutate(`/api/admin/lessons/${l.id}/move`, 'POST', { direction: 'down' })),
      iconBtn('edit', 'Edit lesson', false, () => lessonDialog(u.id, l.id)),
      iconBtn('trash', 'Delete lesson', false, () => {
        if (confirm(`Delete lesson “${l.title}”? Its video and files are deleted too.`)) mutate(`/api/admin/lessons/${l.id}`, 'DELETE');
      }))),
    h('div', { class: 'foot row' },
      h('button', { class: 'btn btn-sm', type: 'button', onclick: () => lessonDialog(u.id, null) }, icon('plus'), 'Add lesson'),
      h('span', { class: 'spacer' }),
      h('span', { class: 'small faint' }, u.questions.length
        ? `Quiz: ${u.questions.length} question${u.questions.length > 1 ? 's' : ''} · pass ${u.passPercent}%`
        : 'No quiz yet'),
      h('button', { class: 'btn btn-sm', type: 'button', onclick: () => quizDialog(u.id) }, icon('quiz'), u.questions.length ? 'Edit quiz' : 'Add quiz')));
}

function iconBtn(name, label, disabled, onclick) {
  return h('button', { class: 'btn btn-ghost btn-sm icon-btn', type: 'button', title: label, 'aria-label': label, disabled, onclick }, icon(name));
}

async function saveSkill(e) {
  e.preventDefault();
  const body = {
    title: $('#f-title').value.trim(),
    slug: $('#f-slug').value.trim(),
    summary: $('#f-summary').value.trim(),
    description: $('#f-desc').value,
    level: $('#f-level').value,
    accent: $('#f-accent').value.toUpperCase(),
    published: $('#f-published').checked,
  };
  const s = state.skill;
  const saved = await run(() => (s
    ? api(`/api/admin/skills/${s.id}`, { method: 'PUT', body })
    : api('/api/admin/skills', { method: 'POST', body })), s ? 'Course saved' : 'Course created');
  if (saved) {
    state.skill = saved;
    renderEditor();
    await refreshSkillList();
  }
}

async function deleteSkill() {
  const s = state.skill;
  const typed = prompt(`This permanently deletes “${s.title}”, all its units, lessons, files and learner progress.\n\nType the course slug (${s.slug}) to confirm:`);
  if (typed !== s.slug) {
    if (typed !== null) toast('The slug did not match. Nothing was deleted.', 'error');
    return;
  }
  if (await run(() => api(`/api/admin/skills/${s.id}`, { method: 'DELETE' }), 'Course deleted') !== undefined) {
    state.skill = null;
    $('#editor').replaceChildren(h('div', { class: 'empty' }, 'Select a course to edit, or create a new one.'));
    await refreshSkillList();
  }
}

/** Runs an API call that returns the updated course, then re-renders. */
async function mutate(path, method, body) {
  const updated = await run(() => api(path, { method, body }));
  if (updated) {
    state.skill = updated;
    renderEditor();
  }
  return updated;
}

/** Shows errors as toasts. Returns the result, or undefined on failure. */
async function run(fn, success) {
  try {
    const result = await fn();
    if (success) toast(success);
    return result;
  } catch (e) {
    toast(e.message, 'error');
    return undefined;
  }
}

// ---------------------------------------------------------------- dialogs

const dialog = () => $('#lesson-dialog');

function openDialog(title, body, footer) {
  const d = dialog();
  d.replaceChildren(
    h('div', { class: 'modal-head' }, h('h3', {}, title),
      h('button', { class: 'btn btn-ghost icon-btn', type: 'button', 'aria-label': 'Close', onclick: () => d.close() }, icon('close'))),
    h('div', { class: 'modal-body' }, body),
    footer ? h('div', { class: 'modal-foot' }, footer) : null);
  if (!d.open) d.showModal();
}

function editUnit(unit) {
  const title = h('input', { class: 'input', id: 'u-title', maxlength: '120', required: true, value: unit?.title || '' });
  const summary = h('input', { class: 'input', id: 'u-summary', maxlength: '300', value: unit?.summary || '' });
  const form = h('form', { class: 'stack', id: 'unit-form', onsubmit: async (e) => {
    e.preventDefault();
    const body = { title: title.value.trim(), summary: summary.value.trim() };
    const ok = unit
      ? await mutate(`/api/admin/units/${unit.id}`, 'PUT', body)
      : await mutate(`/api/admin/skills/${state.skill.id}/units`, 'POST', body);
    if (ok) dialog().close();
  } }, field('Unit title', title), field('Short summary (optional)', summary));
  openDialog(unit ? 'Edit unit' : 'New unit', form, [
    h('button', { class: 'btn', type: 'button', onclick: () => dialog().close() }, 'Cancel'),
    h('button', { class: 'btn btn-primary', type: 'submit', form: 'unit-form' }, unit ? 'Save' : 'Add unit')]);
  title.focus();
}

function findLesson(lessonId) {
  for (const u of state.skill.units) for (const l of u.lessons) if (l.id === lessonId) return l;
  return null;
}

function lessonDialog(unitId, lessonId) {
  const l = lessonId ? findLesson(lessonId) : null;
  const inputs = {
    title: h('input', { class: 'input', id: 'l-title', maxlength: '160', required: true, value: l?.title || '' }),
    kind: h('select', { class: 'input', id: 'l-kind' },
      Object.entries(KINDS).map(([k, label]) => h('option', { value: k, selected: (l?.kind || 'VIDEO') === k }, label))),
    minutes: h('input', { class: 'input', id: 'l-min', type: 'number', min: '0', max: '1440',
      value: l?.durationSeconds ? String(Math.round(l.durationSeconds / 60)) : '' }),
    link: h('input', { class: 'input', id: 'l-link', maxlength: '500', placeholder: 'https://www.youtube.com/watch?v=…', value: l?.videoLink ? l.videoLink : '' }),
    body: h('textarea', { class: 'input code', id: 'l-body', rows: '10', value: l?.body || '' }),
  };
  const form = h('form', { class: 'form-grid', id: 'lesson-form', onsubmit: async (e) => {
    e.preventDefault();
    const body = {
      title: inputs.title.value.trim(),
      kind: inputs.kind.value,
      body: inputs.body.value,
      videoLink: inputs.link.value.trim() || null,
      durationMinutes: inputs.minutes.value ? Number(inputs.minutes.value) : null,
    };
    const updated = l
      ? await mutate(`/api/admin/lessons/${l.id}`, 'PUT', body)
      : await mutate(`/api/admin/units/${unitId}/lessons`, 'POST', body);
    if (!updated) return;
    if (l) {
      toast('Lesson saved');
      dialog().close();
    } else {
      // Re-open as an existing lesson so files can be uploaded right away.
      const unit = updated.units.find((u) => u.id === unitId);
      toast('Lesson created. Now add its video and files.');
      lessonDialog(unitId, unit.lessons[unit.lessons.length - 1].id);
    }
  } },
  h('div', { class: 'full' }, field('Title', inputs.title)),
  field('Type', inputs.kind),
  field('Duration (minutes)', inputs.minutes, 'Filled in automatically for uploaded MP4/MOV files.'),
  h('div', { class: 'full' }, field('YouTube or Vimeo link (optional)', inputs.link, 'Use this instead of uploading a file. An uploaded file takes priority.')),
  h('div', { class: 'full' }, field('Lesson notes (Markdown)', inputs.body, 'Headings, lists, links, tables and ```code blocks``` are supported.')));

  const media = l ? mediaSection(l) : h('p', { class: 'muted small' }, 'Save the lesson first, then you can upload a video and resources.');
  openDialog(l ? 'Edit lesson' : 'New lesson', [form, h('hr', { class: 'sep' }), media], [
    h('button', { class: 'btn', type: 'button', onclick: () => dialog().close() }, 'Close'),
    h('button', { class: 'btn btn-primary', type: 'submit', form: 'lesson-form' }, l ? 'Save lesson' : 'Create lesson')]);
  if (!l) inputs.title.focus();
}

function mediaSection(l) {
  const box = h('div', { class: 'stack', id: 'media' });
  const render = (lesson) => {
    box.replaceChildren(
      h('h3', {}, 'Video file'),
      h('div', { class: 'upload-box stack' },
        lesson.hasVideoFile
          ? h('div', { class: 'row' }, h('span', { class: 'badge badge-success' }, `Uploaded (${lesson.videoMime})`),
            lesson.durationSeconds ? h('span', { class: 'small muted' }, formatDuration(lesson.durationSeconds)) : null,
            h('span', { class: 'spacer' }),
            h('button', { class: 'btn btn-sm btn-danger', type: 'button', onclick: async () => {
              if (!confirm('Remove the uploaded video?')) return;
              const updated = await mutate(`/api/admin/lessons/${lesson.id}/video`, 'DELETE');
              if (updated) render(findLesson(lesson.id));
            } }, icon('trash'), 'Remove'))
          : h('p', { class: 'small muted m0' }, 'MP4, WebM or MOV. Every upload is checked by our file inspector before it is stored.'),
        uploader({ accept: 'video/mp4,video/webm,video/quicktime,.mp4,.webm,.mov', label: lesson.hasVideoFile ? 'Replace video' : 'Upload video',
          send: (fd, progress) => upload(`/api/admin/lessons/${lesson.id}/video`, fd, progress),
          done: () => render(findLesson(lesson.id)) })),
      h('h3', {}, 'Resources'),
      lesson.resources.length
        ? h('div', { class: 'card' }, lesson.resources.map((r) => h('div', { class: 'file-row' },
          h('span', { class: 'ico', 'aria-hidden': 'true' }, icon('files')),
          h('div', { class: 'name' }, h('div', {}, r.title), h('div', { class: 'small faint' }, `${r.fileName} · ${formatBytes(r.sizeBytes)}`)),
          h('button', { class: 'btn btn-sm btn-ghost icon-btn', type: 'button', 'aria-label': `Delete ${r.title}`, onclick: async () => {
            if (!confirm(`Delete “${r.title}”?`)) return;
            const updated = await mutate(`/api/admin/resources/${r.id}`, 'DELETE');
            if (updated) render(findLesson(lesson.id));
          } }, icon('trash')))))
        : null,
      h('div', { class: 'upload-box' },
        uploader({ accept: '', label: 'Upload resource', withTitle: true,
          send: (fd, progress) => upload(`/api/admin/lessons/${lesson.id}/resources`, fd, progress),
          done: () => render(findLesson(lesson.id)) }),
        h('p', { class: 'small faint m0 mt-sm' }, 'PDF, images, ZIP/Office documents, audio, video and text/code files.')));
  };
  render(l);
  return box;
}

function uploader({ accept, label, withTitle, send, done }) {
  const file = h('input', { class: 'input', type: 'file', accept: accept || null, 'aria-label': 'Choose file' });
  const title = withTitle ? h('input', { class: 'input', placeholder: 'Title (optional)', maxlength: '160', 'aria-label': 'Resource title' }) : null;
  const bar = h('span', {});
  const progress = h('div', { class: 'progress hidden' }, bar);
  const status = h('span', { class: 'small muted' });
  const btn = h('button', { class: 'btn btn-primary btn-sm', type: 'button', onclick: async () => {
    const f = file.files[0];
    if (!f) return toast('Choose a file first', 'error');
    const fd = new FormData();
    fd.append('file', f);
    if (title && title.value.trim()) fd.append('title', title.value.trim());
    btn.disabled = true;
    progress.classList.remove('hidden');
    try {
      const updated = await send(fd, (p) => {
        bar.style.width = `${Math.round(p * 100)}%`;
        status.textContent = p < 1 ? `Uploading… ${Math.round(p * 100)}%` : 'Checking and storing the file…';
      });
      state.skill = updated;
      renderEditor();
      toast('Upload complete');
      done();
    } catch (e) {
      toast(e.message, 'error');
      status.textContent = '';
      progress.classList.add('hidden');
      btn.disabled = false;
    }
  } }, icon('upload'), label);
  return h('div', { class: 'stack' }, h('div', { class: 'row' }, file, title, btn), progress, status);
}

// ---------------------------------------------------------------- unit quiz

function findUnit(unitId) {
  return state.skill.units.find((u) => u.id === unitId);
}

function quizDialog(unitId, editingId = null) {
  const u = findUnit(unitId);
  if (!u) return dialog().close();
  const pass = h('input', { class: 'input input-sm', id: 'q-pass', type: 'number', min: '1', max: '100', value: String(u.passPercent) });
  const settings = h('div', { class: 'row' },
    h('label', { for: 'q-pass', class: 'small' }, 'Passing score (%)'), pass,
    h('button', { class: 'btn btn-sm', type: 'button', onclick: async () => {
      const passPercent = Number(pass.value);
      if (!(passPercent >= 1 && passPercent <= 100)) return toast('Passing score must be 1–100', 'error');
      if (await mutate(`/api/admin/units/${unitId}/quiz`, 'PUT', { passPercent })) toast('Passing score saved');
    } }, 'Save'));

  const list = u.questions.map((q, i) => (q.id === editingId ? questionEditor(unitId, q) : h('div', { class: 'quiz-admin-q' },
    h('div', { class: 'grow' },
      h('div', { class: 'small faint' }, `Question ${i + 1}`),
      h('div', { class: 'q-text' }, q.prompt),
      h('div', { class: 'small muted' }, '✓ ', q.options[q.correctIndex], h('span', { class: 'faint' }, ` (of ${q.options.length} answers)`))),
    iconBtn('up', 'Move question up', i === 0, () => quizMutate(unitId, `/api/admin/quiz/questions/${q.id}/move`, 'POST', { direction: 'up' })),
    iconBtn('down', 'Move question down', i === u.questions.length - 1, () => quizMutate(unitId, `/api/admin/quiz/questions/${q.id}/move`, 'POST', { direction: 'down' })),
    iconBtn('edit', 'Edit question', false, () => quizDialog(unitId, q.id)),
    iconBtn('trash', 'Delete question', false, () => {
      if (confirm('Delete this question?')) quizMutate(unitId, `/api/admin/quiz/questions/${q.id}`, 'DELETE');
    }))));

  const adding = editingId === 'new';
  openDialog(`Unit quiz: ${u.title}`, [
    h('p', { class: 'muted small' }, 'Learners answer these multiple-choice questions at the end of the unit. Answers are checked on the server, so learners cannot see the right answers until they submit.'),
    settings,
    h('hr', { class: 'sep' }),
    u.questions.length ? h('div', { class: 'stack' }, list) : (adding ? null : h('div', { class: 'empty' }, 'No questions yet.')),
    adding ? questionEditor(unitId, null)
      : h('button', { class: 'btn btn-primary section-gap-sm', type: 'button', onclick: () => quizDialog(unitId, 'new') }, icon('plus'), 'Add question'),
  ], [h('button', { class: 'btn', type: 'button', onclick: () => dialog().close() }, 'Done')]);
}

async function quizMutate(unitId, path, method, body) {
  const updated = await mutate(path, method, body);
  if (updated) quizDialog(unitId);
  return updated;
}

function questionEditor(unitId, q) {
  const prompt = h('textarea', { class: 'input', rows: '3', maxlength: '1000', 'aria-label': 'Question', placeholder: 'e.g. Which keyword creates a constant in Java?', value: q?.prompt || '' });
  const explanation = h('input', { class: 'input', maxlength: '2000', 'aria-label': 'Explanation', placeholder: 'Why is the right answer right? (optional, shown after submitting)', value: q?.explanation || '' });
  const group = `correct-${q?.id || 'new'}`;
  const optionsBox = h('div', { class: 'stack' });

  const addOption = (text = '', checked = false) => {
    if (optionsBox.children.length >= 6) return toast('A question can have at most 6 answers', 'error');
    const row = h('div', { class: 'row option-edit' },
      h('input', { type: 'radio', name: group, checked, 'aria-label': 'Mark as correct answer', title: 'Correct answer' }),
      h('input', { class: 'input', maxlength: '300', placeholder: `Answer ${optionsBox.children.length + 1}`, value: text, 'aria-label': 'Answer text' }),
      h('button', { class: 'btn btn-ghost btn-sm icon-btn', type: 'button', 'aria-label': 'Remove answer', onclick: () => {
        if (optionsBox.children.length <= 2) return toast('A question needs at least 2 answers', 'error');
        row.remove();
      } }, icon('close')));
    optionsBox.append(row);
  };
  if (q) q.options.forEach((o, i) => addOption(o, i === q.correctIndex));
  else { addOption('', true); addOption(); addOption(); }

  const save = async () => {
    const rows = [...optionsBox.children];
    const body = {
      prompt: prompt.value.trim(),
      options: rows.map((r) => r.querySelector('.input').value.trim()),
      correctIndex: rows.findIndex((r) => r.querySelector('input[type="radio"]').checked),
      explanation: explanation.value.trim(),
    };
    if (!body.prompt) return toast('Write the question first', 'error');
    if (body.options.some((o) => !o)) return toast('Fill in every answer or remove the empty ones', 'error');
    if (body.correctIndex < 0) return toast('Select the correct answer', 'error');
    const updated = q
      ? await quizMutate(unitId, `/api/admin/quiz/questions/${q.id}`, 'PUT', body)
      : await quizMutate(unitId, `/api/admin/units/${unitId}/quiz/questions`, 'POST', body);
    if (updated) toast(q ? 'Question saved' : 'Question added');
  };

  return h('div', { class: 'card card-pad stack quiz-editor' },
    h('h3', { class: 'm0' }, q ? 'Edit question' : 'New question'),
    prompt,
    h('div', { class: 'small muted' }, 'Answers. Select the correct one.'),
    optionsBox,
    h('button', { class: 'btn btn-sm btn-ghost', type: 'button', onclick: () => addOption() }, icon('plus'), 'Add answer'),
    explanation,
    h('div', { class: 'row' },
      h('button', { class: 'btn btn-primary', type: 'button', onclick: save }, q ? 'Save question' : 'Add question'),
      h('button', { class: 'btn', type: 'button', onclick: () => quizDialog(unitId) }, 'Cancel')));
}

// ---------------------------------------------------------------- learners

const PAGE_SIZE = 25;

async function loadLearners() {
  $('#section-learners').replaceChildren(
    h('div', { class: 'card panel' },
      h('div', { class: 'toolbar-admin' },
        h('div', { class: 'search-wrap' },
          icon('search'),
          h('label', { class: 'sr-only', for: 'learner-search' }, 'Search learners by name or email'),
          h('input', { class: 'input', id: 'learner-search', type: 'search', placeholder: 'Search by name or email', autocomplete: 'off' })),
        h('span', { class: 'spacer' }),
        h('span', { class: 'small faint', id: 'learner-count', 'aria-live': 'polite' })),
      h('div', { id: 'learner-table' }),
      h('div', { class: 'pager', id: 'learner-pager' })));

  let timer;
  $('#learner-search').addEventListener('input', (e) => {
    clearTimeout(timer);
    timer = setTimeout(() => {
      state.users.q = e.target.value.trim();
      state.users.page = 0;
      fetchLearners();
    }, 250);
  });
  await fetchLearners();
}

async function fetchLearners() {
  const { q, page } = state.users;
  $('#learner-table').replaceChildren(h('div', { class: 'skeleton' }));
  const result = await api(`/api/admin/users?q=${encodeURIComponent(q)}&page=${page}&size=${PAGE_SIZE}`);
  state.users.total = result.total;
  renderLearners(result);
}

function roleSelect(u) {
  return h('select', { class: 'input input-sm', 'aria-label': `Role of ${u.email}`, disabled: u.id === state.me.id,
    onchange: async (e) => {
      const role = e.target.value;
      if (role === 'admin' && !confirm(`Give ${u.email} full admin access?`)) {
        e.target.value = u.role;
        return;
      }
      const ok = await run(() => api(`/api/admin/users/${u.id}/role`, { method: 'PUT', body: { role } }), 'Role updated');
      if (ok === undefined) e.target.value = u.role;
      else u.role = role;
    } },
  h('option', { value: 'student', selected: u.role === 'student' }, 'Learner'),
  h('option', { value: 'admin', selected: u.role === 'admin' }, 'Admin'));
}

function renderLearners(result) {
  const { items, total, page } = result;
  const pages = Math.max(1, Math.ceil(total / PAGE_SIZE));
  $('#learner-count').textContent = `${total} learner${total === 1 ? '' : 's'}`;
  const rows = items.map((u) => h('tr', {},
    h('td', {}, h('div', { class: 'person' },
      h('span', { class: 'avatar', 'aria-hidden': 'true', css: { background: 'var(--surface-3)', color: 'var(--text)' } }, initials(u.fullName, u.email)),
      h('div', {}, h('div', { class: 'name' }, u.fullName || '—'), h('div', { class: 'email' }, u.email)))),
    h('td', {}, roleSelect(u)),
    h('td', {}, String(u.lessonsCompleted)),
    h('td', {}, new Date(u.createdAt).toLocaleDateString()),
    h('td', {}, timeAgo(u.lastSeenAt))));
  $('#learner-table').replaceChildren(h('div', { class: 'table-wrap' }, h('table', { class: 'table' },
    h('thead', {}, h('tr', {}, ['Learner', 'Role', 'Lessons done', 'Joined', 'Last seen'].map((t) => h('th', {}, t)))),
    h('tbody', {}, rows.length ? rows : h('tr', {}, h('td', { colspan: '5', class: 'muted' }, state.users.q ? 'No learners match that search.' : 'No learners yet.'))))));
  $('#learner-pager').replaceChildren(
    h('span', { class: 'small muted' }, `Page ${page + 1} of ${pages}`),
    h('button', { class: 'btn btn-sm', type: 'button', disabled: page === 0, onclick: () => { state.users.page -= 1; fetchLearners(); } }, 'Previous'),
    h('button', { class: 'btn btn-sm', type: 'button', disabled: page + 1 >= pages, onclick: () => { state.users.page += 1; fetchLearners(); } }, 'Next'));
}

// ---------------------------------------------------------------- init

async function main() {
  await requireUser({ admin: true });
  await layout();
  state.me = await api('/api/me');
  for (const btn of document.querySelectorAll('[data-section]')) {
    btn.prepend(icon(btn.dataset.section === 'overview' ? 'chart' : btn.dataset.section === 'courses' ? 'layers' : 'users'));
    btn.addEventListener('click', () => showSection(btn.dataset.section));
  }
  const initial = location.hash.slice(1);
  showSection(Object.keys(SECTIONS).includes(initial) ? initial : 'overview');
}

main();
