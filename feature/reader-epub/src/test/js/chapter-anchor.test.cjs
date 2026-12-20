const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const { runInNewContext } = require('node:vm');

const script = readFileSync(join(__dirname, '../../main/assets/yomu/reader.js'), 'utf8');
const start = script.indexOf('function goToChapter(');
const end = script.indexOf('function scrollToSection(', start);

function reopen(offset, len = 90, firstPage = 3) {
  const section = { start: 100, len };
  let target;
  const goToChapter = runInNewContext('(' + script.slice(start, end).trim() + ')', {
    cfg: { paged: true },
    isSectioned: () => true,
    nodes: () => ({ byChapter: new Map([[7, section]]) }),
    sectionStartPage: () => firstPage,
    setPage: page => { target = 'page ' + page; },
    goToGlobal: value => { target = 'offset ' + value; },
  });
  assert.equal(goToChapter(7, { offset }), true);
  return target;
}

test('local text offset survives repagination', () => {
  assert.equal(reopen(89), 'offset 189');
  assert.equal(reopen(89, 90, 12), 'offset 189');
});

test('stale text anchor cannot jump into the next section', () => {
  for (const offset of [90, 8400, -1, 1.5, null]) assert.equal(reopen(offset), 'page 3');
  assert.equal(reopen(0, 0), 'page 3');
});
