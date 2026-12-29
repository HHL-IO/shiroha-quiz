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

  return {
    SORT_MODES,
    getSeed,
    reshuffleSeed,
    seededShuffle,
    sortWrongEntries,
    orderPracticeWrongItems,
    countBankWrong
  };
});
