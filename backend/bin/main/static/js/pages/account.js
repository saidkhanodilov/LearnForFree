import { api, supabase, layout, requireUser, showAlert, passwordScore, $ } from '../core.js';

async function main() {
  await requireUser();
  layout();
  const me = await api('/api/me');
  $('#email').value = me.email;
  $('#name').value = me.fullName;

  $('#profile-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const msg = $('#profile-msg');
    const fullName = $('#name').value.trim();
    if (!fullName) return showAlert(msg, 'Please enter your name.');
    try {
      await api('/api/me', { method: 'PUT', body: { fullName } });
      showAlert(msg, 'Profile saved.', 'success');
    } catch (err) {
      showAlert(msg, err.message);
    }
  });

  $('#password').addEventListener('input', (e) => { $('#meter').dataset.score = passwordScore(e.target.value); });
  $('#pw-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const msg = $('#pw-msg');
    const password = $('#password').value;
    if (password.length < 8) return showAlert(msg, 'Your password needs at least 8 characters.');
    if (passwordScore(password) < 2) return showAlert(msg, 'Please choose a stronger password.');
    if (password !== $('#confirm').value) return showAlert(msg, 'The passwords do not match.');
    const sb = await supabase();
    const { error } = await sb.auth.updateUser({ password });
    if (error) {
      return showAlert(msg, /reauth|recent/i.test(error.message)
        ? 'For security, please log out and back in, then change your password.'
        : error.message);
    }
    await sb.auth.signOut({ scope: 'others' });
    e.target.reset();
    $('#meter').dataset.score = 0;
    showAlert(msg, 'Password updated. Other devices have been signed out.', 'success');
  });

  $('#signout-all').addEventListener('click', async () => {
    const sb = await supabase();
    await sb.auth.signOut({ scope: 'global' });
    location.href = '/login';
  });
}

main();
