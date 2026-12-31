const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const codeMod = require('../plus/plus-code.js');
const inlineMod = require('../plus/plus-inline-blank.js');
const imgMod = require('../plus/plus-image.js');
const typeMod = require('../plus/plus-type-progress.js');
const uxMod = require('../plus/plus-ux.js');
const wb = require('../plus/plus-wrongbook.js');
const anki = require('../plus/plus-anki.js');
const owMod = require('../plus/plus-overwrite.js');

const PNG_A = 'data:image/png;base64,AAAA';
const PNG_B = 'data:image/png;base64,BBBB';

// 1. Pure marker & ID helpers
assert.equal(imgMod.formatMarker('img_0001'), '[[SHIROHA_IMAGE:img_0001]]');
assert.equal(imgMod.hasImageMarker('见图 [[SHIROHA_IMAGE:img_0001]]'), true);
assert.equal(imgMod.hasImageMarker('无图文本'), false);
assert.equal(imgMod.nextImageId([], ''), 'img_0001');
assert.equal(imgMod.nextImageId([{ id: 'img_0001' }], '[[SHIROHA_IMAGE:img_0003]]'), 'img_0004');

const markers = imgMod.extractImageMarkers('头 [[SHIROHA_IMAGE:img_0001]] 中 [[shiroha_image:img_0002]] 尾');
assert.equal(markers.length, 2);
assert.equal(markers[0].id, 'img_0001');
assert.equal(markers[1].id, 'img_0002');

const ranges = imgMod.collectImageTokenRanges('a [[SHIROHA_IMAGE:img_0001]] b ![x()](data:image/png;base64,AAAA) c [[DOCX_IMAGE_2]]');
assert.equal(ranges.length, 3);

assert.equal(imgMod.removeImageMarkerById('上文\n[[SHIROHA_IMAGE:img_0001]]\n下文', 'img_0001'), '上文\n下文');

// 2. Lookup (exact ID + ordinal fallback)
const lookup = imgMod.buildImageLookup([
  { id: 'custom_pic', dataUrl: PNG_A, sourceName: 'ER图', order: 1 },
  { id: 'second_pic', dataUrl: PNG_B, sourceName: '表格图', order: 2 }
]);
assert.equal(imgMod.resolveImage(lookup, 'custom_pic').src, PNG_A);
assert.equal(imgMod.resolveImage(lookup, 'CUSTOM_PIC').src, PNG_A);
assert.equal(imgMod.resolveImage(lookup, 'img_0001').src, PNG_A);
assert.equal(imgMod.resolveImage(lookup, 'img_0002').src, PNG_B);
assert.equal(imgMod.resolveImage(lookup, 'img_0099'), null);

// 3. Inline rendering order, option compatibility, missing chip & unreferenced fallback
const ctx = { images: [{ id: 'img_0001', dataUrl: PNG_A, sourceName: 'ER图', order: 1 }, { id: 'img_0002', dataUrl: PNG_B, sourceName: '附图', order: 2 }] };
const html = imgMod.renderInlineTextWithImages('前文 [[SHIROHA_IMAGE:img_0001]] 后文 [[SHIROHA_IMAGE:missing_9]]', ctx, s => `<t>${s}</t>`);
assert.ok(html.indexOf('<t>前文 </t>') < html.indexOf('data-plus-img-id="img_0001"'));
assert.ok(html.indexOf('data-plus-img-id="img_0001"') < html.indexOf('<t> 后文 </t>'));
assert.ok(html.includes('plus-img-missing'));
assert.ok(html.includes('missing_9'));
const remaining = imgMod.renderRemainingStructuredImages('', ctx.images, ctx);
assert.ok(!remaining.includes('img_0001'), 'already-rendered inline image must not repeat at bottom');
assert.ok(remaining.includes('img_0002'), 'unreferenced structured image must still render at bottom');

const optHtml = imgMod.renderFigureHtml({ id: 'opt1', src: PNG_A, alt: '选项图' }, { mode: 'option' });
assert.equal(optHtml, `<figure class="question-media question-rich-media"><img class="question-image" src="${PNG_A}" alt="选项图" loading="lazy"></figure>`);

// 3b. Question figure markup: intrinsic size + async decode + keyboard focusability (option mode stays legacy)
const sizedFig = imgMod.renderFigureHtml({ id: 'img_9', src: PNG_A, alt: '流程图', width: 320, height: 200 });
assert.ok(sizedFig.includes('width="320" height="200"'), 'figure should expose intrinsic size to stabilise layout');
assert.ok(sizedFig.includes('decoding="async"'));
assert.ok(sizedFig.includes('tabindex="0"') && sizedFig.includes('role="button"'));
assert.ok(sizedFig.includes('aria-label="放大查看：流程图"'));
const unsizedFig = imgMod.renderFigureHtml({ id: 'img_9', src: PNG_A, alt: '流程图' });
assert.ok(!unsizedFig.includes('width="'), 'missing dimensions must not emit bogus width/height');

// 4. Draft paste image binding
const draftMap = new Map([
  ['img_0001', { id: 'img_0001', dataUrl: PNG_A, localPath: PNG_A, sourceName: 'paste1.png' }],
  ['img_0002', { id: 'img_0002', dataUrl: PNG_B, localPath: PNG_B, sourceName: 'paste2.png' }]
]);
const parsed = [
  { id: 'q1', question: '请看图\n[[SHIROHA_IMAGE:img_0001]]\n答题', analysis: '参考 [[SHIROHA_IMAGE:img_0002]]' },
  { id: 'q2', question: '纯文字题', analysis: '' }
];
const bound = imgMod.bindDraftImagesToQuestions(parsed, draftMap);
assert.equal(bound, 2);
assert.equal(parsed[0].images.length, 2);
assert.equal(parsed[0].images[0].id, 'img_0001');
assert.equal(parsed[1].images, undefined);

// 5. Full app.js VM integration tests
const source = fs.readFileSync(path.join(__dirname, '..', 'app.js'), 'utf8');
const testSource = source.replace(/\ninit\(\);\s*\n\}\)\(\);/, `
globalThis.api = {
  questionHtml, normalizeQuestion, serializeQuestionForCrossExportV53,
  sameAnswerForQuestion, aiSingleTextV613, aiSingleHasImagesV613, explicitBlankCountV58914,
  renderQuestionContent, rewriteQuestionMarkdownImagesForNativeZipV611,
  choiceReview, choiceContent, stripQuestionImages, state
};
})();`);
assert.notEqual(source, testSource);

const windowObj = {
  ShirohaPlus: {
    code: codeMod,
    inlineBlank: inlineMod,
    image: imgMod,
    typeProgress: typeMod,
    ux: uxMod,
    wrongbook: wb,
    anki,
    overwrite: owMod
  }
};
const vmCtx = {
  console, window: windowObj,
  document: {
    body: { classList: { contains: () => false } },
    getElementById: () => null,
    querySelector: () => null,
    querySelectorAll: () => [],
    documentElement: { dataset: {}, style: { setProperty() {} } },
    head: { appendChild() {} },
    createElement: () => ({ style: {}, classList: { add() {}, toggle() {} }, setAttribute() {}, appendChild() {}, querySelector: () => null }),
    addEventListener() {}
  },
  localStorage: { getItem: () => null, setItem() {}, removeItem() {} },
  sessionStorage: { getItem: () => null, setItem() {} },
  crypto: require('node:crypto').webcrypto, TextDecoder, Blob, URL, btoa,
  setTimeout: () => 0, clearTimeout() {}, requestAnimationFrame: () => 0
};
vm.createContext(vmCtx);
vm.runInContext(testSource, vmCtx);
const api = vmCtx.api;

// 5a. Full PTA E-R fill-in-the-blank scenario with inline image + Markdown pipe table blanks
const ptaQ = {
  id: 'pta_er_1',
  type: 'blank',
  question: [
    '请分析以下E-R图（班级-运动员-比赛项目）将其转换为相应的关系模式完成逻辑模型设计。',
    '[[SHIROHA_IMAGE:img_0001]]',
    '运动员（运动员编号，姓名，性别，年龄，____）',
    '____（____，____，____，____）',
    '',
    '请根据设计的逻辑模型分析关系模式，完善如下表格。',
    '| 关系模式 | 主码 | 外码 |',
    '| --- | --- | --- |',
    '| 运动员 | 运动员编号 | ____ |',
    '| 参加 | ____ | 运动员编号,项目号 |'
  ].join('\n'),
  blankAnswers: [
    ['班级号'], ['参加'], ['运动员编号'], ['项目号'], ['比赛名次'], ['成绩'],
    ['班级号'], ['运动员编号,项目号']
  ],
  images: [{ id: 'img_0001', dataUrl: PNG_A, localPath: PNG_A, sourceName: 'er.png', order: 1 }]
};
const ptaHtml = api.questionHtml(ptaQ, false, 0, null);
const introPos = ptaHtml.indexOf('请分析以下E-R图');
const imgPos = ptaHtml.indexOf('data-plus-img-id="img_0001"');
const firstInputPos = ptaHtml.indexOf('plus-inline-blank-input');
assert.ok(introPos >= 0 && imgPos > introPos && firstInputPos > imgPos, 'E-R diagram must stay between intro text and inline blanks');
assert.equal((ptaHtml.match(/data-plus-img-id="img_0001"/g) || []).length, 1, 'E-R diagram must render exactly once');
assert.equal((ptaHtml.match(/class="plus-inline-blank-input /g) || []).length, 8, 'All 8 inline blanks (including 2 inside Markdown table) must render');
assert.ok(ptaHtml.includes('<table class="q-table">'), 'Markdown pipe table must render as .q-table');
assert.ok(ptaHtml.includes('<td>运动员</td>'), 'Table body cells must render');
const tableStart = ptaHtml.indexOf('<table class="q-table">');
assert.ok(ptaHtml.indexOf('plus-inline-blank-input', tableStart) > tableStart, 'Inline blank inputs must render inside table cells');

// 5b. Fenced code block containing pipe chars must NOT become a table
const fencedPipe = '```java\nint a = x | y;\n| a | b |\n| --- | --- |\n| 1 | 2 |\n```';
assert.ok(!api.renderQuestionContent(fencedPipe).includes('<table class="q-table">'));

// 5c. Regression test: legacy structured q.images with inline blank (app.js:10390 bug)
const legacyBlankQ = {
  id: 'legacy_blank_img',
  type: 'blank',
  question: '看图回答：图中数值为 ____ 。',
  answer: ['42'],
  images: [{ id: 'legacy1', dataUrl: PNG_B, localPath: PNG_B, sourceName: 'chart.png', order: 1 }]
};
const legacyHtml = api.questionHtml(legacyBlankQ, false, 0, null);
assert.ok(legacyHtml.includes('plus-inline-blank-input'), 'inline blank input must render');
assert.ok(legacyHtml.includes('<img class="question-image"'), 'legacy structured q.images must NOT be dropped in inline blank mode');
assert.ok(legacyHtml.includes(PNG_B));

// 5d. Cross-export & round-trip fidelity preserves [[SHIROHA_IMAGE:img_0001]] in place without duplicating markdown image
const exportedInline = api.serializeQuestionForCrossExportV53({
  id: 'rt1',
  type: 'blank',
  question: `导语\n![ER图](${PNG_A})\n填空：____`,
  answer: ['A,B']
});
assert.ok(exportedInline.question.includes('[[SHIROHA_IMAGE:img_0001]]'));
assert.ok(!exportedInline.question.includes('data:image/'));
const restored = api.normalizeQuestion(exportedInline);
assert.ok(restored.question.includes('[[SHIROHA_IMAGE:img_0001]]'));
assert.ok(!restored.question.includes('data:image/'), 'restored question must NOT duplicate marker-referenced image as markdown data URI');
assert.equal(restored.images.length, 1);

// 5e. AI sanitization strips [[SHIROHA_IMAGE:...]]
assert.equal(api.aiSingleTextV613('看图 [[SHIROHA_IMAGE:img_0001]] 作答'), '看图 [图片未发送] 作答');
assert.equal(api.aiSingleHasImagesV613({ question: { question: '看图 [[SHIROHA_IMAGE:img_0001]]' } }), true);
assert.equal(api.explicitBlankCountV58914('[[SHIROHA_IMAGE:img___01]] 答案：____'), 1);

// 5f. Comma-whitespace grading parity between sameAnswerForQuestion and inlineMod.evaluateBlank
const commaQ = { id: 'c1', type: 'blank', question: '填外码：____', blankAnswers: [['A,B']] };
assert.equal(api.sameAnswerForQuestion(commaQ, ['A, B'], ['A,B']), true);
assert.equal(api.sameAnswerForQuestion(commaQ, ['A，B'], ['A,B']), true);
assert.equal(inlineMod.evaluateBlank(['A,B'], 'A, B'), true);
assert.equal(inlineMod.evaluateBlank(['A,B'], 'A，B'), true);

// 6. Phase 2: Universal rich HTML structure detection & conversion (tables + inputs + inline/external images)
assert.equal(imgMod.hasRichHtmlStructure('<p><span style="color:red">普通加粗文本</span></p>'), false);
assert.equal(imgMod.hasRichHtmlStructure('<input type="hidden" value="1"><input type="checkbox">'), false);
assert.equal(imgMod.hasRichHtmlStructure('<input type="text">'), true);
assert.equal(imgMod.hasRichHtmlStructure('<table><tr><td>A</td><td>B</td></tr></table>'), true);
assert.equal(imgMod.hasRichHtmlStructure('<img src="https://example.invalid/fig.png" alt="示意图">'), true);

const richHtml = [
  '<div><p>请阅读图表并填表：</p>',
  `<img src="${PNG_A}" alt="内联图">`,
  '<p>答案：<input type="text" value=""> ，参考：</p>',
  '<table><tr><th>项目</th><th>值</th></tr><tr><td>A</td><td><input type="text"></td></tr><tr><td>B|C</td><td><img src="https://example.invalid/ext.png" alt="外链图"></td></tr></table>',
  '<script>alert(1)</script></div>'
].join('');
const richRes = imgMod.convertRichHtmlToStructuredText(richHtml, { existingImages: [], existingText: '' });
assert.equal(richRes.tableCount, 1);
assert.equal(richRes.inputCount, 2);
assert.equal(richRes.inlineImages.length, 1);
assert.equal(richRes.pendingImages.length, 1);
assert.equal(richRes.inlineImages[0].id, 'img_0001');
assert.equal(richRes.pendingImages[0].id, 'img_0002');
assert.ok(richRes.text.includes('[[SHIROHA_IMAGE:img_0001]]'));
assert.ok(richRes.text.includes('[[SHIROHA_IMAGE:img_0002]]'));
assert.ok(richRes.text.includes('| 项目 | 值 |'));
assert.ok(richRes.text.includes('| --- | --- |'));
assert.ok(richRes.text.includes('| A | ____ |'));
assert.ok(richRes.text.includes('B\\|C'));
assert.ok(!richRes.text.includes('alert(1)'));

// 7. Phase 2: Analysis-only image isolation & full-field rendering
const dualFieldQ = {
  id: 'dual_img_q',
  type: 'blank',
  question: '看题干图作答：\n[[SHIROHA_IMAGE:img_0001]]\n结果是 ____ 。',
  answer: ['10'],
  analysis: '详见解析示意图：\n[[SHIROHA_IMAGE:img_0002]]',
  images: [
    { id: 'img_0001', dataUrl: PNG_A, localPath: PNG_A, sourceName: 'stem.png', order: 1 },
    { id: 'img_0002', dataUrl: PNG_B, localPath: PNG_B, sourceName: 'analysis.png', order: 2 }
  ]
};
const normalizedDual = api.normalizeQuestion(dualFieldQ);
assert.ok(!normalizedDual.question.includes(PNG_B), 'normalizeQuestion must NOT inject analysis-only image into question stem');
const stemOnlyHtml = api.questionHtml(normalizedDual, false, 0, null);
assert.ok(stemOnlyHtml.includes('data-plus-img-id="img_0001"'), 'stem image must render in questionHtml');
assert.ok(!stemOnlyHtml.includes('data-plus-img-id="img_0002"'), 'analysis-only image must NOT leak into question stem');
assert.ok(!stemOnlyHtml.includes(PNG_B), 'analysis-only dataUrl must NOT appear in question stem HTML');
const pinList = imgMod.extractQuestionImagesForDisplay(normalizedDual);
assert.deepEqual(pinList.map(x => x.id), ['img_0001'], 'pin dock must NOT spoil analysis-only images');
const analysisHtml = api.choiceContent(normalizedDual.analysis, { mode: 'analysis', images: normalizedDual.images });
assert.ok(analysisHtml.includes('data-plus-img-id="img_0002"'), 'analysis renderer must resolve [[SHIROHA_IMAGE:img_0002]]');
const reviewHtml = api.choiceReview(normalizedDual);
assert.ok(reviewHtml.includes('查看解析配图'));
assert.ok(reviewHtml.includes('data-plus-img-id="img_0002"'));
assert.equal(api.stripQuestionImages('看图 [[SHIROHA_IMAGE:img_0001]]'), '看图 [图片]');

// 8. Phase 2: Local storage usage meter
const mockStorage = {
  _map: new Map([['shiroha_state', 'a'.repeat(1000)]]),
  get length() { return this._map.size; },
  key(i) { return [...this._map.keys()][i] ?? null; },
  getItem(k) { return this._map.get(k) ?? null; }
};
const meterOk = imgMod.measureStorageUsage(mockStorage, { banks: [{ questions: [dualFieldQ] }] }, 100000);
assert.equal(meterOk.level, 'ok');
assert.ok(meterOk.usedBytes > 2000);
assert.ok(meterOk.imageBytes > 0);
const meterWarn = imgMod.measureStorageUsage(mockStorage, { banks: [] }, 2800);
assert.equal(meterWarn.level, 'warn');
assert.ok(imgMod.renderStorageMeterHtml(meterWarn).includes('空间占用偏高'));
const meterDanger = imgMod.measureStorageUsage(mockStorage, { banks: [] }, 2100);
assert.equal(meterDanger.level, 'danger');
assert.ok(imgMod.renderStorageMeterHtml(meterDanger).includes('空间即将用尽'));
// The same data URI referenced from images, stem and two options must only be counted once
const dupImageQ = {
  question: `看图 ${PNG_A}`,
  analysis: '',
  options: [{ text: `![A](${PNG_A})` }, { text: `![B](${PNG_A})` }],
  images: [{ dataUrl: PNG_A }]
};
const dupMeter = imgMod.measureStorageUsage({ length: 0, key: () => null, getItem: () => null }, { banks: [{ questions: [dupImageQ] }] }, 1000000);
assert.equal(dupMeter.imageBytes, PNG_A.length * 2, 'duplicate data URIs across fields must be counted once');

// 9. Built-in demo bank integrity (plus-image-demo.json)
const demoPath = path.join(__dirname, '..', 'data', 'plus-demo', 'plus-image-demo.json');
const demoRaw = fs.readFileSync(demoPath, 'utf8');
assert.ok(Buffer.byteLength(demoRaw, 'utf8') < 260 * 1024, 'demo bank JSON must stay under 260 KB');
const demoBank = JSON.parse(demoRaw);
assert.equal(Array.isArray(demoBank.questions), true);
assert.equal(demoBank.questions.length, 5);
for (const dq of demoBank.questions) {
  assert.ok(Array.isArray(dq.images) && dq.images.length >= 1, `${dq.id} should include images`);
  for (const img of dq.images) {
    assert.ok(/^data:image\/png;base64,[A-Za-z0-9+/=]+$/.test(img.dataUrl), `${dq.id}/${img.id} must be PNG data URL`);
  }
}
const demoQ1 = demoBank.questions.find(q => q.id === 'img-demo-1');
assert.ok(demoQ1.question.includes('[[SHIROHA_IMAGE:img_0001]]'));
assert.ok(demoQ1.question.includes('| 关系名 | 主码 | 外码 |'));
assert.equal(demoQ1.blankAnswers.length, 8);
assert.equal(inlineMod.analyzeInlineBlanks(demoQ1).eligible, true);
assert.equal(inlineMod.analyzeInlineBlanks(demoQ1).blankCount, 8);
const demoQ2 = demoBank.questions.find(q => q.id === 'img-demo-2');
assert.ok(demoQ2.question.includes('[[SHIROHA_IMAGE:img_0001]]'));
assert.equal(demoQ2.question.includes('img_0002'), false);
assert.ok(demoQ2.analysis.includes('[[SHIROHA_IMAGE:img_0002]]'));
assert.deepEqual(imgMod.extractQuestionImagesForDisplay(demoQ2).map(x => x.id), ['img_0001']);
const demoQ3 = demoBank.questions.find(q => q.id === 'img-demo-3');
assert.deepEqual(imgMod.extractImageMarkers(demoQ3.question).map(m => m.id), ['img_0001', 'img_0002']);
const demoQ4 = demoBank.questions.find(q => q.id === 'img-demo-4');
assert.equal(demoQ4.blankAnswers.length, 3);
assert.equal(inlineMod.analyzeInlineBlanks(demoQ4).blankCount, 3);
const demoQ5 = demoBank.questions.find(q => q.id === 'img-demo-5');
assert.equal(imgMod.hasImageMarker(demoQ5.question), false);
assert.equal(demoQ5.blankAnswers.length, 2);
assert.equal(inlineMod.analyzeInlineBlanks(demoQ5).blankCount, 2);

// 10. Lightbox: white plate and image must share one zoom transform (transparent PNG regression)
(function testLightboxPlateZoom() {
  function makeClassList(initial) {
    const set = new Set(initial || []);
    return {
      add: n => set.add(n),
      remove: n => set.delete(n),
      contains: n => set.has(n),
      toggle: (n, force) => {
        const on = force === undefined ? !set.has(n) : !!force;
        if (on) set.add(n); else set.delete(n);
        return on;
      }
    };
  }
  function makeEl(tag, classes, attrs) {
    return {
      tagName: String(tag).toUpperCase(),
      style: {},
      className: '',
      textContent: '',
      innerHTML: '',
      hidden: false,
      attrs: Object.assign({}, attrs || {}),
      listeners: {},
      children: [],
      classList: makeClassList(classes),
      addEventListener(type, fn) { (this.listeners[type] = this.listeners[type] || []).push(fn); },
      emit(type, event) { (this.listeners[type] || []).forEach(fn => fn(event)); },
      setAttribute(k, v) { this.attrs[k] = String(v); },
      getAttribute(k) { return Object.prototype.hasOwnProperty.call(this.attrs, k) ? this.attrs[k] : null; },
      appendChild(child) { this.children.push(child); return child; },
      querySelector() { return null; },
      remove() { this.removed = true; }
    };
  }
  const btn = (act) => makeEl('button', ['plus-lb-btn'], { 'data-lb': act });
  const stage = makeEl('div', ['plus-lb-stage', 'is-white-plate']);
  const img = makeEl('img', ['plus-lb-img']);
  const viewport = makeEl('div', ['plus-lb-viewport']);
  const zoomEl = makeEl('span', ['plus-lb-zoom']);
  const map = {
    '.plus-lb-title': makeEl('b', ['plus-lb-title']),
    '.plus-lb-counter': makeEl('span', ['plus-lb-counter']),
    '.plus-lb-zoom': zoomEl,
    '.plus-lb-viewport': viewport,
    '.plus-lb-stage': stage,
    '.plus-lb-img': img,
    '[data-lb="prev"]': btn('prev'),
    '[data-lb="next"]': btn('next'),
    '[data-lb="plate"]': btn('plate'),
    '[data-lb="invert"]': btn('invert')
  };
  const fitBtn = btn('fit');
  const oneBtn = btn('one');
  const plateBtn = map['[data-lb="plate"]'];
  const dialog = makeEl('dialog', ['plus-img-lightbox']);
  dialog.querySelector = sel => map[sel] || null;
  dialog.showModal = function () { this.open = true; };
  dialog.close = function () { this.open = false; this.emit('close', {}); };

  const prevDocument = globalThis.document;
  const prevFocus = { isConnected: true, focused: false, focus() { this.focused = true; } };
  globalThis.document = {
    body: makeEl('body'),
    activeElement: prevFocus,
    createElement: tag => (String(tag).toLowerCase() === 'dialog' ? dialog : makeEl(tag))
  };
  try {
    const opened = imgMod.openLightbox([{ src: PNG_A, alt: '流程图' }], 0);
    assert.ok(opened, 'lightbox dialog should open');
    assert.equal(stage.style.transform, 'translate(0px, 0px) scale(1)');
    assert.equal(img.style.transform, '', 'inner <img> must not carry its own zoom transform');
    assert.equal(plateBtn.attrs['aria-pressed'], 'true', 'white-plate toggle must expose aria-pressed');
    assert.equal(map['[data-lb="invert"]'].attrs['aria-pressed'], 'false');

    const click = (target) => dialog.emit('click', { target: { closest: sel => (sel === '[data-lb]' ? target : null) } });
    const inBtn = btn('in');
    const outBtn = btn('out');

    // Wheel zoom up: continuous zoom, plate (stage) scales together with the image
    viewport.emit('wheel', { deltaY: -120, preventDefault() {} });
    const zoomIn = parseFloat(/scale\(([\d.]+)\)/.exec(stage.style.transform)[1]);
    assert.ok(zoomIn > 1.1 && zoomIn < 1.5, `wheel zoom should be continuous, got: ${stage.style.transform}`);
    assert.equal(img.style.transform, '');
    assert.equal(zoomEl.textContent, `${Math.round(zoomIn * 100)}%`);
    assert.ok(stage.classList.contains('is-white-plate'), 'white plate stays on the scaled stage');

    // Ctrl+wheel (trackpad pinch) uses finer steps than a plain mouse wheel
    viewport.emit('wheel', { deltaY: -10, ctrlKey: true, preventDefault() {} });
    const zoomPinch = parseFloat(/scale\(([\d.]+)\)/.exec(stage.style.transform)[1]);
    assert.ok(zoomPinch > zoomIn && zoomPinch < zoomIn * 1.1, `ctrl+wheel pinch should be fine-grained, got ${zoomIn} -> ${zoomPinch}`);

    // Wheel zoom down below fit
    viewport.emit('wheel', { deltaY: 120, preventDefault() {} });
    viewport.emit('wheel', { deltaY: 120, preventDefault() {} });
    const zoomOut = parseFloat(/scale\(([\d.]+)\)/.exec(stage.style.transform)[1]);
    assert.ok(zoomOut < 1, `plate and image shrink together, got: ${stage.style.transform}`);

    // Button step zoom is exact +/-25% and stays on the plate
    click(fitBtn);
    click(inBtn);
    assert.ok(/scale\(1\.25\)/.test(stage.style.transform), `+ button should step to 125%, got: ${stage.style.transform}`);
    click(outBtn);
    assert.ok(/scale\(1\)/.test(stage.style.transform), `- button back to 100%, got: ${stage.style.transform}`);
    click(outBtn);
    assert.ok(/scale\(0\.75\)/.test(stage.style.transform), `- button should step to 75%, got: ${stage.style.transform}`);
    click(fitBtn);

    // Plate toggle swaps background on the same scaled element
    click(plateBtn);
    assert.equal(stage.classList.contains('is-white-plate'), false);
    assert.equal(plateBtn.attrs['aria-pressed'], 'false');
    click(plateBtn);
    assert.equal(stage.classList.contains('is-white-plate'), true);
    assert.equal(plateBtn.attrs['aria-pressed'], 'true');

    // 1:1 natural size then fit: both the image AND its white plate drop the viewport size cap
    click(oneBtn);
    assert.ok(img.classList.contains('is-natural'));
    assert.ok(stage.classList.contains('is-natural'), '1:1 must also uncap the plate so large originals stay on the white plate');
    assert.equal(stage.style.transform, 'translate(0px, 0px) scale(1)');
    click(fitBtn);
    assert.equal(img.classList.contains('is-natural'), false);
    assert.equal(stage.classList.contains('is-natural'), false);
    assert.equal(zoomEl.textContent, '100%');

    // Invert still applies only as a filter on the image; toggle back so shared pinState stays clean
    click(map['[data-lb="invert"]']);
    assert.ok(stage.classList.contains('is-inverted'));
    assert.ok(!img.classList.contains('is-inverted'));
    click(map['[data-lb="invert"]']);
    assert.equal(stage.classList.contains('is-inverted'), false);

    dialog.close();
    assert.equal(dialog.removed, true);
    assert.equal(prevFocus.focused, true, 'closing the lightbox should restore focus to the trigger element');
  } finally {
    if (prevDocument === undefined) delete globalThis.document;
    else globalThis.document = prevDocument;
  }
})();

// 11. Lightbox item collection: question images never page into analysis images (and vice versa)
(function testLightboxItemCollection() {
  const SRC_Q1 = 'data:image/png;base64,QUJD';
  const SRC_Q2 = 'data:image/png;base64,REVG';
  const SRC_ANALYSIS = 'data:image/png;base64,R0hJ';
  const SRC_CHOICE = 'data:image/png;base64,SktM';
  const feedbackScope = { id: 'p-feedback', querySelectorAll: () => [analysisImg] };
  const practiceScope = {
    id: 'practice-card',
    querySelectorAll: () => [questionImg, analysisImg, choiceImg]
  };
  const questionImg = {
    src: SRC_Q1,
    getAttribute: k => (k === 'src' ? SRC_Q1 : k === 'alt' ? '题干图' : null),
    closest: sel => (sel === '#practice-card' ? practiceScope : null)
  };
  const analysisImg = {
    src: SRC_ANALYSIS,
    getAttribute: k => (k === 'src' ? SRC_ANALYSIS : k === 'alt' ? '解析图' : null),
    closest: sel => {
      if (sel === '#practice-card') return practiceScope;
      if (sel === '#p-feedback' || sel === '.feedback' || sel === '.choice-review') return feedbackScope;
      return null;
    }
  };
  const choiceImg = {
    src: SRC_CHOICE,
    getAttribute: k => (k === 'src' ? SRC_CHOICE : null),
    closest: sel => {
      if (sel === '#practice-card') return practiceScope;
      if (sel === '.choice-media') return {};
      return null;
    }
  };

  assert.equal(imgMod.resolveLightboxScope(analysisImg), feedbackScope, 'clicking an analysis image scopes the lightbox to the analysis area');
  assert.equal(imgMod.resolveLightboxScope(questionImg), practiceScope);

  const fromQuestion = imgMod.collectLightboxItemsForImg(questionImg);
  assert.deepEqual(fromQuestion.items.map(it => it.src), [SRC_Q1], 'analysis and choice images must not leak into question lightbox paging');
  assert.equal(fromQuestion.index, 0);

  const fromAnalysis = imgMod.collectLightboxItemsForImg(analysisImg);
  assert.deepEqual(fromAnalysis.items.map(it => it.src), [SRC_ANALYSIS]);
  assert.equal(fromAnalysis.index, 0);
})();

// 12. Image single-copy storage: normalized stems reference images by marker instead of inlining base64
assert.equal(imgMod.isSafeMarkerId('img_0001'), true);
assert.equal(imgMod.isSafeMarkerId('题目图片'), false);
assert.equal(imgMod.isSafeMarkerId(''), false);
assert.equal(
  imgMod.compactDuplicateInlineImages(`前 ![图](${PNG_A}) 后`, [{ id: 'img_0001', dataUrl: PNG_A }]),
  '前 [[SHIROHA_IMAGE:img_0001]] 后'
);
assert.equal(
  imgMod.compactDuplicateInlineImages(`前 ![图](${PNG_A}) 后`, [{ id: 'img_0001', dataUrl: PNG_B }]),
  `前 ![图](${PNG_A}) 后`,
  'non-matching images must stay untouched'
);

const slimImageQ = api.normalizeQuestion({
  id: 'slim_img_q', type: 'blank', question: '看图作答：____', answer: ['10'],
  images: [{ id: 'img_0001', dataUrl: PNG_A, localPath: PNG_A, sourceName: 'chart.png', order: 1 }]
});
assert.ok(slimImageQ.question.includes('[[SHIROHA_IMAGE:img_0001]]'), 'normalize should append a marker for unreferenced images');
assert.ok(!slimImageQ.question.includes('data:image/'), 'normalized stem must not embed base64');
assert.equal(slimImageQ.images.length, 1);
const slimHtml = api.questionHtml(slimImageQ, false, 0, null);
assert.ok(slimHtml.includes('data-plus-img-id="img_0001"'), 'marker-only stem must still render the image');
assert.ok(slimHtml.includes(PNG_A));

const legacyDupQ = api.normalizeQuestion({
  id: 'legacy_dup_q', type: 'single', question: `阅读图 ![同图](${PNG_A}) 选择`,
  options: [{ key: 'A', text: '甲' }, { key: 'B', text: '乙' }], answer: ['A'],
  images: [{ id: 'img_0001', dataUrl: PNG_A, localPath: PNG_A, sourceName: 'same.png', order: 1 }]
});
assert.ok(legacyDupQ.question.includes('[[SHIROHA_IMAGE:img_0001]]'), 'duplicated inline base64 should collapse into a marker');
assert.ok(!legacyDupQ.question.includes('data:image/'), 'legacy duplicated base64 must not persist in stem');
assert.equal(legacyDupQ.images.length, 1);
const legacyDupHtml = api.questionHtml(legacyDupQ, false, 0, null);
assert.equal((legacyDupHtml.match(/data-plus-img-id="img_0001"/g) || []).length, 1, 'collapsed marker must render exactly once');

const slimAgain = api.normalizeQuestion(slimImageQ);
assert.ok(slimAgain.question.includes('[[SHIROHA_IMAGE:img_0001]]'), 're-normalizing keeps the marker');
assert.ok(!slimAgain.question.includes('data:image/'), 're-normalizing stays single-copy');
assert.equal(slimAgain.images.length, 1);
const slimAgainHtml = api.questionHtml(slimAgain, false, 0, null);
assert.equal((slimAgainHtml.match(/data-plus-img-id="img_0001"/g) || []).length, 1, 're-normalized stem still renders the image once');

// 13. Pan bounds + persisted image prefs
assert.deepEqual(imgMod.panBoundsForLayout(1000, 800, 1000, 800, 1), { maxX: 16, maxY: 16 });
assert.deepEqual(imgMod.panBoundsForLayout(1000, 800, 1000, 800, 2), { maxX: 516, maxY: 416 });
assert.equal(imgMod.panBoundsForLayout(0, 0, 0, 0, 2).maxX, Infinity, 'missing measurements must not constrain panning');

(function testImagePrefsPersistence() {
  const prevStorage = globalThis.localStorage;
  const store = {};
  globalThis.localStorage = {
    getItem: k => (Object.prototype.hasOwnProperty.call(store, k) ? store[k] : null),
    setItem: (k, v) => { store[k] = String(v); },
    removeItem: k => { delete store[k]; }
  };
  try {
    imgMod.saveImagePrefs();
    const saved = JSON.parse(store['shiroha_plus_image_prefs_v1'] || '{}');
    assert.equal(typeof saved.whitePlate, 'boolean');
    assert.equal(typeof saved.inverted, 'boolean');
    assert.ok(['sticky', 'float', 'split'].includes(saved.mode), `mode pref must be persisted, got: ${saved.mode}`);
    imgMod.loadImagePrefs();
  } finally {
    if (prevStorage === undefined) delete globalThis.localStorage;
    else globalThis.localStorage = prevStorage;
  }
})();

// 14. Pin dock: zoom / invert / plate update in place without rebuilding the DOM
(function testPinDockIncrementalUpdate() {
  function makeClassList(initial) {
    const set = new Set(initial || []);
    return {
      add: n => set.add(n),
      remove: n => set.delete(n),
      contains: n => set.has(n),
      toggle: (n, force) => {
        const on = force === undefined ? !set.has(n) : !!force;
        if (on) set.add(n); else set.delete(n);
        return on;
      }
    };
  }
  function makeEl(tag, classes, attrs) {
    return {
      tagName: String(tag).toUpperCase(),
      style: {},
      className: '',
      textContent: '',
      innerHTML: '',
      hidden: false,
      attrs: Object.assign({}, attrs || {}),
      listeners: {},
      classList: makeClassList(classes),
      addEventListener(type, fn) { (this.listeners[type] = this.listeners[type] || []).push(fn); },
      emit(type, event) { (this.listeners[type] || []).forEach(fn => fn(event)); },
      setAttribute(k, v) { this.attrs[k] = String(v); },
      getAttribute(k) { return Object.prototype.hasOwnProperty.call(this.attrs, k) ? this.attrs[k] : null; },
      appendChild() {},
      remove() { this.removed = true; }
    };
  }
  const pinBtn = (act) => makeEl('button', ['plus-pin-btn'], { 'data-pin': act });
  const bodyEl = makeEl('div', ['plus-pin-body', 'is-white-plate']);
  const imgEl = makeEl('img', ['plus-pin-img', 'is-fit']);
  const zoomEl = makeEl('span', ['plus-pin-zoom']);
  const counterEl = makeEl('span', ['plus-pin-counter']);
  const invertBtn = pinBtn('invert');
  const plateBtn = pinBtn('plate');
  const collapseBtn = pinBtn('collapse');
  const btnMap = {
    '[data-pin="invert"]': invertBtn,
    '[data-pin="plate"]': plateBtn,
    '[data-pin="collapse"]': collapseBtn,
    '[data-pin="prev"]': pinBtn('prev'),
    '[data-pin="next"]': pinBtn('next')
  };

  let created = 0;
  const mount = { innerHTML: '', children: [], appendChild(child) { child.isConnected = true; this.children.push(child); } };
  const dock = makeEl('div', []);
  dock.querySelector = sel => {
    if (sel === '.plus-pin-head') return makeEl('div', ['plus-pin-head']);
    if (sel === '.plus-pin-body') return bodyEl;
    if (sel === '.plus-pin-img') return imgEl;
    if (sel === '.plus-pin-zoom') return zoomEl;
    if (sel === '.plus-pin-counter') return counterEl;
    return btnMap[sel] || null;
  };

  const card = makeEl('section', ['practice-card']);
  const body = makeEl('body', []);
  const prevDocument = globalThis.document;
  globalThis.document = {
    body,
    getElementById: id => (id === 'plus-img-pin-mount' ? mount : id === 'practice-card' ? card : null),
    querySelector: () => null,
    createElement: tag => {
      if (String(tag).toLowerCase() === 'div') { created += 1; return dock; }
      return makeEl(tag);
    }
  };

  try {
    const opened = imgMod.openPinDock(null, [{ src: PNG_A, alt: '流程图' }], 0);
    assert.equal(opened, true);
    assert.equal(created, 1, 'pin dock builds one DOM node');
    assert.equal(imgEl.src, PNG_A);
    assert.equal(zoomEl.textContent, '100%');
    assert.equal(invertBtn.attrs['aria-pressed'], 'false', 'invert toggle must expose aria-pressed');
    assert.equal(plateBtn.attrs['aria-pressed'], 'true', 'plate toggle must expose aria-pressed');
    assert.equal(collapseBtn.attrs['aria-expanded'], 'true', 'collapse button must expose aria-expanded');

    const click = (act) => dock.emit('click', { target: { closest: () => pinBtn(act) } });

    click('in');
    assert.equal(created, 1, 'zoom must NOT rebuild the dock DOM');
    assert.equal(zoomEl.textContent, '125%');
    assert.ok(imgEl.style.transform.includes('scale(1.25)'), `pin image should scale via transform, got: ${imgEl.style.transform}`);
    click('in');
    assert.equal(zoomEl.textContent, '150%');

    click('plate');
    assert.equal(created, 1);
    assert.equal(bodyEl.classList.contains('is-white-plate'), false);
    assert.equal(plateBtn.textContent, '深底');
    assert.equal(plateBtn.attrs['aria-pressed'], 'false');

    click('invert');
    assert.equal(created, 1);
    assert.equal(bodyEl.classList.contains('is-inverted'), true);
    assert.equal(invertBtn.classList.contains('is-active'), true);
    assert.equal(invertBtn.attrs['aria-pressed'], 'true');

    click('collapse');
    assert.equal(created, 1);
    assert.equal(dock.classList.contains('is-collapsed'), true);
    assert.equal(collapseBtn.textContent, '展开');
    assert.equal(collapseBtn.attrs['aria-expanded'], 'false');

    click('close');
    assert.equal(mount.innerHTML, '');
  } finally {
    if (prevDocument === undefined) delete globalThis.document;
    else globalThis.document = prevDocument;
  }
})();

console.log('Plus image markers, Phase 2 HTML paste, analysis isolation, storage meter, PTA E-R table blanks & demo bank passed');
