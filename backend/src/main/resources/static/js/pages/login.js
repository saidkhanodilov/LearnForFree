import { supabase, layout, getSession, safeNext, showAlert, $ } from '../core.js';

const params = new URLSearchParams(location.search);
let asTeacher = params.get('as') === 'teacher';
let next = asTeacher ? '/teacher' : safeNext(params.get('next'));

/** Learners go to their dashboard. Teachers go to the teaching console. The server checks the role either way. */
function setMode(teacher) {
  asTeacher = teacher;
  next = teacher ? '/teacher' : safeNext(params.get('next'));
  $('#as-learner').setAttribute('aria-pressed', String(!teacher));
  $('#as-teacher').setAttribute('aria-pressed', String(teacher));
  $('#auth-title').textContent = teacher ? 'Teacher sign-in' : 'Welcome back';
  $('#auth-sub').textContent = teacher
    ? 'Sign in to build courses, lessons and learning paths for your learners.'
    : 'Log in to pick up where you left off.';
}

async function main() {
  await layout();
  const msg = $('#msg');
  $('#as-learner').addEventListener('click', () => setMode(false));
  $('#as-teacher').addEventListener('click', () => setMode(true));
  setMode(asTeacher);

  // Arriving from the "confirm your email" link: Supabase signs the user in.
  const session = await getSession();
  if (session) {
    location.replace(next);
    return;
  }
  if (params.get('reset') === '1') showAlert(msg, 'Password updated. Log in with your new password.', 'success');

  $('#form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const email = $('#email').value.trim();
    const password = $('#password').value;
    if (!email || !password) return showAlert(msg, 'Enter your email and password.');

    const btn = e.submitter;
    btn.disabled = true;
    btn.textContent = 'Logging in…';
    const sb = await supabase();
    const { error } = await sb.auth.signInWithPassword({ email, password });
    if (error) {
      btn.disabled = false;
      btn.textContent = 'Log in';
      const text = /confirm/i.test(error.message)
        ? 'Please confirm your email first. Check your inbox for the link.'
        : /rate|too many/i.test(error.message)
          ? 'Too many attempts. Please wait a minute and try again.'
          : 'Incorrect email or password.';
      return showAlert(msg, text);
    }
    location.replace(next);
  });
}

main();
