/* Shiroha Quiz+ Web Extension: Inline blank inputs inside question stems & code blocks */
(function (root, factory) {
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = api;
  }
  if (root && typeof root === 'object') {
    root.ShirohaPlus = root.ShirohaPlus || {};
    root.ShirohaPlus.inlineBlank = api;
  }
})(typeof window !== 'undefined' ? window : (typeof globalThis !== 'undefined' ? globalThis : this), function () {
  'use strict';

  const SENTINEL_PREFIX = '__SHIROHA_INLINE_BLANK_';
  const SENTINEL_SUFFIX = '__';
  const SENTINEL_RE = /__SHIROHA_INLINE_BLANK_(\d+)__/g;

  function escHtml(value) {
    return String(value == null ? '' : value)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function normalizeBlankText(value) {
    let text = String(value == null ? '' : value);
    try {
      text = text.normalize('NFKC');
    } catch (_) {}
    text = text.replace(/[，；：（）。！？]/g, char => ({
      '，': ',',
      '；': ';',
      '：': ':',
      '（': '(',
      '）': ')',
      '。': '.',
      '！': '!',
      '？': '?'
    })[char] || char);
    return text
      .trim()
      .replace(/[\u3000\s]+/g, '')
      .toLowerCase()
      .replace(/^[.,;:!?，。；：！？、]+|[.,;:!?，。；：！？、]+$/g, '');
  }

  function normalizeBlankGroups(q) {
    if (Array.isArray(q && q.blankAnswers) && q.blankAnswers.length > 0) {
      return q.blankAnswers.map(group => {
        if (Array.isArray(group)) {
          return group.map(v => String(v == null ? '' : v).trim()).filter(Boolean);
        }
        const s = String(group == null ? '' : group).trim();
        return s ? [s] : [];
      });
    }
    const ans = Array.isArray(q && q.answer) ? q.answer : (q && q.answer != null ? [q.answer] : []);
    const expanded = ans
      .flatMap(v => String(v == null ? '' : v).split('||'))
      .map(v => v.trim())
      .filter(Boolean);
    return [expanded];
  }

  function isFunctionCallParen(text, startIndex) {
    if (startIndex <= 0) return false;
    let i = startIndex - 1;
    // Skip optional spaces between identifier and "("? Usually `foo()` has no space;
    // only treat immediately attached ASCII identifier/digit/]/)/$ as a call/empty param list.
    const ch = text[i];
    return /[A-Za-z0-9_$\]\)]/.test(ch);
  }

  function collectFormulaRanges(text) {
    const ranges = [];
    const patterns = [
      /\$\$[\s\S]*?\$\$/g,
      /\\\[[\s\S]*?\\\]/g,
      /\\\([\s\S]*?\\\)/g,
      /(?<!\\)\$(?!\$)(?:\\.|[^$\\\n])+?(?<!\\)\$/g
    ];
    for (const re of patterns) {
      let m;
      while ((m = re.exec(text))) {
        ranges.push([m.index, m.index + m[0].length]);
      }
    }
    return ranges;
  }

  function collectImageRanges(text) {
    const imgMod = (typeof window !== 'undefined' && window.ShirohaPlus && window.ShirohaPlus.image)
      || (typeof globalThis !== 'undefined' && globalThis.ShirohaPlus && globalThis.ShirohaPlus.image)
      || null;
    if (imgMod && typeof imgMod.collectImageTokenRanges === 'function') {
      return imgMod.collectImageTokenRanges(text);
    }
    const ranges = [];
    const patterns = [
      /\[\[\s*SHIROHA_IMAGE\s*:\s*[A-Za-z0-9_-]{1,64}\s*\]\]/gi,
      /!\[[^\]]{0,120}\]\(data:image\/(?:png|jpeg|jpg|gif|webp|bmp);base64,[^)]+\)/gi,
      /\[\[DOCX_IMAGE_\d+\]\]/gi
    ];
    for (const re of patterns) {
      let m;
      while ((m = re.exec(text))) {
        ranges.push([m.index, m.index + m[0].length]);
      }
    }
    return ranges;
  }

  function inRanges(start, end, ranges) {
    for (let i = 0; i < ranges.length; i++) {
      const r = ranges[i];
      if (start < r[1] && end > r[0]) return true;
    }
    return false;
  }

  function analyzeInlineBlanks(question) {
    const q = question || {};
    const type = String(q.type || '').trim().toLowerCase();
    const isBlank = type === 'blank' || type === 'fill' || type === 'fill_blank' || type === 'fillblank';
    const isMulti = isBlank && Array.isArray(q.blankAnswers) && q.blankAnswers.length > 0;
    const expectedCount = isMulti ? q.blankAnswers.length : 1;

    if (!isBlank) {
      return { eligible: false, isMulti: false, blankCount: 0, matches: [], sentinelText: '' };
    }

    const raw = String(q.question || '');
    if (!raw) {
      return { eligible: false, isMulti, blankCount: expectedCount, matches: [], sentinelText: '' };
    }

    const formulaRanges = collectFormulaRanges(raw);
    const imageRanges = collectImageRanges(raw);
    const placeholderRe = /_{3,}|（\s*）|\(\s*\)/g;
    const matches = [];
    let m;
    while ((m = placeholderRe.exec(raw))) {
      const start = m.index;
      const end = start + m[0].length;
      // Ignore placeholders inside image markers / inline image alt or data URIs
      if (inRanges(start, end, imageRanges)) {
        continue;
      }
      // Do not treat code calls like main(), foo(), arr[0]() as fill-in blanks
      if (m[0][0] === '(' && isFunctionCallParen(raw, start)) {
        continue;
      }
      // If any explicit placeholder sits inside a LaTeX formula segment, bail out safely
      if (inRanges(start, end, formulaRanges)) {
        return { eligible: false, isMulti, blankCount: expectedCount, matches: [], sentinelText: '' };
      }
      matches.push({ start, end, raw: m[0] });
    }

    if (matches.length !== expectedCount) {
      return { eligible: false, isMulti, blankCount: expectedCount, matches: [], sentinelText: '' };
    }

    let sentinelText = '';
    let cursor = 0;
    for (let i = 0; i < matches.length; i++) {
      sentinelText += raw.slice(cursor, matches[i].start);
      sentinelText += `${SENTINEL_PREFIX}${i}${SENTINEL_SUFFIX}`;
      cursor = matches[i].end;
    }
    sentinelText += raw.slice(cursor);

    return {
      eligible: true,
      isMulti,
      blankCount: expectedCount,
      matches,
      sentinelText
    };
  }

  function injectInlineInputs(renderedHtml, options) {
    const opts = options || {};
    const q = opts.q || {};
    const isMulti = !!opts.isMulti;
    const reciteMask = !!opts.reciteMask;
    const revealed = !!opts.revealed;
    const qid = escHtml(q.id || '');
    const blankCount = Number(opts.blankCount || 1);

    return String(renderedHtml || '').replace(SENTINEL_RE, (full, idxStr) => {
      const idx = Number(idxStr);
      if (!Number.isInteger(idx) || idx < 0 || idx >= blankCount) return full;

      if (reciteMask && !revealed) {
        return `<span class="plus-inline-blank-pill is-masked" data-inline-blank-index="${idx}" role="button" tabindex="0" title="点击翻面查看答案" aria-label="第${idx + 1}空已遮罩，点击翻面">?</span>`;
      }

      const cls = `plus-inline-blank-input text-answer${isMulti ? ' multi-blank-answer-input-v58914' : ''}`;
      const label = blankCount > 1 ? `第${idx + 1}空` : '填写答案';
      return `<span class="plus-inline-blank-wrap" data-inline-blank-wrap="${idx}"><input type="text" class="${cls}" data-qid="${qid}" data-blank-index-v58914="${idx}" data-inline-blank-index="${idx}" autocomplete="off" autocorrect="off" autocapitalize="off" spellcheck="false" placeholder="${label}" aria-label="${label}" /></span>`;
    });
  }

  function calcInputWidthCh(text, placeholder) {
    const s = String(text != null ? text : '');
    const measure = s.length > 0 ? s : String(placeholder || '');
    let units = 0;
    for (let i = 0; i < measure.length; i++) {
      units += measure.charCodeAt(i) > 127 ? 1.85 : 1.05;
    }
    const ch = Math.ceil(units + 2);
    return Math.max(6, Math.min(28, ch));
  }

  function syncInputWidth(input) {
    if (!input || !input.style) return;
    const widthCh = calcInputWidthCh(input.value, input.placeholder);
    input.style.width = `${widthCh}ch`;
  }

  function queryInputs(root) {
    const container = typeof root === 'string'
      ? (typeof document !== 'undefined' ? document.querySelector(root) : null)
      : root;
    if (!container || !container.querySelectorAll) return [];
    return [...container.querySelectorAll('.plus-inline-blank-input')];
  }

  function bindInlineBlankInteractions(root, options) {
    const opts = options || {};
    const container = typeof root === 'string'
      ? (typeof document !== 'undefined' ? document.querySelector(root) : null)
      : root;
    if (!container) return;

    const inputs = queryInputs(container);
    inputs.forEach((input, idx) => {
      syncInputWidth(input);
      if (input.dataset.plusInlineBound === '1') return;
      input.dataset.plusInlineBound = '1';

      input.addEventListener('input', () => {
        syncInputWidth(input);
        if (typeof opts.onChange === 'function') opts.onChange(input, idx);
      });

      input.addEventListener('keydown', event => {
        if (event.isComposing) return;
        if (event.key === 'Enter') {
          event.preventDefault();
          const currentInputs = queryInputs(container).filter(el => !el.disabled);
          const pos = currentInputs.indexOf(input);
          if (pos >= 0 && pos < currentInputs.length - 1) {
            currentInputs[pos + 1].focus();
            if (typeof currentInputs[pos + 1].select === 'function') {
              currentInputs[pos + 1].select();
            }
          } else if (typeof opts.onSubmitLast === 'function' && !input.disabled) {
            opts.onSubmitLast(input, idx);
          }
        }
      });
    });

    if (typeof opts.onMaskClick === 'function') {
      const pills = [...container.querySelectorAll('.plus-inline-blank-pill.is-masked')];
      pills.forEach(pill => {
        if (pill.dataset.plusMaskBound === '1') return;
        pill.dataset.plusMaskBound = '1';
        pill.addEventListener('click', () => opts.onMaskClick(pill));
        pill.addEventListener('keydown', event => {
          if (event.key === 'Enter' || event.key === ' ') {
            event.preventDefault();
            opts.onMaskClick(pill);
          }
        });
      });
    }
  }

  function evaluateBlank(acceptedList, userValue) {
    const actual = normalizeBlankText(userValue);
    if (!actual) return false;
    return (acceptedList || []).some(item => normalizeBlankText(item) === actual);
  }

  function gradeInlineBlanks(root, q, chosen, options) {
    const opts = options || {};
    const container = typeof root === 'string'
      ? (typeof document !== 'undefined' ? document.querySelector(root) : null)
      : root;
    if (!container) return [];

    const wraps = [...container.querySelectorAll('.plus-inline-blank-wrap')];
    if (!wraps.length) return [];

    const groups = normalizeBlankGroups(q);
    const values = Array.isArray(chosen) ? chosen : [];
    const results = [];

    wraps.forEach((wrap, idx) => {
      const input = wrap.querySelector('.plus-inline-blank-input');
      const accepted = groups[idx] || [];
      const userVal = values[idx] != null ? String(values[idx]) : (input ? String(input.value || '') : '');
      const ok = !opts.revealed && !opts.isRecite && evaluateBlank(accepted, userVal);

      wrap.classList.remove('is-correct', 'is-wrong', 'is-revealed');
      const oldBadge = wrap.querySelector('.plus-inline-blank-ans');
      if (oldBadge) oldBadge.remove();

      if (opts.isRecite && opts.revealed) {
        wrap.classList.add('is-revealed');
        if (input) {
          input.value = accepted[0] || '';
          input.disabled = true;
          syncInputWidth(input);
        }
        results.push({ index: idx, status: 'revealed', accepted, userVal });
        return;
      }

      if (opts.revealed) {
        wrap.classList.add('is-revealed');
        if (input) {
          input.disabled = true;
          syncInputWidth(input);
        }
        if (accepted.length > 0 && typeof document !== 'undefined') {
          const badge = document.createElement('span');
          badge.className = 'plus-inline-blank-ans';
          badge.textContent = accepted.join(' / ');
          wrap.appendChild(badge);
        }
        results.push({ index: idx, status: 'revealed', accepted, userVal });
        return;
      }

      if (ok) {
        wrap.classList.add('is-correct');
        if (input) {
          input.disabled = true;
          syncInputWidth(input);
        }
        results.push({ index: idx, status: 'correct', accepted, userVal });
      } else {
        wrap.classList.add('is-wrong');
        if (input) {
          input.disabled = true;
          syncInputWidth(input);
        }
        if (accepted.length > 0 && typeof document !== 'undefined') {
          const badge = document.createElement('span');
          badge.className = 'plus-inline-blank-ans';
          badge.textContent = `正确答案：${accepted.join(' / ')}`;
          wrap.appendChild(badge);
        }
        results.push({ index: idx, status: 'wrong', accepted, userVal });
      }
    });

    return results;
  }

  return {
    SENTINEL_PREFIX,
    SENTINEL_SUFFIX,
    analyzeInlineBlanks,
    injectInlineInputs,
    calcInputWidthCh,
    syncInputWidth,
    bindInlineBlankInteractions,
    normalizeBlankText,
    normalizeBlankGroups,
    evaluateBlank,
    gradeInlineBlanks
  };
});
