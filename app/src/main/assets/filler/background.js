"use strict";
// Sits between the app and the pages: a request goes to the frames of the
// active tab and the answers come back together.
const app = browser.runtime.connectNative("browser");

async function activeTab() {
  const [tab] = await browser.tabs.query({ active: true });
  if (!tab) throw new Error("No open page");
  return tab.id;
}

async function askFrame(tabId, frameId, message) {
  try {
    const reply = await browser.tabs.sendMessage(tabId, message, { frameId });
    return reply ? { frameId, ...reply } : null;
  } catch (e) {
    return null; // Frames without our script, such as about: pages.
  }
}

async function handle(request) {
  const tabId = await activeTab();
  let work;
  if (request.type === "fill") {
    // answers: {frameId: {fieldId: value}}; each frame only gets its own.
    work = Object.entries(request.answers).map(([frameId, answers]) =>
      askFrame(tabId, Number(frameId), { type: "fill", answers }));
  } else {
    const frames = await browser.webNavigation.getAllFrames({ tabId });
    work = frames.map(({ frameId }) => askFrame(tabId, frameId, request));
  }
  return (await Promise.all(work)).filter(Boolean);
}

app.onMessage.addListener(async (request) => {
  try {
    app.postMessage({ id: request.id, frames: await handle(request) });
  } catch (e) {
    app.postMessage({ id: request.id, error: String(e.message || e) });
  }
});
