const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const wb = require('../plus/plus-wrongbook.js');
const anki = require('../plus/plus-anki.js');
const codeMod = require('../plus/plus-code.js');
const owMod = require('../plus/plus-overwrite.js');

// 1. Wrongbook sorting: earliestWrong is exact inverse of lastWrong
const entries = [
  { id: 'a', wrongCount: 1, status: '已掌握', lastWrongAt: '2026-12-01T10:00:00.000Z' },
  { id: 'b', wrongCount: 4, status: '未掌握', lastWrongAt: '2026-12-03T10:00:00.000Z' },
  { id: 'c', wrongCount: 2, status: '复习中', lastWrongAt: '2026-12-02T10:00:00.000Z' },
  { id: 'd', wrongCount: 3, status: '未掌握', lastWrongAt: '2026-12-04T10:00:00.000Z' }
];
const desc = wb.sortWrongEntries(entries, 'lastWrong').map(e => e.id);
const asc = wb.sortWrongEntries(entries, 'earliestWrong').map(e => e.id);
assert.deepEqual(desc, ['d', 'b', 'c', 'a']);
assert.deepEqual(asc, desc.slice().reverse());
assert.deepEqual(wb.sortWrongEntries(entries, 'wrongCount').map(e => e.id), ['b', 'd', 'c', 'a']);
assert.deepEqual(wb.sortWrongEntries(entries, 'status').map(e => e.id), ['d', 'b', 'c', 'a']);

// Deterministic seeded shuffle & reshuffle
const r1 = wb.sortWrongEntries(entries, 'random', 42).map(e => e.id);
const r2 = wb.sortWrongEntries(entries, 'random', 42).map(e => e.id);
assert.deepEqual(r1, r2);
assert.equal(r1.length, 4);
const items = entries.map(e => ({ bankId: 'b1', question: { id: e.id } }));
const byBank = new Map([['b1', new Map(entries.map(e => [e.id, e]))]]);
const ordered = wb.orderPracticeWrongItems(items, byBank, 'earliestWrong');
assert.deepEqual(ordered.map(i => i.question.id), asc);
assert.deepEqual(wb.countBankWrong(entries), { active: 3, total: 4 });

// 2. Anki flashcard self-rating state transitions
const store = new Map();
const getWrongEntries = bid => store.get(bid) || [];
const setWrongEntries = (arr, bid) => store.set(bid, arr);
const markRight = (qid, bid) => {
  const arr = getWrongEntries(bid).slice();
  const e = arr.find(x => x.id === qid);
  if (e) {
    e.streakCorrectCount = (e.streakCorrectCount || 0) + 1;
    e.status = e.streakCorrectCount >= 2 ? '已掌握' : '复习中';
  }
  setWrongEntries(arr, bid);
};
const state = { settings: {} };
assert.equal(anki.isFlashcardMaskEnabled(state), true);
anki.setFlashcardMaskEnabled(state, false);
assert.equal(anki.isFlashcardMaskEnabled(state), false);

const q = { id: 'q1' };
const t0 = Date.parse('2026-12-29T00:00:00.000Z');
anki.recordFlashcardRating({ rating: 'FORGOT', question: q, bankId: 'b1', getWrongEntries, setWrongEntries, markRight, nowTs: t0 });
assert.equal(getWrongEntries('b1')[0].status, '未掌握');
assert.equal(getWrongEntries('b1')[0].wrongCount, 1);

anki.recordFlashcardRating({ rating: 'HARD', question: q, bankId: 'b1', getWrongEntries, setWrongEntries, markRight, nowTs: t0 + 1000 });
assert.equal(getWrongEntries('b1')[0].status, '复习中');
assert.equal(Date.parse(getWrongEntries('b1')[0].nextReviewAt), t0 + 1000 + 12 * 3600000);

anki.recordFlashcardRating({ rating: 'EASY', question: q, bankId: 'b1', getWrongEntries, setWrongEntries, markRight, nowTs: t0 + 2000 });
assert.equal(getWrongEntries('b1')[0].streakCorrectCount, 1);
anki.recordFlashcardRating({ rating: 'EASY', question: q, bankId: 'b1', getWrongEntries, setWrongEntries, markRight, nowTs: t0 + 3000 });
assert.equal(getWrongEntries('b1')[0].status, '已掌握');

const statsHtml = anki.renderFlashcardStatsSummary({ a: { flashRating: 'FORGOT' }, b: { flashRating: 'EASY' } });
assert.ok(statsHtml.includes('未记住 1') && statsHtml.includes('已记住 1'));

// 3. VM smoke test loading ShirohaPlus + apps/web/app.js together
const source = fs.readFileSync(path.join(__dirname, '..', 'app.js'), 'utf8');
const testSource = source.replace(/\ninit\(\);\s*\n\}\)\(\);/, `
globalThis.api = { renderCodeAwareTextV5910, studyMarkdown, state };
})();`);
assert.notEqual(source, testSource);
const windowObj = { ShirohaPlus: { code: codeMod, wrongbook: wb, anki, overwrite: owMod } };
const context = {
  console, window: windowObj,
  document: { body: { classList: { contains: () => false } }, querySelector: () => null, querySelectorAll: () => [], documentElement: { dataset: {}, style: { setProperty() {} } }, head: { appendChild() {} }, createElement: () => ({ style: {}, classList: { add() {}, toggle() {} }, setAttribute() {}, appendChild() {}, querySelector: () => null }), addEventListener() {} },
  localStorage: { getItem: () => null, setItem() {}, removeItem() {} },
  crypto: require('node:crypto').webcrypto, TextDecoder, Blob, URL, btoa,
  setTimeout: () => 0, clearTimeout() {}, requestAnimationFrame: () => 0
};
vm.createContext(context);
vm.runInContext(testSource, context);
const stemHtml = context.api.renderCodeAwareTextV5910('看代码：public class A { public void f() { int a = 1; } } 输出？', { mode: 'stem' });
assert.ok(stemHtml.includes('plus-code-card'));
const analysisHtml = context.api.renderCodeAwareTextV5910('接口方法默认 public abstract。', { mode: 'analysis' });
assert.ok(!analysisHtml.includes('plus-code-card'));
assert.ok(analysisHtml.includes('plus-tok-kw'));
const mdHtml = context.api.studyMarkdown('说明： @Override 修饰方法\n```java\nint x = 1;   // keep\n```');
assert.ok(mdHtml.includes('plus-tok-ann'));
assert.ok(mdHtml.includes('is-lightweight'));
assert.ok(mdHtml.includes(';   <span class="plus-tok-cmt">// keep</span>'));

// 4. Wrongbook bank summary cards
const nowTs = Date.parse('2026-12-31T02:00:00.000Z');
const demoBanks = [
  { id: 'b1', name: 'Java 基础' },
  { id: 'b2', name: '数据库原理' },
  { id: 'b3', name: '无错题库' }
];
const demoMap = new Map([
  ['b1', [
    { id: 'q1', status: '未掌握', nextReviewAt: '2026-12-30T00:00:00.000Z' },
    { id: 'q2', status: '已掌握', nextReviewAt: '2027-01-10T00:00:00.000Z' }
  ]],
  ['b2', [
    { id: 'q3', status: '未掌握', nextReviewAt: '2026-12-31T00:00:00.000Z' },
    { id: 'q4', status: '复习中', nextReviewAt: '2027-01-02T00:00:00.000Z' }
  ]],
  ['b3', []]
]);
const wbSummary = wb.summarizeBankWrongCards(demoBanks, bid => demoMap.get(bid) || [], nowTs);
assert.equal(wbSummary.cards.length, 2);
assert.equal(wbSummary.cards[0].bankId, 'b2'); // 2 active > 1 active
assert.equal(wbSummary.all.active, 3);
assert.equal(wbSummary.all.mastered, 1);
assert.equal(wbSummary.all.dueCount, 2);
assert.equal(wbSummary.all.masteryPercent, 25);

const wbHtml = wb.renderBankWrongCardsHtml(wbSummary, 'bank:b1');
assert.ok(wbHtml.includes('data-plus-wb-range="all"'));
assert.ok(wbHtml.includes('data-plus-wb-range="bank:b1"'));
assert.ok(wbHtml.includes('plus-wb-bank-card is-selected'));
assert.ok(wbHtml.includes('到期 1'));
assert.ok(wbHtml.includes('data-plus-wb-practice-bank="b2"'));

console.log('Plus wrongbook, Anki flashcard & app.js VM integration tests passed');
