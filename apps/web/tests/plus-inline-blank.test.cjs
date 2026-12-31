const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const codeMod = require('../plus/plus-code.js');
const inlineMod = require('../plus/plus-inline-blank.js');
const typeMod = require('../plus/plus-type-progress.js');
const uxMod = require('../plus/plus-ux.js');
const wb = require('../plus/plus-wrongbook.js');
const anki = require('../plus/plus-anki.js');
const owMod = require('../plus/plus-overwrite.js');

// 1. Single & multi-blank placeholder detection
const singleQ = { id: 'b1', type: 'blank', question: '一小时有 ____ 分钟。', answer: ['60'] };
const singleRes = inlineMod.analyzeInlineBlanks(singleQ);
assert.equal(singleRes.eligible, true);
assert.equal(singleRes.isMulti, false);
assert.equal(singleRes.blankCount, 1);
assert.ok(singleRes.sentinelText.includes('__SHIROHA_INLINE_BLANK_0__'));

const multiQ = {
  id: 'b2',
  type: 'blank',
  question: '在 Java 中，入口方法是（  ），输出换行使用____。',
  blankAnswers: [['main'], ['System.out.println', 'println']]
};
const multiRes = inlineMod.analyzeInlineBlanks(multiQ);
assert.equal(multiRes.eligible, true);
assert.equal(multiRes.isMulti, true);
assert.equal(multiRes.blankCount, 2);
assert.ok(multiRes.sentinelText.includes('__SHIROHA_INLINE_BLANK_0__'));
assert.ok(multiRes.sentinelText.includes('__SHIROHA_INLINE_BLANK_1__'));

// 2. Code function calls like main() / toString() must NOT be misclassified as blanks
const codeQ = {
  id: 'b3',
  type: 'blank',
  question: '补全代码：public class A { public static void main(String[] args) { String s = getName(); ____; } }',
  answer: ['System.out.println(s)']
};
const codeRes = inlineMod.analyzeInlineBlanks(codeQ);
assert.equal(codeRes.eligible, true);
assert.equal(codeRes.blankCount, 1);
assert.ok(codeRes.sentinelText.includes('getName()'));
assert.ok(codeRes.sentinelText.includes('__SHIROHA_INLINE_BLANK_0__'));

// Verify sentinel survives plus-code.js formatting & syntax highlighting untouched!
const codeHtml = codeMod.renderRichText(codeRes.sentinelText, { mode: 'stem', enabled: true });
assert.ok(codeHtml.includes('plus-code-card'));
assert.ok(codeHtml.includes('__SHIROHA_INLINE_BLANK_0__'));
const injectedCode = inlineMod.injectInlineInputs(codeHtml, { q: codeQ, blankCount: 1, isMulti: false });
assert.ok(!injectedCode.includes('__SHIROHA_INLINE_BLANK_0__'));
assert.ok(injectedCode.includes('plus-inline-blank-input'));
assert.ok(injectedCode.includes('text-answer'));

// 3. Multi-blank injects both multi-blank-answer-input-v58914 & data-blank-index-v58914
const multiHtml = inlineMod.injectInlineInputs(multiRes.sentinelText, { q: multiQ, blankCount: 2, isMulti: true });
assert.ok(multiHtml.includes('multi-blank-answer-input-v58914'));
assert.ok(multiHtml.includes('data-blank-index-v58914="0"'));
assert.ok(multiHtml.includes('data-blank-index-v58914="1"'));

// 4. Recite flashcard mask renders ? pill
const maskedHtml = inlineMod.injectInlineInputs(singleRes.sentinelText, {
  q: singleQ, blankCount: 1, isMulti: false, reciteMask: true, revealed: false
});
assert.ok(maskedHtml.includes('plus-inline-blank-pill is-masked'));
assert.ok(!maskedHtml.includes('<input'));

// 5. Fallback safety: mismatched count or LaTeX formula containing placeholder
const mismatchQ = { id: 'b4', type: 'blank', question: '这里有 ____ 和 ____', blankAnswers: [['only-one']] };
assert.equal(inlineMod.analyzeInlineBlanks(mismatchQ).eligible, false);

const latexQ = { id: 'b5', type: 'blank', question: '求 $f(x) = \\text{____}$ 的值', answer: ['1'] };
assert.equal(inlineMod.analyzeInlineBlanks(latexQ).eligible, false);

const nonBlankQ = { id: 's1', type: 'single', question: '请选择 ____ 项', answer: ['A'] };
assert.equal(inlineMod.analyzeInlineBlanks(nonBlankQ).eligible, false);

// 6. Blank evaluation & width calculation
assert.equal(inlineMod.evaluateBlank(['System.out.println', 'println'], '  PRINTLN  '), true);
assert.equal(inlineMod.evaluateBlank(['A,B'], 'A, B'), true);
assert.equal(inlineMod.evaluateBlank(['A,B'], 'A，B'), true);
assert.equal(inlineMod.evaluateBlank(['A,B'], 'A , B'), true);
assert.equal(inlineMod.evaluateBlank(['60'], '61'), false);
assert.equal(inlineMod.evaluateBlank(['60'], '   '), false);
assert.ok(inlineMod.calcInputWidthCh('hello', '填写答案') >= 6);
assert.ok(inlineMod.calcInputWidthCh('这是一个非常非常非常非常非常非常非常非常非常非常长的答案内容', '') <= 28);

// 6b. Image tokens containing ___ or () must not be miscounted as blank placeholders
const imgMarkerBlankQ = {
  id: 'b_img1',
  type: 'blank',
  question: '如图：\n[[SHIROHA_IMAGE:img___01]]\n![图1(___)](data:image/png;base64,AAAA)\n请填写：____。',
  answer: ['主码']
};
const imgMarkerRes = inlineMod.analyzeInlineBlanks(imgMarkerBlankQ);
assert.equal(imgMarkerRes.eligible, true);
assert.equal(imgMarkerRes.blankCount, 1);
assert.ok(imgMarkerRes.sentinelText.includes('[[SHIROHA_IMAGE:img___01]]'));
assert.ok(imgMarkerRes.sentinelText.includes('![图1(___)](data:image/png;base64,AAAA)'));
assert.ok(imgMarkerRes.sentinelText.includes('__SHIROHA_INLINE_BLANK_0__'));

// 7. VM smoke test through app.js questionHtml
const source = fs.readFileSync(path.join(__dirname, '..', 'app.js'), 'utf8');
const testSource = source.replace(/\ninit\(\);\s*\n\}\)\(\);/, `
globalThis.api = { questionHtml, state };
})();`);
assert.notEqual(source, testSource);
const windowObj = {
  ShirohaPlus: {
    code: codeMod,
    inlineBlank: inlineMod,
    typeProgress: typeMod,
    ux: uxMod,
    wrongbook: wb,
    anki,
    overwrite: owMod
  }
};
const context = {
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
vm.createContext(context);
vm.runInContext(testSource, context);

const renderedInline = context.api.questionHtml(codeQ, false, 0, null);
assert.ok(renderedInline.includes('plus-inline-blank-input'));
assert.ok(renderedInline.includes('plus-code-card'));
assert.ok(!renderedInline.includes('answer-input-wrap'));

const renderedFallback = context.api.questionHtml(mismatchQ, false, 0, null);
assert.ok(!renderedFallback.includes('plus-inline-blank-input'));
assert.ok(renderedFallback.includes('multi-blank-answer-list-v58914'));

const renderedReciteMasked = context.api.questionHtml(singleQ, false, 0, null, { reciteMask: true, revealed: false });
assert.ok(renderedReciteMasked.includes('plus-inline-blank-pill is-masked'));

console.log('Plus inline blank & app.js VM integration tests passed');
