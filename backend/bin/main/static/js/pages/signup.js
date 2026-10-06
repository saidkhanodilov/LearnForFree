import { supabase, layout, getSession, showAlert, passwordScore, $ } from '../core.js';

async function main() {
  await layout();
  if (await getSession()) return location.replace('/dashboard');
  const msg = $('#msg');
  const meter = $('#meter');
  $('#password').addEventListener('input', (e) => { meter.dataset.score = passwordScore(e.target.value); });

  $('#form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const name = $('#name').value.trim();
    const email = $('#email').value.trim();
    const password = $('#password').value;
    if (!name) return showAlert(msg, 'Please enter your name.');
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return showAlert(msg, 'Please enter a valid email address.');
    if (password.length < 8) return showAlert(msg, 'Your password needs at least 8 characters.');
    if (passwordScore(password) < 2) return showAlert(msg, 'Please choose a stronger password — try a longer one with numbers or symbols.');
    if (password !== $('#confirm').value) return showAlert(msg, 'The passwords do not match.');

    const btn = e.submitter;
    btn.disabled = true;
    btn.textContent = 'Creating account…';
    const sb = await supabase();
    const { data, error } = await sb.auth.signUp({
      email,
      password,
      options: { data: { full_name: name }, emailRedirectTo: `${location.origin}/login?confirmed=1` },
    });
    if (error) {
      btn.disabled = false;
      btn.textContent = 'Create account';
      const text = /weak|pwned|leaked/i.test(error.message)
        ? 'That password appears in known data breaches. Please choose a different one.'
        : /rate|too many/i.test(error.message)
          ? 'Too many sign-up attempts. Please wait a little and try again.'
          : error.message;
      return showAlert(msg, text);
    }
    if (data.session) return location.replace('/dashboard'); // email confirmation disabled
    $('#form').classList.add('hidden');
    // Same message whether or not the email was already registered (no account enumeration).
    showAlert(msg, `Almost there! We sent a confirmation link to ${email}. Open it to activate your account.`, 'success');
  });
}

main();
