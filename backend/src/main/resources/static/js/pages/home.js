import { api, h, layout, $ } from '../core.js';
import { skillCard, featureTile } from '../components.js';

const LEVELS = ['Beginner', 'Intermediate', 'Advanced'];
const PATH_STEPS = 4;

let allSkills = [];
let level = null; // null means every level

const FEATURES = [
  { iconName: 'bolt', tone: 'tone-xp', title: 'Streaks and XP', text: 'Finish a lesson each day to grow your streak. Every lesson and passed quiz earns XP.' },
  { iconName: 'bell', tone: 'tone-flame', title: 'A reminder when you need one', text: 'Choose a time and get one gentle reminder on your phone or computer. Turn it off any time.' },
  { iconName: 'quiz', tone: 'tone-success', title: 'Quizzes that check you', text: 'A short quiz closes every unit. Answers are checked on the server, so you get honest feedback.' },
  { iconName: 'target', tone: 'tone-indigo', title: 'A clear path', text: 'Units and lessons come in order, so you always know what to learn next.' },
];

function matches(skill, query) {
  if (level && skill.level !== level) return false;
  if (!query) return true;
  return `${skill.title} ${skill.summary} ${skill.level}`.toLowerCase().includes(query);
}

function renderSkills() {
  const query = $('#skill-search').value.trim().toLowerCase();
  const shown = allSkills.filter((s) => matches(s, query));
  $('#skill-grid').replaceChildren(...(shown.length
    ? shown.map(skillCard)
    : [h('div', { class: 'empty' }, allSkills.length
      ? 'No courses match your search. Try another word or level.'
      : 'New courses are on their way. Check back soon!')]));
}

function renderChips() {
  const options = [[null, 'All levels'], ...LEVELS.map((l) => [l, l])];
  $('#level-chips').replaceChildren(...options.map(([value, label]) => h('button', {
    type: 'button',
    class: 'chip',
    'aria-pressed': String(level === value),
    onclick: () => {
      level = value;
      renderChips();
      renderSkills();
    },
  }, label)));
}

/** Shows the first course's units as a path, using the same outline the course page uses. */
async function renderPathPreview(skill) {
  const outline = await api(`/api/skills/${encodeURIComponent(skill.slug)}`);
  if (!outline.units.length) return;

  $('#path-preview').style.setProperty('--skill', outline.accent);
  $('#path-title').textContent = outline.title;
  $('#path-list').replaceChildren(...outline.units.slice(0, PATH_STEPS).map((u, i) =>
    h('li', { class: 'path-step' },
      h('span', { class: 'path-dot', 'aria-hidden': 'true' }, String(i + 1)),
      h('div', {},
        h('strong', {}, u.title),
        h('span', { class: 'small muted' },
          `${u.lessons.length} lesson${u.lessons.length === 1 ? '' : 's'}${u.quiz ? ' · unit quiz' : ''}`)))));
  const more = $('#path-more');
  more.href = `/skill?s=${encodeURIComponent(outline.slug)}`;
  more.textContent = outline.units.length > PATH_STEPS
    ? `See all ${outline.units.length} units →`
    : 'Open this course →';
  $('#path-preview').hidden = false;
}

async function main() {
  const session = await layout();
  $('#features').replaceChildren(...FEATURES.map(featureTile));
  if (session) {
    $('#hero-cta').replaceChildren(
      h('a', { class: 'btn btn-primary btn-lg', href: '/dashboard' }, 'Continue learning'),
      h('a', { class: 'btn btn-lg', href: '#skills' }, 'Browse courses'));
  }
  const grid = $('#skill-grid');
  try {
    allSkills = await api('/api/skills');
    if (!allSkills.length) $('#skill-toolbar').hidden = true;
    renderChips();
    renderSkills();
    $('#skill-search').addEventListener('input', renderSkills);
    if (allSkills.length) {
      // The preview is decoration: if it fails, the page still works without it.
      renderPathPreview(allSkills[0]).catch(() => {});
    }
  } catch {
    grid.replaceChildren(h('div', { class: 'empty' }, 'Could not load courses right now.'));
  }
  grid.removeAttribute('aria-busy');
}

main();
