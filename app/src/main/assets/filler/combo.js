"use strict";
// Custom-made dropdowns: boxes that look like a dropdown but are built by the
// site, so they have to be opened and clicked like a person would.
(() => {
  const clean = (s) => (s || "").replace(/\s+/g, " ").trim();
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));
  const plain = (s) => clean(s).toLowerCase();
  const letters = (s) => plain(s).replace(/[^\p{L}\p{N}]/gu, "");

  FormFill.isCombo = (el) =>
    el.getAttribute("role") === "combobox" ||
    (el.matches("input") && (el.getAttribute("aria-autocomplete") === "list" || el.getAttribute("aria-haspopup") === "listbox"));

  function press(el, ...names) {
    for (const n of names) {
      const Kind = n.startsWith("pointer") ? PointerEvent : MouseEvent;
      el.dispatchEvent(new Kind(n, { bubbles: true, cancelable: true, composed: true, button: 0, detail: 1 }));
    }
  }

  function list(el) {
    const id = el.getAttribute("aria-controls") || el.getAttribute("aria-owns");
    const own = id && el.getRootNode().getElementById(id);
    if (own) return own;
    return [...document.querySelectorAll("[role=listbox]")].find((l) => l.getClientRects().length && !l.contains(el));
  }

  const rows = (el) => {
    const l = list(el);
    return l ? [...l.querySelectorAll("[role=option]")].filter((o) => o.getAttribute("aria-disabled") !== "true") : [];
  };

  async function until(test, ms) {
    for (const end = performance.now() + ms; ; await wait(15)) {
      const got = test();
      if (got || performance.now() > end) return got;
    }
  }

  async function open(el) {
    const ready = () => (rows(el).length ? rows(el) : null);
    if (ready()) return ready();
    press(el, "pointerdown", "mousedown", "pointerup", "mouseup");
    return (await until(ready, 200)) || (press(el, "click"), await until(ready, 200)) || [];
  }

  async function close(el) {
    el.focus({ preventScroll: true });
    el.blur();
    if (await until(() => !rows(el).length, 100)) return;
    el.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", code: "Escape", bubbles: true, composed: true }));
    await until(() => !rows(el).length, 100);
  }

  /** The row that means the wanted value. Longer rows count only if a single one starts with it. */
  function match(options, value) {
    const text = (o) => o.textContent;
    const same = options.find((o) => plain(text(o)) === plain(value));
    if (same) return same;
    const only = (found) => (found.length === 1 ? found[0] : null);
    const starts = (o) => plain(text(o)).startsWith(plain(value)) && !/^[\p{L}\p{N}]/u.test(plain(text(o)).slice(plain(value).length));
    return only(options.filter((o) => letters(value) && letters(text(o)) === letters(value))) || only(options.filter(starts));
  }

  function typeInto(el, value) {
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set.call(el, value);
    el.dispatchEvent(new InputEvent("input", { bubbles: true, composed: true, inputType: "insertText", data: value }));
  }

  FormFill.listOptions = async (el) => {
    const texts = (await open(el)).map((o) => clean(o.textContent));
    await close(el);
    return texts;
  };

  FormFill.choose = async (el, value) => {
    let row = match(await open(el), value);
    const canType = el.matches("input") && !el.readOnly;
    if (!row && canType) {
      typeInto(el, value);
      row = await until(() => match(rows(el), value), 2000);
    }
    if (row) {
      press(row, "pointerdown", "mousedown", "pointerup", "mouseup", "click");
      await until(() => !rows(el).length, 150);
    } else if (canType) {
      typeInto(el, "");
      await wait(50); // Clearing the search can open the list once more.
    }
    if (rows(el).length) await close(el);
  };
})();
