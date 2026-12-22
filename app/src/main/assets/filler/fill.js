"use strict";
(() => {
  const clean = (s) => (s || "").replace(/\s+/g, " ").trim();
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));
  const tell = (el, ...names) => names.forEach((n) => el.dispatchEvent(new Event(n, { bubbles: true, composed: true })));

  /** Uses the browser's own setter, so frameworks such as React notice the change. */
  function setValue(el, value) {
    const type = { INPUT: HTMLInputElement, TEXTAREA: HTMLTextAreaElement }[el.tagName];
    Object.getOwnPropertyDescriptor(type.prototype, "value").set.call(el, value);
  }

  function type(el, value) {
    el.focus({ preventScroll: true });
    if (el.isContentEditable) {
      getSelection().selectAllChildren(el);
      document.execCommand("insertText", false, value);
    } else {
      setValue(el, value);
      el.dispatchEvent(new InputEvent("input", { bubbles: true, composed: true, inputType: "insertText", data: value }));
      tell(el, "change");
    }
    el.blur();
  }

  const DATE_PARTS = { date: [0, 10], month: [0, 7], time: [11, 16], "datetime-local": [0, 16] };

  /** The value as this control needs it, for example only year and month. */
  function shape(kind, value) {
    if (kind === "number") return (value.replace(/,/g, "").match(/-?\d+(\.\d+)?/) || [""])[0];
    if (kind === "time" && /^\d\d:\d\d/.test(value)) return value.slice(0, 5);
    if (kind === "datetime-local" && value.length === 10) return "";
    return DATE_PARTS[kind] ? value.slice(...DATE_PARTS[kind]) : value;
  }

  function attach(el, file) {
    const bytes = Uint8Array.from(atob(file.data), (c) => c.charCodeAt(0));
    const carrier = new DataTransfer();
    carrier.items.add(new File([bytes], file.name, { type: "application/pdf" }));
    el.files = carrier.files;
    tell(el, "input", "change");
  }

  async function put(f, value) {
    const el = f.els[0];
    if (f.kind === "combo") {
      await FormFill.choose(el, value);
    } else if (f.kind === "file") {
      attach(el, value);
    } else if (f.kind === "checkbox") {
      if (value === "true" && !el.checked) el.click();
    } else if (f.kind === "radio" || f.kind === "checks") {
      const wanted = f.kind === "radio" ? [value] : value.split(" | ");
      f.els.forEach((e, i) => { if (wanted.includes(f.options[i]) && !e.checked) e.click(); });
    } else if (f.kind === "select") {
      const wanted = el.multiple ? value.split(" | ") : [value];
      let done = false;
      for (const o of el.options) {
        const hit = !o.disabled && o.value !== "" && wanted.includes(clean(o.text)) && (el.multiple || !done);
        if (hit) o.selected = done = true;
      }
      if (done) tell(el, "input", "change");
    } else {
      type(el, shape(f.kind, value));
    }
  }

  function stuck(f, value) {
    const now = FormFill.describe(f);
    if (["radio", "checks", "select", "checkbox"].includes(f.kind)) {
      return value.split(" | ").every((v) => now.split(" | ").includes(v));
    }
    // Sites may reformat what was typed, so only an empty box counts as a failure.
    return now !== "";
  }

  /** answers: {fieldId: value}. Replies with the ids that really took their value. */
  FormFill.fill = async (answers) => {
    // Never overwrite something already filled in.
    const entries = Object.entries(answers)
      .filter(([id]) => FormFill.found[id] && !FormFill.describe(FormFill.found[id]));
    for (const [id, value] of entries) {
      const f = FormFill.found[id];
      try { await put(f, value); } catch (e) { console.error("FormFill", f.kind, e); }
    }
    await wait(60); // Give the page a moment to undo or reformat.
    return { filled: entries.filter(([id, v]) => stuck(FormFill.found[id], v)).map(([id]) => Number(id)) };
  };

  browser.runtime.onMessage.addListener((request) => {
    if (request.type === "scan") return Promise.resolve(FormFill.scan());
    if (request.type === "fill") return FormFill.fill(request.answers);
  });
})();
