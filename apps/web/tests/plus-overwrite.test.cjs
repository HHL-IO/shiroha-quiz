const assert = require('node:assert/strict');
const ow = require('../plus/plus-overwrite.js');

const oldQuestions = [
  { id: 'old-1', number: 1, type: 'single', question: 'Java 中 String 是否是不可变类？', answer: ['A'], chapterId: 'ch-1' },
  { id: 'old-2', number: 2, type: 'single', question: '下面这段超过二十行的循环代码执行完毕之后变量 total 的最终结果应该是多少？', answer: ['C'], chapterId: 'ch-1' },
  { id: 'old-3', number: 3, type: 'single', question: '哪个集合底层使用哈希表实现？', answer: ['B'], chapterId: 'ch-2' },
  { id: 'old-4', number: 4, type: 'single', question: '仅存在于旧题库里的错题与收藏测试题。', answer: ['A'], chapterId: 'ch-2' },
  { id: 'old-5', number: 5, type: 'single', question: '旧题库里的普通未收藏未做错题目。', answer: ['D'], chapterId: 'ch-2' }
];

const newQuestions = [
  // Pass 1: exact normalized stem
  { id: 'new-1', number: 1, type: 'single', question: '  Java 中  string 是否是不可变类？ ', answer: ['A'], analysis: '更新解析', chapterId: 'nc-1' },
  // Pass 2: shifted number + high similarity (>= 0.80)
  { id: 'new-2', number: 5, type: 'single', question: '下面这段超过二十行的循环代码执行完毕后变量 total 的最终值应该是多少？', answer: ['C'], analysis: '模糊匹配', chapterId: 'nc-1' },
  // Pass 3: unique same number + moderate similarity (>= 0.45)
  { id: 'new-3', number: 3, type: 'single', question: '下列哪一个集合类底层基于哈希表实现？', answer: ['B'], analysis: '题号兜底', chapterId: 'nc-2' },
  // Brand new question
  { id: 'new-4', number: 6, type: 'single', question: 'StringBuilder 与 StringBuffer 的区别是什么？', answer: ['B'], analysis: '新增', chapterId: 'nc-2' }
];

const alignment = ow.alignQuestions(oldQuestions, newQuestions);
assert.deepEqual(alignment, [0, 1, 2, null]);

const preview = ow.previewOverwrite(oldQuestions, newQuestions, {
  wrongIds: ['old-2', 'old-4'],
  favoriteIds: ['old-4']
});
assert.equal(preview.matchedCount, 3);
assert.equal(preview.addedCount, 1);
assert.equal(preview.unmatchedOldCount, 2);
assert.equal(preview.unmatchedProtectedCount, 1);

const bank = {
  id: 'b1',
  name: '测试库',
  chapters: [{ id: 'ch-1', title: '基础' }, { id: 'ch-2', title: '集合' }],
  questions: oldQuestions,
  slashed: { 'old-1': 123, 'old-5': 456 },
  practicedIds: ['old-1', 'old-2', 'old-5'],
  studyNotes: { 'old-1': { text: '记笔记' }, 'old-5': { text: '旧普通题笔记' } }
};

const batch = {
  chapters: [{ id: 'nc-1', title: '基础' }, { id: 'nc-2', title: '新集合' }],
  questions: newQuestions
};

const wrongEntries = [
  { id: 'old-2', wrongCount: 3, status: '未掌握', nativeQuestion: oldQuestions[1] },
  { id: 'old-4', wrongCount: 1, status: '未掌握', nativeQuestion: oldQuestions[3] }
];
const favIds = ['old-4'];
const favMeta = { 'old-4': { question: oldQuestions[3], favoritedAt: 100 } };

// Keep unmatched learning data = true
const kept = ow.applyOverwriteToBank({
  bank, preparedBatch: batch, wrongEntries, favoriteIds: favIds, favoriteMeta: favMeta, keepUnmatchedLearning: true
});
assert.equal(kept.summary.alignedCount, 3);
assert.equal(kept.summary.addedCount, 1);
assert.equal(kept.summary.retainedUnmatchedCount, 1);
assert.equal(kept.summary.keptWrongCount, 2);
assert.equal(kept.summary.keptFavoriteCount, 1);
assert.equal(kept.nextQuestions.length, 5); // 4 new + 1 protected old-4
assert.equal(kept.nextQuestions[0].id, 'old-1');
assert.equal(kept.nextQuestions[0].analysis, '更新解析');
assert.equal(kept.nextQuestions[0].chapterId, 'ch-1'); // reused chapter ID by matching title
assert.ok(kept.nextWrongEntries.find(e => e.id === 'old-2').nativeQuestion.analysis === '模糊匹配');
assert.deepEqual(Object.keys(kept.nextSlashed), ['old-1']);
assert.deepEqual(kept.nextPracticedIds, ['old-1', 'old-2']);
assert.deepEqual(Object.keys(kept.nextStudyNotes), ['old-1']);

// Keep unmatched learning data = false
const pruned = ow.applyOverwriteToBank({
  bank, preparedBatch: batch, wrongEntries, favoriteIds: favIds, favoriteMeta: favMeta, keepUnmatchedLearning: false
});
assert.equal(pruned.summary.retainedUnmatchedCount, 0);
assert.equal(pruned.summary.removedUnmatchedWrongCount, 1);
assert.equal(pruned.summary.removedUnmatchedFavoriteCount, 1);
assert.equal(pruned.nextQuestions.length, 4);
assert.deepEqual(pruned.nextWrongEntries.map(e => e.id), ['old-2']);
assert.deepEqual(pruned.nextFavoriteIds, []);

// Snapshot save / load / clear (including storage quota failure fallback)
const mem = new Map();
const storage = {
  getItem: k => mem.get(k) || null,
  setItem: (k, v) => mem.set(k, v),
  removeItem: k => mem.delete(k)
};
assert.equal(ow.saveSnapshot(storage, { bankId: 'b1', label: 'snap' }).persisted, true);
assert.equal(ow.loadSnapshot(storage).label, 'snap');
ow.clearSnapshot(storage);
assert.equal(ow.loadSnapshot(storage), null);

const brokenStorage = {
  getItem: () => null,
  setItem: () => { throw new Error('QuotaExceededError'); },
  removeItem: () => {}
};
assert.equal(ow.saveSnapshot(brokenStorage, { bankId: 'b2', label: 'fallback' }).persisted, false);
assert.equal(ow.loadSnapshot(brokenStorage).label, 'fallback');
ow.clearSnapshot(brokenStorage);
assert.equal(ow.loadSnapshot(brokenStorage), null);

console.log('Plus overwrite alignment, protection & undo snapshot tests passed');
