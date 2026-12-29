/* Shiroha Quiz+ Web Extension: Java code smart formatting, IDEA syntax highlighting & analysis in-place coloring */
(function (root, factory) {
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = api;
  }
  if (root && typeof root === 'object') {
    root.ShirohaPlus = root.ShirohaPlus || {};
    root.ShirohaPlus.code = api;
  }
})(typeof window !== 'undefined' ? window : (typeof globalThis !== 'undefined' ? globalThis : this), function () {
  'use strict';

  const KEYWORDS = new Set([
    'abstract', 'assert', 'boolean', 'break', 'byte', 'case', 'catch', 'char', 'class', 'const', 'continue',
    'default', 'do', 'double', 'else', 'enum', 'extends', 'final', 'finally', 'float', 'for', 'goto', 'if',
    'implements', 'import', 'instanceof', 'int', 'interface', 'long', 'native', 'new', 'package', 'private',
    'protected', 'public', 'return', 'short', 'static', 'strictfp', 'super', 'switch', 'synchronized', 'this',
    'throw', 'throws', 'transient', 'try', 'void', 'volatile', 'while', 'true', 'false', 'null', 'var'
  ]);

  const CONTROL_KEYWORDS = new Set(['if', 'for', 'while', 'switch', 'catch', 'synchronized']);
  const BINARY_OPS = new Set([
    '=', '==', '!=', '+', '-', '*', '/', '%', '<', '>', '<=', '>=', '&&', '||', '&', '|', '^',
    '+=', '-=', '*=', '/=', '%=', '&=', '|=', '^=', '<<', '>>', '>>>', '?', ':'
  ]);
  const MULTI_OPS = [
    '>>>=', '<<=', '>>=', '>>>', '...', '==', '!=', '<=', '>=', '&&', '||', '++', '--',
    '+=', '-=', '*=', '/=', '%=', '&=', '|=', '^=', '<<', '>>', '->', '::'
  ];
  const WORD_KINDS = new Set(['ID', 'NUM', 'STR', 'CHAR', 'TEXT']);
  const UNARY_PREFIX_PREV = new Set(['(', '[', '{', '=', ',', ':', '?', ';']);
  const KEEP_AFTER_CLOSE_BRACE = new Set(['else', 'catch', 'finally', 'while']);
  const TOP_LEVEL_BLANK_NEXT = new Set(['class', 'public', 'abstract', 'interface', 'final']);

  const START_PATTERNS = [
    /(?:(?:public|private|protected|abstract|final)\s+)*(?:class|interface)\s+[A-Za-z_$][\w$]*/g,
    /(?:(?:public|private|protected|abstract|final|static|synchronized)\s+)+[A-Za-z_$][\w$]*(?:\s*\[\s*\])*\s+[A-Za-z_$][\w$]*\s*\(/g,
    /(?:void|int|boolean|double|float|char|long|short|byte|String)\s+[A-Za-z_$][\w$]*\s*\([^)]*\)\s*\{/g,
    /import\s+(?:java|javax)\./g,
    /(?:int|long|short|byte|float|double|char|boolean|String|StringBuilder|StringBuffer|Object|var)\s*(?:\[\s*\]\s*)*[A-Za-z_$][\w$]*\s*(?:\[\s*\]\s*)*=/g,
    /(?:for|while|switch|if)\s*\(/g
  ];

  const COMMENT_END_RE = /[\s\n]+(?=\{|\}|System\.|public\s|private\s|class\s|int\s|String\s|final\s|if\s*\(|for\s*\(|while\s*\(|switch\s*\(|catch|try\b|return\b|\/\/|import\s)/;
  const EN_PROSE_SUFFIX_RE = /^(?:What|Which|How|Why|Select|Choose|The result|Please)\b/;
  const BLOCK_HEAD_KEYWORD_RE = /(class\s+\w|void\s+\w+\s*\(|if\s*\(|for\s*\(|while\s*\(|switch\s*\(|catch|try\s*\{|int\s+\w+\s*=)/;
  const TRAILING_CJK_PREFIXES = [
    '请问', '下面', '下列', '则', '已知', '上述', '以上', '这段', '程序输出', '最终', '用该', '执行', '以下'
  ];
  const NUMBER_LINE_PREFIX_RE = /(?:^|[\s。；])(\d+)\.\s*$/;
  const FENCE_OPEN_RE = /```([A-Za-z0-9_+#-]*)[ \t]*\n/g;
  const FENCE_LINE_RE = /^\s*(`{3,}|~{3,})\s*([A-Za-z0-9_+#-]*)\s*$/;
  const STRONG_STMT_HINTS = [
    'System.', 'public ', 'class ', 'int ', 'String ', 'boolean ', 'float ', 'char ', 'double ',
    'long ', 'short ', 'byte ', 'return ', 'void ', 'import ', 'i++', 'x++'
  ];
  const MAX_INLINE_STRING_LENGTH = 400;
  const COLLAPSE_THRESHOLD_LINES = 22;
  const COLLAPSE_PREVIEW_LINES = 20;

  const PREVIEW_SAMPLE_CODE = [
    'public class Hello {',
    '    @Override',
    '    public String toString() {',
    '        String msg = "Shiroha"; // 预览',
    '        return msg + 42;',
    '    }',
    '}'
  ].join('\n');

  function escHtml(value) {
    return String(value == null ? '' : value)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function isAsciiLetter(ch) {
    return !!ch && ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z'));
  }

  function isAsciiDigit(ch) {
    return !!ch && ch >= '0' && ch <= '9';
  }

  function isAsciiAlnum(ch) {
    return isAsciiLetter(ch) || isAsciiDigit(ch);
  }

  function isWhitespace(ch) {
    return !!ch && /\s/.test(ch);
  }

  function isInlineIdentStart(ch) {
    return isAsciiLetter(ch) || ch === '_' || ch === '$';
  }

  function isInlineIdentPart(ch) {
    return isInlineIdentStart(ch) || isAsciiDigit(ch);
  }

  function isAnnotationBoundary(text, at) {
    if (at <= 0) return true;
    const prev = text[at - 1];
    return isWhitespace(prev) || prev === '(' || prev === '（' || prev === '{';
  }

  function isCjkChar(ch) {
    if (!ch) return false;
    const code = ch.charCodeAt(0);
    return (code >= 0x4e00 && code <= 0x9fff) || '；。，：？！（）【】'.indexOf(ch) >= 0;
  }

  function isBoundaryBefore(text, pos) {
    if (pos <= 0) return true;
    const prev = text[pos - 1];
    if (isAsciiAlnum(prev) || '._$'.indexOf(prev) >= 0) return false;
    if (prev === ' ' || prev === '\t' || prev === '\n') {
      let j = pos - 1;
      while (j >= 0 && (text[j] === ' ' || text[j] === '\t' || text[j] === '\n')) j--;
      if (j < 0) return true;
      const c = text[j];
      return isCjkChar(c) || ':：;；?？。!！.\n({})])'.indexOf(c) >= 0;
    }
    return isCjkChar(prev) || ':：;；?？。!！.\n({})])'.indexOf(prev) >= 0;
  }

  function matchFenceLine(line) {
    const m = FENCE_LINE_RE.exec(line);
    if (!m) return null;
    return [m[1], m[2] || ''];
  }

  function findLineCommentEnd(text, slashIdx, lineHasNewline) {
    if (lineHasNewline) {
      const nl = text.indexOf('\n', slashIdx + 2);
      return nl >= 0 ? nl : text.length;
    }
    const rest = text.slice(slashIdx);
    const m = COMMENT_END_RE.exec(rest.slice(2));
    if (m) return slashIdx + 2 + m.index;
    const tail = rest.slice(2);
    let punct = -1;
    for (let k = 0; k < tail.length; k++) {
      if (tail[k] === '?' || tail[k] === '？' || tail[k] === '。') {
        punct = k;
        break;
      }
    }
    if (punct >= 0) {
      const absPunct = slashIdx + 2 + punct;
      if (absPunct + 1 < text.length && isWhitespace(text[absPunct + 1])) {
        return absPunct + 1;
      }
    }
    return text.length;
  }

  function prevNonSpace(text, i, start) {
    let j = i - 1;
    while (j >= start && isWhitespace(text[j])) j--;
    return j >= start ? text[j] : '\0';
  }

  function tokenize(src) {
    const tokens = [];
    const n = src.length;
    let i = 0;
    let spaceBefore = false;
    const hasNewline = src.indexOf('\n') >= 0;
    while (i < n) {
      const ch = src[i];
      if (isWhitespace(ch)) {
        spaceBefore = true;
        i++;
        continue;
      }
      const hadSpace = spaceBefore;
      spaceBefore = false;
      if (ch === '"') {
        let j = i + 1;
        while (j < n) {
          if (src[j] === '\\') { j += 2; continue; }
          if (src[j] === '"') { j++; break; }
          j++;
        }
        j = Math.min(j, n);
        tokens.push({ kind: 'STR', text: src.slice(i, j), spaceBefore: hadSpace });
        i = j;
      } else if (ch === "'") {
        let j = i + 1;
        while (j < n) {
          if (src[j] === '\\') { j += 2; continue; }
          if (src[j] === "'") { j++; break; }
          j++;
        }
        j = Math.min(j, n);
        tokens.push({ kind: 'CHAR', text: src.slice(i, j), spaceBefore: hadSpace });
        i = j;
      } else if (ch === '/' && i + 1 < n && src[i + 1] === '/') {
        const end = Math.min(Math.max(findLineCommentEnd(src, i, hasNewline), i + 2), n);
        tokens.push({ kind: 'COMMENT', text: src.slice(i, end).trim(), spaceBefore: hadSpace });
        i = end;
      } else if (ch === '/' && i + 1 < n && src[i + 1] === '*') {
        const close = src.indexOf('*/', i + 2);
        const end = close < 0 ? n : close + 2;
        tokens.push({ kind: 'COMMENT', text: src.slice(i, end), spaceBefore: hadSpace });
        i = end;
      } else if (isAsciiLetter(ch) || ch === '_' || ch === '$') {
        let j = i + 1;
        while (j < n && (isAsciiAlnum(src[j]) || src[j] === '_' || src[j] === '$')) j++;
        tokens.push({ kind: 'ID', text: src.slice(i, j), spaceBefore: hadSpace });
        i = j;
      } else if (isAsciiDigit(ch)) {
        let j = i + 1;
        while (j < n && (isAsciiAlnum(src[j]) || src[j] === '.')) {
          if (src[j] === '.' && (j + 1 >= n || !isAsciiDigit(src[j + 1]))) break;
          j++;
        }
        tokens.push({ kind: 'NUM', text: src.slice(i, j), spaceBefore: hadSpace });
        i = j;
      } else {
        let matched = null;
        for (let k = 0; k < MULTI_OPS.length; k++) {
          if (src.startsWith(MULTI_OPS[k], i)) {
            matched = MULTI_OPS[k];
            break;
          }
        }
        if (matched !== null) {
          tokens.push({ kind: 'OP', text: matched, spaceBefore: hadSpace });
          i += matched.length;
        } else {
          let kind = 'OP';
          if ('{}()[];,'.indexOf(ch) >= 0 || ch === '.') kind = 'PUNCT';
          else if (ch.charCodeAt(0) > 127 && '，；：（）。？！'.indexOf(ch) < 0) kind = 'TEXT';
          tokens.push({ kind, text: ch, spaceBefore: hadSpace });
          i++;
        }
      }
    }
    return tokens;
  }

  function needsSpace(prev2, prev, cur, ternaryContext, inLabel) {
    if (!prev) return false;
    const pk = prev.kind;
    const pv = prev.text;
    const ck = cur.kind;
    const cv = cur.text;

    if (pk === 'COMMENT' || ck === 'COMMENT') return true;
    if (cv === ';' || cv === ',' || cv === ')' || cv === ']' || cv === '.' || cv === '::') return false;
    if (pv === '(' || pv === '[' || pv === '::' || pv === '@') return false;
    if (pv === '.') return !!prev2 && prev2.kind === 'NUM' && (ck === 'ID' || ck === 'TEXT');

    if (cv === '(') return CONTROL_KEYWORDS.has(pv) || (pk === 'OP' && pv !== '++' && pv !== '--' && pv !== '!');
    if (cv === '[') return false;
    if (cv === '{') return pv !== '(' && pv !== '{';
    if (pv === '{') return false;
    if (pv === '}') return cv !== ';' && cv !== ',' && cv !== ')' && cv !== ']' && cv !== '.';

    if (cv === '++' || cv === '--') return false;
    if (pv === '++' || pv === '--') return ck === 'OP' && BINARY_OPS.has(cv);

    if (cv === '!') return pv === 'return' || pv === 'case';
    if (pv === '!') return false;

    if (cv === '-' || cv === '+') {
      if (pk === 'OP' || pv === '(' || pv === '[' || pv === '{' || pv === ',') return true;
    }
    if (pv === '-' || pv === '+') {
      const p2v = prev2 ? prev2.text : null;
      if (!prev2 || UNARY_PREFIX_PREV.has(p2v) || prev2.kind === 'OP') {
        return false;
      }
    }

    if (cv === ':') return !inLabel && ternaryContext;
    if (pv === ':') return true;

    if (ck === 'OP' && BINARY_OPS.has(cv)) return true;
    if (pk === 'OP' && BINARY_OPS.has(pv)) return true;
    if (pv === ',') return true;
    if (pv === ']' && (ck === 'ID' || ck === 'NUM')) return true;
    if (pv === ')' && ck === 'ID') return true;

    return WORD_KINDS.has(pk) && WORD_KINDS.has(ck);
  }

  function joinInline(tokens) {
    let out = '';
    let prev = null;
    let prev2 = null;
    for (let i = 0; i < tokens.length; i++) {
      const t = tokens[i];
      if (needsSpace(prev2, prev, t, false, true)) out += ' ';
      out += t.text;
      prev2 = prev;
      prev = t;
    }
    return out;
  }

  function keepsAfterClosingBraceOnSameLine(after) {
    if (after.text === ';' || after.text === ',' || after.text === ')' || after.text === ']' || after.text === '.') {
      return true;
    }
    return after.kind === 'ID' && KEEP_AFTER_CLOSE_BRACE.has(after.text);
  }

  function maybeInsertTopLevelBlankLine(outLines, indent, next) {
    if (indent === 0 && TOP_LEVEL_BLANK_NEXT.has(next.text)) {
      if (outLines.length > 0 && outLines[outLines.length - 1] !== '') outLines.push('');
    }
  }

  function lineHasKeywordBefore(tokens, index, keyword) {
    let j = index - 1;
    while (j >= 0 && j >= index - 16) {
      const tv = tokens[j].text;
      if (tv === ';' || tv === '{' || tv === '}') return false;
      if (tv === keyword) return true;
      j--;
    }
    return false;
  }

  function format(code) {
    if (!code || !String(code).trim()) return '';
    const tokens = tokenize(String(code));
    if (!tokens.length) return '';

    const n = tokens.length;
    const outLines = [];
    let line = '';
    let lastTok = null;
    let last2Tok = null;
    let lineQuestionMarks = 0;
    let indent = 0;
    let parenDepth = 0;
    const bstack = [];

    function caseExtra() {
      return bstack.some(b => b.isSwitch && b.caseActive) ? 1 : 0;
    }
    function curIndent() {
      return Math.max(0, indent + caseExtra());
    }
    function emitLine() {
      const txt = line.replace(/\s+$/, '');
      if (txt.length > 0) {
        outLines.push('    '.repeat(curIndent()) + txt);
      }
      line = '';
      lastTok = null;
      last2Tok = null;
      lineQuestionMarks = 0;
    }
    function appendTok(t) {
      if (needsSpace(last2Tok, lastTok, t, lineQuestionMarks > 0, false)) {
        line += ' ';
      }
      line += t.text;
      if (t.kind === 'OP' && t.text === '?') lineQuestionMarks++;
      last2Tok = lastTok;
      lastTok = t;
    }

    let i = 0;
    while (i < n) {
      const tok = tokens[i];
      const kind = tok.kind;
      const value = tok.text;
      const next = i + 1 < n ? tokens[i + 1] : null;

      if (value === '{' && next && next.text === '}') {
        appendTok(tok);
        line += '}';
        last2Tok = lastTok;
        lastTok = next;
        const after = i + 2 < n ? tokens[i + 2] : null;
        if (after && !keepsAfterClosingBraceOnSameLine(after)) {
          emitLine();
          maybeInsertTopLevelBlankLine(outLines, indent, after);
        }
        i += 2;
        continue;
      }

      if (value === '{') {
        const isSwitch = lineHasKeywordBefore(tokens, i, 'switch');
        appendTok(tok);
        emitLine();
        bstack.push({ isSwitch, caseActive: false });
        indent++;
        i++;
        continue;
      }

      if (value === '}') {
        emitLine();
        indent = Math.max(0, indent - 1);
        if (bstack.length) bstack.pop();
        line += '}';
        last2Tok = null;
        lastTok = tok;
        if (next && !keepsAfterClosingBraceOnSameLine(next)) {
          emitLine();
          maybeInsertTopLevelBlankLine(outLines, indent, next);
        }
        i++;
        continue;
      }

      if (value === ';') {
        const curTrim = line.replace(/^\s+/, '');
        const isPkgImport = curTrim.startsWith('import ') || curTrim.startsWith('package ');
        line += ';';
        last2Tok = lastTok;
        lastTok = tok;
        if (parenDepth === 0) {
          if (next && next.kind === 'COMMENT') {
            const combined = line.replace(/\s+$/, '') + ' ' + next.text.trim();
            outLines.push('    '.repeat(curIndent()) + combined);
            line = '';
            lastTok = null;
            last2Tok = null;
            lineQuestionMarks = 0;
            i += 2;
            continue;
          }
          emitLine();
          if (isPkgImport && next && next.text !== 'import' && outLines[outLines.length - 1] !== '') {
            outLines.push('');
          }
        } else {
          line += ' ';
          lastTok = null;
          last2Tok = null;
        }
        i++;
        continue;
      }

      if (kind === 'COMMENT') {
        appendTok(tok);
        emitLine();
        i++;
        continue;
      }

      if (kind === 'ID' && (value === 'case' || value === 'default') && !line.trim()) {
        let j = i + 1;
        let pd = 0;
        while (j < n) {
          const tv = tokens[j].text;
          if (tv === '(') pd++;
          else if (tv === ')') pd = Math.max(0, pd - 1);
          else if (tv === ':' && pd === 0) break;
          else if ((tv === ';' || tv === '{' || tv === '}') && pd === 0) break;
          j++;
        }
        if (j < n && tokens[j].text === ':') {
          const label = joinInline(tokens.slice(i, j + 1));
          outLines.push('    '.repeat(Math.max(0, indent)) + label);
          line = '';
          lastTok = null;
          last2Tok = null;
          lineQuestionMarks = 0;
          for (let k = bstack.length - 1; k >= 0; k--) {
            if (bstack[k].isSwitch) {
              bstack[k].caseActive = true;
              break;
            }
          }
          i = j + 1;
          continue;
        }
      }

      if (value === '(') parenDepth++;
      else if (value === ')') parenDepth = Math.max(0, parenDepth - 1);
      appendTok(tok);
      i++;
    }
    emitLine();

    const cleaned = [];
    for (let k = 0; k < outLines.length; k++) {
      const l = outLines[k];
      if (l === '' && (cleaned.length === 0 || cleaned[cleaned.length - 1] === '')) continue;
      cleaned.push(l);
    }
    return cleaned.join('\n').trim();
  }

  function stripNonLiteralWhitespace(source) {
    return tokenize(String(source || '')).map(t => (t.kind === 'COMMENT' ? t.text.trim() : t.text)).join('');
  }

  function scanCodeEnd(text, start, initialParen, initialBrace) {
    let i = start;
    const n = text.length;
    let parenDepth = initialParen || 0;
    let braceDepth = initialBrace || 0;
    const hasNl = text.indexOf('\n') >= 0;

    while (i < n) {
      const ch = text[i];
      if (ch === '"') {
        i++;
        while (i < n) {
          if (text[i] === '\\') { i += 2; continue; }
          if (text[i] === '"') { i++; break; }
          i++;
        }
        continue;
      }
      if (ch === "'") {
        i++;
        while (i < n) {
          if (text[i] === '\\') { i += 2; continue; }
          if (text[i] === "'") { i++; break; }
          i++;
        }
        continue;
      }
      if (ch === '/') {
        if (i + 1 < n && text[i + 1] === '*') {
          const close = text.indexOf('*/', i + 2);
          i = close < 0 ? n : close + 2;
          continue;
        }
        if (i + 1 < n && text[i + 1] === '/') {
          i = findLineCommentEnd(text, i, hasNl);
          continue;
        }
      }

      if (ch === '(') parenDepth++;
      else if (ch === ')') parenDepth = Math.max(0, parenDepth - 1);
      else if (ch === '{') braceDepth++;
      else if (ch === '}') {
        if (braceDepth === 0) return i;
        braceDepth--;
      }

      if (ch === '\n' && parenDepth === 0 && braceDepth === 0) {
        let jn = i + 1;
        while (jn < n && (text[jn] === ' ' || text[jn] === '\t')) jn++;
        if (jn < n && text[jn] === '\n') return i;
        if (jn < n && isCjkChar(text[jn])) return i;
      }

      if (parenDepth === 0 && braceDepth <= 1 && isCjkChar(ch)) {
        const prev = prevNonSpace(text, i, start);
        const tail = text.slice(i, Math.min(i + 18, n));
        if (prev === ';' || prev === '；' || prev === '}' || (braceDepth === 1 && prev === ')')) return i;
        if (TRAILING_CJK_PREFIXES.some(p => tail.startsWith(p))) return i;
      }
      if (parenDepth === 0 && braceDepth === 0 && isAsciiLetter(ch)) {
        const prev = prevNonSpace(text, i, start);
        if (prev === '}' || prev === ';') {
          if (EN_PROSE_SUFFIX_RE.test(text.slice(i))) return i;
        }
      }
      i++;
    }
    return n;
  }

  function isStrongCode(cand) {
    const c = String(cand || '').trim();
    if (c.length < 8) return false;
    const hasKwBlock = c.indexOf('{') >= 0 && c.indexOf('}') >= 0 && BLOCK_HEAD_KEYWORD_RE.test(c);
    const hasStmt = (c.indexOf(';') >= 0 || c.indexOf('；') >= 0) && STRONG_STMT_HINTS.some(h => c.indexOf(h) >= 0);
    return hasKwBlock || hasStmt;
  }

  function findCodeSpans(text) {
    const spans = [];
    const n = text.length;
    let searchFrom = 0;
    while (searchFrom < n) {
      let bestStart = -1;
      let bestEnd = -1;
      let pos = searchFrom;
      while (pos < n && bestStart < 0) {
        let earliest = null;
        for (let p = 0; p < START_PATTERNS.length; p++) {
          const re = START_PATTERNS[p];
          re.lastIndex = pos;
          const m = re.exec(text);
          if (!m) continue;
          if (!earliest || m.index < earliest.index) earliest = m;
        }
        if (!earliest) break;
        let s = earliest.index;
        if (!isBoundaryBefore(text, s)) {
          pos = s + 1;
          continue;
        }

        const backLimit = Math.max(0, Math.min(searchFrom, s - 90));
        const ls = text.lastIndexOf('//', s - 1);
        if (ls >= backLimit && ls >= searchFrom && ls < s) {
          const slice = text.slice(ls, s);
          if (slice.indexOf('\n') < 0 && slice.indexOf(';') < 0 && isBoundaryBefore(text, ls)) {
            if (slice.indexOf('{') >= 0 || slice.indexOf('声明') >= 0 || slice.indexOf('代码') >= 0 ||
              (slice.length < 35 && isCjkChar(text[ls + 2]) && s - ls < 30)) {
              s = ls;
            }
          }
        }

        const numMatch = NUMBER_LINE_PREFIX_RE.exec(text.slice(0, s));
        if (numMatch) {
          const groupStart = numMatch.index + numMatch[0].indexOf(numMatch[1]);
          if (isBoundaryBefore(text, groupStart)) s = groupStart;
        }

        let end = Math.min(scanCodeEnd(text, s), n);
        while (end > s && isWhitespace(text[end - 1])) end--;
        const cand = text.slice(s, end);
        if (isStrongCode(cand)) {
          bestStart = s;
          bestEnd = end;
        } else {
          pos = earliest.index + 1;
        }
      }
      if (bestStart < 0 || bestEnd <= bestStart) break;
      spans.push([bestStart, bestEnd]);
      searchFrom = bestEnd;
    }
    return spans;
  }

  function parsePlainSegment(text, autoDetect) {
    if (!autoDetect || !text.trim()) {
      return text.trim() ? [{ type: 'prose', text: text.trim() }] : [];
    }
    const spans = findCodeSpans(text);
    if (!spans.length) return [{ type: 'prose', text: text.trim() }];

    const out = [];
    let last = 0;
    for (let i = 0; i < spans.length; i++) {
      const [s, e] = spans[i];
      const pre = text.slice(last, s).trim();
      if (pre) out.push({ type: 'prose', text: pre });
      const code = text.slice(s, e).trim();
      if (code) out.push({ type: 'code', code: format(code), language: 'java' });
      last = e;
    }
    const post = text.slice(last).trim();
    if (post) out.push({ type: 'prose', text: post });
    return out;
  }

  function splitSegments(rawText, autoDetect = true) {
    const text = String(rawText || '').replace(/\r\n/g, '\n').replace(/\r/g, '\n');
    if (!text.trim()) return [];
    const result = [];
    let cursor = 0;
    while (cursor < text.length) {
      FENCE_OPEN_RE.lastIndex = cursor;
      const m = FENCE_OPEN_RE.exec(text);
      if (!m) break;
      if (m.index > cursor) {
        result.push(...parsePlainSegment(text.slice(cursor, m.index), autoDetect));
      }
      const contentStart = m.index + m[0].length;
      const closeIdx = text.indexOf('\n```', contentStart);
      const codeEnd = closeIdx >= 0 ? closeIdx : text.length;
      const nextCursor = closeIdx >= 0 ? closeIdx + 4 : text.length;
      const rawCode = text.slice(contentStart, codeEnd).trim();
      if (rawCode) {
        result.push({ type: 'code', code: format(rawCode), language: (m[1] || '').trim() || 'java' });
      }
      cursor = nextCursor;
    }
    if (cursor < text.length) {
      result.push(...parsePlainSegment(text.slice(cursor), autoDetect));
    }
    return result;
  }

  function splitAnalysisSegments(rawText) {
    const text = String(rawText || '').replace(/\r\n/g, '\n').replace(/\r/g, '\n');
    if (!text.trim()) return [];
    const lines = text.split('\n');
    const out = [];
    let prose = '';

    function flushProse() {
      const trimmed = prose.trim();
      if (trimmed) out.push({ type: 'prose', text: trimmed });
      prose = '';
    }

    let i = 0;
    while (i < lines.length) {
      const open = matchFenceLine(lines[i]);
      if (!open) {
        prose = prose ? prose + '\n' + lines[i] : lines[i];
        i++;
        continue;
      }
      flushProse();
      const fenceMarker = open[0];
      const language = open[1];
      i++;
      const codeLines = [];
      while (i < lines.length) {
        const close = matchFenceLine(lines[i]);
        if (close && !close[1] && close[0][0] === fenceMarker[0]) {
          i++;
          break;
        }
        codeLines.push(lines[i]);
        i++;
      }
      const code = codeLines.join('\n').replace(/^\n+|\n+$/g, '');
      if (code) {
        out.push({ type: 'code', code, language: language || 'java' });
      }
    }
    flushProse();
    return out;
  }

  function findInlineCodeHighlights(text) {
    const str = String(text || '');
    const spans = [];
    const n = str.length;
    let i = 0;
    while (i < n) {
      const ch = str[i];
      if (ch === '/' && i + 1 < n && str[i + 1] === '/') {
        const prev = i > 0 ? str[i - 1] : null;
        if (prev === null || isWhitespace(prev) || prev === '(' || prev === '（') {
          let end = str.indexOf('\n', i);
          if (end < 0) end = n;
          spans.push({ start: i, end, kind: 'COMMENT' });
          i = end;
        } else {
          i++;
        }
      } else if (ch === '/' && i + 1 < n && str[i + 1] === '*') {
        const close = str.indexOf('*/', i + 2);
        if (close >= 0) {
          spans.push({ start: i, end: close + 2, kind: 'COMMENT' });
          i = close + 2;
        } else {
          i++;
        }
      } else if (ch === '"') {
        let j = i + 1;
        while (j < n && str[j] !== '\n') {
          if (str[j] === '\\') { j += 2; continue; }
          if (str[j] === '"') break;
          j++;
        }
        if (j < n && str[j] === '"' && j - i <= MAX_INLINE_STRING_LENGTH) {
          spans.push({ start: i, end: j + 1, kind: 'STRING' });
          i = j + 1;
        } else {
          i++;
        }
      } else if (ch === "'") {
        let j = i + 1;
        if (j < n && str[j] === '\\') j += 2;
        else if (j < n) j++;
        if (j < n && str[j] === "'" && j - i <= 8) {
          spans.push({ start: i, end: j + 1, kind: 'CHAR' });
          i = j + 1;
        } else {
          i++;
        }
      } else if (ch === '@' && i + 1 < n && isInlineIdentStart(str[i + 1]) && isAnnotationBoundary(str, i)) {
        let j = i + 2;
        while (j < n && isInlineIdentPart(str[j])) j++;
        spans.push({ start: i, end: j, kind: 'ANNOTATION' });
        i = j;
      } else if (isInlineIdentStart(ch)) {
        let j = i + 1;
        while (j < n && isInlineIdentPart(str[j])) j++;
        const word = str.slice(i, j);
        if (KEYWORDS.has(word)) spans.push({ start: i, end: j, kind: 'KEYWORD' });
        i = j;
      } else {
        i++;
      }
    }
    return spans;
  }

  function highlightInlineSlice(text) {
    const spans = findInlineCodeHighlights(text);
    if (!spans.length) return escHtml(text).replace(/\n/g, '<br>');
    let out = '';
    let last = 0;
    for (let i = 0; i < spans.length; i++) {
      const s = spans[i];
      if (s.start > last) out += escHtml(text.slice(last, s.start)).replace(/\n/g, '<br>');
      const cls = s.kind === 'KEYWORD' ? 'plus-tok-kw'
        : s.kind === 'STRING' || s.kind === 'CHAR' ? 'plus-tok-str'
          : s.kind === 'COMMENT' ? 'plus-tok-cmt'
            : 'plus-tok-ann';
      out += `<span class="${cls}">${escHtml(text.slice(s.start, s.end)).replace(/\n/g, '<br>')}</span>`;
      last = s.end;
    }
    if (last < text.length) out += escHtml(text.slice(last)).replace(/\n/g, '<br>');
    return out;
  }

  function highlightCodeHtml(code) {
    const src = String(code || '');
    if (!src) return '';
    let out = '';
    const n = src.length;
    let i = 0;
    while (i < n) {
      const ch = src[i];
      if (ch === '/' && i + 1 < n && src[i + 1] === '/') {
        let end = src.indexOf('\n', i);
        if (end < 0) end = n;
        out += `<span class="plus-tok-cmt">${escHtml(src.slice(i, end))}</span>`;
        i = end;
      } else if (ch === '/' && i + 1 < n && src[i + 1] === '*') {
        const close = src.indexOf('*/', i + 2);
        const end = close < 0 ? n : close + 2;
        out += `<span class="plus-tok-cmt">${escHtml(src.slice(i, end))}</span>`;
        i = end;
      } else if (ch === '"') {
        let j = i + 1;
        while (j < n) {
          if (src[j] === '\\') { j += 2; continue; }
          if (src[j] === '"') { j++; break; }
          j++;
        }
        j = Math.min(j, n);
        out += `<span class="plus-tok-str">${escHtml(src.slice(i, j))}</span>`;
        i = j;
      } else if (ch === "'") {
        let j = i + 1;
        while (j < n) {
          if (src[j] === '\\') { j += 2; continue; }
          if (src[j] === "'") { j++; break; }
          j++;
        }
        j = Math.min(j, n);
        out += `<span class="plus-tok-str">${escHtml(src.slice(i, j))}</span>`;
        i = j;
      } else if (ch === '@' && i + 1 < n && isInlineIdentStart(src[i + 1])) {
        let j = i + 2;
        while (j < n && isInlineIdentPart(src[j])) j++;
        out += `<span class="plus-tok-ann">${escHtml(src.slice(i, j))}</span>`;
        i = j;
      } else if (isAsciiDigit(ch) && (i === 0 || !isInlineIdentPart(src[i - 1]))) {
        let j = i + 1;
        while (j < n && (isAsciiAlnum(src[j]) || (src[j] === '.' && j + 1 < n && isAsciiDigit(src[j + 1])))) j++;
        out += `<span class="plus-tok-num">${escHtml(src.slice(i, j))}</span>`;
        i = j;
      } else if (isInlineIdentStart(ch)) {
        let j = i + 1;
        while (j < n && isInlineIdentPart(src[j])) j++;
        const word = src.slice(i, j);
        if (KEYWORDS.has(word)) out += `<span class="plus-tok-kw">${escHtml(word)}</span>`;
        else out += escHtml(word);
        i = j;
      } else {
        out += escHtml(ch);
        i++;
      }
    }
    return out;
  }

  function renderProseWithInlineCode(text, extractFormulas, renderFormula) {
    const str = String(text || '');
    if (!str) return '';
    if (typeof extractFormulas !== 'function' || typeof renderFormula !== 'function') {
      return highlightInlineSlice(str);
    }
    const segments = extractFormulas(str) || [];
    if (!segments.length) return highlightInlineSlice(str);
    let out = '';
    let last = 0;
    for (let i = 0; i < segments.length; i++) {
      const seg = segments[i];
      if (!seg || seg.index < last) continue;
      if (seg.index > last) out += highlightInlineSlice(str.slice(last, seg.index));
      out += renderFormula(seg);
      last = seg.index + seg.raw.length;
    }
    if (last < str.length) out += highlightInlineSlice(str.slice(last));
    return out;
  }

  function renderCodeCardHtml(code, language, opts) {
    const lightweight = !!(opts && opts.lightweight);
    const langLabel = String(language || 'java').toUpperCase();
    const lines = String(code || '').split('\n');
    const totalLines = lines.length;
    const isCollapsible = !lightweight && totalLines > COLLAPSE_THRESHOLD_LINES;

    if (lightweight) {
      return `<div class="plus-code-card is-lightweight" data-language="${escHtml(language || 'java')}">` +
        `<div class="plus-code-header"><span class="plus-code-lang">${escHtml(langLabel)}</span>` +
        `<div class="plus-code-actions"><button type="button" class="plus-code-btn" data-plus-code-copy>复制</button></div></div>` +
        `<pre class="plus-code-pre"><code class="plus-code-full">${highlightCodeHtml(code)}</code></pre></div>`;
    }

    if (isCollapsible) {
      const preview = lines.slice(0, COLLAPSE_PREVIEW_LINES).join('\n');
      const remaining = totalLines - COLLAPSE_PREVIEW_LINES;
      return `<div class="plus-code-card" data-language="${escHtml(language || 'java')}" data-collapsed="true" data-remaining="${remaining}" data-total="${totalLines}">` +
        `<div class="plus-code-header"><span class="plus-code-lang">${escHtml(langLabel)}</span>` +
        `<div class="plus-code-actions">` +
        `<button type="button" class="plus-code-btn plus-code-wrap-btn" data-plus-code-wrap>自动换行</button>` +
        `<button type="button" class="plus-code-btn" data-plus-code-copy>复制</button>` +
        `</div></div>` +
        `<pre class="plus-code-pre"><code class="plus-code-preview">${highlightCodeHtml(preview)}</code><code class="plus-code-full" hidden>${highlightCodeHtml(code)}</code></pre>` +
        `<button type="button" class="plus-code-collapse-bar" data-plus-code-toggle>展开剩余 ${remaining} 行（共 ${totalLines} 行）</button>` +
        `</div>`;
    }

    return `<div class="plus-code-card" data-language="${escHtml(language || 'java')}">` +
      `<div class="plus-code-header"><span class="plus-code-lang">${escHtml(langLabel)}</span>` +
      `<div class="plus-code-actions">` +
      `<button type="button" class="plus-code-btn plus-code-wrap-btn" data-plus-code-wrap>自动换行</button>` +
      `<button type="button" class="plus-code-btn" data-plus-code-copy>复制</button>` +
      `</div></div>` +
      `<pre class="plus-code-pre"><code class="plus-code-full">${highlightCodeHtml(code)}</code></pre></div>`;
  }

  function renderRichText(rawText, opts) {
    const options = opts || {};
    if (options.enabled === false) return null;
    const text = String(rawText || '');
    if (!text) return '';
    const mode = options.mode || 'stem';
    const extractFormulas = options.extractFormulas;
    const renderFormula = options.renderFormula;

    if (mode === 'analysis') {
      const segs = splitAnalysisSegments(text);
      if (!segs.length) return '';
      return segs.map(seg => {
        if (seg.type === 'code') return renderCodeCardHtml(seg.code, seg.language, { lightweight: true });
        return renderProseWithInlineCode(seg.text, extractFormulas, renderFormula);
      }).join('<br>');
    }

    if (mode === 'option') {
      const segs = splitSegments(text, true);
      if (!segs.length) return '';
      if (segs.length === 1 && segs[0].type === 'code') {
        return `<span class="plus-code-option">${highlightCodeHtml(segs[0].code)}</span>`;
      }
      return segs.map(seg => {
        if (seg.type === 'code') return `<span class="plus-code-option">${highlightCodeHtml(seg.code)}</span>`;
        return renderProseWithInlineCode(seg.text, extractFormulas, renderFormula);
      }).join(' ');
    }

    const segs = splitSegments(text, true);
    if (!segs.length) return '';
    return segs.map((seg, idx) => {
      const prefix = idx > 0 && segs[idx - 1].type === 'prose' && seg.type === 'prose' ? '<br>' : '';
      if (seg.type === 'code') return renderCodeCardHtml(seg.code, seg.language, { lightweight: false });
      return prefix + renderProseWithInlineCode(seg.text, extractFormulas, renderFormula);
    }).join('');
  }

  function copyText(text) {
    if (typeof navigator !== 'undefined' && navigator.clipboard && navigator.clipboard.writeText) {
      return navigator.clipboard.writeText(text).catch(() => fallbackCopy(text));
    }
    fallbackCopy(text);
    return Promise.resolve();
  }

  function fallbackCopy(text) {
    if (typeof document === 'undefined') return;
    const ta = document.createElement('textarea');
    ta.value = text;
    ta.style.position = 'fixed';
    ta.style.left = '-9999px';
    document.body.appendChild(ta);
    ta.select();
    try { document.execCommand('copy'); } catch (_) {}
    document.body.removeChild(ta);
  }

  function syncOverflowButtons(scope) {
    if (typeof document === 'undefined') return;
    const rootEl = scope || document;
    const cards = rootEl.querySelectorAll ? rootEl.querySelectorAll('.plus-code-card:not(.is-lightweight)') : [];
    const list = rootEl.matches && rootEl.matches('.plus-code-card:not(.is-lightweight)') ? [rootEl] : Array.from(cards);
    list.forEach(card => {
      const pre = card.querySelector('.plus-code-pre');
      if (!pre || !card.isConnected) return;
      if (pre.clientWidth <= 0) return;
      const wasWrapped = card.classList.contains('is-wrapped');
      if (wasWrapped) card.classList.remove('is-wrapped');
      const overflowing = pre.scrollWidth > pre.clientWidth + 2;
      if (wasWrapped) card.classList.add('is-wrapped');
      card.classList.toggle('has-overflow', overflowing || wasWrapped);
    });
  }

  let interactionsBound = false;
  function bindInteractions() {
    if (interactionsBound || typeof document === 'undefined') return;
    interactionsBound = true;
    document.addEventListener('click', event => {
      const copyBtn = event.target.closest && event.target.closest('[data-plus-code-copy]');
      if (copyBtn) {
        event.preventDefault();
        event.stopPropagation();
        const card = copyBtn.closest('.plus-code-card');
        const fullEl = card && card.querySelector('.plus-code-full');
        const text = fullEl ? fullEl.textContent : '';
        copyText(text).then(() => {
          const prev = copyBtn.dataset.prevLabel || copyBtn.textContent;
          copyBtn.dataset.prevLabel = prev;
          copyBtn.textContent = '已复制';
          clearTimeout(copyBtn.__plusTimer);
          copyBtn.__plusTimer = setTimeout(() => { copyBtn.textContent = prev; }, 1400);
        });
        return;
      }
      const wrapBtn = event.target.closest && event.target.closest('[data-plus-code-wrap]');
      if (wrapBtn) {
        event.preventDefault();
        event.stopPropagation();
        const card = wrapBtn.closest('.plus-code-card');
        if (!card) return;
        const wrapped = card.classList.toggle('is-wrapped');
        wrapBtn.textContent = wrapped ? '横滑查看' : '自动换行';
        return;
      }
      const toggleBtn = event.target.closest && event.target.closest('[data-plus-code-toggle]');
      if (toggleBtn) {
        event.preventDefault();
        event.stopPropagation();
        const card = toggleBtn.closest('.plus-code-card');
        if (!card) return;
        const previewEl = card.querySelector('.plus-code-preview');
        const fullEl = card.querySelector('.plus-code-full');
        const collapsed = card.getAttribute('data-collapsed') === 'true';
        if (collapsed) {
          card.setAttribute('data-collapsed', 'false');
          if (previewEl) previewEl.hidden = true;
          if (fullEl) fullEl.hidden = false;
          toggleBtn.textContent = '收起代码';
        } else {
          card.setAttribute('data-collapsed', 'true');
          if (previewEl) previewEl.hidden = false;
          if (fullEl) fullEl.hidden = true;
          toggleBtn.textContent = `展开剩余 ${card.getAttribute('data-remaining')} 行（共 ${card.getAttribute('data-total')} 行）`;
        }
        syncOverflowButtons(card);
      }
    });
    if (typeof window !== 'undefined' && window.addEventListener) {
      let resizeRaf = 0;
      window.addEventListener('resize', () => {
        if (resizeRaf) cancelAnimationFrame(resizeRaf);
        resizeRaf = requestAnimationFrame(() => syncOverflowButtons(document));
      });
    }
  }

  function renderCodeSizePreview(container, sizePx) {
    if (!container) return;
    const size = Math.max(13, Math.min(21, Number(sizePx) || 15));
    container.innerHTML = `<pre class="plus-code-pre plus-code-preview-sample" style="font-size:${size}px"><code>${highlightCodeHtml(PREVIEW_SAMPLE_CODE)}</code></pre>`;
  }

  return {
    KEYWORDS,
    COLLAPSE_THRESHOLD_LINES,
    COLLAPSE_PREVIEW_LINES,
    PREVIEW_SAMPLE_CODE,
    escHtml,
    tokenize,
    format,
    stripNonLiteralWhitespace,
    splitSegments,
    splitAnalysisSegments,
    findInlineCodeHighlights,
    highlightCodeHtml,
    renderProseWithInlineCode,
    renderCodeCardHtml,
    renderRichText,
    syncOverflowButtons,
    bindInteractions,
    renderCodeSizePreview
  };
});
