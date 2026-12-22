"use strict";
// Sits between the app and the pages: a request goes to every frame of the
// active tab and the answers come back together.
const app = browser.runtime.connectNative("browser");

async function askFrames(message) {
  const [tab] = await browser.tabs.query({ active: true });
  if (!tab) throw new Error("No open page");
  const frames = await browser.webNavigation.getAllFrames({ tabId: tab.id });
  const replies = await Promise.all(frames.map(async ({ frameId }) => {
    try {
      const reply = await browser.tabs.sendMessage(tab.id, message, { frameId });
      return reply ? { frameId, ...reply } : null;
    } catch (e) {
      return null; // Frames without our script, such as about: pages.
    }
  }));
  return replies.filter(Boolean);
}

app.onMessage.addListener(async (request) => {
  try {
    app.postMessage({ id: request.id, frames: await askFrames(request) });
  } catch (e) {
    app.postMessage({ id: request.id, error: String(e.message || e) });
  }
});
