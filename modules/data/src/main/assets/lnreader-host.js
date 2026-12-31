/* Yomu's isolated LNReader v3 host bridge.
 * Network, DOM fallback, storage, charset, and optional WebView rendering run through native capabilities.
 * Bundled MIT/BSD/ISC libraries (cheerio, htmlparser2, dayjs, @noble/ciphers) are exposed via globalThis.__yomuLnLibs.
 */
(function () {
  'use strict';

  globalThis.module = { exports: {} };
  globalThis.exports = globalThis.module.exports;

  function invokeNative(bridge, a, b, c) {
    if (typeof bridge === 'function') {
      if (c !== undefined) return bridge(a, b, c);
      return b === undefined ? bridge(a) : bridge(a, b);
    }
    if (c !== undefined) return bridge.call(a, b, c);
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
        return list.map(function (el) { return el && el.text != null ? String(el.text) : ''; }).join(' ').trim();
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
          ? childSel.split(',').map(function (s) { return parentSel + ' ' + s.trim(); }).join(', ')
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
      toArray: function () { return list.slice(); },
      get: function (index) { return index === undefined ? list.slice() : list[index]; },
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

  function fallbackLoadCheerio(html) {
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
  }

  const libs = globalThis.__yomuLnLibs || {};

  globalThis.loadCheerio = function (html, opts) {
    if (libs.cheerio && typeof libs.cheerio.load === 'function') {
      return libs.cheerio.load(html == null ? '' : String(html), opts);
    }
    return fallbackLoadCheerio(html);
  };

  /* Minimal URLSearchParams polyfill for QuickJS if absent. */
  if (typeof globalThis.URLSearchParams === 'undefined') {
    globalThis.URLSearchParams = function URLSearchParams(init) {
      this._pairs = [];
      if (typeof init === 'string') {
        const s = init.charAt(0) === '?' ? init.slice(1) : init;
        if (s) {
          s.split('&').forEach(function (part) {
            const idx = part.indexOf('=');
            const k = decodeURIComponent((idx >= 0 ? part.slice(0, idx) : part).replace(/\+/g, ' '));
            const v = decodeURIComponent((idx >= 0 ? part.slice(idx + 1) : '').replace(/\+/g, ' '));
            this._pairs.push([k, v]);
          }, this);
        }
      } else if (init && typeof init === 'object') {
        Object.keys(init).forEach(function (k) {
          this._pairs.push([String(k), String(init[k])]);
        }, this);
      }
    };
    globalThis.URLSearchParams.prototype.append = function (k, v) { this._pairs.push([String(k), String(v)]); };
    globalThis.URLSearchParams.prototype.set = function (k, v) {
      const ks = String(k);
      let replaced = false;
      this._pairs = this._pairs.filter(function (p) {
        if (p[0] === ks) {
          if (!replaced) { replaced = true; p[1] = String(v); return true; }
          return false;
        }
        return true;
      });
      if (!replaced) this._pairs.push([ks, String(v)]);
    };
    globalThis.URLSearchParams.prototype.get = function (k) {
      const ks = String(k);
      for (let i = 0; i < this._pairs.length; i++) if (this._pairs[i][0] === ks) return this._pairs[i][1];
      return null;
    };
    globalThis.URLSearchParams.prototype.toString = function () {
      return this._pairs.map(function (p) {
        return encodeURIComponent(p[0]) + '=' + encodeURIComponent(p[1]);
      }).join('&');
    };
  }

  /* Minimal Web URL polyfill for QuickJS (handles relative resolution, searchParams, pathname, origin, host). */
  if (typeof globalThis.URL === 'undefined') {
    globalThis.URL = function URL(input, base) {
      var raw = String(input == null ? '' : input).trim();
      var baseUrl = base != null ? (base instanceof globalThis.URL ? base : new globalThis.URL(String(base))) : null;
      if (raw.indexOf('//') === 0 && baseUrl) {
        raw = baseUrl.protocol + raw;
      }
      var m = /^([a-zA-Z][a-zA-Z0-9+.-]*:)\/\/([^\/?#]*)([^?#]*)(\?[^#]*)?(#.*)?$/.exec(raw);
      if (!m && baseUrl) {
        var bPath = baseUrl.pathname || '/';
        var resolvedPath;
        if (!raw || raw.charAt(0) === '?' || raw.charAt(0) === '#') {
          var qIdx = raw.indexOf('?'), hIdx = raw.indexOf('#');
          var qPart = raw.charAt(0) === '?' ? (hIdx >= 0 ? raw.slice(0, hIdx) : raw) : (raw.charAt(0) === '#' ? baseUrl.search : baseUrl.search);
          var hPart = hIdx >= 0 ? raw.slice(hIdx) : '';
          raw = baseUrl.origin + bPath + qPart + hPart;
        } else {
          var pq = raw.split('#');
          var hashPart = pq.length > 1 ? '#' + pq.slice(1).join('#') : '';
          var pqs = pq[0].split('?');
          var searchPart = pqs.length > 1 ? '?' + pqs.slice(1).join('?') : '';
          var relPath = pqs[0];
          if (relPath.charAt(0) === '/') {
            resolvedPath = relPath;
          } else {
            var dir = bPath.slice(0, bPath.lastIndexOf('/') + 1);
            resolvedPath = dir + relPath;
          }
          // Normalize dot segments (./ and ../)
          var segs = resolvedPath.split('/');
          var out = [];
          for (var i = 0; i < segs.length; i++) {
            var seg = segs[i];
            if (seg === '' && i > 0 && i < segs.length - 1) continue;
            if (seg === '.') continue;
            if (seg === '..') { if (out.length > 1) out.pop(); }
            else out.push(seg);
          }
          resolvedPath = out.join('/');
          if (resolvedPath.charAt(0) !== '/') resolvedPath = '/' + resolvedPath;
          raw = baseUrl.origin + resolvedPath + searchPart + hashPart;
        }
        m = /^([a-zA-Z][a-zA-Z0-9+.-]*:)\/\/([^\/?#]*)([^?#]*)(\?[^#]*)?(#.*)?$/.exec(raw);
      }
      if (!m) throw new TypeError('Invalid URL: ' + input);
      this.protocol = m[1].toLowerCase();
      var authority = m[2] || '';
      var atIdx = authority.lastIndexOf('@');
      var hostPort = atIdx >= 0 ? authority.slice(atIdx + 1) : authority;
      var colonIdx = hostPort.lastIndexOf(':');
      this.host = hostPort.toLowerCase();
      if (colonIdx >= 0 && hostPort.indexOf(']') < colonIdx) {
        this.hostname = hostPort.slice(0, colonIdx).toLowerCase();
        this.port = hostPort.slice(colonIdx + 1);
      } else {
        this.hostname = hostPort.toLowerCase();
        this.port = '';
      }
      this.origin = this.protocol + '//' + this.host;
      this.pathname = m[3] || '/';
      this.search = m[4] || '';
      this.hash = m[5] || '';
      this.searchParams = new globalThis.URLSearchParams(this.search);
      var self = this;
      Object.defineProperty(this, 'href', {
        enumerable: true,
        get: function () {
          var qs = self.searchParams.toString();
          var s = qs ? '?' + qs : '';
          return self.origin + self.pathname + s + self.hash;
        },
        set: function (v) {
          var u = new globalThis.URL(v);
          self.protocol = u.protocol; self.host = u.host; self.hostname = u.hostname;
          self.port = u.port; self.origin = u.origin; self.pathname = u.pathname;
          self.search = u.search; self.hash = u.hash; self.searchParams = u.searchParams;
        },
      });
    };
    globalThis.URL.prototype.toString = function () { return this.href; };
    globalThis.URL.prototype.toJSON = function () { return this.href; };
  }

  /* Base64 polyfills for QuickJS if absent. */
  if (typeof globalThis.atob === 'undefined' && libs.aes && libs.aes.base64ToBytes) {
    globalThis.atob = function (b64) {
      var bytes = libs.aes.base64ToBytes(String(b64));
      var out = '';
      for (var i = 0; i < bytes.length; i++) out += String.fromCharCode(bytes[i]);
      return out;
    };
  }
  if (typeof globalThis.btoa === 'undefined' && libs.aes && libs.aes.bytesToBase64) {
    globalThis.btoa = function (str) {
      var s = String(str);
      var bytes = new Uint8Array(s.length);
      for (var i = 0; i < s.length; i++) bytes[i] = s.charCodeAt(i) & 0xff;
      return libs.aes.bytesToBase64(bytes);
    };
  }

  /* urlencode with native charset support (GBK, Big5, Shift_JIS, EUC-KR, etc.). */
  const urlencodeLib = {
    encode: function (str, charset) {
      const s = str == null ? '' : String(str);
      const cs = charset ? String(charset).trim().toLowerCase() : 'utf-8';
      if (cs === 'utf-8' || cs === 'utf8') return encodeURIComponent(s);
      if (typeof __nativeEncode !== 'undefined') {
        return String(invokeNative(__nativeEncode, s, cs));
      }
      return encodeURIComponent(s);
    },
    decode: function (str, charset) {
      const s = str == null ? '' : String(str);
      const cs = charset ? String(charset).trim().toLowerCase() : 'utf-8';
      if (cs === 'utf-8' || cs === 'utf8') return decodeURIComponent(s.replace(/\+/g, ' '));
      if (typeof __nativeDecode !== 'undefined') {
        return String(invokeNative(__nativeDecode, s, cs));
      }
      return decodeURIComponent(s.replace(/\+/g, ' '));
    },
  };

  function makeHeaders(rawHeaders) {
    const map = {};
    if (rawHeaders && typeof rawHeaders === 'object') {
      Object.keys(rawHeaders).forEach(function (k) { map[k.toLowerCase()] = String(rawHeaders[k]); });
    }
    return {
      get: function (name) { return map[String(name || '').toLowerCase()] || null; },
      has: function (name) { return Object.prototype.hasOwnProperty.call(map, String(name || '').toLowerCase()); },
      forEach: function (cb) { Object.keys(map).forEach(function (k) { cb(map[k], k); }); },
    };
  }

  globalThis.fetchApi = function (url, options) {
    return Promise.resolve().then(function () {
      const raw = invokeNative(__nativeFetch, String(url), JSON.stringify(options || {}));
      const res = JSON.parse(raw);
      return {
        ok: Boolean(res.ok),
        status: Number(res.status || 0),
        url: String(res.url || url),
        headers: makeHeaders(res.headers),
        text: function () { return Promise.resolve(res.body == null ? '' : String(res.body)); },
        json: function () { return Promise.resolve(JSON.parse(res.body == null ? 'null' : String(res.body))); },
      };
    });
  };

  globalThis.fetch = globalThis.fetchApi;

  globalThis.fetchText = function (url, options) {
    return Promise.resolve().then(function () {
      return invokeNative(__nativeFetchText, String(url), JSON.stringify(options || {}));
    });
  };

  globalThis.fetchViaWebview = function (url, options) {
    return Promise.resolve().then(function () {
      if (typeof __nativeFetchViaWebview === 'undefined') {
        throw new Error('fetchViaWebview is not available in this environment');
      }
      const raw = invokeNative(__nativeFetchViaWebview, String(url), JSON.stringify(options || {}));
      return JSON.parse(raw);
    });
  };

  globalThis.fetchProto = function () {
    return Promise.reject(new Error('fetchProto is not supported'));
  };

  globalThis.fetchFile = function () {
    return Promise.reject(new Error('fetchFile is not supported'));
  };

  /* 3-namespace @libs/storage shim (db = settings, state = plugin runtime, web = browser storage). */
  function createStorageProxy(namespace, initialMap) {
    const cache = Object.assign(Object.create(null), initialMap || {});
    function persist(op, key, value) {
      if (typeof __nativeStorageOp !== 'undefined') {
        invokeNative(__nativeStorageOp, JSON.stringify({ ns: namespace, op: op, key: key || '', value: value }));
      }
    }
    return {
      get: function (key) {
        if (!Object.prototype.hasOwnProperty.call(cache, key)) return null;
        const raw = cache[key];
        if (raw && typeof raw === 'object' && Object.prototype.hasOwnProperty.call(raw, 'value')) {
          if (raw.expires && Date.now() > raw.expires) {
            delete cache[key];
            persist('delete', key);
            return null;
          }
          return raw.value;
        }
        return raw;
      },
      set: function (key, value, expires) {
        const entry = expires ? { created: Date.now(), value: value, expires: expires } : value;
        cache[key] = entry;
        persist('set', key, entry);
      },
      delete: function (key) {
        delete cache[key];
        persist('delete', key);
      },
      clearAll: function () {
        Object.keys(cache).forEach(function (k) { delete cache[k]; });
        persist('clear', '');
      },
      getAllKeys: function () { return Object.keys(cache); },
      getAll: function () { return Object.assign({}, cache); },
    };
  }

  globalThis.storage = createStorageProxy('db', {});
  globalThis.__yomu_stateStorage = createStorageProxy('state', {});
  globalThis.__yomu_webStorage = createStorageProxy('web', {});

  const novelStatusLib = {
    NovelStatus: {
      Unknown: 'Unknown',
      Ongoing: 'Ongoing',
      Completed: 'Completed',
      Licensed: 'Licensed',
      PublishingFinished: 'Publishing Finished',
      Cancelled: 'Cancelled',
      OnHiatus: 'On Hiatus',
    },
  };

  const filterInputsLib = {
    FilterTypes: {
      TextInput: 'Text',
      Picker: 'Picker',
      CheckboxGroup: 'Checkbox',
      Switch: 'Switch',
      ExcludableCheckboxGroup: 'XCheckbox',
    },
  };

  const fetchLib = {
    fetchApi: globalThis.fetchApi,
    fetchText: globalThis.fetchText,
    fetchViaWebview: globalThis.fetchViaWebview,
    fetchProto: globalThis.fetchProto,
    fetchFile: globalThis.fetchFile,
  };

  const storageLib = {
    get storage() { return globalThis.storage; },
    get localStorage() { return globalThis.__yomu_webStorage; },
    get sessionStorage() { return globalThis.__yomu_stateStorage; },
  };

  const pluginErrorLib = (function () {
    const PluginError = {
      Unknown: 'UNKNOWN',
      UNKNOWN: 'UNKNOWN',
      NotFound: 'NOT_FOUND',
      NOT_FOUND: 'NOT_FOUND',
      NovelNotFound: 'NOVEL_NOT_FOUND',
      ChapterNotFound: 'CHAPTER_NOT_FOUND',
      Cloudflare: 'CLOUDFLARE',
      CLOUDFLARE: 'CLOUDFLARE',
      Challenge: 'CHALLENGE',
      LoginRequired: 'LOGIN_REQUIRED',
      LOGIN_REQUIRED: 'LOGIN_REQUIRED',
      RateLimited: 'RATE_LIMIT',
      RATE_LIMIT: 'RATE_LIMIT',
      InvalidResponse: 'INVALID_RESPONSE',
      NetworkError: 'NETWORK_ERROR',
      ParseError: 'PARSE_ERROR',
      PARSE_ERROR: 'PARSE_ERROR',
      Locked: 'LOCKED',
    };
    function createPluginError(code, opts) {
      const o = opts && typeof opts === 'object' ? opts : {};
      const msg = o.message || (typeof code === 'string' ? code : 'Plugin error');
      const err = new Error(String(msg));
      err.name = 'PluginError';
      err.code = typeof code === 'string' ? code : PluginError.Unknown;
      err.status = o.status || 0;
      err.url = o.url || '';
      err.isPluginError = true;
      return err;
    }
    function isPluginError(err) {
      return Boolean(err && err.isPluginError);
    }
    function httpError(status, url, opts) {
      const o = opts && typeof opts === 'object' ? opts : {};
      const code = status === 404
        ? (o.notFoundCode || PluginError.NotFound)
        : status === 429
          ? PluginError.RateLimited
          : (status === 401 || status === 403)
            ? PluginError.Cloudflare
            : PluginError.NetworkError;
      return createPluginError(code, { status: status, url: url, message: 'HTTP ' + status });
    }
    function checkResponse(res, opts) {
      if (!res || !res.ok) {
        throw httpError(res ? Number(res.status || 0) : 0, res ? String(res.url || '') : '', opts);
      }
      return res;
    }
    function assertNoChallenge(body, requestUrl, responseUrl) {
      const head = String(body || '').slice(0, 4096).toLowerCase();
      if (head.indexOf('just a moment...') >= 0 || head.indexOf('cf-browser-verification') >= 0 || head.indexOf('attention required! | cloudflare') >= 0) {
        throw createPluginError(PluginError.Cloudflare, { url: responseUrl || requestUrl || '', message: 'Cloudflare challenge' });
      }
    }
    return {
      PluginError: PluginError,
      createPluginError: createPluginError,
      isPluginError: isPluginError,
      httpError: httpError,
      checkResponse: checkResponse,
      assertNoChallenge: assertNoChallenge,
      ErrorCode: PluginError,
      ErrorTypes: PluginError,
    };
  })();

  function ensureLibs() {
    if (!globalThis.__yomuLnLibs && typeof globalThis.__nativeLoadLibs === 'function') {
      globalThis.__nativeLoadLibs();
    }
    return globalThis.__yomuLnLibs || {};
  }

  function lazyCheerio() {
    const loadFn = function () {
      const c = ensureLibs().cheerio;
      const fn = (c && typeof c.load === 'function') ? c.load : globalThis.loadCheerio;
      return fn.apply(c || null, arguments);
    };
    const base = { load: loadFn };
    if (typeof Proxy === 'function') {
      return new Proxy(base, {
        get: function (target, prop) {
          if (prop === 'load') return target.load;
          const c = ensureLibs().cheerio;
          return c ? c[prop] : undefined;
        },
      });
    }
    return base;
  }

  globalThis.require = function (name) {
    switch (name) {
      case 'cheerio':
        return globalThis.__yomuLnLibs ? (globalThis.__yomuLnLibs.cheerio || { load: globalThis.loadCheerio }) : lazyCheerio();
      case 'htmlparser2':
        return ensureLibs().htmlparser2 || { load: globalThis.loadCheerio };
      case 'dayjs': {
        const d = ensureLibs().dayjs;
        if (d) return d;
        throw new Error('dayjs bundle not loaded');
      }
      case 'urlencode':
        return urlencodeLib;
      case '@libs/fetch':
        return fetchLib;
      case '@libs/storage':
        return storageLib;
      case '@libs/novelStatus':
        return novelStatusLib;
      case '@libs/filterInputs':
        return filterInputsLib;
      case '@libs/pluginError':
        return pluginErrorLib;
      case '@libs/defaultCover':
        return { defaultCover: '' };
      case '@libs/isAbsoluteUrl':
        return { isUrlAbsolute: function (u) { return /^https?:\/\//i.test(String(u || '')); } };
      case '@libs/aes':
      case '@libs/utils':
        return ensureLibs().aes || {};
      default:
        throw new Error('Module not permitted: ' + name);
    }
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

  globalThis.__yomu_meta = function () {
    const target = globalThis.__yomu_resolvePlugin();
    return {
      id: target && target.id ? String(target.id) : '',
      name: target && target.name ? String(target.name) : '',
      version: target && target.version ? String(target.version) : '',
      site: target && target.site ? String(target.site) : '',
      filters: (target && target.filters && typeof target.filters === 'object') ? target.filters : {},
      pluginSettings: (target && target.pluginSettings && typeof target.pluginSettings === 'object') ? target.pluginSettings : {},
      hasParsePage: Boolean(target && typeof target.parsePage === 'function'),
      usesWebStorage: Boolean(target && target.usesWebStorage),
    };
  };

  function cloneDefaultFilters(target) {
    const out = {};
    if (target && target.filters && typeof target.filters === 'object') {
      Object.keys(target.filters).forEach(function (k) {
        const f = target.filters[k];
        if (f && typeof f === 'object') {
          const copy = Object.assign({}, f);
          if (Array.isArray(f.value)) copy.value = f.value.slice();
          else if (f.value && typeof f.value === 'object') {
            const valCopy = Object.assign({}, f.value);
            if (Array.isArray(valCopy.include)) valCopy.include = valCopy.include.slice();
            if (Array.isArray(valCopy.exclude)) valCopy.exclude = valCopy.exclude.slice();
            copy.value = valCopy;
          }
          out[k] = copy;
        } else {
          out[k] = f;
        }
      });
    }
    return out;
  }

  function coerceArgs(methodName, rawArgs, target) {
    if (methodName === 'popularNovels') {
      const page = rawArgs.length > 0 ? Number(rawArgs[0]) || 1 : 1;
      const mergedFilters = cloneDefaultFilters(target);
      let showLatest = false;
      if (rawArgs.length > 1 && typeof rawArgs[1] === 'string' && rawArgs[1].trim().charAt(0) === '{') {
        try {
          const parsed = JSON.parse(rawArgs[1]);
          if (parsed && typeof parsed.showLatestNovels === 'boolean') showLatest = parsed.showLatestNovels;
          if (parsed && parsed.filters && typeof parsed.filters === 'object') {
            Object.keys(parsed.filters).forEach(function (k) {
              mergedFilters[k] = Object.assign({}, mergedFilters[k] || {}, parsed.filters[k]);
            });
          }
        } catch (_) {}
      }
      return [page, { showLatestNovels: showLatest, filters: mergedFilters }];
    }
    if (methodName === 'searchNovels') {
      const q = rawArgs.length > 0 ? String(rawArgs[0]) : '';
      const page = rawArgs.length > 1 ? Number(rawArgs[1]) || 1 : 1;
      return [q, page];
    }
    if (methodName === 'parsePage') {
      const path = rawArgs.length > 0 ? String(rawArgs[0]) : '';
      const page = rawArgs.length > 1 ? String(rawArgs[1]) : '1';
      return [path, page];
    }
    return rawArgs;
  }

  globalThis.__yomu_initStorage = function (settingsJson, stateJson, webJson) {
    const settingsObj = settingsJson ? JSON.parse(settingsJson) : {};
    const stateObj = stateJson ? JSON.parse(stateJson) : {};
    const webObj = webJson ? JSON.parse(webJson) : {};
    globalThis.__yomu_settings = settingsObj;
    globalThis.storage = createStorageProxy('db', settingsObj);
    globalThis.__yomu_stateStorage = createStorageProxy('state', stateObj);
    globalThis.__yomu_webStorage = createStorageProxy('web', webObj);

  };

  globalThis.__yomu_invoke = function (methodName, argsJson, settingsJson, stateJson, webJson) {
    if (settingsJson !== undefined) globalThis.__yomu_initStorage(settingsJson, stateJson, webJson);
    const rawArgs = argsJson ? JSON.parse(argsJson) : [];
    const target = globalThis.__yomu_resolvePlugin();
    let fn = null;
    let ctx = target;
    if (methodName === '__yomu_meta') {
      fn = globalThis.__yomu_meta;
      ctx = globalThis;
    } else if (target && typeof target[methodName] === 'function') {
      fn = target[methodName];
      ctx = target;
    } else if (typeof globalThis[methodName] === 'function') {
      fn = globalThis[methodName];
      ctx = globalThis;
    }
    if (!fn) {
      globalThis.__yomu_error = 'Missing plugin method: ' + methodName;
      globalThis.__yomu_done = true;
      return;
    }
    const args = coerceArgs(methodName, rawArgs, target);
    globalThis.__yomu_done = false;
    globalThis.__yomu_result = 'null';
    globalThis.__yomu_error = null;
    globalThis.__yomu_error_meta = null;
    Promise.resolve()
      .then(function () { return fn.apply(ctx, args); })
      .then(
        function (val) {
          globalThis.__yomu_result = JSON.stringify(val === undefined ? null : val);
          globalThis.__yomu_done = true;
        },
        function (err) {
          if (err && typeof err === 'object') {
            if (pluginErrorLib.isPluginError(err) || err.code || err.status) {
              try {
                globalThis.__yomu_error_meta = JSON.stringify({
                  code: err.code ? String(err.code) : '',
                  status: Number(err.status || 0),
                  url: err.url ? String(err.url) : '',
                  message: err.message ? String(err.message) : '',
                });
              } catch (_) {}
            }
            const msg = (err.name ? String(err.name) + ': ' : '') + (err.message ? String(err.message) : String(err));
            globalThis.__yomu_error = err.stack ? (msg + '\n' + String(err.stack)) : msg;
          } else {
            globalThis.__yomu_error = String(err);
          }
          globalThis.__yomu_done = true;
        }
      );
  };
})();
