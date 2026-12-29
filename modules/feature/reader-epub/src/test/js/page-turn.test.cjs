// Run with node --test feature/reader-epub/src/test/js/page-turn.test.cjs
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const { runInNewContext } = require('node:vm');

const reader = readFileSync(join(__dirname, '../../main/assets/yomu/reader.js'), 'utf8');

// Drive the public reader API before fonts load, with five 400px pages and a manual frame clock.
function openBook(pageAnimation, reduceMotion = false, width = 400) {
  const root = {
    style: {}, scrollLeft: 0, scrollWidth: Math.round(width * 5),
    getBoundingClientRect: () => ({ width, height: 800 }),
  };
  const pad = { style: {}, parentNode: root, remove() {} };
  const window = {
    __yomuConfig: { paged: true, pageAnimation, reduceMotion },
    innerWidth: Math.round(width), innerHeight: 800, addEventListener() {},
  };
  let now = 0;
  const pending = new Map();
  function schedule(callback, delay) {
    const id = Symbol();
    pending.set(id, { callback, at: now + delay });
    return id;
  }
  runInNewContext(reader, {
    window, document: {
      documentElement: root, readyState: 'interactive', addEventListener() {},
      getElementById: id => id === 'yomu-layout' ? {} : id === 'yomu-pad' ? pad : null,
    },
    performance: { now: () => now },
    requestAnimationFrame: fn => schedule(fn, 16), cancelAnimationFrame: id => pending.delete(id),
    setTimeout: schedule, clearTimeout: id => pending.delete(id),
  });
  function advance(ms) {
    const end = now + ms;
    while (pending.size) {
      const [id, task] = [...pending].sort((a, b) => a[1].at - b[1].at)[0];
      if (task.at > end) break;
      pending.delete(id);
      now = task.at;
      task.callback(now);
    }
    now = end;
  }
  return { api: window.yomu, root, advance };
}

test('direct jump keeps the fractional column stride', () => {
  const { api, root } = openBook('SLIDE', true, 392.75);
  api.goToPage(4);
  assert.equal(root.scrollLeft, 1571);
});

for (const mode of ['SLIDE', 'FADE']) {
  test(mode + ' does not undo a direct jump', () => {
    const { api, root, advance } = openBook(mode);
    api.next();
    advance(64);
    api.goToPage(4);
    advance(500);
    assert.equal(root.scrollLeft, 1600);
    assert.notEqual(root.style.opacity, '0');
  });

  test(mode + ' keeps both quick turns and accepts reversal', () => {
    const { api, root, advance } = openBook(mode);
    api.next();
    advance(64);
    api.next();
    advance(500);
    assert.equal(root.scrollLeft, 800);
    api.next();
    advance(48);
    api.prev();
    advance(500);
    assert.equal(root.scrollLeft, 800);
  });

  test(mode + ' respects reduced motion', () => {
    const { api, root } = openBook(mode, true);
    api.next();
    assert.equal(root.scrollLeft, 400);
  });
}

test('rapid setConfig cancels stale timers and switches paged <-> scroll cleanly', () => {
  const { api, root, advance } = openBook('SLIDE', true, 400);
  api.goToPage(2);
  assert.equal(root.scrollLeft, 800);
  // Rapidly toggle typography and presentation mode in-place without reloading the document.
  api.setConfig({ paged: true, marginH: 24 }, 'body{font-size:110%;}');
  api.setConfig({ paged: false, marginH: 24 }, 'body{font-size:120%;}');
  assert.equal(root.scrollLeft, 0);
  advance(200);
  api.setConfig({ paged: true, marginH: 20 }, 'body{font-size:100%;}');
  advance(200);
  api.goToPage(3);
  assert.equal(root.scrollLeft, 1200);
});
