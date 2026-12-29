const assert = require('node:assert/strict');
const codeMod = require('../plus/plus-code.js');

// 1. Flattened Java code detection & non-whitespace zero-mutation invariant
const flat = '阅读下面的代码：public class Demo { public static void main(String[] args) { int x = 10; if(x>0){System.out.println("ok");} } } 请问输出什么？';
const segs = codeMod.splitSegments(flat, true);
assert.equal(segs.length, 3);
assert.equal(segs[0].type, 'prose');
assert.equal(segs[1].type, 'code');
assert.equal(segs[2].type, 'prose');
assert.match(segs[1].code, /\n    public static void main/);

const buggy = 'public class D { public static void test() { int x = 10 System.out.println(x); } }';
const formattedBuggy = codeMod.format(buggy);
assert.equal(codeMod.stripNonLiteralWhitespace(formattedBuggy), codeMod.stripNonLiteralWhitespace(buggy));

// 2. Generics & HTML escaping safety
const genericHtml = codeMod.highlightCodeHtml('List<String> list = new ArrayList<>();');
assert.ok(genericHtml.includes('List&lt;String&gt;'));
assert.ok(!genericHtml.includes('List<String>'));

// 3. Explicit fenced code with indentation preserved in analysis mode
const analysisText = '接口方法默认 public abstract。\n```java\nint a = 1;    // keep   spaces\n    return a;\n```\n详见 https://docs.oracle.com';
const aSegs = codeMod.splitAnalysisSegments(analysisText);
assert.equal(aSegs.length, 3);
assert.equal(aSegs[0].type, 'prose');
assert.equal(aSegs[1].type, 'code');
assert.ok(aSegs[1].code.includes('int a = 1;    // keep   spaces'));
assert.ok(aSegs[1].code.includes('    return a;'));
assert.equal(aSegs[2].type, 'prose');

// 4. Inline highlights: keywords, strings, chars, annotations, comments; skip https:// & numbers
const sampleProse = '使用 public abstract 方法与 @Override，返回值 "hi" 和 \'a\'，共 100 次，参考 https://example.com // 尾注';
const spans = codeMod.findInlineCodeHighlights(sampleProse);
const kinds = spans.map(s => ({ text: sampleProse.slice(s.start, s.end), kind: s.kind }));
assert.ok(kinds.some(k => k.text === 'public' && k.kind === 'KEYWORD'));
assert.ok(kinds.some(k => k.text === 'abstract' && k.kind === 'KEYWORD'));
assert.ok(kinds.some(k => k.text === '@Override' && k.kind === 'ANNOTATION'));
assert.ok(kinds.some(k => k.text === '"hi"' && k.kind === 'STRING'));
assert.ok(kinds.some(k => k.text === "'a'" && k.kind === 'CHAR'));
assert.ok(kinds.some(k => k.text === '// 尾注' && k.kind === 'COMMENT'));
assert.ok(!kinds.some(k => k.text.includes('example.com')));
assert.ok(!kinds.some(k => k.text === '100'));

// 5. Long code (>22 lines) renders collapsible bar with 20-line preview & full hidden copy source
const longLines = Array.from({ length: 28 }, (_, i) => `int v${i} = ${i};`).join('\n');
const cardHtml = codeMod.renderCodeCardHtml(longLines, 'java', { lightweight: false });
assert.ok(cardHtml.includes('data-collapsed="true"'));
assert.ok(cardHtml.includes('plus-code-collapse-bar'));
assert.ok(cardHtml.includes('展开剩余 8 行（共 28 行）'));
assert.ok(cardHtml.includes('plus-code-wrap-btn'));

// 6. Lightweight analysis code card has no wrap button or collapse bar
const lightHtml = codeMod.renderCodeCardHtml(longLines, 'java', { lightweight: true });
assert.ok(lightHtml.includes('is-lightweight'));
assert.ok(!lightHtml.includes('plus-code-wrap-btn'));
assert.ok(!lightHtml.includes('plus-code-collapse-bar'));

// 7. Formula extraction preservation in prose
const mathHtml = codeMod.renderProseWithInlineCode(
  'public class 满足 $x + 1 = 2$',
  s => { const idx = s.indexOf('$'); return idx >= 0 ? [{ index: idx, raw: '$x + 1 = 2$' }] : []; },
  seg => `<math>${seg.raw}</math>`
);
assert.ok(mathHtml.includes('<span class="plus-tok-kw">public</span>'));
assert.ok(mathHtml.includes('<math>$x + 1 = 2$</math>'));

console.log('Plus code formatter, highlighter & analysis inline coloring tests passed');
