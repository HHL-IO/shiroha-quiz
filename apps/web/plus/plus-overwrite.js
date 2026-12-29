/* Shiroha Quiz+ Web Extension: In-place bank overwrite preserving wrongbook, favorites, notes & progress */
(function (root, factory) {
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = api;
  }
  if (root && typeof root === 'object') {
    root.ShirohaPlus = root.ShirohaPlus || {};
    root.ShirohaPlus.overwrite = api;
  }
})(typeof window !== 'undefined' ? window : (typeof globalThis !== 'undefined' ? globalThis : this), function () {
  'use strict';

  const SNAPSHOT_KEY = 'shiroha_plus_overwrite_snapshot_v1';
  let memorySnapshot = null;

  function cloneJson(value) {
    return value == null ? value : JSON.parse(JSON.stringify(value));
  }

  function normalizeStem(text) {
    return String(text || '')
      .normalize('NFKC')
      .toLowerCase()
      .replace(/\s+/g, '');
  }

  function bigrams(normalized) {
    const set = new Set();
    if (!normalized) return set;
    if (normalized.length === 1) {
      set.add(normalized);
      return set;
    }
    for (let i = 0; i < normalized.length - 1; i++) {
      set.add(normalized.slice(i, i + 2));
    }
    return set;
  }

  function makeCandidate(raw) {
    const normalized = normalizeStem(raw);
    return { normalized, bigrams: bigrams(normalized) };
  }

  function similarity(a, b) {
    if (!a.normalized || !b.normalized) return 0;
    const ratio = a.normalized.length / b.normalized.length;
    if (ratio < 0.45 || ratio > 2.2) return 0;
    const small = a.bigrams.size <= b.bigrams.size ? a.bigrams : b.bigrams;
    const large = a.bigrams.size <= b.bigrams.size ? b.bigrams : a.bigrams;
    let intersection = 0;
    small.forEach(token => { if (large.has(token)) intersection++; });
    return (2 * intersection) / (a.bigrams.size + b.bigrams.size);
  }

  function questionNumber(q) {
    return String(q && q.number != null ? q.number : '').trim();
  }

  function alignQuestions(oldQuestions, newQuestions) {
    const oldList = Array.isArray(oldQuestions) ? oldQuestions : [];
    const newList = Array.isArray(newQuestions) ? newQuestions : [];
    const result = new Array(newList.length).fill(null);
    if (!oldList.length || !newList.length) return result;

    const usedOld = new Array(oldList.length).fill(false);
    const matchedNew = new Array(newList.length).fill(false);
    const oldCandidates = oldList.map(q => makeCandidate(q && q.question));
    const newCandidates = newList.map(q => makeCandidate(q && q.question));

    // Pass 1: exact normalized stem (length >= 4), preferring same question type
    const oldByStem = new Map();
    for (let idx = 0; idx < oldList.length; idx++) {
      const stem = oldCandidates[idx].normalized;
      if (stem.length >= 4) {
        if (!oldByStem.has(stem)) oldByStem.set(stem, []);
        oldByStem.get(stem).push(idx);
      }
    }
    const stemCursor = new Map();
    for (let nIdx = 0; nIdx < newList.length; nIdx++) {
      if (matchedNew[nIdx]) continue;
      const stem = newCandidates[nIdx].normalized;
      if (stem.length < 4) continue;
      const candidates = oldByStem.get(stem);
      if (!candidates) continue;
      let start = stemCursor.get(stem) || 0;
      while (start < candidates.length && usedOld[candidates[start]]) start++;
      stemCursor.set(stem, start);
      if (start >= candidates.length) continue;
      const pool = candidates.slice(start);
      let chosenIdxInPool = pool.findIndex(oIdx => !usedOld[oIdx] && oldList[oIdx].type === newList[nIdx].type);
      if (chosenIdxInPool < 0) chosenIdxInPool = pool.findIndex(oIdx => !usedOld[oIdx]);
      if (chosenIdxInPool < 0) continue;
      const chosen = pool[chosenIdxInPool];
      if (!usedOld[chosen]) {
        usedOld[chosen] = true;
        matchedNew[nIdx] = true;
        result[nIdx] = chosen;
      }
    }

    // Pass 2: high stem similarity (>= 0.80, same type), order-independent greedy descending
    const fuzzyPairs = [];
    for (let nIdx = 0; nIdx < newList.length; nIdx++) {
      if (matchedNew[nIdx]) continue;
      for (let oIdx = 0; oIdx < oldList.length; oIdx++) {
        if (usedOld[oIdx] || oldList[oIdx].type !== newList[nIdx].type) continue;
        const sim = similarity(newCandidates[nIdx], oldCandidates[oIdx]);
        if (sim >= 0.80) fuzzyPairs.push({ sim, nIdx, oIdx });
      }
    }
    fuzzyPairs.sort((a, b) => b.sim - a.sim);
    for (let k = 0; k < fuzzyPairs.length; k++) {
      const { nIdx, oIdx } = fuzzyPairs[k];
      if (!matchedNew[nIdx] && !usedOld[oIdx]) {
        matchedNew[nIdx] = true;
        usedOld[oIdx] = true;
        result[nIdx] = oIdx;
      }
    }

    // Pass 3: unique same question number + moderate similarity (>= 0.45, same type)
    const oldNumberCounts = new Map();
    for (let idx = 0; idx < oldList.length; idx++) {
      const num = questionNumber(oldList[idx]);
      if (num) oldNumberCounts.set(num, (oldNumberCounts.get(num) || 0) + 1);
    }
    const newNumberCounts = new Map();
    for (let idx = 0; idx < newList.length; idx++) {
      const num = questionNumber(newList[idx]);
      if (num) newNumberCounts.set(num, (newNumberCounts.get(num) || 0) + 1);
    }
    const oldByNumber = new Map();
    for (let idx = 0; idx < oldList.length; idx++) {
      const num = questionNumber(oldList[idx]);
      if (num && oldNumberCounts.get(num) === 1) oldByNumber.set(num, idx);
    }
    for (let nIdx = 0; nIdx < newList.length; nIdx++) {
      if (matchedNew[nIdx]) continue;
      const num = questionNumber(newList[nIdx]);
      if (!num || newNumberCounts.get(num) !== 1) continue;
      const oIdx = oldByNumber.get(num);
      if (oIdx === undefined || usedOld[oIdx]) continue;
      if (oldList[oIdx].type !== newList[nIdx].type) continue;
      const sameShort = !!newCandidates[nIdx].normalized &&
        newCandidates[nIdx].normalized === oldCandidates[oIdx].normalized;
      if (sameShort || similarity(newCandidates[nIdx], oldCandidates[oIdx]) >= 0.45) {
        matchedNew[nIdx] = true;
        usedOld[oIdx] = true;
        result[nIdx] = oIdx;
      }
    }

    return result;
  }

  function previewOverwrite(oldQuestions, newQuestions, opts) {
    const oldList = Array.isArray(oldQuestions) ? oldQuestions : [];
    const newList = Array.isArray(newQuestions) ? newQuestions : [];
    const wrongIds = new Set(opts && opts.wrongIds ? opts.wrongIds : []);
    const favoriteIds = new Set(opts && opts.favoriteIds ? opts.favoriteIds : []);
    const aligned = alignQuestions(oldList, newList);
    const matchedOldSet = new Set();
    let matchedCount = 0;
    for (let i = 0; i < aligned.length; i++) {
      if (aligned[i] !== null) {
        matchedCount++;
        matchedOldSet.add(aligned[i]);
      }
    }
    let unmatchedProtectedCount = 0;
    for (let o = 0; o < oldList.length; o++) {
      if (matchedOldSet.has(o)) continue;
      const qid = oldList[o] && oldList[o].id;
      if (qid && (wrongIds.has(qid) || favoriteIds.has(qid))) unmatchedProtectedCount++;
    }
    return {
      matchedCount,
      addedCount: newList.length - matchedCount,
      unmatchedOldCount: oldList.length - matchedOldSet.size,
      unmatchedProtectedCount
    };
  }

  function applyOverwriteToBank(params) {
    const bank = params.bank || {};
    const oldQuestions = Array.isArray(bank.questions) ? bank.questions : [];
    const oldChapters = Array.isArray(bank.chapters) ? bank.chapters : [];
    const batch = params.preparedBatch || { questions: [], chapters: [] };
    const incomingQuestions = Array.isArray(batch.questions) ? batch.questions : [];
    const incomingChapters = Array.isArray(batch.chapters) ? batch.chapters : [];
    const wrongEntries = Array.isArray(params.wrongEntries) ? params.wrongEntries : [];
    const favoriteIds = Array.isArray(params.favoriteIds) ? params.favoriteIds : [];
    const favoriteMeta = params.favoriteMeta && typeof params.favoriteMeta === 'object' ? cloneJson(params.favoriteMeta) : {};
    const keepUnmatchedLearning = params.keepUnmatchedLearning !== false;

    const alignment = alignQuestions(oldQuestions, incomingQuestions);
    const matchedOldIndices = new Set();
    let alignedCount = 0;

    // Remap incoming chapter IDs to reuse matching old chapter IDs by title
    const oldChapterByTitle = new Map();
    oldChapters.forEach(c => {
      if (c && c.title && c.id) oldChapterByTitle.set(String(c.title).trim(), c.id);
    });
    const chapterIdMap = new Map();
    const nextChapters = [];
    const usedChapterIds = new Set();
    incomingChapters.forEach(c => {
      if (!c || !c.id) return;
      const title = String(c.title || '').trim();
      const reused = title && oldChapterByTitle.get(title);
      const finalId = reused && !usedChapterIds.has(reused) ? reused : c.id;
      chapterIdMap.set(c.id, finalId);
      if (!usedChapterIds.has(finalId)) {
        usedChapterIds.add(finalId);
        nextChapters.push({ ...c, id: finalId });
      }
    });

    const nextQuestions = incomingQuestions.map((q, idx) => {
      const cloned = cloneJson(q);
      const oldIdx = alignment[idx];
      if (oldIdx !== null) {
        alignedCount++;
        matchedOldIndices.add(oldIdx);
        cloned.id = oldQuestions[oldIdx].id;
      }
      if (cloned.chapterId && chapterIdMap.has(cloned.chapterId)) {
        cloned.chapterId = chapterIdMap.get(cloned.chapterId);
      }
      return cloned;
    });

    const wrongIdSet = new Set(wrongEntries.map(e => e && e.id).filter(Boolean));
    const favIdSet = new Set(favoriteIds.filter(Boolean));

    const retainedUnmatchedQuestions = [];
    for (let oIdx = 0; oIdx < oldQuestions.length; oIdx++) {
      if (matchedOldIndices.has(oIdx)) continue;
      const oq = oldQuestions[oIdx];
      if (!oq || !oq.id) continue;
      if (keepUnmatchedLearning && (wrongIdSet.has(oq.id) || favIdSet.has(oq.id))) {
        const retained = cloneJson(oq);
        retainedUnmatchedQuestions.push(retained);
        if (retained.chapterId && !usedChapterIds.has(retained.chapterId)) {
          const oldCh = oldChapters.find(c => c && c.id === retained.chapterId);
          if (oldCh) {
            usedChapterIds.add(oldCh.id);
            nextChapters.push(cloneJson(oldCh));
          }
        }
      }
    }

    const finalQuestions = nextQuestions.concat(retainedUnmatchedQuestions);
    const newById = new Map(finalQuestions.map(q => [q.id, q]));

    let keptWrongCount = 0;
    let removedUnmatchedWrongCount = 0;
    const nextWrongEntries = [];
    wrongEntries.forEach(entry => {
      if (!entry || !entry.id) return;
      const updated = newById.get(entry.id);
      if (updated) {
        keptWrongCount++;
        nextWrongEntries.push({ ...cloneJson(entry), nativeQuestion: cloneJson(updated) });
      } else if (keepUnmatchedLearning) {
        keptWrongCount++;
        nextWrongEntries.push(cloneJson(entry));
      } else {
        removedUnmatchedWrongCount++;
      }
    });

    let keptFavoriteCount = 0;
    let removedUnmatchedFavoriteCount = 0;
    const nextFavoriteIds = [];
    favoriteIds.forEach(id => {
      if (!id) return;
      const updated = newById.get(id);
      if (updated) {
        keptFavoriteCount++;
        nextFavoriteIds.push(id);
        if (favoriteMeta[id] && typeof favoriteMeta[id] === 'object') {
          favoriteMeta[id] = { ...favoriteMeta[id], question: cloneJson(updated) };
        }
      } else if (keepUnmatchedLearning) {
        keptFavoriteCount++;
        nextFavoriteIds.push(id);
      } else {
        removedUnmatchedFavoriteCount++;
        delete favoriteMeta[id];
      }
    });

    const nextSlashed = {};
    Object.entries(bank.slashed || {}).forEach(([k, v]) => {
      if (newById.has(k)) nextSlashed[k] = v;
    });
    const nextPracticedIds = (Array.isArray(bank.practicedIds) ? bank.practicedIds : []).filter(id => newById.has(id));
    const nextStudyNotes = {};
    Object.entries(bank.studyNotes || {}).forEach(([k, v]) => {
      if (newById.has(k)) nextStudyNotes[k] = cloneJson(v);
    });

    return {
      nextQuestions: finalQuestions,
      nextChapters,
      nextWrongEntries,
      nextFavoriteIds,
      nextFavoriteMeta: favoriteMeta,
      nextSlashed,
      nextPracticedIds,
      nextStudyNotes,
      summary: {
        totalNew: incomingQuestions.length,
        alignedCount,
        addedCount: incomingQuestions.length - alignedCount,
        unmatchedOldCount: oldQuestions.length - matchedOldIndices.size,
        retainedUnmatchedCount: retainedUnmatchedQuestions.length,
        keptWrongCount,
        removedUnmatchedWrongCount,
        keptFavoriteCount,
        removedUnmatchedFavoriteCount
      }
    };
  }

  function saveSnapshot(storage, snapshot) {
    memorySnapshot = cloneJson(snapshot);
    if (!storage || typeof storage.setItem !== 'function') return { persisted: false };
    try {
      storage.setItem(SNAPSHOT_KEY, JSON.stringify(memorySnapshot));
      return { persisted: true };
    } catch (_) {
      return { persisted: false };
    }
  }

  function loadSnapshot(storage) {
    if (storage && typeof storage.getItem === 'function') {
      try {
        const raw = storage.getItem(SNAPSHOT_KEY);
        if (raw) return JSON.parse(raw);
      } catch (_) {}
    }
    return memorySnapshot ? cloneJson(memorySnapshot) : null;
  }

  function clearSnapshot(storage) {
    memorySnapshot = null;
    if (storage && typeof storage.removeItem === 'function') {
      try { storage.removeItem(SNAPSHOT_KEY); } catch (_) {}
    }
  }

  return {
    SNAPSHOT_KEY,
    normalizeStem,
    similarity,
    alignQuestions,
    previewOverwrite,
    applyOverwriteToBank,
    saveSnapshot,
    loadSnapshot,
    clearSnapshot
  };
});
