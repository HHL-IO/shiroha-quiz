const assert = require('node:assert/strict');
const tp = require('../plus/plus-type-progress.js');
const ux = require('../plus/plus-ux.js');

// 1. Per-type progress calculation
const items = [
  { bankId: 'b1', question: { id: 'q1', type: 'single' } },
  { bankId: 'b1', question: { id: 'q2', type: 'single' } },
  { bankId: 'b1', question: { id: 'q3', type: 'multiple' } },
  { bankId: 'b1', question: { id: 'q4', type: 'blank' } },
  { bankId: 'b1', question: { id: 'q5', type: 'blank' } },
  { bankId: 'b1', question: { id: 'q6', type: 'judge' } }
];
const keyFn = it => `${it.bankId}#${it.question.id}`;
const seen = new Set(['b1#q1', 'b1#q3', 'b1#q4']);
const wrong = new Set(['b1#q1', 'b1#q5']);

const summary = tp.computeTypeProgress(items, seen, wrong, keyFn);
assert.deepEqual(summary.all, {
  type: 'all',
  label: '全部',
  total: 6,
  done: 3,
  remaining: 3,
  wrongCount: 2,
  percent: 50
});
assert.deepEqual(summary.types.map(t => t.type), ['single', 'multiple', 'judge', 'blank']);
const single = summary.types.find(t => t.type === 'single');
assert.equal(single.done, 1);
assert.equal(single.total, 2);
assert.equal(single.wrongCount, 1);
assert.equal(single.percent, 50);
const multiple = summary.types.find(t => t.type === 'multiple');
assert.equal(multiple.percent, 100);
assert.equal(multiple.remaining, 0);

// 2. Setup grid HTML & Focus switcher HTML
const gridHtml = tp.renderSetupGridHtml(summary, 'blank');
assert.ok(gridHtml.includes('data-plus-type-card="blank"'));
assert.ok(gridHtml.includes('plus-type-tile is-selected'));
assert.ok(gridHtml.includes('错 1'));
assert.ok(gridHtml.includes('data-plus-type-start="single"'));

const switcherHtml = tp.renderFocusSwitcherHtml(summary, 'single');
assert.ok(switcherHtml.includes('data-plus-focus-type="all"'));
assert.ok(switcherHtml.includes('data-plus-focus-type="blank"'));
assert.ok(switcherHtml.includes('1/2'));

// Switcher hides when only 1 type is present
const singleOnly = tp.computeTypeProgress(items.slice(0, 2), seen, wrong, keyFn);
assert.equal(tp.renderFocusSwitcherHtml(singleOnly, 'single'), '');
assert.ok(tp.renderSetupGridHtml(singleOnly, 'all').includes('单选'));

// 3. UX undoPracticeQuestion logic
const practice = {
  recite: false,
  answered: 2,
  correct: 1,
  wrong: 1,
  details: [
    { questionId: 'q1', correct: true },
    { questionId: 'q2', correct: false }
  ],
  answerState: {
    'b1#q2': { chosen: ['B'], answered: true, revealed: false, correct: false, pendingGrade: false }
  }
};
const getSt = k => practice.answerState[k];
const setSt = (k, next) => { practice.answerState[k] = { ...getSt(k), ...next }; };

const undoRes = ux.undoPracticeQuestion(practice, 'b1#q2', 'q2', getSt, setSt);
assert.deepEqual(undoRes, { undone: true, wasAnswered: true });
assert.equal(practice.answered, 1);
assert.equal(practice.wrong, 0);
assert.equal(practice.correct, 1);
assert.equal(practice.details.length, 1);
assert.equal(practice.answerState['b1#q2'].answered, false);
assert.deepEqual(practice.answerState['b1#q2'].chosen, []);

// Cannot undo in recite mode
assert.equal(ux.undoPracticeQuestion({ recite: true }, 'b1#q2', 'q2', getSt, setSt).undone, false);

// Shortcut help HTML contains key hints
const helpHtml = ux.buildShortcutHelpHtml();
assert.ok(helpHtml.includes('plus-hotkey-popover'));
assert.ok(helpHtml.includes('回退重选'));
assert.ok(helpHtml.includes('背题闪卡'));
assert.ok(helpHtml.includes('演算草稿纸'));

// AI quick prompts rendering
assert.ok(Array.isArray(ux.AI_QUICK_PROMPTS) && ux.AI_QUICK_PROMPTS.length >= 4);
const promptsHtml = ux.renderAiQuickPromptsHtml();
assert.ok(promptsHtml.includes('plus-ai-quick-prompts'));
assert.ok(promptsHtml.includes('data-plus-ai-prompt="讲清解题思路"'));

// Dashboard stat routes integrity
assert.ok(Array.isArray(ux.DASHBOARD_STAT_ROUTES) && ux.DASHBOARD_STAT_ROUTES.some(r => r.id === 'stat-wrong' && r.view === 'wrongbook'));
assert.ok(ux.DASHBOARD_STAT_ROUTES.some(r => r.id === 'stat-today-count' && r.view === 'insights'));
assert.equal(ux.bindDashboardStatLinks(() => {}), 0); // safe no-op without DOM

console.log('Plus type progress, switcher & UX unit tests passed');
