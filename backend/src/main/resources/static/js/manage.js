// Shared authoring tools for teachers and admins: the course editor, learning paths and class reports.
// Each tool takes the API base it talks to ('/api/manage'). The server decides what the caller may change:
// admins see everything, teachers see and edit only the courses and paths they own.
import {
  api, upload, h, icon, kindIcon, toast, formatBytes, formatDuration, initials, percent, progressBar,
} from './core.js';

const KINDS = { VIDEO: 'Video', ARTICLE: 'Article', RESOURCES: 'Resources' };
const LEVELS = ['Beginner', 'Intermediate', 'Advanced'];

function field(label, input, hint) {
  return h('div', { class: 'field' }, h('label', { for: input.id }, label), input, hint ? h('span', { class: 'hint' }, hint) : null);
}

function iconBtn(name, label, disabled, onclick) {
  return h('button', { class: 'btn btn-ghost btn-sm icon-btn', type: 'button', title: label, 'aria-label': label, disabled, onclick }, icon(name));
}

/**
 * A Write / Preview field for Markdown. The preview is rendered by the server, which escapes raw HTML,
 * so what a teacher previews is exactly what learners will see.
 */
function markdownField(base, textarea) {
  const preview = h('div', { class: 'prose preview-box', hidden: true });
  const write = h('button', { class: 'chip', type: 'button', 'aria-pressed': 'true' }, 'Write');
  const look = h('button', { class: 'chip', type: 'button', 'aria-pressed': 'false' }, 'Preview');
  const show = async (mode) => {
    write.setAttribute('aria-pressed', String(mode === 'write'));
    look.setAttribute('aria-pressed', String(mode === 'preview'));
    textarea.hidden = mode === 'preview';
    preview.hidden = mode !== 'preview';
    if (mode === 'preview') {
      try {
        const { html } = await api(`${base}/preview`, { method: 'POST', body: { markdown: textarea.value } });
        preview.replaceChildren();
        preview.insertAdjacentHTML('beforeend', html); // server-sanitised Markdown, raw HTML already escaped
      } catch (e) {
        preview.textContent = e.message;
      }
    }
  };
  write.addEventListener('click', () => show('write'));
  look.addEventListener('click', () => show('preview'));
  return h('div', { class: 'stack' }, h('div', { class: 'row' }, write, look), textarea, preview);
}

/**
 * The course editor: list of courses, plus the details, learning objectives, units, lessons and quizzes of the
 * one you pick. Returns a handle with refresh() and open(id).
 */
export function courseManager(root, { base = '/api/manage' } = {}) {
  const state = { skills: [], skill: null };

  const filter = h('input', { class: 'input', id: 'course-filter', type: 'search', placeholder: 'Filter courses', autocomplete: 'off' });
  const list = h('div', { class: 'course-list' });
  const editor = h('div', { class: 'editor' }, h('div', { class: 'empty' }, 'Choose a course to edit, or create a new one.'));
  root.replaceChildren(h('div', { class: 'admin-layout' },
    h('aside', { class: 'card panel' },
      h('div', { class: 'search-wrap' }, icon('search'), h('label', { class: 'sr-only', for: 'course-filter' }, 'Filter courses'), filter),
      list,
      h('button', { class: 'btn btn-primary btn-block section-gap-sm', type: 'button', onclick: () => newCourse() }, icon('plus'), 'New course')),
    editor));
  filter.addEventListener('input', () => renderList());

  async function refresh() {
    state.skills = await api(`${base}/skills`);
    renderList();
    return state.skills;
  }

  function renderList() {
    const needle = filter.value.trim().toLowerCase();
    if (!state.skills.length) {
      list.replaceChildren(h('p', { class: 'muted small pad-sm' }, 'No courses yet. Create your first one.'));
      return;
    }
    const visible = state.skills.filter((s) => !needle || s.title.toLowerCase().includes(needle));
    if (!visible.length) {
      list.replaceChildren(h('p', { class: 'muted small pad-sm' }, 'No course matches that filter.'));
      return;
    }
    list.replaceChildren(...visible.map((s) => {
      const index = state.skills.indexOf(s);
      return h('div', {
        class: 'course-item', css: { '--skill': s.accent }, 'aria-current': String(state.skill?.id === s.id),
        role: 'button', tabindex: '0',
        onclick: () => open(s.id),
        onkeydown: (e) => { if (e.key === 'Enter') open(s.id); },
      },
      h('span', { class: 'swatch' }, initials(s.title)),
      h('span', { class: 'grow' },
        h('span', { class: 't' }, s.title),
        h('span', { class: 'sub' }, `${s.published ? 'Published' : 'Draft'} · ${s.unitCount} unit${s.unitCount === 1 ? '' : 's'} · ${s.lessonCount} lesson${s.lessonCount === 1 ? '' : 's'}`)),
      h('span', { class: 'move' },
        iconBtn('up', `Move ${s.title} up`, index === 0, () => moveCourse(s.id, 'up')),
        iconBtn('down', `Move ${s.title} down`, index === state.skills.length - 1, () => moveCourse(s.id, 'down'))));
    }));
  }

  async function moveCourse(id, direction) {
    const ok = await run(() => api(`${base}/skills/${id}/move`, { method: 'POST', body: { direction } }));
    if (ok !== undefined) await refresh();
  }

  async function open(id) {
    state.skill = await api(`${base}/skills/${id}`);
    renderEditor();
    renderList();
  }

  function newCourse() {
    state.skill = null;
    renderEditor();
    renderList();
    editor.querySelector('#f-title')?.focus();
  }

  async function reload() {
    if (state.skill) state.skill = await api(`${base}/skills/${state.skill.id}`);
    renderEditor();
    renderList();
  }

  function renderEditor() {
    const s = state.skill;
    const description = h('textarea', { class: 'input code', id: 'f-desc', rows: '6', maxlength: '10000' }, s?.description || '');
    const form = h('form', { class: 'form-grid', onsubmit: saveCourse },
      field('Title', h('input', { class: 'input', id: 'f-title', required: true, maxlength: '120', value: s?.title || '' })),
      field('URL slug', h('input', { class: 'input', id: 'f-slug', maxlength: '60', value: s?.slug || '', placeholder: 'created from the title' }),
        'Lowercase letters, digits and dashes.'),
      h('div', { class: 'full' }, field('Summary', h('input', { class: 'input', id: 'f-summary', maxlength: '300', value: s?.summary || '' }),
        'One sentence shown on the course card.')),
      field('Level', h('select', { class: 'input', id: 'f-level' },
        LEVELS.map((l) => h('option', { value: l, selected: (s?.level || 'Beginner') === l }, l)))),
      field('Colour', h('input', { class: 'input', id: 'f-accent', type: 'color', value: s?.accent || '#4F46E5' }),
        'Colours the course card and its lessons.'),
      h('div', { class: 'full' }, field('Description', markdownField(base, description), 'Shown at the top of the course page. Markdown is supported.')),
      h('label', { class: 'checkbox full' }, h('input', { type: 'checkbox', id: 'f-published', checked: !!s?.published }),
        'Published: visible to learners'),
      h('div', { class: 'row full' },
        h('button', { class: 'btn btn-primary', type: 'submit' }, s ? 'Save course' : 'Create course'),
        s ? h('a', { class: 'btn', href: `/skill?s=${encodeURIComponent(s.slug)}`, target: '_blank', rel: 'noopener' }, icon('eye'), 'View as learner') : null,
        h('span', { class: 'spacer' }),
        s ? h('button', { class: 'btn btn-danger', type: 'button', onclick: deleteCourse }, icon('trash'), 'Delete course') : null));

    const lessonCount = s ? s.units.reduce((n, u) => n + u.lessons.length, 0) : 0;
    const parts = [
      h('section', { class: 'card card-pad' },
        h('div', { class: 'editor-head' },
          h('div', { class: 'grow' },
            h('div', { class: 'row' }, h('h2', {}, s ? s.title : 'New course'),
              s ? (s.published ? h('span', { class: 'badge badge-success' }, 'Published') : h('span', { class: 'badge badge-warn' }, 'Draft')) : null),
            h('p', { class: 'muted small m0' }, s
              ? `${s.units.length} unit${s.units.length === 1 ? '' : 's'} · ${lessonCount} lesson${lessonCount === 1 ? '' : 's'} · ${s.objectives.length} objective${s.objectives.length === 1 ? '' : 's'}`
              : 'Give your course a name to get started.'))),
        form),
    ];

    if (s) {
      parts.push(objectivesCard(s), h('div', { class: 'section-head section-gap' },
        h('h2', {}, 'Units and lessons'), h('span', { class: 'spacer' }),
        h('button', { class: 'btn btn-primary', type: 'button', onclick: () => editUnit() }, icon('plus'), 'Add unit')));
      if (!s.units.length) parts.push(h('div', { class: 'empty' }, 'No units yet. A unit is a chapter, like “Variables and types”.'));
      parts.push(...s.units.map((u, i) => unitCard(u, i, s.units.length)));
    }
    editor.replaceChildren(...parts);
  }

  /** What learners should know by the end of the course. Lessons are tagged with these in the lesson editor. */
  function objectivesCard(s) {
    const input = h('input', { class: 'input', placeholder: 'e.g. Explain the difference between int and long', maxlength: '300', 'aria-label': 'New objective' });
    const addButton = h('button', { class: 'btn', type: 'button', onclick: async () => {
      const text = input.value.trim();
      if (!text) return toast('Write the objective first', 'error');
      if (await run(() => api(`${base}/skills/${s.id}/objectives`, { method: 'POST', body: { text } }))) reload();
    } }, icon('plus'), 'Add');
    const rows = s.objectives.map((o, i) => {
      const text = h('input', { class: 'input', value: o.text, maxlength: '300', 'aria-label': `Objective ${i + 1}` });
      return h('div', { class: 'objective-row' },
        h('span', { class: 'objective-num', 'aria-hidden': 'true' }, String(i + 1)),
        text,
        h('button', { class: 'btn btn-sm', type: 'button', onclick: async () => {
          const value = text.value.trim();
          if (!value) return toast('An objective cannot be empty', 'error');
          if (await run(() => api(`${base}/objectives/${o.id}`, { method: 'PUT', body: { text: value } }), 'Objective saved')) reload();
        } }, 'Save'),
        iconBtn('up', 'Move objective up', i === 0, async () => { if (await run(() => api(`${base}/objectives/${o.id}/move`, { method: 'POST', body: { direction: 'up' } }))) reload(); }),
        iconBtn('down', 'Move objective down', i === s.objectives.length - 1, async () => { if (await run(() => api(`${base}/objectives/${o.id}/move`, { method: 'POST', body: { direction: 'down' } }))) reload(); }),
        iconBtn('trash', 'Delete objective', false, async () => {
          if (!confirm('Delete this objective? It will be removed from every lesson that teaches it.')) return;
          if (await run(() => api(`${base}/objectives/${o.id}`, { method: 'DELETE' }), 'Objective deleted')) reload();
        }));
    });
    return h('section', { class: 'card card-pad section-gap-sm', 'aria-labelledby': 'objectives-title' },
      h('div', { class: 'panel-head' }, h('h2', { id: 'objectives-title' }, 'Learning objectives'), h('span', { class: 'spacer' }),
        h('span', { class: 'small faint' }, 'What learners should know by the end')),
      s.objectives.length ? h('div', { class: 'objective-list' }, rows) : h('p', { class: 'muted m0' }, 'No objectives yet. Add the things a learner should be able to do after this course.'),
      h('div', { class: 'row section-gap-sm' }, input, addButton));
  }

  async function saveCourse(e) {
    e.preventDefault();
    const body = {
      title: editor.querySelector('#f-title').value.trim(),
      slug: editor.querySelector('#f-slug').value.trim(),
      summary: editor.querySelector('#f-summary').value.trim(),
      description: editor.querySelector('#f-desc').value,
      level: editor.querySelector('#f-level').value,
      accent: editor.querySelector('#f-accent').value.toUpperCase(),
      published: editor.querySelector('#f-published').checked,
    };
    const s = state.skill;
    const saved = await run(() => (s
      ? api(`${base}/skills/${s.id}`, { method: 'PUT', body })
      : api(`${base}/skills`, { method: 'POST', body })), s ? 'Course saved' : 'Course created');
    if (saved) {
      state.skill = saved;
      renderEditor();
      await refresh();
    }
  }

  async function deleteCourse() {
    const s = state.skill;
    const typed = prompt(`This permanently deletes “${s.title}”, all its units, lessons, objectives, files and learner progress.\n\nType the course slug (${s.slug}) to confirm:`);
    if (typed !== s.slug) {
      if (typed !== null) toast('The slug did not match. Nothing was deleted.', 'error');
      return;
    }
    if (await run(() => api(`${base}/skills/${s.id}`, { method: 'DELETE' }), 'Course deleted') !== undefined) {
      state.skill = null;
      editor.replaceChildren(h('div', { class: 'empty' }, 'Choose a course to edit, or create a new one.'));
      await refresh();
    }
  }

  function unitCard(u, i, count) {
    return h('article', { class: 'card admin-unit', css: { '--skill': state.skill.accent }, 'aria-label': `Unit ${i + 1}: ${u.title}` },
      h('div', { class: 'head' },
        h('span', { class: 'badge badge-accent' }, `Unit ${i + 1}`),
        h('span', { class: 't' }, u.title),
        iconBtn('up', 'Move unit up', i === 0, () => mutate(`${base}/units/${u.id}/move`, 'POST', { direction: 'up' })),
        iconBtn('down', 'Move unit down', i === count - 1, () => mutate(`${base}/units/${u.id}/move`, 'POST', { direction: 'down' })),
        iconBtn('edit', 'Edit unit', false, () => editUnit(u)),
        iconBtn('trash', 'Delete unit', false, () => {
          if (confirm(`Delete unit “${u.title}” and all ${u.lessons.length} lessons in it? Uploaded files are deleted too.`)) {
            mutate(`${base}/units/${u.id}`, 'DELETE');
          }
        })),
      u.lessons.map((l, j) => h('div', { class: 'admin-lesson' },
        h('span', { class: 'kind faint', 'aria-hidden': 'true' }, kindIcon(l.kind)),
        h('span', { class: 't' }, l.title),
        l.hasVideoFile ? h('span', { class: 'badge badge-success' }, 'Video file')
          : l.videoLink ? h('span', { class: 'badge badge-accent' }, 'Embedded video')
            : l.kind === 'VIDEO' ? h('span', { class: 'badge badge-warn' }, 'No video yet') : null,
        l.objectiveIds.length ? h('span', { class: 'badge badge-xp' }, `${l.objectiveIds.length} objective${l.objectiveIds.length === 1 ? '' : 's'}`) : null,
        l.resources.length ? h('span', { class: 'badge' }, `${l.resources.length} file${l.resources.length > 1 ? 's' : ''}`) : null,
        l.durationSeconds ? h('span', { class: 'small faint' }, formatDuration(l.durationSeconds)) : null,
        iconBtn('up', 'Move lesson up', j === 0, () => mutate(`${base}/lessons/${l.id}/move`, 'POST', { direction: 'up' })),
        iconBtn('down', 'Move lesson down', j === u.lessons.length - 1, () => mutate(`${base}/lessons/${l.id}/move`, 'POST', { direction: 'down' })),
        iconBtn('edit', 'Edit lesson', false, () => lessonDialog(u.id, l.id)),
        iconBtn('trash', 'Delete lesson', false, () => {
          if (confirm(`Delete lesson “${l.title}”? Its video and files are deleted too.`)) mutate(`${base}/lessons/${l.id}`, 'DELETE');
        }))),
      h('div', { class: 'foot row' },
        h('button', { class: 'btn btn-sm', type: 'button', onclick: () => lessonDialog(u.id, null) }, icon('plus'), 'Add lesson'),
        h('span', { class: 'spacer' }),
        h('span', { class: 'small faint' }, u.questions.length
          ? `Quiz: ${u.questions.length} question${u.questions.length > 1 ? 's' : ''} · pass ${u.passPercent}%`
          : 'No quiz yet'),
        h('button', { class: 'btn btn-sm', type: 'button', onclick: () => quizDialog(u.id) }, icon('quiz'), u.questions.length ? 'Edit quiz' : 'Add quiz')));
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

  // ---- dialogs ---------------------------------------------------------------

  const dialog = () => document.querySelector('#lesson-dialog');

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
        ? await mutate(`${base}/units/${unit.id}`, 'PUT', body)
        : await mutate(`${base}/skills/${state.skill.id}/units`, 'POST', body);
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
      body: h('textarea', { class: 'input code', id: 'l-body', rows: '10' }, l?.body || ''),
    };
    const taught = new Set(l?.objectiveIds || []);
    const objectiveBoxes = state.skill.objectives.length
      ? state.skill.objectives.map((o) => h('label', { class: 'checkbox objective-pick' },
        h('input', { type: 'checkbox', value: o.id, checked: taught.has(o.id) }), o.text))
      : [h('p', { class: 'muted small m0' }, 'Add learning objectives to the course first, then tag lessons with them.')];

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
        ? await mutate(`${base}/lessons/${l.id}`, 'PUT', body)
        : await mutate(`${base}/units/${unitId}/lessons`, 'POST', body);
      if (!updated) return;
      const lessonNow = l || state.skill.units.find((u) => u.id === unitId).lessons.at(-1);
      const picked = [...form.querySelectorAll('.objective-pick input:checked')].map((c) => c.value);
      if (state.skill.objectives.length && lessonNow) {
        await run(() => api(`${base}/lessons/${lessonNow.id}/objectives`, { method: 'PUT', body: { objectiveIds: picked } }));
        await reload();
      }
      if (l) {
        toast('Lesson saved');
        dialog().close();
      } else {
        toast('Lesson created. Now add its video and files.');
        lessonDialog(unitId, lessonNow.id);
      }
    } },
    h('div', { class: 'full' }, field('Title', inputs.title)),
    field('Type', inputs.kind),
    field('Duration (minutes)', inputs.minutes, 'Filled in automatically for uploaded MP4/MOV files.'),
    h('div', { class: 'full' }, field('YouTube or Vimeo link (optional)', inputs.link, 'Use this instead of uploading a file. An uploaded file takes priority.')),
    h('div', { class: 'full' }, field('Lesson notes', markdownField(base, inputs.body), 'Headings, lists, links, tables and code blocks are supported.')),
    h('fieldset', { class: 'full objective-fieldset' }, h('legend', {}, 'This lesson teaches'), h('div', { class: 'objective-picks' }, objectiveBoxes)));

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
                const updated = await mutate(`${base}/lessons/${lesson.id}/video`, 'DELETE');
                if (updated) render(findLesson(lesson.id));
              } }, icon('trash'), 'Remove'))
            : h('p', { class: 'small muted m0' }, 'MP4, WebM or MOV. Every upload is checked by our file inspector before it is stored.'),
          uploader({ accept: 'video/mp4,video/webm,video/quicktime,.mp4,.webm,.mov', label: lesson.hasVideoFile ? 'Replace video' : 'Upload video',
            send: (fd, progress) => upload(`${base}/lessons/${lesson.id}/video`, fd, progress),
            done: () => render(findLesson(lesson.id)) })),
        h('h3', {}, 'Resources'),
        lesson.resources.length
          ? h('div', { class: 'card' }, lesson.resources.map((r) => h('div', { class: 'file-row' },
            h('span', { class: 'ico', 'aria-hidden': 'true' }, icon('files')),
            h('div', { class: 'name' }, h('div', {}, r.title), h('div', { class: 'small faint' }, `${r.fileName} · ${formatBytes(r.sizeBytes)}`)),
            h('button', { class: 'btn btn-sm btn-ghost icon-btn', type: 'button', 'aria-label': `Delete ${r.title}`, onclick: async () => {
              if (!confirm(`Delete “${r.title}”?`)) return;
              const updated = await mutate(`${base}/resources/${r.id}`, 'DELETE');
              if (updated) render(findLesson(lesson.id));
            } }, icon('trash')))))
          : null,
        h('div', { class: 'upload-box' },
          uploader({ accept: '', label: 'Upload resource', withTitle: true,
            send: (fd, progress) => upload(`${base}/lessons/${lesson.id}/resources`, fd, progress),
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

  // ---- unit quiz ------------------------------------------------------------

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
        if (await mutate(`${base}/units/${unitId}/quiz`, 'PUT', { passPercent })) toast('Passing score saved');
      } }, 'Save'));

    const list = u.questions.map((q, i) => (q.id === editingId ? questionEditor(unitId, q) : h('div', { class: 'quiz-admin-q' },
      h('div', { class: 'grow' },
        h('div', { class: 'small faint' }, `Question ${i + 1}`),
        h('div', { class: 'q-text' }, q.prompt),
        h('div', { class: 'small muted' }, '✓ ', q.options[q.correctIndex], h('span', { class: 'faint' }, ` (of ${q.options.length} answers)`))),
      iconBtn('up', 'Move question up', i === 0, () => quizMutate(unitId, `${base}/quiz/questions/${q.id}/move`, 'POST', { direction: 'up' })),
      iconBtn('down', 'Move question down', i === u.questions.length - 1, () => quizMutate(unitId, `${base}/quiz/questions/${q.id}/move`, 'POST', { direction: 'down' })),
      iconBtn('edit', 'Edit question', false, () => quizDialog(unitId, q.id)),
      iconBtn('trash', 'Delete question', false, () => {
        if (confirm('Delete this question?')) quizMutate(unitId, `${base}/quiz/questions/${q.id}`, 'DELETE');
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
    const prompt = h('textarea', { class: 'input', rows: '3', maxlength: '1000', 'aria-label': 'Question', placeholder: 'e.g. Which keyword creates a constant in Java?' }, q?.prompt || '');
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
        ? await quizMutate(unitId, `${base}/quiz/questions/${q.id}`, 'PUT', body)
        : await quizMutate(unitId, `${base}/units/${unitId}/quiz/questions`, 'POST', body);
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

  return { refresh, open, newCourse };
}

/** Learning paths: ordered journeys through courses. */
export function pathManager(root, { base = '/api/manage' } = {}) {
  const state = { paths: [], courses: [], current: null };
  const list = h('div', { class: 'course-list' });
  const editor = h('div', { class: 'editor' }, h('div', { class: 'empty' }, 'Choose a path, or create one.'));
  root.replaceChildren(h('div', { class: 'admin-layout' },
    h('aside', { class: 'card panel' },
      list,
      h('button', { class: 'btn btn-primary btn-block section-gap-sm', type: 'button', onclick: () => newPath() }, icon('plus'), 'New path')),
    editor));

  async function refresh() {
    [state.paths, state.courses] = await Promise.all([api(`${base}/paths`), api(`${base}/skills`)]);
    renderList();
  }

  function renderList() {
    if (!state.paths.length) {
      list.replaceChildren(h('p', { class: 'muted small pad-sm' }, 'No paths yet. A path puts several courses in order for learners.'));
      return;
    }
    list.replaceChildren(...state.paths.map((p) => h('div', {
      class: 'course-item', role: 'button', tabindex: '0', 'aria-current': String(state.current?.id === p.id),
      onclick: () => open(p.id), onkeydown: (e) => { if (e.key === 'Enter') open(p.id); },
    },
    h('span', { class: 'swatch' }, initials(p.title)),
    h('span', { class: 'grow' }, h('span', { class: 't' }, p.title),
      h('span', { class: 'sub' }, `${p.published ? 'Published' : 'Draft'} · ${p.courses.length} course${p.courses.length === 1 ? '' : 's'}`)))));
  }

  async function open(id) {
    state.current = state.paths.find((p) => p.id === id) || null;
    renderList();
    renderEditor();
  }

  function newPath() {
    state.current = null;
    renderEditor();
  }

  function renderEditor() {
    const p = state.current;
    const title = h('input', { class: 'input', id: 'p-title', maxlength: '120', required: true, value: p?.title || '' });
    const summary = h('input', { class: 'input', id: 'p-summary', maxlength: '300', value: p?.summary || '' });
    const published = h('input', { type: 'checkbox', id: 'p-published', checked: !!p?.published });
    const save = async () => {
      const body = { title: title.value.trim(), summary: summary.value.trim(), published: published.checked };
      if (!body.title) return toast('Give the path a title', 'error');
      try {
        const saved = p
          ? await api(`${base}/paths/${p.id}`, { method: 'PUT', body })
          : await api(`${base}/paths`, { method: 'POST', body });
        toast(p ? 'Path saved' : 'Path created');
        state.current = saved;
        await refresh();
        renderEditor();
      } catch (e) { toast(e.message, 'error'); }
    };
    const details = h('section', { class: 'card card-pad' },
      h('div', { class: 'editor-head' }, h('div', { class: 'grow' }, h('h2', {}, p ? p.title : 'New learning path'),
        p ? h('p', { class: 'muted small m0' }, `Learners reach it at /path?p=${p.slug}`) : null)),
      h('div', { class: 'form-grid' },
        field('Title', title), field('Summary', summary),
        h('label', { class: 'checkbox full' }, published, 'Published: visible to learners'),
        h('div', { class: 'row full' }, h('button', { class: 'btn btn-primary', type: 'button', onclick: save }, p ? 'Save path' : 'Create path'))));

    const parts = [details];
    if (p) {
      const ordered = p.courses.map((c, i) => h('div', { class: 'objective-row' },
        h('span', { class: 'objective-num', 'aria-hidden': 'true' }, String(i + 1)),
        h('span', { class: 'grow' }, c.title, c.published ? null : h('span', { class: 'badge badge-warn' }, 'Draft')),
        iconBtn('up', 'Move course up', i === 0, () => reorder(i, -1)),
        iconBtn('down', 'Move course down', i === p.courses.length - 1, () => reorder(i, 1)),
        iconBtn('close', 'Remove course from path', false, () => setCourses(p.courses.filter((x) => x.skillId !== c.skillId).map((x) => x.skillId)))));
      const available = state.courses.filter((c) => !p.courses.some((x) => x.skillId === c.id));
      const picker = h('select', { class: 'input', 'aria-label': 'Course to add' },
        available.length ? available.map((c) => h('option', { value: c.id }, c.title)) : h('option', { value: '' }, 'No more courses to add'));
      const add = h('button', { class: 'btn', type: 'button', disabled: !available.length, onclick: () => setCourses([...p.courses.map((c) => c.skillId), picker.value]) }, icon('plus'), 'Add course');
      parts.push(h('section', { class: 'card card-pad section-gap-sm' },
        h('div', { class: 'panel-head' }, h('h2', {}, 'Courses in order'), h('span', { class: 'spacer' }),
          h('span', { class: 'small faint' }, 'Learners move through them top to bottom')),
        p.courses.length ? h('div', { class: 'objective-list' }, ordered) : h('p', { class: 'muted m0' }, 'Add courses to build the journey.'),
        h('div', { class: 'row section-gap-sm' }, picker, add)));
    }
    editor.replaceChildren(...parts);
  }

  async function reorder(index, delta) {
    const ids = state.current.courses.map((c) => c.skillId);
    const target = index + delta;
    [ids[index], ids[target]] = [ids[target], ids[index]];
    await setCourses(ids);
  }

  async function setCourses(skillIds) {
    try {
      state.current = await api(`${base}/paths/${state.current.id}/courses`, { method: 'PUT', body: { skillIds } });
      await refresh();
      renderEditor();
    } catch (e) { toast(e.message, 'error'); }
  }

  return { refresh };
}

/** Class reports: each course's learners, how far they are, and which objectives the class has achieved. */
export function classReport(root, { base = '/api/manage' } = {}) {
  const picker = h('select', { class: 'input', id: 'class-course', 'aria-label': 'Course' });
  const body = h('div', { class: 'stack section-gap-sm' }, h('div', { class: 'empty' }, 'Choose a course to see your learners.'));
  root.replaceChildren(h('div', { class: 'card card-pad' },
    h('div', { class: 'row' }, h('label', { class: 'small faint', for: 'class-course' }, 'Course'), picker)), body);

  async function refresh(preselect) {
    const courses = await api(`${base}/skills`);
    picker.replaceChildren(...(courses.length
      ? courses.map((c) => h('option', { value: c.id, selected: c.id === preselect }, c.title))
      : [h('option', { value: '' }, 'No courses yet')]));
    picker.onchange = () => show(picker.value);
    if (courses.length) await show(preselect || courses[0].id);
  }

  async function show(id) {
    if (!id) return;
    body.replaceChildren(h('div', { class: 'skeleton' }));
    try {
      const r = await api(`${base}/skills/${id}/class`);
      const learners = r.learners.length;
      const avg = learners && r.lessonCount ? percent(r.learners.reduce((n, l) => n + l.completedLessons, 0), learners * r.lessonCount) : 0;
      body.replaceChildren(
        h('div', { class: 'kpis' },
          kpi('Learners', String(learners), `${r.lessonCount} lesson${r.lessonCount === 1 ? '' : 's'} in the course`),
          kpi('Average progress', `${avg}%`, 'across everyone in the class'),
          kpi('Objectives', String(r.objectives.length), r.objectives.length ? 'what the course teaches' : 'add objectives in Courses')),
        h('section', { class: 'card panel section-gap-sm' },
          h('div', { class: 'panel-head' }, h('h2', {}, 'What learners are supposed to know'), h('span', { class: 'spacer' }),
            h('span', { class: 'small faint' }, 'share of learners who have achieved each objective'))),
        r.objectives.length ? h('div', { class: 'card panel' }, r.objectives.map((o) => h('div', { class: 'objective-stat' },
          h('div', { class: 'row' }, h('span', { class: 'grow' }, o.text), h('strong', {}, `${o.percent}%`)),
          progressBar(o.learnersAchieved, Math.max(learners, 1)),
          o.lessonsLinked === 0 ? h('p', { class: 'small faint m0' }, 'No lesson teaches this yet.') : null))) : null,
        h('section', { class: 'card panel section-gap-sm' },
          h('div', { class: 'panel-head' }, h('h2', {}, 'Learners'), h('span', { class: 'spacer' }),
            h('button', { class: 'btn btn-sm', type: 'button', onclick: () => exportCsv(r) }, icon('download'), 'Export CSV')),
          learners ? h('div', { class: 'table-wrap' }, h('table', { class: 'table' },
            h('thead', {}, h('tr', {}, ['Learner', 'Progress', 'Objectives achieved'].map((t) => h('th', {}, t)))),
            h('tbody', {}, r.learners.map((l) => h('tr', {},
              h('td', {}, h('div', { class: 'person' }, h('span', { class: 'avatar is-soft', 'aria-hidden': 'true' }, initials(l.name)),
                h('div', {}, h('div', { class: 'name' }, l.name || 'Learner')))),
              h('td', {}, h('div', { class: 'row' }, progressBar(l.completedLessons, Math.max(r.lessonCount, 1)), h('span', { class: 'small' }, `${l.percent}%`))),
              h('td', {}, `${l.objectivesAchieved} / ${l.objectivesTotal}`))))))
            : h('p', { class: 'muted m0' }, 'Nobody has started this course yet.')));
    } catch (e) {
      body.replaceChildren(h('div', { class: 'alert alert-error' }, e.message));
    }
  }

  function kpi(label, value, sub) {
    return h('div', { class: 'card kpi' }, h('div', { class: 'num' }, value), h('div', { class: 'label' }, label), h('div', { class: 'sub' }, sub));
  }

  function exportCsv(r) {
    const rows = [['Learner', 'Completed lessons', 'Total lessons', 'Progress %', 'Objectives achieved', 'Objectives total']];
    for (const l of r.learners) rows.push([l.name || 'Learner', l.completedLessons, r.lessonCount, l.percent, l.objectivesAchieved, l.objectivesTotal]);
    const csv = rows.map((row) => row.map((cell) => `"${String(cell ?? '').replaceAll('"', '""')}"`).join(',')).join('\n');
    const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv' }));
    const a = h('a', { href: url, download: `${r.course.slug}-class.csv` });
    document.body.append(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }

  return { refresh };
}
