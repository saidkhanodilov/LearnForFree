import {
  api, supabase, layout, requireUser, showAlert, passwordScore, $, h, icon, toast, appConfig, refreshSummary, summary, logout,
} from '../core.js';
import { reminderSupport, enableReminders, disableReminders, setReminderHour, sendTestReminder } from '../push.js';

function hourOptions(selected) {
  return Array.from({ length: 24 }, (_, hour) => h('option', { value: String(hour), selected: hour === selected },
    `${String(hour).padStart(2, '0')}:00`));
}

/** The reminder settings: on or off, the time of day, and a test message. */
async function renderReminders() {
  const config = await appConfig();
  const state = summary()?.reminders;
  const box = $('#reminder-body');
  if (!state?.available || !config.vapidPublicKey) {
    box.replaceChildren(h('p', { class: 'muted m0' }, 'Reminders are not available on this server yet.'));
    return;
  }
  const support = reminderSupport();
  const message = (text, type = 'error') => showAlert($('#reminder-msg'), text, type);
  const hasDevice = state.devices > 0;

  if (!support.supported || support.needsInstall) {
    box.replaceChildren(h('p', { class: 'muted' }, support.needsInstall
      ? 'On iPhone and iPad, first add LearnForFree to your Home Screen (Share, then Add to Home Screen). Open it from there and turn on reminders.'
      : 'This browser does not support notifications. Try Chrome, Edge, Safari or Firefox.'));
    return;
  }

  const toggle = h('input', { type: 'checkbox', id: 'reminder-toggle', checked: state.enabled, 'aria-describedby': 'reminder-help' });
  const hour = h('select', { class: 'input select-compact', id: 'reminder-hour', 'aria-label': 'Reminder time' }, hourOptions(state.hour));
  const test = h('button', { class: 'btn', type: 'button', disabled: !state.enabled || !hasDevice, onclick: async (e) => {
    e.currentTarget.disabled = true;
    try {
      const delivered = await sendTestReminder();
      toast(delivered ? 'Test sent. Check your notifications.' : 'No device accepted the test. Try turning reminders off and on again.', delivered ? 'info' : 'error');
    } catch (err) {
      toast(err.message, 'error');
    } finally {
      e.currentTarget.disabled = !state.enabled;
    }
  } }, icon('send'), 'Send a test');

  toggle.addEventListener('change', async () => {
    toggle.disabled = true;
    try {
      if (toggle.checked) {
        await enableReminders({ vapidPublicKey: config.vapidPublicKey, hour: Number(hour.value) });
        message('Reminders are on.', 'success');
      } else {
        await disableReminders({ hour: Number(hour.value) });
        message('Reminders are off on this account.', 'success');
      }
      await refreshSummary();
      await renderReminders();
    } catch (err) {
      toggle.checked = !toggle.checked;
      toggle.disabled = false;
      message(err.message);
    }
  });

  hour.addEventListener('change', async () => {
    try {
      await setReminderHour(Number(hour.value), state.enabled);
      message(`Reminders will arrive at ${hour.value.padStart(2, '0')}:00 your time.`, 'success');
      await refreshSummary();
    } catch (err) {
      message(err.message);
    }
  });

  box.replaceChildren(
    h('div', { class: 'setting-row' },
      h('div', { class: 'grow' },
        h('h3', {}, 'Remind me to learn'),
        h('p', { id: 'reminder-help' }, 'One reminder a day, only if you have not learned anything yet that day.')),
      h('label', { class: 'switch', 'aria-label': 'Remind me to learn' }, toggle, h('span', {}))),
    h('div', { class: 'setting-row' },
      h('div', { class: 'grow' },
        h('h3', {}, 'Reminder time'),
        h('p', {}, 'Your local time. We use the time zone of this device.')),
      hour),
    h('div', { class: 'setting-row' },
      h('div', { class: 'grow' },
        h('h3', {}, 'Devices'),
        h('p', {}, hasDevice
          ? `${state.devices} device${state.devices === 1 ? '' : 's'} will get reminders.`
          : 'No device is set up yet. Turn reminders on to add this one.')),
      test));
}

async function main() {
  await requireUser();
  await layout();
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
      await refreshSummary();
    } catch (err) {
      showAlert(msg, err.message);
    }
  });

  await renderReminders();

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
  $('#logout').addEventListener('click', logout);
}

main();
