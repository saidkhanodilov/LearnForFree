import { api, h, layout, $ } from '../core.js';
import { skillCard } from '../components.js';

async function main() {
  const session = await layout();
  if (session) {
    $('#hero-cta').replaceChildren(
      h('a', { class: 'btn btn-primary btn-lg', href: '/dashboard' }, 'Go to your dashboard'),
      h('a', { class: 'btn btn-lg', href: '#skills' }, 'Browse skills'));
  }
  const grid = $('#skill-grid');
  try {
    const skills = await api('/api/skills');
    grid.replaceChildren(...(skills.length
      ? skills.map(skillCard)
      : [h('div', { class: 'empty' }, 'New courses are on their way. Check back soon!')]));
  } catch {
    grid.replaceChildren(h('div', { class: 'empty' }, 'Could not load skills right now.'));
  }
  grid.removeAttribute('aria-busy');
}

main();
