package dev.hermeskotlin.core.uicards4

/**
 * The runtime live ```ui cards run in (UiCardProgram5): their state, code and binds, inside a sandboxed worker with no
 * network. Adapted from Conduit's card-runtime.js (https://github.com/kaishi00/hermes-conduit @7d15e2ed5, MIT License,
 * Copyright (c) 2026 Hermes Conduit) for Luna's component tree. Generated from card-program5.js; edit both together.
 */
const val CARD_RUNTIME5_JS: String = """
/*
 * Luna's card runtime: runs a ```ui card's state, code and binds.
 * Adapted from Conduit's card-runtime.js (https://github.com/kaishi00/hermes-conduit @7d15e2ed5, MIT,
 * Copyright (c) 2026 Hermes Conduit) for Luna's component tree: paths are "root", "root/0", "root/0/2"; a card's
 * state is an object of named values; a component's bind maps its properties to expressions over the state.
 *
 * The host sends {op: "load", id, card, saved} and {op: "event", id, event: {path, value}}; each answer is
 * {id, card, state, errors}. It runs as a Web Worker with no network; the host stops a worker that runs too long and
 * checks every answer with the same rules as any card before drawing it.
 */
(function (root) {
  "use strict";

  var TEXTS = { text: 4000, content: 4000, label: 200, title: 200, note: 500, detail: 500, unit: 40, language: 40 };
  var NUMBERS = { min: 1, max: 1, step: 1, columns: 1 };
  var ARRAYS = { rows: 50, values: 200, labels: 200, series: 8, items: 50, options: 24, columns: 8 };
  var TONES = ["neutral", "good", "success", "positive", "warn", "warning", "bad", "danger", "error", "info", "accent", "note"];
  var NAME = /^[A-Za-z_${'$'}][A-Za-z0-9_${'$'}]*${'$'}/;
  var RESERVED = ("break case catch class const continue debugger default delete do else enum export extends " +
    "false finally for function if import in instanceof new null return super switch this throw true try typeof " +
    "var void while with yield let static implements interface package private protected public await async " +
    "arguments eval undefined NaN Infinity globalThis self state derive value __proto__").split(" ");
  var MENTION = /@[\p{L}\p{N}_\/.~]/u;
  function plain(text) {
    return !(text.charAt(0) === "/" || text.charAt(0) === "!" || MENTION.test(text) || text.indexOf("`") >= 0);
  }
  var HIDDEN = /[\u202A-\u202E\u2066-\u2069\u200B\u2060\uFEFF]/g;
  function clean(text) {
    return text.replace(/[\u0000-\u0009\u000B-\u001F\u007F-\u009F]/g, " ").replace(HIDDEN, "");
  }
  function usable(name) {
    return typeof name === "string" && NAME.test(name) && RESERVED.indexOf(name) < 0;
  }
  var MAX_STATE = 40;
  var MAX_ERRORS = 20;
  var MAX_TEXT = 500;
  var MAX_TEXTS = 100;
  var MAX_TEXTS_ITEM = 200;
  var MAX_NUMBERS = 200;

  function copy(value) {
    return value === undefined ? undefined : JSON.parse(JSON.stringify(value));
  }

  function typeOf(value) {
    if (typeof value === "number") return isFinite(value) ? "number" : undefined;
    if (typeof value === "string") return "text";
    if (typeof value === "boolean") return "on";
    if (Array.isArray(value)) {
      if (value.every(function (item) { return typeof item === "number"; })) return "numbers";
      if (value.every(function (item) { return typeof item === "string"; })) return "texts";
    }
    return undefined;
  }

  function coerce(type, value) {
    if (type === "number") return typeof value === "number" && isFinite(value) ? value : undefined;
    if (type === "text") return typeof value === "string" ? value.slice(0, MAX_TEXT) : undefined;
    if (type === "on") return typeof value === "boolean" ? value : undefined;
    if (type === "numbers") {
      if (!Array.isArray(value)) return undefined;
      var numbers = value.slice(0, MAX_NUMBERS);
      return numbers.every(function (item) { return typeof item === "number" && isFinite(item); }) ? numbers : undefined;
    }
    if (type === "texts") {
      if (!Array.isArray(value)) return undefined;
      var texts = value.slice(0, MAX_TEXTS);
      if (!texts.every(function (item) { return typeof item === "string"; })) return undefined;
      return texts.map(function (item) { return item.slice(0, MAX_TEXTS_ITEM); });
    }
    return undefined;
  }

  // An input's value as a state value of the type it writes.
  function fromField(type, value) {
    if (type === "number") {
      var number = typeof value === "number" ? value : Number(value);
      return typeof value === "string" && value.trim() === "" ? undefined : coerce("number", number);
    }
    if (type === "text") {
      if (typeof value === "number" || typeof value === "boolean") return String(value);
      return coerce("text", value);
    }
    if (type === "on") {
      if (typeof value === "boolean") return value;
      return value === "on" || value === "true" ? true : value === "off" || value === "false" ? false : undefined;
    }
    return coerce(type, value);
  }

  function asText(value) {
    if (typeof value === "number") return isFinite(value) ? String(Math.round(value * 1e6) / 1e6) : undefined;
    if (typeof value === "boolean") return value ? "on" : "off";
    if (typeof value === "string") return value;
    return undefined;
  }

  function walk(node, path, visit) {
    if (!node || typeof node !== "object") return;
    visit(node, path);
    (Array.isArray(node.children) ? node.children : []).forEach(function (child, i) { walk(child, path + "/" + i, visit); });
  }

  function find(card, path) {
    var found = null;
    walk(card, "root", function (node, where) { if (where === path) found = node; });
    return found;
  }

  function handlerNames(card) {
    var names = [];
    walk(card, "root", function (node) {
      if (usable(node.on) && names.indexOf(node.on) < 0) names.push(node.on);
    });
    return names;
  }

  function compile(card) {
    if (typeof card.code !== "string" || !card.code.trim()) return { derive: null, handlers: {} };
    var names = handlerNames(card);
    var body = '"use strict";\n' + card.code + "\n;return {derive: typeof derive === \"function\" ? derive : null, " +
      "handlers: {" + names.map(function (name) {
        return JSON.stringify(name) + ": typeof " + name + " === \"function\" ? " + name + " : null";
      }).join(", ") + "}};";
    // The card's own code: the sandbox, not this file, is what keeps it in.
    var program = (new Function(body))(); // eslint-disable-line no-new-func
    if (!program || typeof program !== "object" || typeof program.handlers !== "object" || !program.handlers) {
      throw new Error("the code returned before its functions were read");
    }
    return program;
  }

  var INPUTS = ["slider", "range", "stepper", "choice", "radio", "select", "segmented", "toggle", "switch", "checkbox",
    "checklist", "checks", "multiselect", "tabs"];

  function createCard(card, saved) {
    var types = Object.create(null);
    var state = Object.create(null);
    var typed = Object.create(null);
    var declared = card.state && typeof card.state === "object" && !Array.isArray(card.state) ? card.state : {};
    Object.keys(declared).slice(0, MAX_STATE).forEach(function (name) {
      if (!usable(name)) return;
      var type = typeOf(declared[name]);
      var value = type && coerce(type, declared[name]);
      if (value !== undefined) {
        types[name] = type;
        state[name] = value;
      }
    });
    if (saved && typeof saved === "object") {
      Object.keys(types).forEach(function (name) {
        var value = coerce(types[name], saved[name]);
        if (value !== undefined) state[name] = value;
      });
    }

    var errors = [];
    function fail(where, error) {
      if (errors.length < MAX_ERRORS) errors.push(where + ": " + (error && error.message ? error.message : String(error)));
    }

    var program = { derive: null, handlers: {} };
    try {
      program = compile(card);
    } catch (error) {
      fail("code", error);
    }

    var expressions = {};
    function evaluate(expr, scope) {
      var names = Object.keys(scope);
      var key = names.join(",") + "\u0000" + expr;
      if (!expressions[key]) {
        expressions[key] = new Function(names.join(","), '"use strict"; return (' + expr + "\n);"); // eslint-disable-line no-new-func
      }
      return expressions[key].apply(null, names.map(function (name) { return scope[name]; }));
    }

    function apply(patch, where) {
      if (!patch || typeof patch !== "object" || Array.isArray(patch)) return false;
      var changed = false;
      Object.keys(patch).forEach(function (name) {
        if (!usable(name) || !Object.prototype.hasOwnProperty.call(types, name)) {
          fail(where, "no state value named " + name);
          return;
        }
        var value = coerce(types[name], patch[name]);
        if (value === undefined) {
          fail(where, name + " must be " + types[name]);
          return;
        }
        if (JSON.stringify(value) !== JSON.stringify(state[name])) {
          state[name] = value;
          changed = true;
        }
      });
      return changed;
    }

    function scope() {
      var values = Object.create(null);
      Object.keys(state).forEach(function (name) { values[name] = copy(state[name]); });
      if (program.derive) {
        try {
          var derived = program.derive(copy(state));
          if (derived && typeof derived === "object" && !Array.isArray(derived)) {
            Object.keys(derived).forEach(function (name) {
              if (usable(name) && !Object.prototype.hasOwnProperty.call(values, name)) values[name] = derived[name];
            });
          }
        } catch (error) {
          fail("derive", error);
        }
      }
      return values;
    }

    function isSend(node) {
      var action = node.action;
      if (typeof action === "string") return action.toLowerCase() === "send";
      return action && typeof action === "object" && (action.kind === "send" || action.type === "send" || "send" in action);
    }

    function resolve(node, path, values) {
      var out = {};
      Object.keys(node).forEach(function (key) { if (key !== "children") out[key] = copy(node[key]); });
      if (Object.prototype.hasOwnProperty.call(typed, path)) out.value = copy(typed[path]);
      var binds = node.bind && typeof node.bind === "object" && !Array.isArray(node.bind) ? node.bind : {};
      Object.keys(binds).forEach(function (prop) {
        var at = path + ".bind." + prop;
        var expr = binds[prop];
        if (typeof expr !== "string") {
          fail(at, "a bind is an expression in text");
          return;
        }
        var value;
        try {
          value = evaluate(expr, values);
        } catch (error) {
          fail(at, error);
          return;
        }
        if (prop === "hidden") {
          out.hidden = !!value;
        } else if (prop === "tone") {
          if (TONES.indexOf(value) >= 0) out.tone = value;
          else fail(at, "tone must be one of " + TONES.join(", "));
        } else if (prop === "value") {
          if (typeof value === "number" && isFinite(value)) out.value = value;
          else if (typeof value === "boolean") out.value = value;
          else if (Array.isArray(value)) out.values = copy(value.slice(0, ARRAYS.values));
          else if (typeof value === "string") out.value = clean(value).slice(0, TEXTS.text);
          else fail(at, "value must be a number, text, true or false, or a list");
        } else if (Object.prototype.hasOwnProperty.call(NUMBERS, prop)) {
          if (typeof value === "number" && isFinite(value)) out[prop] = value;
          else fail(at, prop + " must be a number");
        } else if (Object.prototype.hasOwnProperty.call(ARRAYS, prop)) {
          if (Array.isArray(value)) out[prop] = copy(value.slice(0, ARRAYS[prop]));
          else fail(at, prop + " must be a list");
        } else if (Object.prototype.hasOwnProperty.call(TEXTS, prop)) {
          var text = asText(value);
          if (text === undefined) {
            fail(at, prop + " must be text, a number or true or false");
          } else {
            text = clean(text).slice(0, TEXTS[prop]).trim();
            if (prop === "text" && isSend(node) && !plain(text)) {
              fail(at, "a message can't start with / or !, mention anyone or hold a backtick");
            } else {
              out[prop] = text;
            }
          }
        } else {
          fail(at, "nothing to bind named " + prop);
        }
      });
      if (Array.isArray(node.children)) {
        out.children = node.children.map(function (child, i) {
          return child && typeof child === "object" ? resolve(child, path + "/" + i, values) : child;
        });
      }
      return out;
    }

    function render() {
      var drawn = resolve(card, "root", scope());
      var answer = { card: drawn, state: copy(state), errors: errors.slice() };
      errors.length = 0;
      return answer;
    }

    function call(name, value, where) {
      var handler = program.handlers[name];
      if (typeof handler !== "function") {
        fail(where, "the code has no function " + name);
        return false;
      }
      try {
        return apply(handler(copy(state), copy(value)), where);
      } catch (error) {
        fail(where, error);
        return false;
      }
    }

    function dispatch(event) {
      var where = event && typeof event.path === "string" ? event.path : "";
      var node = find(card, where);
      if (!node) {
        fail("event", "no element at " + where);
        return render();
      }
      var kind = typeof node.type === "string" ? node.type.toLowerCase() : "";
      if (INPUTS.indexOf(kind) >= 0) {
        var bound = node.bind && typeof node.bind === "object" ? node.bind.value : undefined;
        if (typeof bound === "string" && Object.prototype.hasOwnProperty.call(types, bound)) {
          var value = fromField(types[bound], event.value);
          if (value === undefined) fail(where, bound + " must be " + types[bound]);
          else {
            var patch = {};
            patch[bound] = value;
            apply(patch, where);
          }
        } else if (bound === undefined) {
          typed[where] = copy(event.value);
        }
        if (typeof node.on === "string") call(node.on, event.value, where);
      } else if (typeof node.on === "string") {
        call(node.on, undefined, where);
      } else {
        fail(where, "nothing runs here");
      }
      return render();
    }

    return { render: render, dispatch: dispatch, state: function () { return copy(state); } };
  }

  var api = { createCard: createCard, version: 1 };
  root.LunaCardRuntime = api;

  // In a worker: take away what a card could reach other cards or the network with, then answer the host.
  if (typeof root.WorkerGlobalScope !== "undefined" && root instanceof root.WorkerGlobalScope) {
    ["BroadcastChannel", "Worker", "SharedWorker", "fetch", "XMLHttpRequest", "WebSocket", "EventSource",
      "WebTransport", "importScripts", "indexedDB", "caches", "navigator"].forEach(function (name) {
      try {
        Object.defineProperty(root, name, { value: undefined, writable: false, configurable: false });
      } catch (error) {
        try { delete root[name]; } catch (ignored) { /* not ours to take */ }
      }
    });
    var current = null;
    root.onmessage = function (message) {
      var data = message.data || {};
      var answer;
      try {
        if (data.op === "load") {
          current = createCard(data.card || {}, data.saved);
          answer = current.render();
        } else if (data.op === "event" && current) {
          answer = current.dispatch(data.event);
        } else {
          answer = { errors: ["nothing loaded"] };
        }
      } catch (error) {
        answer = { errors: [String(error && error.message ? error.message : error)] };
      }
      answer.id = data.id;
      root.postMessage(answer);
    };
  }
})(typeof globalThis !== "undefined" ? globalThis : this);
"""
