/* Shiroha Quiz+ Web Extension: PTA-style per-type progress overview & practice top type switcher */
(function (root, factory) {
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = api;
  }
  if (root && typeof root === 'object') {
    root.ShirohaPlus = root.ShirohaPlus || {};
    root.ShirohaPlus.typeProgress = api;
  }
})(typeof window !== 'undefined' ? window : (typeof globalThis !== 'undefined' ? globalThis : this), function () {
  'use strict';

  const TYPE_ORDER = ['single', 'multiple', 'judge', 'blank', 'short', 'cloze'];
  const TYPE_SHORT_LABEL = {
    all: '全部',
    single: '单选',
    multiple: '多选',
    judge: '判断',
    blank: '填空',
    short: '简答',
    cloze: '完形'
  };

  function escHtml(value) {
    return String(value == null ? '' : value)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function normalizeType(rawType) {
    const t = String(rawType || '').trim().toLowerCase();
    if (t === 'multi') return 'multiple';
    return TYPE_ORDER.includes(t) ? t : 'single';
  }

  function computeTypeProgress(items, seenSet, wrongKeySet, keyFn) {
    const list = Array.isArray(items) ? items : [];
    const seen = seenSet instanceof Set ? seenSet : new Set(seenSet || []);
    const wrong = wrongKeySet instanceof Set ? wrongKeySet : new Set(wrongKeySet || []);
    const getKey = typeof keyFn === 'function'
      ? keyFn
      : item => `${item?.bankId || ''}::${item?.question?.id || item?.id || ''}`;

    const buckets = new Map();
    TYPE_ORDER.forEach(t => buckets.set(t, { type: t, label: TYPE_SHORT_LABEL[t], total: 0, done: 0, wrongCount: 0 }));

    let totalAll = 0;
    let doneAll = 0;
    let wrongAll = 0;

    for (let i = 0; i < list.length; i++) {
      const item = list[i];
      const q = item && item.question ? item.question : item;
      const type = normalizeType(q && q.type);
      const key = getKey(item);
      const bucket = buckets.get(type);
      bucket.total++;
      totalAll++;
      if (seen.has(key)) {
        bucket.done++;
        doneAll++;
      }
      if (wrong.has(key)) {
        bucket.wrongCount++;
        wrongAll++;
      }
    }

    const types = [];
    for (const t of TYPE_ORDER) {
      const b = buckets.get(t);
      if (b.total > 0) {
        b.remaining = Math.max(0, b.total - b.done);
        b.percent = Math.round((b.done / b.total) * 100);
        types.push(b);
      }
    }

    return {
      all: {
        type: 'all',
        label: TYPE_SHORT_LABEL.all,
        total: totalAll,
        done: doneAll,
        remaining: Math.max(0, totalAll - doneAll),
        wrongCount: wrongAll,
        percent: totalAll > 0 ? Math.round((doneAll / totalAll) * 100) : 0
      },
      types
    };
  }

  function normalizeActiveType(activeType) {
    const t = String(activeType || 'all').trim().toLowerCase();
    if (t === 'multi') return 'multiple';
    return t || 'all';
  }

  function renderSetupGridHtml(summary, activeType) {
    if (!summary || !summary.all || summary.all.total === 0) return '';
    const active = normalizeActiveType(activeType);
    const cards = [summary.all, ...(summary.types || [])];

    const html = cards.map(entry => {
      const isSelected = active === entry.type;
      const wrongBadge = entry.wrongCount > 0
        ? `<span class="plus-type-wrong-badge">错 ${entry.wrongCount}</span>`
        : '';
      const pct = Math.max(0, Math.min(100, entry.percent || 0));
      return `<div class="plus-type-tile${isSelected ? ' is-selected' : ''}" data-plus-type-card="${escHtml(entry.type)}" role="button" tabindex="0" aria-pressed="${isSelected ? 'true' : 'false'}">`
        + `<div class="plus-type-tile-head"><b>${escHtml(entry.label)}</b>${wrongBadge}</div>`
        + `<div class="plus-type-tile-meta"><span>${entry.done} / ${entry.total}</span><span>${pct}%</span></div>`
        + `<div class="plus-type-bar"><i style="width:${pct}%"></i></div>`
        + `<div class="plus-type-tile-foot"><small>剩 ${entry.remaining}</small><button type="button" class="plus-type-go-btn" data-plus-type-start="${escHtml(entry.type)}" title="立即练习${escHtml(entry.label)}">开练</button></div>`
        + `</div>`;
    }).join('');

    return `<div class="plus-type-grid" aria-label="分题型练习进度">${html}</div>`;
  }

  function renderFocusSwitcherHtml(summary, activeType) {
    if (!summary || !Array.isArray(summary.types) || summary.types.length < 2) return '';
    const active = normalizeActiveType(activeType);
    const pills = [summary.all, ...summary.types];

    const html = pills.map(entry => {
      const isSelected = active === entry.type;
      return `<button type="button" class="plus-type-pill${isSelected ? ' is-selected' : ''}" data-plus-focus-type="${escHtml(entry.type)}" aria-pressed="${isSelected ? 'true' : 'false'}">`
        + `<span>${escHtml(entry.label)}</span><small>${entry.done}/${entry.total}</small>`
        + `</button>`;
    }).join('');

    return `<div class="plus-type-switcher" role="tablist" aria-label="快速切换题型">${html}</div>`;
  }

  return {
    TYPE_ORDER,
    TYPE_SHORT_LABEL,
    computeTypeProgress,
    renderSetupGridHtml,
    renderFocusSwitcherHtml
  };
});
