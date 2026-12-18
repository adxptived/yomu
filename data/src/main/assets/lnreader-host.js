/* Yomu's isolated LNReader bridge. Network and DOM operations run through native capabilities. */
(function () {
  'use strict';

  globalThis.module = { exports: {} };
  globalThis.exports = globalThis.module.exports;

  function invokeNative(bridge, a, b) {
    if (typeof bridge === 'function') {
      return b === undefined ? bridge(a) : bridge(a, b);
    }
    return b === undefined ? bridge.call(a) : bridge.call(a, b);
  }

  function domCall(payload) {
    if (typeof __nativeDom === 'undefined') {
      throw new Error('DOM bridge is unavailable');
    }
    return JSON.parse(invokeNative(__nativeDom, JSON.stringify(payload)));
  }

  function wrapElements(items, state) {
    const list = Array.isArray(items) ? items : [];
    const collection = {
      length: list.length,
      text: function () {
        return list.map(el => (el && el.text != null ? String(el.text) : '')).join(' ').trim();
      },
      html: function () {
        if (list.length === 0) return null;
        return list[0].html != null ? String(list[0].html) : '';
      },
      attr: function (name) {
        if (list.length === 0 || !name) return undefined;
        const attrs = list[0].attrs || {};
        return Object.prototype.hasOwnProperty.call(attrs, name) ? attrs[name] : undefined;
      },
      find: function (subSelector) {
        if (!subSelector) return wrapElements([], state);
        const found = [];
        for (let i = 0; i < list.length; i++) {
          const fragment = list[i].outerHtml || list[i].html || '';
          const children = domCall({ op: 'select', html: fragment, selector: String(subSelector) });
          for (let j = 0; j < children.length; j++) found.push(children[j]);
        }
        const sub = wrapElements(found, state);
        const parentSel = collection.__removeSelector || (state && state.lastSelector) || '';
        const childSel = String(subSelector);
        sub.__removeSelector = parentSel
          ? childSel.split(',').map(s => parentSel + ' ' + s.trim()).join(', ')
          : childSel;
        return sub;
      },
      first: function () {
        return wrapElements(list.length > 0 ? [list[0]] : [], state);
      },
      last: function () {
        return wrapElements(list.length > 0 ? [list[list.length - 1]] : [], state);
      },
      eq: function (index) {
        const i = Number(index) || 0;
        const normalized = i < 0 ? list.length + i : i;
        return wrapElements(normalized >= 0 && normalized < list.length ? [list[normalized]] : [], state);
      },
      each: function (cb) {
        for (let i = 0; i < list.length; i++) {
          if (cb.call(list[i], i, list[i]) === false) break;
        }
        return collection;
      },
      map: function (cb) {
        const mapped = [];
        for (let i = 0; i < list.length; i++) {
          const val = cb.call(list[i], i, list[i]);
          if (val !== null && val !== undefined) mapped.push(val);
        }
        return {
          get: function () { return mapped; },
          toArray: function () { return mapped; },
          length: mapped.length,
        };
      },
      toArray: function () {
        return list.slice();
      },
      get: function (index) {
        return index === undefined ? list.slice() : list[index];
      },
      remove: function () {
        const selector = collection.__removeSelector || (state && state.lastSelector);
        if (state && selector) {
          const res = domCall({ op: 'remove', html: state.html, selector: selector });
          if (res && typeof res.html === 'string') state.html = res.html;
        }
        return wrapElements([], state);
      },
    };
    for (let i = 0; i < list.length; i++) collection[i] = list[i];
    return collection;
  }

  globalThis.loadCheerio = function (html) {
    const state = { html: html == null ? '' : String(html), lastSelector: '' };
    const $ = function (selector) {
      if (selector == null) return wrapElements([], state);
      if (typeof selector === 'string') {
        state.lastSelector = selector;
        const items = domCall({ op: 'select', html: state.html, selector: selector });
        const wrapped = wrapElements(items, state);
        wrapped.__removeSelector = selector;
        return wrapped;
      }
      if (typeof selector === 'object') {
        if (typeof selector.length === 'number' && typeof selector.each === 'function') return selector;
        if (Array.isArray(selector)) return wrapElements(selector, state);
        return wrapElements([selector], state);
      }
      return wrapElements([], state);
    };
    $.html = function (target) {
      if (target !== undefined) return $(target).html();
      return state.html;
    };
    $.text = function (target) {
      if (target !== undefined) return $(target).text();
      return domCall({ op: 'text', html: state.html, selector: '' }).text || '';
    };
    return $;
  };

  globalThis.require = function (name) {
    if (name === 'cheerio' || name === 'htmlparser2') {
      return { load: globalThis.loadCheerio };
    }
    throw new Error('Module not permitted: ' + name);
  };

  globalThis.fetchApi = function (url, options) {
    return Promise.resolve().then(function () {
      const raw = invokeNative(__nativeFetch, String(url), JSON.stringify(options || {}));
      const res = JSON.parse(raw);
      return {
        ok: Boolean(res.ok),
        status: Number(res.status || 0),
        url: String(res.url || url),
        text: function () { return Promise.resolve(res.body == null ? '' : String(res.body)); },
        json: function () { return Promise.resolve(JSON.parse(res.body == null ? 'null' : String(res.body))); },
      };
    });
  };

  globalThis.fetchText = function (url, options) {
    return Promise.resolve().then(function () {
      return invokeNative(__nativeFetchText, String(url), JSON.stringify(options || {}));
    });
  };

  globalThis.__yomu_validate = function () { return true; };

  globalThis.__yomu_resolvePlugin = function () {
    let exported = null;
    if (globalThis.module && globalThis.module.exports !== undefined) {
      exported = globalThis.module.exports;
    } else if (globalThis.exports !== undefined) {
      exported = globalThis.exports;
    }
    if (exported && typeof exported === 'object' && exported.default !== undefined) {
      exported = exported.default;
    }
    if (typeof exported === 'function') {
      try { exported = new exported(); } catch (_) {}
    }
    if (exported && typeof exported === 'object') {
      const proto = Object.getPrototypeOf(exported);
      if (Object.keys(exported).length > 0 || (proto && proto !== Object.prototype)) {
        return exported;
      }
    }
    return globalThis;
  };

  globalThis.__yomu_invoke = function (methodName, argsJson, settingsJson) {
    const settingsObj = settingsJson ? JSON.parse(settingsJson) : {};
    globalThis.__yomu_settings = settingsObj;
    globalThis.storage = {
      get: function (key) {
        return Object.prototype.hasOwnProperty.call(settingsObj, key) ? settingsObj[key] : null;
      },
      getAll: function () { return Object.assign({}, settingsObj); },
    };
    const args = argsJson ? JSON.parse(argsJson) : [];
    const target = globalThis.__yomu_resolvePlugin();
    let fn = target && typeof target[methodName] === 'function' ? target[methodName] : null;
    let ctx = target;
    if (!fn && typeof globalThis[methodName] === 'function') {
      fn = globalThis[methodName];
      ctx = globalThis;
    }
    if (!fn) {
      globalThis.__yomu_error = 'Missing plugin method: ' + methodName;
      globalThis.__yomu_done = true;
      return;
    }
    globalThis.__yomu_done = false;
    globalThis.__yomu_result = 'null';
    globalThis.__yomu_error = null;
    Promise.resolve()
      .then(function () { return fn.apply(ctx, args); })
      .then(
        function (val) {
          globalThis.__yomu_result = JSON.stringify(val === undefined ? null : val);
          globalThis.__yomu_done = true;
        },
        function (err) {
          globalThis.__yomu_error = (err && err.stack) ? String(err.stack) : String(err);
          globalThis.__yomu_done = true;
        }
      );
  };
})();
