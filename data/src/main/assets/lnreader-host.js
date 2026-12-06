/* Yomu's minimal LNReader bridge. Network and DOM operations are supplied by native callbacks. */
(function () {
  'use strict';
  globalThis.fetchApi = function (url, options) { return __nativeFetch(url, options || {}); };
  globalThis.fetchText = function (url, options) { return __nativeFetchText(url, options || {}); };
  globalThis.__yomu_validate = function () { return true; };
})();
