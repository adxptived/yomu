// Run with Node. Pass reader.js from an earlier checkout as argv[2] for a comparison.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const reader = fs.readFileSync(process.argv[2] || path.join(__dirname,
  '../../../modules/feature/reader-epub/src/main/assets/yomu/reader.js'), 'utf8');

// Exercise the actual range selection without timing the DOM or the Android bridge.
const start = reader.includes('function documentHighlights()')
  ? reader.indexOf('function documentHighlights()') : reader.indexOf('function drawAll(');
const end = reader.indexOf('var savedWordsSet', start);
assert(start > 0 && end > start);
const makeReader = new Function(`
  let highlights = [], cache = {}, sectioned = true, shift = 0, drawnHighlights;
  const ready = true, savedWords = [], marks = {}, scrollingActive = true;
  const nodes = () => cache, isSectioned = () => sectioned;
  const toGlobal = (chapter, offset) => chapter < 0 ? null : chapter * 100 + offset + shift;
  const layer = () => null;
  const drawRanges = (_, rows) => rows.forEach(h => { h.rects = []; });
  ${reader.slice(start, end)}
  return {
    set: rows => { highlights = rows; },
    layout: delta => { cache = {}; shift = delta; },
    single: () => { sectioned = false; },
    draw: from => { drawAll(from, from + 100); return drawnHighlights; },
    cached: () => cache.highlightRanges || []
  };
`);
const test = makeReader();
test.set([{ id: 1, chapter: 0, start: 0, end: 9000 },
  { id: 2, chapter: 50, start: 1, end: 2 }, { id: 3, chapter: -1, start: 1, end: 2 }]);
assert.deepEqual(test.draw(5000).map(h => h.id), [1, 2]);
assert.deepEqual(test.draw(0).map(h => h.id), [1]);
assert(!test.cached().some(h => h.rects));
test.layout(10000);
assert.equal(test.draw(5000).length, 0);
test.set([{ id: 4, chapter: 0, start: 10, end: 20 }]);
assert.equal(test.draw(10000)[0].start, 10010);
test.single();
assert.equal(test.draw(0)[0].start, 10);
test.set([]);
assert.deepEqual(test.draw(0), []);

const indexed = makeReader();
const shuffled = Array.from({length: 521}, (_, id) => ({
  id, chapter: (id * 31) % 521, start: 0, end: id % 53 ? 100 : 50000
}));
indexed.set(shuffled);
for (const shift of [0, 123]) {
  indexed.layout(shift);
  for (let from = 0; from < 55000; from += 500) {
    assert.deepEqual(indexed.draw(from).map(h => h.id), shuffled.filter(h =>
      h.chapter * 100 + shift + h.end >= from - 2000 &&
      h.chapter * 100 + shift <= from + 2100).map(h => h.id));
  }
}

for (const count of [0, 100, 5000]) {
  const api = makeReader();
  api.set(Array.from({length: count}, (_, id) => ({ id, chapter: id, start: 1, end: 20 })));
  const samples = [];
  for (let run = 0; run < 12; run++) {
    const t = performance.now();
    for (let page = 0; page < 200; page++) api.draw((page % (count || 1)) * 100);
    if (run >= 3) samples.push(performance.now() - t);
  }
  console.log(count, 'highlights, median ms per 200 draws', samples.sort((a,b) => a-b)[4].toFixed(3));
}
