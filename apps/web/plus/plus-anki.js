/* Shiroha Quiz+ Web Extension: Anki-style flashcard mask & 3-tier self-rating for recite mode */
(function (root, factory) {
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = api;
  }
  if (root && typeof root === 'object') {
    root.ShirohaPlus = root.ShirohaPlus || {};
    root.ShirohaPlus.anki = api;
  }
})(typeof window !== 'undefined' ? window : (typeof globalThis !== 'undefined' ? globalThis : this), function () {
  'use strict';

  const RATINGS = {
    FORGOT: { key: 'FORGOT', label: '未记住', hotkey: '1', statusText: '已记入错题本（未掌握）' },
    HARD: { key: 'HARD', label: '模糊', hotkey: '2', statusText: '已标记为复习中（12 小时后再巩固）' },
    EASY: { key: 'EASY', label: '已记住', hotkey: '3', statusText: '已记录本次记住' }
  };

  function isFlashcardMaskEnabled(state) {
    return state?.settings?.webStudy?.reciteFlashcardMask !== false;
  }

  function setFlashcardMaskEnabled(state, enabled) {
    if (!state) return;
    if (!state.settings || typeof state.settings !== 'object') state.settings = {};
    if (!state.settings.webStudy || typeof state.settings.webStudy !== 'object') state.settings.webStudy = {};
    state.settings.webStudy.reciteFlashcardMask = !!enabled;
  }

  function ensureEntry(question, bankId, nowTs, iso) {
    return {
      id: question.id,
      reviewed: true,
      wrongCount: 1,
      rightCount: 0,
      reviewRightCount: 0,
      streakCorrectCount: 0,
      lastWrongAt: iso,
      lastCorrectAt: '',
      lastReviewedAt: iso,
      nextReviewAt: iso,
      reviewLevel: 0,
      lastAnswer: [],
      source: '闪卡背题',
      timestamp: nowTs,
      status: '未掌握'
    };
  }

  function recordFlashcardRating(opts) {
    const rating = String(opts?.rating || '').toUpperCase();
    const meta = RATINGS[rating];
    if (!meta || !opts?.question?.id || !opts?.bankId) return null;
    const nowTs = Number.isFinite(opts.nowTs) ? opts.nowTs : Date.now();
    const iso = new Date(nowTs).toISOString();
    const { question, bankId, getWrongEntries, setWrongEntries, markRight } = opts;

    if (rating === 'FORGOT') {
      const arr = getWrongEntries(bankId).slice();
      const idx = arr.findIndex(x => x.id === question.id);
      if (idx >= 0) {
        const cur = arr[idx];
        arr[idx] = {
          ...cur,
          wrongCount: Number(cur.wrongCount || 0) + 1,
          rightCount: 0,
          reviewRightCount: 0,
          streakCorrectCount: 0,
          reviewLevel: 0,
          status: '未掌握',
          lastWrongAt: iso,
          lastReviewedAt: iso,
          nextReviewAt: iso,
          timestamp: nowTs,
          reviewed: true
        };
      } else {
        arr.unshift(ensureEntry(question, bankId, nowTs, iso));
      }
      setWrongEntries(arr, bankId);
      return { rating, label: meta.label, statusText: meta.statusText };
    }

    if (rating === 'HARD') {
      const arr = getWrongEntries(bankId).slice();
      const nextAt = new Date(nowTs + 12 * 3600000).toISOString();
      const idx = arr.findIndex(x => x.id === question.id);
      if (idx >= 0) {
        const cur = arr[idx];
        arr[idx] = {
          ...cur,
          status: '复习中',
          lastReviewedAt: iso,
          nextReviewAt: nextAt,
          timestamp: nowTs,
          reviewed: true
        };
      } else {
        const created = ensureEntry(question, bankId, nowTs, iso);
        created.status = '复习中';
        created.nextReviewAt = nextAt;
        arr.unshift(created);
      }
      setWrongEntries(arr, bankId);
      return { rating, label: meta.label, statusText: meta.statusText };
    }

    if (rating === 'EASY') {
      if (typeof markRight === 'function') markRight(question.id, bankId);
      return { rating, label: meta.label, statusText: meta.statusText };
    }

    return null;
  }

  function renderMaskPromptHtml() {
    return `<div class="plus-flash-cover">` +
      `<p class="plus-flash-hint">先在脑中回想答案，再翻面自评</p>` +
      `<button type="button" class="primary plus-flash-reveal-btn" id="plus-flash-reveal">显示答案与解析 (Space)</button>` +
      `</div>`;
  }

  function renderRatingBarHtml(currentRating) {
    const active = String(currentRating || '').toUpperCase();
    const btn = (meta, cls) =>
      `<button type="button" class="plus-flash-rate-btn ${cls}${active === meta.key ? ' is-selected' : ''}" data-plus-flash-rate="${meta.key}">` +
      `<span class="plus-flash-key">${meta.hotkey}</span>${meta.label}</button>`;
    return `<div class="plus-flash-ratings" role="group" aria-label="闪卡记忆自评">` +
      btn(RATINGS.FORGOT, 'is-forgot') +
      btn(RATINGS.HARD, 'is-hard') +
      btn(RATINGS.EASY, 'is-easy') +
      `</div>`;
  }

  function renderFlashcardStatsSummary(answerState) {
    const counts = { FORGOT: 0, HARD: 0, EASY: 0 };
    Object.values(answerState || {}).forEach(st => {
      const r = st && String(st.flashRating || '').toUpperCase();
      if (Object.prototype.hasOwnProperty.call(counts, r)) counts[r]++;
    });
    const total = counts.FORGOT + counts.HARD + counts.EASY;
    if (!total) return '';
    return `<div class="plus-flash-stats"><span>未记住 ${counts.FORGOT}</span><span>模糊 ${counts.HARD}</span><span>已记住 ${counts.EASY}</span></div>`;
  }

  return {
    RATINGS,
    isFlashcardMaskEnabled,
    setFlashcardMaskEnabled,
    recordFlashcardRating,
    renderMaskPromptHtml,
    renderRatingBarHtml,
    renderFlashcardStatsSummary
  };
});
