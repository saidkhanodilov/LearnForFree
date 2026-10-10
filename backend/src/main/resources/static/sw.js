// LearnForFree service worker: shows daily learning reminders and opens the app when they are tapped.
// It deliberately does not cache pages, so learners always get fresh content and fresh data.

self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (event) => event.waitUntil(self.clients.claim()));

self.addEventListener('push', (event) => {
  let data = { title: 'LearnForFree', body: 'Time for a lesson?', url: '/dashboard', tag: 'general' };
  try {
    data = { ...data, ...event.data.json() };
  } catch {
    // A malformed payload still shows the default notification.
  }
  event.waitUntil(self.registration.showNotification(data.title, {
    body: data.body,
    tag: data.tag,
    icon: '/img/icon-192.png',
    data: { url: data.url },
  }));
});

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  // Only ever open pages on this site, even if a notification payload asks for another address.
  const requested = new URL(event.notification.data?.url || '/dashboard', self.location.origin);
  const target = requested.origin === self.location.origin ? requested.href : new URL('/dashboard', self.location.origin).href;
  event.waitUntil((async () => {
    const windows = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
    const open = windows.find((c) => c.url.startsWith(self.location.origin));
    if (open) {
      await open.focus();
      return open.navigate(target);
    }
    return self.clients.openWindow(target);
  })());
});
