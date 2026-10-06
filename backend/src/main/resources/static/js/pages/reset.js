import { supabase, showAlert, passwordScore, $, h, layout } from '../core.js';

async function main() {
  const sb = await supabase();
  const msg = $('#msg');
  const form = $('#form');
  const intro = $('#intro');

  // The emailed link carries a one-time recovery token in the URL hash.
  // supabase-js exchanges it for a short session and fires PASSWORD_RECOVERY.
  const hash = new URLSearchParams(location.hash.slice(1));
  const linkError = hash.get('error_description');

  let ready = false;
  const showForm = () => {
    if (ready) return;
    ready = true;
    intro.textContent = 'Pick a strong password you have not used before.';
    form.classList.remove('hidden');
  };
  sb.auth.onAuthStateChange((event) => { if (event === 'PASSWORD_RECOVERY') showForm(); });

  await layout();
  const { data } = await sb.auth.getSession();
  if (linkError) {
    intro.textContent = '';
    showAlert(msg, 'This reset link is invalid or has expired. Please request a new one.');
  } else if (data.session) {
    showForm();
  } else {
    setTimeout(() => {
      if (!ready) {
        intro.textContent = '';
        showAlert(msg, 'This reset link is invalid or has expired. Please request a new one.');
      }
    }, 2500);
  }

  $('#password').addEventListener('input', (e) => { $('#meter').dataset.score = passwordScore(e.target.value); });
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const password = $('#password').value;
    if (password.length < 8) return showAlert(msg, 'Your password needs at least 8 characters.');
    if (passwordScore(password) < 2) return showAlert(msg, 'Please choose a stronger password.');
    if (password !== $('#confirm').value) return showAlert(msg, 'The passwords do not match.');
    e.submitter.disabled = true;
    const { error } = await sb.auth.updateUser({ password });
    if (error) {
      e.submitter.disabled = false;
      return showAlert(msg, /same|different/i.test(error.message)
        ? 'Your new password must be different from the old one.' : error.message);
    }
    // End every other session that may have been using the old password.
    await sb.auth.signOut({ scope: 'others' });
    form.replaceWith(h('a', { class: 'btn btn-primary btn-lg btn-block', href: '/dashboard' }, 'Continue to your dashboard'));
    showAlert(msg, 'Your password has been changed.', 'success');
  });
}

main();
