/* Shiroha Quiz+ Web Extension: Wrongbook sorting (earliestWrong & seeded random) + bank count helper */
(function (root, factory) {
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = api;
  }
  if (root && typeof root === 'object') {
    root.ShirohaPlus = root.ShirohaPlus || {};
    root.ShirohaPlus.wrongbook = api;
  }
})(typeof window !== 'undefined' ? window : (typeof globalThis !== 'undefined' ? globalThis : this), function () {
  'use strict';

  const SORT_MODES = ['lastWrong', 'earliestWrong', 'wrongCount', 'status', 'random'];
  const STATUS_PRIORITY = { '未掌握': 0, '复习中': 1, '已掌握': 2 };

  let currentSeed = (Date.now() ^ 0x5f3759df) >>> 0;

  function getSeed() {
    return currentSeed;
  }

  function reshuffleSeed(explicitSeed) {
    if (Number.isFinite(explicitSeed)) {
      currentSeed = (explicitSeed >>> 0);
    } else {
      const rand = Math.floor(Math.random() * 0xffffffff) >>> 0;
      currentSeed = (rand === currentSeed ? (rand + 0x9e3779b9) >>> 0 : rand);
    }
    return currentSeed;
  }

  function mulberry32(seed) {
    let a = seed >>> 0;
    return function () {
      a = (a + 0x6d2b79f5) >>> 0;
      let t = Math.imul(a ^ (a >>> 15), 1 | a);
      t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
  }

  function entryTimeMs(entry) {
    if (!entry) return NaN;
    if (entry.lastWrongAt) {
      const parsed = Date.parse(String(entry.lastWrongAt));
      if (Number.isFinite(parsed)) return parsed;
    }
    const ts = Number(entry.timestamp);
    return Number.isFinite(ts) && ts > 0 ? ts : NaN;
  }

  function compareDescTime(a, b) {
    const ta = entryTimeMs(a);
    const tb = entryTimeMs(b);
    const va = Number.isFinite(ta);
    const vb = Number.isFinite(tb);
    if (va && vb) return tb - ta;
    if (va) return -1;
    if (vb) return 1;
    return 0;
  }

  function compareAscTime(a, b) {
    const ta = entryTimeMs(a);
    const tb = entryTimeMs(b);
    const va = Number.isFinite(ta);
    const vb = Number.isFinite(tb);
    if (va && vb) return ta - tb;
    if (va) return -1;
    if (vb) return 1;
    return 0;
  }

  function seededShuffle(list, seed) {
    const out = list.slice();
    const rng = mulberry32(Number.isFinite(seed) ? seed : currentSeed);
    for (let i = out.length - 1; i > 0; i--) {
      const j = Math.floor(rng() * (i + 1));
      const tmp = out[i];
      out[i] = out[j];
      out[j] = tmp;
    }
    return out;
  }

  function sortWrongEntries(entries, sortMode, seed) {
    const list = Array.isArray(entries) ? entries.slice() : [];
    const mode = SORT_MODES.includes(sortMode) ? sortMode : 'lastWrong';
    if (mode === 'random') {
      return seededShuffle(list, seed);
    }
    if (mode === 'earliestWrong') {
      return list.sort(compareAscTime);
    }
    if (mode === 'wrongCount') {
      return list.sort((a, b) => (Number(b?.wrongCount || 0) - Number(a?.wrongCount || 0)) || compareDescTime(a, b));
    }
    if (mode === 'status') {
      return list.sort((a, b) => {
        const pa = Object.prototype.hasOwnProperty.call(STATUS_PRIORITY, a?.status) ? STATUS_PRIORITY[a.status] : 9;
        const pb = Object.prototype.hasOwnProperty.call(STATUS_PRIORITY, b?.status) ? STATUS_PRIORITY[b.status] : 9;
        return (pa - pb) || compareDescTime(a, b);
      });
    }
    return list.sort(compareDescTime);
  }

  function orderPracticeWrongItems(items, entriesByBank, sortMode, seed) {
    const list = Array.isArray(items) ? items : [];
    if (!list.length) return [];
    const wrapped = list.map((item, idx) => {
      const bankId = item.bankId;
      const qid = item.question ? item.question.id : item.id;
      const map = entriesByBank instanceof Map ? entriesByBank.get(bankId) : (entriesByBank && entriesByBank[bankId]);
      const entry = map instanceof Map ? map.get(qid) : (map && map[qid]);
      return { item, entry: entry || { id: qid, wrongCount: 0, status: '未掌握', lastWrongAt: '', timestamp: 0 }, idx };
    });
    const sorted = sortWrongEntries(
      wrapped.map(w => ({ ...w.entry, __wrap: w })),
      sortMode,
      seed
    );
    return sorted.map(e => e.__wrap.item);
  }

  function countBankWrong(entries) {
    const arr = Array.isArray(entries) ? entries : [];
    let active = 0;
    for (let i = 0; i < arr.length; i++) {
      if (arr[i] && arr[i].status !== '已掌握') active++;
    }
    return { active, total: arr.length };
  }

  function escHtml(value) {
    return String(value == null ? '' : value)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function summarizeBankWrongCards(banks, getWrongEntries, nowTs) {
    const list = Array.isArray(banks) ? banks : [];
    const now = Number.isFinite(nowTs) ? nowTs : Date.now();
    const cards = [];
    let allActive = 0;
    let allMastered = 0;
    let allTotal = 0;
    let allDue = 0;

    for (let i = 0; i < list.length; i++) {
      const bank = list[i];
      if (!bank || !bank.id) continue;
      const entries = typeof getWrongEntries === 'function' ? (getWrongEntries(bank.id) || []) : [];
      if (!entries.length) continue;
      let active = 0;
      let mastered = 0;
      let dueCount = 0;
      for (let j = 0; j < entries.length; j++) {
        const e = entries[j];
        if (!e) continue;
        if (e.status === '已掌握') {
          mastered++;
        } else {
          active++;
          if (e.nextReviewAt) {
            const nextMs = Date.parse(String(e.nextReviewAt));
            if (Number.isFinite(nextMs) && nextMs <= now) dueCount++;
          }
        }
      }
      const total = active + mastered;
      if (total === 0) continue;
      cards.push({
        bankId: bank.id,
        bankName: bank.name || '未命名题库',
        active,
        mastered,
        total,
        dueCount,
        masteryPercent: Math.round((mastered / total) * 100)
      });
      allActive += active;
      allMastered += mastered;
      allTotal += total;
      allDue += dueCount;
    }

    cards.sort((a, b) => (b.active - a.active) || (b.total - a.total));
    return {
      all: {
        active: allActive,
        mastered: allMastered,
        total: allTotal,
        dueCount: allDue,
        masteryPercent: allTotal > 0 ? Math.round((allMastered / allTotal) * 100) : 0
      },
      cards
    };
  }

  function renderBankWrongCardsHtml(summary, currentRangeValue) {
    if (!summary || !Array.isArray(summary.cards) || !summary.cards.length) return '';
    const current = String(currentRangeValue || 'all');
    const items = [];

    if (summary.cards.length >= 2) {
      const a = summary.all;
      const selected = current === 'all' || current === 'scope';
      const dueBadge = a.dueCount > 0 ? `<span class="plus-wb-due-badge">到期 ${a.dueCount}</span>` : '';
      items.push(
        `<div class="plus-wb-bank-card is-all${selected ? ' is-selected' : ''}" data-plus-wb-range="all" role="button" tabindex="0" aria-pressed="${selected ? 'true' : 'false'}">`
        + `<div class="plus-wb-card-head"><b>全部错题</b><span class="plus-wb-active-badge">待攻克 ${a.active}</span></div>`
        + `<div class="plus-wb-card-meta"><span>已掌握 ${a.mastered} / ${a.total}</span>${dueBadge}</div>`
        + `<div class="plus-wb-bar"><i style="width:${a.masteryPercent}%"></i></div>`
        + `<div class="plus-wb-card-foot"><small>掌握率 ${a.masteryPercent}%</small><span class="plus-wb-range-tag">${selected ? '当前查看' : '切换查看'}</span></div>`
        + `</div>`
      );
    }

    for (let i = 0; i < summary.cards.length; i++) {
      const c = summary.cards[i];
      const rangeVal = `bank:${c.bankId}`;
      const selected = current === rangeVal;
      const dueBadge = c.dueCount > 0 ? `<span class="plus-wb-due-badge">到期 ${c.dueCount}</span>` : '';
      items.push(
        `<div class="plus-wb-bank-card${selected ? ' is-selected' : ''}" data-plus-wb-range="${escHtml(rangeVal)}" role="button" tabindex="0" aria-pressed="${selected ? 'true' : 'false'}">`
        + `<div class="plus-wb-card-head"><b title="${escHtml(c.bankName)}">${escHtml(c.bankName)}</b><span class="plus-wb-active-badge${c.active === 0 ? ' is-clear' : ''}">${c.active === 0 ? '已清空' : '待攻克 ' + c.active}</span></div>`
        + `<div class="plus-wb-card-meta"><span>已掌握 ${c.mastered} / ${c.total}</span>${dueBadge}</div>`
        + `<div class="plus-wb-bar"><i style="width:${c.masteryPercent}%"></i></div>`
        + `<div class="plus-wb-card-foot"><small>掌握率 ${c.masteryPercent}%</small><button type="button" class="plus-wb-practice-btn" data-plus-wb-practice-bank="${escHtml(c.bankId)}"${c.active === 0 ? ' disabled' : ''}>重练本库</button></div>`
        + `</div>`
      );
    }

    return `<div class="plus-wb-bank-grid" aria-label="按题库查看错题">${items.join('')}</div>`;
  }

  return {
    SORT_MODES,
    getSeed,
    reshuffleSeed,
    seededShuffle,
    sortWrongEntries,
    orderPracticeWrongItems,
    countBankWrong,
    summarizeBankWrongCards,
    renderBankWrongCardsHtml
  };
});
