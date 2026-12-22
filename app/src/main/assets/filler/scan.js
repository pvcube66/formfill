"use strict";
browser.runtime.onMessage.addListener((request) => {
  if (request.type !== "scan") return;
  const inputs = document.querySelectorAll("input, select, textarea").length;
  return Promise.resolve({ url: location.href, inputs });
});
