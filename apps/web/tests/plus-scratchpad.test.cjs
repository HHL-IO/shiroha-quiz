const assert = require('node:assert/strict');
const sc = require('../plus/plus-scratchpad.js');

// 1. Height clamp & swatch resolution
assert.equal(sc.clampHeight(50), sc.MIN_HEIGHT);
assert.equal(sc.clampHeight(999), sc.MAX_HEIGHT);
assert.equal(sc.clampHeight(240.6), 241);
assert.equal(sc.clampHeight('bad'), sc.HEIGHT_PRESETS.md);
assert.equal(sc.resolveSwatchColor('ink', false), '#1e293b');
assert.equal(sc.resolveSwatchColor('ink', true), '#f1f5f9');
assert.equal(sc.resolveSwatchColor('blue', false), '#2563eb');

// 2. Stroke store isolation, undo & clear
const store = sc.createStrokeStore();
store.addStroke('b1#q1', { tool: 'pen', sizeIndex: 1, swatchId: 'ink', points: [{ x: 1, y: 2 }, { x: 10, y: 20 }] });
store.addStroke('b1#q1', { tool: 'marker', sizeIndex: 2, swatchId: 'amber', points: [{ x: 5, y: 5 }] });
store.addStroke('b1#q2', { tool: 'pen', sizeIndex: 0, swatchId: 'red', points: [{ x: 0, y: 0 }] });

assert.equal(store.count('b1#q1'), 2);
assert.equal(store.count('b1#q2'), 1);

const popped = store.undo('b1#q1');
assert.equal(popped.tool, 'marker');
assert.equal(store.count('b1#q1'), 1);
assert.equal(store.count('b1#q2'), 1);

store.clear('b1#q1');
assert.equal(store.count('b1#q1'), 0);
assert.equal(store.count('b1#q2'), 1);

// 3. Session open state toggle
assert.equal(sc.isOpen(), false);
assert.equal(sc.toggleOpen(), true);
assert.equal(sc.isOpen(), true);
sc.setOpen(false);
assert.equal(sc.isOpen(), false);

// 4. Panel HTML structure
const html = sc.buildPanelHtml({ tool: 'marker', sizeIndex: 2, swatchId: 'blue', height: 300, heightPreset: 'lg', darkMode: true });
assert.ok(html.includes('id="plus-scratch-panel"'));
assert.ok(html.includes('data-sc-tool="marker"'));
assert.ok(html.includes('style="height:300px"'));
assert.ok(html.includes('plus-scratch-canvas'));
assert.ok(html.includes('plus-scratch-resize'));

// 5. Exam drawer exports exist & safely no-op without DOM
assert.equal(typeof sc.openExamDrawer, 'function');
assert.equal(typeof sc.closeExamDrawer, 'function');
assert.equal(typeof sc.toggleExamDrawer, 'function');
assert.equal(sc.isExamDrawerOpen(), false);
assert.equal(sc.closeExamDrawer(), false);

console.log('Plus dot-grid scratchpad unit tests passed');
