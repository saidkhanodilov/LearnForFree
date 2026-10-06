import { supabase, layout, showAlert, $ } from '../core.js';

async function main() {
  await layout();
  const msg = $('#msg');
  $('#form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const email = $('#email').value.trim();
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return showAlert(msg, 'Please enter a valid email address.');
    const btn = e.submitter;
    btn.disabled = true;
    const sb = await supabase();
    const { error } = await sb.auth.resetPasswordForEmail(email, { redirectTo: `${location.origin}/reset-password` });
    if (error && /rate|too many/i.test(error.message)) {
      btn.disabled = false;
      return showAlert(msg, 'Too many requests. Please wait a minute and try again.');
    }
    $('#form').classList.add('hidden');
    // Never reveal whether an account exists for this email.
    showAlert(msg, 'If an account exists for that email, a reset link is on its way. It expires in 1 hour.', 'success');
  });
}

main();
