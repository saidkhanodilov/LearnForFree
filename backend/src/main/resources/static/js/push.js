// Daily reminders on phones and desktops (Web Push). Everything the learner sees about reminders is decided here.
import { api, timeZone } from './core.js';

/** What this browser can do, and what the learner must do first. */
export function reminderSupport() {
  const ios = /iphone|ipad|ipod/i.test(navigator.userAgent)
    || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
  const installed = matchMedia('(display-mode: standalone)').matches || navigator.standalone === true;
  const supported = 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window;
  return {
    supported,
    // iOS only allows web push for apps added to the home screen.
    needsInstall: ios && !installed,
    blocked: supported && Notification.permission === 'denied',
  };
}

function base64UrlToBytes(value) {
  const padded = value.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(value.length / 4) * 4, '=');
  const raw = atob(padded);
  return Uint8Array.from(raw, (c) => c.charCodeAt(0));
}

async function currentRegistration() {
  const existing = await navigator.serviceWorker.getRegistration('/');
  return existing || navigator.serviceWorker.register('/sw.js');
}

/** Asks for permission, subscribes this browser and turns reminders on at the chosen hour. */
export async function enableReminders({ vapidPublicKey, hour }) {
  if (!vapidPublicKey) throw new Error('Reminders are not available on this server yet.');
  const permission = await Notification.requestPermission();
  if (permission !== 'granted') {
    throw new Error('Notifications are blocked. Allow them for this site in your browser settings, then try again.');
  }
  const registration = await currentRegistration();
  await navigator.serviceWorker.ready;
  let subscription = await registration.pushManager.getSubscription();
  if (!subscription) {
    subscription = await registration.pushManager.subscribe({
      userVisibleOnly: true,
      applicationServerKey: base64UrlToBytes(vapidPublicKey),
    });
  }
  const json = subscription.toJSON();
  await api('/api/me/push-subscriptions', {
    method: 'POST',
    body: { endpoint: json.endpoint, keys: { p256dh: json.keys.p256dh, auth: json.keys.auth } },
  });
  await api('/api/me/reminders', { method: 'PUT', body: { enabled: true, hour, timeZone: timeZone() } });
}

/** Turns reminders off for the account and removes this browser's subscription. */
export async function disableReminders({ hour }) {
  await api('/api/me/reminders', { method: 'PUT', body: { enabled: false, hour, timeZone: timeZone() } });
  if (!('serviceWorker' in navigator)) return;
  const registration = await navigator.serviceWorker.getRegistration('/');
  const subscription = await registration?.pushManager.getSubscription();
  if (subscription) {
    const { endpoint } = subscription.toJSON();
    await subscription.unsubscribe();
    await api('/api/me/push-subscriptions/remove', { method: 'POST', body: { endpoint } });
  }
}

/** Saves a new reminder hour without changing whether reminders are on. */
export async function setReminderHour(hour, enabled) {
  await api('/api/me/reminders', { method: 'PUT', body: { enabled, hour, timeZone: timeZone() } });
}

/** Sends a test notification to this learner's devices. Returns how many accepted it. */
export async function sendTestReminder() {
  const { delivered } = await api('/api/me/push-subscriptions/test', { method: 'POST' });
  return delivered;
}
