"use strict";
// Finds every question on the page and describes it in plain data for the app.
// `found` keeps the matching page elements so fill.js can act on them.
const FormFill = { found: [] };

(() => {
  const CONTROLS = "input, select, textarea, [contenteditable='true'], [contenteditable=''], [role=combobox]";
  const DATES = ["date", "month", "week", "time", "datetime-local"];
  const TEXTS = ["text", "email", "tel", "url", "number", ""];
  const clean = (s) => (s || "").replace(/\s+/g, " ").trim();

  /** Every control in page order, looking inside web components too. */
  function controls(root, out = []) {
    for (const el of root.querySelectorAll("*")) {
      if (el.matches(CONTROLS)) out.push(el);
      const inner = el.openOrClosedShadowRoot || el.shadowRoot;
      if (inner) controls(inner, out);
    }
    return out;
  }

  function shown(el) {
    const box = el.getBoundingClientRect();
    if (box.width < 2 || box.height < 2) return false;
    if (box.right + scrollX <= 0 || box.bottom + scrollY <= 0) return false;
    for (let n = el; n; n = n.parentElement || n.getRootNode().host) {
      const style = getComputedStyle(n);
      if (style.visibility === "hidden" && n === el) return false;
      if (style.display === "none" || style.opacity === "0") return false;
    }
    return true;
  }

  /** Text of a node without the text inside its controls (such as dropdown options). */
  function textOf(node) {
    if (node.nodeType === Node.TEXT_NODE) return node.data;
    if (node.nodeType !== Node.ELEMENT_NODE) return "";
    if (node.matches("select, textarea, button, script, style, noscript, svg, [hidden]")) return "";
    // Skip messages the page is keeping hidden, such as "No results found".
    return [...node.childNodes]
      .filter((n) => n.nodeType !== Node.ELEMENT_NODE || getComputedStyle(n).display !== "none")
      .map(textOf).join(" ");
  }

  /** The closest text before a node; stops at another control, whose text it would be. */
  function textBefore(node) {
    for (let n = node, up = 0; n && up < 5; n = n.parentElement, up++) {
      for (let s = n.previousSibling; s; s = s.previousSibling) {
        if (s.nodeType === Node.ELEMENT_NODE && (s.matches(CONTROLS) || s.querySelector(CONTROLS))) return "";
        const t = clean(textOf(s));
        if (/[\p{L}\p{N}]/u.test(t)) return t;
      }
      if (n.parentElement && n.parentElement.matches("form, body")) return "";
    }
    return "";
  }

  function byIds(el, attr) {
    const ids = (el.getAttribute(attr) || "").split(/\s+/).filter(Boolean);
    const root = el.getRootNode();
    return clean(ids.map((id) => root.getElementById && root.getElementById(id)).filter(Boolean).map(textOf).join(" "));
  }

  function ownLabel(el) {
    return byIds(el, "aria-labelledby") ||
      clean([...(el.labels || [])].map(textOf).join(" ")) ||
      clean(el.getAttribute("aria-label"));
  }

  function textLabel(el) {
    return ownLabel(el) || textBefore(el) || clean(el.placeholder) || clean(el.title) ||
      clean((el.name || el.id || "").replace(/[_\-.[\]]+/g, " ").replace(/([a-z])([A-Z])/g, "$1 $2"));
  }

  /** The caption of one radio button or checkbox. */
  function choiceLabel(el) {
    let after = "";
    for (let s = el.nextSibling; s && !after; s = s.nextSibling) {
      if (s.nodeType === Node.ELEMENT_NODE && s.matches(CONTROLS)) break;
      after = clean(textOf(s));
    }
    return ownLabel(el) || after || clean(el.value);
  }

  function commonParent(els) {
    let p = els[0].parentElement;
    while (p && !els.every((e) => p.contains(e))) p = p.parentElement;
    return p;
  }

  /** The question a group of choices answers. */
  function question(els) {
    const holder = els[0].closest("fieldset, [role=radiogroup], [role=group]");
    if (holder && els.every((e) => holder.contains(e))) {
      const legend = holder.querySelector("legend");
      const t = byIds(holder, "aria-labelledby") || clean(holder.getAttribute("aria-label")) || (legend && clean(textOf(legend)));
      if (t) return t;
    }
    const parent = commonParent(els);
    if (!parent) return "";
    let first = els[0];
    while (first.parentElement !== parent) first = first.parentElement;
    return textBefore(first);
  }

  function section(el) {
    let title = "";
    for (const h of el.getRootNode().querySelectorAll("h1, h2, h3, h4, legend, [role=heading]")) {
      if (!(h.compareDocumentPosition(el) & Node.DOCUMENT_POSITION_FOLLOWING)) break;
      title = clean(textOf(h)) || title;
    }
    return title.slice(0, 120);
  }

  const required = (el, label) =>
    el.required || el.getAttribute("aria-required") === "true" || /\*\s*$|\*\s*:?$|\(required\)/i.test(label);

  /** What a custom-made dropdown shows as chosen, or "" while it shows its placeholder. */
  function chosen(el) {
    const box = el.closest("[class*=control]");
    if (box && box.querySelector("[class*=placeholder]")) return "";
    const t = clean((el.matches("input") && el.value) || (box ? textOf(box) : el.matches("input") ? "" : el.textContent));
    return /^(select|choose|please|search|--)/i.test(t) ? "" : t;
  }

  FormFill.describe = (f) => {
    const el = f.els[0];
    if (f.kind === "combo") return chosen(el);
    if (f.kind === "file") return [...el.files].map((x) => x.name).join(" | ");
    if (f.kind === "radio" || f.kind === "checks") {
      return f.els.filter((e) => e.checked).map((e) => f.options[f.els.indexOf(e)]).join(" | ");
    }
    if (f.kind === "checkbox") return el.checked ? "true" : "";
    if (f.kind === "select") {
      return [...el.selectedOptions].filter((o) => o.value !== "" && !o.disabled).map((o) => clean(o.text)).join(" | ");
    }
    return el.isContentEditable ? clean(el.textContent) : el.value;
  };

  /** File buttons are often labelled only "Attach", so use every name around them. */
  function fileLabel(el) {
    const group = el.closest("[role=group], fieldset");
    const names = [group && (byIds(group, "aria-labelledby") || clean(group.getAttribute("aria-label"))), textLabel(el), el.id, el.name];
    return [...new Set(names.filter(Boolean).map((t) => t.replace(/[_\-]+/g, " ")))].join(" ");
  }

  FormFill.scan = async () => {
    const fields = [];
    const grouped = new Set();
    const all = controls(document);
    const visible = (el) => shown(el) || [...(el.labels || [])].some(shown);
    const usable = (el) => !el.disabled && !el.matches(":disabled") && !el.closest("[aria-hidden=true], [inert]");

    const add = (kind, els, label, extra = {}) => {
      if (!label) return;
      const f = { kind, els, options: [], label, ...extra };
      const id = FormFill.found.push(f) - 1;
      fields.push({
        id, kind, label: label.slice(0, 400), options: f.options, section: section(els[0]),
        required: els.some((e) => required(e, label)), value: FormFill.describe(f),
        hint: f.hint || "", max: els[0].maxLength > 0 ? els[0].maxLength : 0,
      });
    };

    FormFill.found = [];
    for (const el of all) {
      if (grouped.has(el) || !usable(el)) continue;
      const type = el.matches("input") ? el.type : "";

      if (type === "radio" || type === "checkbox") {
        // Styled choices often hide the real control and show only its caption.
        const same = all.filter((o) => o.type === type && usable(o) && o.form === el.form && !grouped.has(o) &&
          (el.name ? o.name === el.name : !o.name && o.closest("fieldset, [role=radiogroup], [role=group]") ===
            el.closest("fieldset, [role=radiogroup], [role=group]") && el.closest("fieldset, [role=radiogroup], [role=group]")));
        const els = (same.length ? same : [el]).filter(visible);
        (same.length ? same : [el]).forEach((o) => grouped.add(o));
        if (!els.length) continue;
        const options = els.map(choiceLabel);
        if (type === "checkbox" && els.length === 1) {
          const q = question(els);
          add("checkbox", els, q && q !== options[0] ? `${q} ${options[0]}` : options[0]);
        } else {
          add(type === "radio" ? "radio" : "checks", els, question(els) || clean(el.name) || options.join(" / "), { options });
        }
        continue;
      }
      if (type === "file") {
        if (el.parentElement && shown(el.parentElement)) add("file", [el], fileLabel(el), { hint: el.accept });
        continue;
      }
      if (!shown(el)) continue;
      if (FormFill.isCombo(el)) {
        const f = { kind: "combo", els: [el] };
        // Long lists (such as countries) are searched when filling instead of being sent to the AI.
        const options = FormFill.describe(f) ? [] : await FormFill.listOptions(el);
        add("combo", [el], textLabel(el), { options: options.length > 100 ? [] : options });
      } else if (el.matches("select")) {
        const options = [...el.options].filter((o) => !o.disabled && o.value !== "").map((o) => clean(o.text));
        add("select", [el], textLabel(el), { options });
      } else if (el.readOnly) {
        continue; // Calendars that only open on tap come later.
      } else if (DATES.includes(type)) {
        add(type, [el], textLabel(el));
      } else if (el.matches("textarea") || el.isContentEditable) {
        add("long", [el], textLabel(el), { hint: clean(el.placeholder) });
      } else if (el.matches("input") && TEXTS.includes(type)) {
        add(type === "number" ? "number" : "text", [el], textLabel(el), { hint: clean(el.placeholder) });
      }
    }
    // The top of the page says which job this is and where.
    return { title: document.title, about: clean(document.body.innerText).slice(0, 600), fields };
  };
})();
