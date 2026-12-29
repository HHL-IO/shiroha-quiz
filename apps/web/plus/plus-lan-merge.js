/* Shiroha Quiz+ Web Extension: SyncTombstones & deterministic bidirectional QuizDataMerger */
(function (root, factory) {
  const cryptoMod = (typeof module !== 'undefined' && module.exports && typeof require === 'function')
    ? require('./plus-lan-crypto.js')
    : (root && root.ShirohaPlus && root.ShirohaPlus.lanCrypto);
  const api = factory(cryptoMod);
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = api;
  }
  if (root && typeof root === 'object') {
    root.ShirohaPlus = root.ShirohaPlus || {};
    root.ShirohaPlus.lanMerge = api;
  }
})(typeof window !== 'undefined' ? window : (typeof globalThis !== 'undefined' ? globalThis : this), function (lanCrypto) {
  'use strict';

  function cloneJson(v) {
    return v == null ? v : JSON.parse(JSON.stringify(v));
  }

  function parseTs(value, fallback) {
    if (value == null || value === '') return fallback;
    if (typeof value === 'number' && Number.isFinite(value)) return value;
    const n = Number(value);
    if (Number.isFinite(n) && n > 0) return n;
    const parsed = Date.parse(String(value));
    return Number.isFinite(parsed) ? parsed : fallback;
  }

  function sortStrings(arr) {
    return Array.from(new Set((arr || []).map(x => String(x)))).sort();
  }

  function sortedObjFromMap(obj) {
    const out = {};
    Object.keys(obj || {}).sort().forEach(k => {
      const ts = Number(obj[k]);
      if (k && Number.isFinite(ts) && ts > 0) out[k] = ts;
    });
    return out;
  }

  // -------------------- SyncTombstones --------------------

  function emptyTombstones() {
    return {
      deletedBanks: {},
      deletedQuestions: {},
      removedWrong: {},
      removedFavorites: {},
      removedSlashed: {}
    };
  }

  function normalizeTombstones(obj) {
    const src = obj && typeof obj === 'object' ? obj : {};
    return {
      deletedBanks: sortedObjFromMap(src.deletedBanks),
      deletedQuestions: sortedObjFromMap(src.deletedQuestions),
      removedWrong: sortedObjFromMap(src.removedWrong),
      removedFavorites: sortedObjFromMap(src.removedFavorites),
      removedSlashed: sortedObjFromMap(src.removedSlashed)
    };
  }

  function isEmptyTombstones(t) {
    if (!t || typeof t !== 'object') return true;
    return !Object.keys(t.deletedBanks || {}).length &&
      !Object.keys(t.deletedQuestions || {}).length &&
      !Object.keys(t.removedWrong || {}).length &&
      !Object.keys(t.removedFavorites || {}).length &&
      !Object.keys(t.removedSlashed || {}).length;
  }

  function mergeTimestampMaps(a, b) {
    const out = {};
    const keys = sortStrings([...Object.keys(a || {}), ...Object.keys(b || {})]);
    for (let i = 0; i < keys.length; i++) {
      const k = keys[i];
      const ts = Math.max(Number((a && a[k]) || 0), Number((b && b[k]) || 0));
      if (ts > 0) out[k] = ts;
    }
    return out;
  }

  function mergeTombstones(a, b) {
    const na = normalizeTombstones(a);
    const nb = normalizeTombstones(b);
    return {
      deletedBanks: mergeTimestampMaps(na.deletedBanks, nb.deletedBanks),
      deletedQuestions: mergeTimestampMaps(na.deletedQuestions, nb.deletedQuestions),
      removedWrong: mergeTimestampMaps(na.removedWrong, nb.removedWrong),
      removedFavorites: mergeTimestampMaps(na.removedFavorites, nb.removedFavorites),
      removedSlashed: mergeTimestampMaps(na.removedSlashed, nb.removedSlashed)
    };
  }

  function withTombstone(t, field, key, at) {
    const next = normalizeTombstones(t);
    const ts = Number.isFinite(at) ? at : Date.now();
    if (!key) return next;
    next[field][key] = Math.max(Number(next[field][key] || 0), ts);
    return next;
  }

  function withDeletedBank(t, bankId, at) { return withTombstone(t, 'deletedBanks', bankId, at); }
  function withDeletedQuestion(t, bankId, qId, at) { return withTombstone(t, 'deletedQuestions', `${bankId}#${qId}`, at); }
  function withRemovedWrong(t, bankId, qId, at) { return withTombstone(t, 'removedWrong', `${bankId}#${qId}`, at); }
  function withRemovedFavorite(t, bankId, qId, at) { return withTombstone(t, 'removedFavorites', `${bankId}#${qId}`, at); }
  function withRemovedSlashed(t, bankId, qKey, at) { return withTombstone(t, 'removedSlashed', `${bankId}#${qKey}`, at); }

  // -------------------- Canonical Merge Helpers --------------------

  function wireType(q) {
    const t = String(q?.type || 'single').trim().toUpperCase();
    return t || 'SINGLE';
  }

  function normalizeQuestionForMerge(q) {
    const src = cloneJson(q) || {};
    src.id = String(src.id || '');
    src.type = String(src.type || 'single').toLowerCase();
    src.question = String(src.question || '');
    src.options = Array.isArray(src.options) ? src.options.map(o => ({ key: String(o.key || ''), text: String(o.text || '') })) : [];
    src.answer = Array.isArray(src.answer) ? src.answer.map(String) : [];
    src.analysis = String(src.analysis || '');
    src.category = String(src.category || '');
    src.chapterId = String(src.chapterId || '');
    src.difficulty = String(src.difficulty || '');
    src.knowledgePoints = Array.isArray(src.knowledgePoints) ? src.knowledgePoints.map(String) : [];
    src.tags = Array.isArray(src.tags) ? src.tags.map(String) : [];
    src.images = Array.isArray(src.images) ? src.images : [];
    src.version = Number(src.version || 0) || 0;
    return src;
  }

  function mergeSingleQuestion(a, b) {
    const na = normalizeQuestionForMerge(a);
    const nb = normalizeQuestionForMerge(b);
    let primary = na;
    let secondary = nb;
    if (nb.version > na.version || (nb.version === na.version && nb.analysis.length > na.analysis.length)) {
      primary = nb;
      secondary = na;
    }
    return {
      ...primary,
      analysis: primary.analysis.trim() ? primary.analysis : secondary.analysis,
      category: primary.category.trim() ? primary.category : secondary.category,
      chapterId: primary.chapterId.trim() ? primary.chapterId : secondary.chapterId,
      difficulty: primary.difficulty.trim() ? primary.difficulty : secondary.difficulty,
      knowledgePoints: Array.from(new Set([...primary.knowledgePoints, ...secondary.knowledgePoints])),
      tags: Array.from(new Set([...primary.tags, ...secondary.tags])),
      images: primary.images.length ? primary.images : secondary.images,
      version: Math.max(na.version, nb.version)
    };
  }

  function mergeQuestions(local, remote) {
    const lMap = new Map((local || []).map(q => [String(q.id), q]));
    const rMap = new Map((remote || []).map(q => [String(q.id), q]));
    const orderedIds = Array.from(new Set([...lMap.keys(), ...rMap.keys()]));
    let added = 0;
    const merged = orderedIds.map(id => {
      const l = lMap.get(id);
      const r = rMap.get(id);
      if (!l && r) { added++; return normalizeQuestionForMerge(r); }
      if (l && !r) return normalizeQuestionForMerge(l);
      return mergeSingleQuestion(l, r);
    });
    return { questions: merged, added };
  }

  function mergeChapters(local, remote) {
    const byId = new Map();
    [...(local || []), ...(remote || [])].forEach(c => {
      if (!c || !c.id) return;
      const id = String(c.id);
      const existing = byId.get(id);
      if (!existing || (!String(existing.title || '').trim() && String(c.title || '').trim())) {
        byId.set(id, { id, title: String(c.title || '') });
      }
    });
    return Array.from(byId.values()).sort((a, b) => a.id.localeCompare(b.id));
  }

  function normalizeNote(note) {
    if (!note || typeof note !== 'object') return { text: '', reasons: [], excerpts: [] };
    return {
      text: String(note.text || ''),
      reasons: sortStrings(note.reasons),
      excerpts: sortStrings(note.excerpts)
    };
  }

  function isNoteEmpty(note) {
    return !note.text.trim() && !note.reasons.length && !note.excerpts.length;
  }

  function mergeNotes(local, remote) {
    const lObj = local && typeof local === 'object' ? local : {};
    const rObj = remote && typeof remote === 'object' ? remote : {};
    const keys = sortStrings([...Object.keys(lObj), ...Object.keys(rObj)]);
    const out = {};
    let count = 0;
    for (let i = 0; i < keys.length; i++) {
      const k = keys[i];
      const l = lObj[k] ? normalizeNote(lObj[k]) : null;
      const r = rObj[k] ? normalizeNote(rObj[k]) : null;
      let merged = null;
      if (!l && r) merged = r;
      else if (l && !r) merged = l;
      else if (l && r) {
        let text = '';
        if (!l.text.trim()) text = r.text;
        else if (!r.text.trim()) text = l.text;
        else if (l.text.trim() === r.text.trim()) text = l.text;
        else if (l.text.includes(r.text)) text = l.text;
        else if (r.text.includes(l.text)) text = r.text;
        else text = [l.text.trim(), r.text.trim()].sort().join('\n---\n');
        merged = {
          text,
          reasons: sortStrings([...l.reasons, ...r.reasons]),
          excerpts: sortStrings([...l.excerpts, ...r.excerpts])
        };
      }
      if (merged && !isNoteEmpty(merged)) {
        out[k] = merged;
        count++;
      }
    }
    return { notes: out, count };
  }

  function wrongActivityTs(e) {
    return Math.max(
      Number(e?.lastWrongAt || 0),
      Number(e?.lastReviewedAt || 0),
      Number(e?.lastCorrectAt || 0),
      Number(e?.timestamp || 0)
    );
  }

  function mergeWrongEntries(local, remote) {
    const lMap = new Map();
    const rMap = new Map();
    (local || []).forEach(e => { if (e && e.bankId && e.question && e.question.id) lMap.set(`${e.bankId}#${e.question.id}`, e); });
    (remote || []).forEach(e => { if (e && e.bankId && e.question && e.question.id) rMap.set(`${e.bankId}#${e.question.id}`, e); });
    const keys = sortStrings([...lMap.keys(), ...rMap.keys()]);
    return keys.map(key => {
      const l = lMap.get(key);
      const r = rMap.get(key);
      if (!l) return cloneJson(r);
      if (!r) return cloneJson(l);
      const la = wrongActivityTs(l);
      const ra = wrongActivityTs(r);
      const latest = (ra > la || (ra === la && Number(r.wrongCount || 0) > Number(l.wrongCount || 0))) ? r : l;
      const other = latest === l ? r : l;
      const lCorrect = l.lastCorrectAt || null;
      const rCorrect = r.lastCorrectAt || null;
      const lRev = l.lastReviewedAt || null;
      const rRev = r.lastReviewedAt || null;
      return {
        ...cloneJson(latest),
        question: mergeSingleQuestion(latest.question, other.question),
        wrongCount: Math.max(Number(l.wrongCount || 0), Number(r.wrongCount || 0)),
        rightCount: Math.max(Number(l.rightCount || 0), Number(r.rightCount || 0)),
        reviewRightCount: Math.max(Number(l.reviewRightCount || 0), Number(r.reviewRightCount || 0)),
        lastWrongAt: Math.max(Number(l.lastWrongAt || 0), Number(r.lastWrongAt || 0)),
        lastCorrectAt: (lCorrect || rCorrect) ? Math.max(Number(lCorrect || 0), Number(rCorrect || 0)) : null,
        lastReviewedAt: (lRev || rRev) ? Math.max(Number(lRev || 0), Number(rRev || 0)) : null,
        reviewed: (l.reviewed === true || r.reviewed === true) ? true : (l.reviewed ?? r.reviewed ?? false),
        timestamp: Math.max(Number(l.timestamp || 0), Number(r.timestamp || 0))
      };
    }).sort((a, b) => a.bankId.localeCompare(b.bankId) || a.question.id.localeCompare(b.question.id));
  }

  function mergeFavorites(local, remote) {
    const byKey = new Map();
    [...(local || []), ...(remote || [])].forEach(e => {
      if (!e || !e.bankId || !e.question || !e.question.id) return;
      const key = `${e.bankId}#${e.question.id}`;
      const existing = byKey.get(key);
      if (!existing || Number(e.favoritedAt || 0) > Number(existing.favoritedAt || 0)) {
        byKey.set(key, cloneJson(e));
      }
    });
    return Array.from(byKey.values()).sort((a, b) => a.bankId.localeCompare(b.bankId) || a.question.id.localeCompare(b.question.id));
  }

  function mergeSlashed(local, remote) {
    const byKey = new Map();
    [...(local || []), ...(remote || [])].forEach(e => {
      if (!e || !e.bankId || !e.questionKey) return;
      const key = `${e.bankId}#${e.questionKey}`;
      const existing = byKey.get(key);
      if (!existing || Number(e.slashedAt || 0) > Number(existing.slashedAt || 0)) {
        byKey.set(key, { bankId: String(e.bankId), questionKey: String(e.questionKey), slashedAt: Number(e.slashedAt || 0) });
      }
    });
    return Array.from(byKey.values()).sort((a, b) => a.bankId.localeCompare(b.bankId) || a.questionKey.localeCompare(b.questionKey));
  }

  function buildCanonicalFingerprintPayload(snapshot) {
    const banksArr = (snapshot.banks || []).slice().sort((a, b) => String(a.id).localeCompare(String(b.id))).map(bank => {
      const qArr = (bank.questions || []).slice().sort((a, b) => String(a.id).localeCompare(String(b.id))).map(q => ({
        id: String(q.id || ''),
        v: Number(q.version || 0),
        t: wireType(q),
        q: String(q.question || ''),
        ans: Array.isArray(q.answer) ? q.answer.map(String) : [],
        ana: String(q.analysis || ''),
        ch: String(q.chapterId || ''),
        cat: String(q.category || ''),
        dif: String(q.difficulty || ''),
        kp: sortStrings(q.knowledgePoints),
        tags: sortStrings(q.tags),
        opt: (q.options || []).map(o => `${o.key}:${o.text}`)
      }));
      const notesObj = {};
      const srcNotes = bank.studyNotes || {};
      Object.keys(srcNotes).sort().forEach(qid => {
        const n = normalizeNote(srcNotes[qid]);
        notesObj[qid] = { t: n.text, r: n.reasons, e: n.excerpts };
      });
      return {
        id: String(bank.id || ''),
        name: String(bank.name || ''),
        group: String(bank.groupName || '未分组'),
        ch: (bank.chapters || []).slice().sort((a, b) => String(a.id).localeCompare(String(b.id))).map(c => `${c.id}:${c.title}`),
        p: sortStrings(bank.practicedIds),
        q: qArr,
        n: notesObj
      };
    });

    const wrongArr = (snapshot.wrong || []).slice().sort((a, b) => a.bankId.localeCompare(b.bankId) || a.question.id.localeCompare(b.question.id)).map(w => ({
      b: String(w.bankId),
      q: String(w.question.id),
      wc: Number(w.wrongCount || 0),
      rc: Number(w.rightCount || 0),
      rrc: Number(w.reviewRightCount || 0),
      sc: Number(w.streakCorrectCount || 0),
      lw: Number(w.lastWrongAt || 0),
      lc: Number(w.lastCorrectAt || 0),
      lr: Number(w.lastReviewedAt || 0),
      s: String(w.status || '未掌握'),
      rv: w.reviewed === true
    }));

    const favArr = (snapshot.favorites || []).slice().sort((a, b) => a.bankId.localeCompare(b.bankId) || a.question.id.localeCompare(b.question.id))
      .map(f => `${f.bankId}#${f.question.id}@${Number(f.favoritedAt || 0)}`);
    const slashArr = (snapshot.slashed || []).slice().sort((a, b) => a.bankId.localeCompare(b.bankId) || a.questionKey.localeCompare(b.questionKey))
      .map(s => `${s.bankId}#${s.questionKey}@${Number(s.slashedAt || 0)}`);
    const recArr = (snapshot.records || []).slice().sort((a, b) => String(a.id).localeCompare(String(b.id)))
      .map(r => `${r.id}@${Number(r.timestamp || 0)}`);

    return {
      banks: banksArr,
      wrong: wrongArr,
      fav: favArr,
      slash: slashArr,
      rec: recArr,
      tomb: normalizeTombstones(snapshot.tombstones)
    };
  }

  async function contentFingerprint(snapshot) {
    const payload = buildCanonicalFingerprintPayload(snapshot);
    return lanCrypto.sha256Hex(JSON.stringify(payload));
  }

  function statsToSummary(stats) {
    const parts = [];
    if (stats.addedBanks > 0) parts.push(`+${stats.addedBanks} 题库`);
    if (stats.addedQuestions > 0) parts.push(`+${stats.addedQuestions} 题目`);
    if (stats.mergedWrong > 0) parts.push(`错题 ${stats.mergedWrong}`);
    if (stats.mergedRecords > 0) parts.push(`+${stats.mergedRecords} 记录`);
    if (stats.mergedFavorites > 0) parts.push(`收藏 ${stats.mergedFavorites}`);
    if (stats.mergedNotes > 0) parts.push(`笔记 ${stats.mergedNotes}`);
    return parts.length ? parts.join(' · ') : '数据已同步';
  }

  async function mergeSnapshots(local, remote) {
    const localHash = await contentFingerprint(local);
    const mergedTombstones = mergeTombstones(local.tombstones, remote.tombstones);

    const lBankMap = new Map((local.banks || []).map(b => [String(b.id), b]));
    const rBankMap = new Map((remote.banks || []).map(b => [String(b.id), b]));
    const allBankIds = sortStrings([...lBankMap.keys(), ...rBankMap.keys()])
      .filter(id => !Object.prototype.hasOwnProperty.call(mergedTombstones.deletedBanks, id));

    let addedBanks = 0;
    let addedQuestions = 0;
    let mergedNotesCount = 0;

    const mergedBanks = allBankIds.map(bankId => {
      const l = lBankMap.get(bankId);
      const r = rBankMap.get(bankId);
      let rawBank;
      if (!l && r) {
        addedBanks++;
        const qs = (r.questions || []).map(normalizeQuestionForMerge);
        addedQuestions += qs.length;
        const nRes = mergeNotes({}, r.studyNotes);
        mergedNotesCount += nRes.count;
        rawBank = {
          id: bankId,
          name: String(r.name || ''),
          groupName: String(r.groupName || '未分组'),
          chapters: mergeChapters(r.chapters, []),
          practicedIds: sortStrings(r.practicedIds),
          questions: qs,
          studyNotes: nRes.notes
        };
      } else if (l && !r) {
        const nRes = mergeNotes(l.studyNotes, {});
        rawBank = {
          id: bankId,
          name: String(l.name || ''),
          groupName: String(l.groupName || '未分组'),
          chapters: mergeChapters(l.chapters, []),
          practicedIds: sortStrings(l.practicedIds),
          questions: (l.questions || []).map(normalizeQuestionForMerge),
          studyNotes: nRes.notes
        };
      } else {
        const qRes = mergeQuestions(l.questions, r.questions);
        addedQuestions += qRes.added;
        const nRes = mergeNotes(l.studyNotes, r.studyNotes);
        mergedNotesCount += nRes.count;
        const lGroup = String(l.groupName || '').trim();
        rawBank = {
          id: bankId,
          name: String(l.name || '').trim() ? l.name : (r.name || ''),
          groupName: (lGroup && lGroup !== '未分组') ? lGroup : (r.groupName || '未分组'),
          chapters: mergeChapters(l.chapters, r.chapters),
          practicedIds: sortStrings([...(l.practicedIds || []), ...(r.practicedIds || [])]),
          questions: qRes.questions,
          studyNotes: nRes.notes
        };
      }
      const aliveQuestions = rawBank.questions.filter(q => !Object.prototype.hasOwnProperty.call(mergedTombstones.deletedQuestions, `${bankId}#${q.id}`));
      const aliveIds = new Set(aliveQuestions.map(q => q.id));
      const aliveNotes = {};
      Object.keys(rawBank.studyNotes).forEach(qid => { if (aliveIds.has(qid)) aliveNotes[qid] = rawBank.studyNotes[qid]; });
      return {
        ...rawBank,
        questions: aliveQuestions,
        practicedIds: rawBank.practicedIds.filter(id => aliveIds.has(id)),
        studyNotes: aliveNotes
      };
    });

    const mergedWrong = mergeWrongEntries(local.wrong, remote.wrong).filter(e => {
      const key = `${e.bankId}#${e.question.id}`;
      if (Object.prototype.hasOwnProperty.call(mergedTombstones.deletedBanks, e.bankId)) return false;
      if (Object.prototype.hasOwnProperty.call(mergedTombstones.deletedQuestions, key)) return false;
      const removedAt = mergedTombstones.removedWrong[key];
      return removedAt == null || wrongActivityTs(e) > removedAt;
    });

    const mergedFavorites = mergeFavorites(local.favorites, remote.favorites).filter(e => {
      const key = `${e.bankId}#${e.question.id}`;
      if (Object.prototype.hasOwnProperty.call(mergedTombstones.deletedBanks, e.bankId)) return false;
      if (Object.prototype.hasOwnProperty.call(mergedTombstones.deletedQuestions, key)) return false;
      const removedAt = mergedTombstones.removedFavorites[key];
      return removedAt == null || Number(e.favoritedAt || 0) > removedAt;
    });

    const mergedSlashed = mergeSlashed(local.slashed, remote.slashed).filter(e => {
      const key = `${e.bankId}#${e.questionKey}`;
      if (Object.prototype.hasOwnProperty.call(mergedTombstones.deletedBanks, e.bankId)) return false;
      const removedAt = mergedTombstones.removedSlashed[key];
      return removedAt == null || Number(e.slashedAt || 0) > removedAt;
    });

    const recMap = new Map();
    [...(local.records || []), ...(remote.records || [])].forEach(r => {
      if (r && r.id && !recMap.has(String(r.id))) recMap.set(String(r.id), cloneJson(r));
    });
    const mergedRecords = Array.from(recMap.values()).sort((a, b) => (Number(b.timestamp || 0) - Number(a.timestamp || 0)) || String(a.id).localeCompare(String(b.id)));
    const localRecIds = new Set((local.records || []).map(r => String(r.id)));
    const addedRecords = mergedRecords.filter(r => !localRecIds.has(String(r.id))).length;

    const aliveBankIds = new Set(mergedBanks.map(b => b.id));
    const activeBankId = aliveBankIds.has(local.activeBankId) ? local.activeBankId
      : aliveBankIds.has(remote.activeBankId) ? remote.activeBankId
        : (mergedBanks[0] ? mergedBanks[0].id : '');

    const snapshot = {
      banks: mergedBanks,
      wrong: mergedWrong,
      favorites: mergedFavorites,
      records: mergedRecords,
      slashed: mergedSlashed,
      activeBankId,
      tombstones: mergedTombstones
    };
    const fingerprint = await contentFingerprint(snapshot);
    const stats = {
      addedBanks,
      addedQuestions,
      mergedWrong: mergedWrong.length,
      mergedFavorites: mergedFavorites.length,
      mergedRecords: addedRecords,
      mergedNotes: mergedNotesCount,
      mergedSlashed: mergedSlashed.length
    };
    return {
      snapshot,
      stats,
      changed: fingerprint !== localHash,
      summary: statsToSummary(stats),
      fingerprint
    };
  }

  // -------------------- Web State Converters --------------------

  function webStateToSnapshot(state) {
    const banks = (state.banks || []).map(b => ({
      id: String(b.id || ''),
      name: String(b.name || ''),
      groupName: String(b.groupName || '未分组'),
      chapters: Array.isArray(b.chapters) ? cloneJson(b.chapters) : [],
      practicedIds: Array.isArray(b.practicedIds) ? b.practicedIds.map(String) : [],
      questions: (b.questions || []).map(normalizeQuestionForMerge),
      studyNotes: b.studyNotes && typeof b.studyNotes === 'object' ? cloneJson(b.studyNotes) : {}
    }));
    const bankMap = new Map(banks.map(b => [b.id, b]));
    const wrong = [];
    Object.entries(state.wrongBook || {}).forEach(([bid, entries]) => {
      const bank = bankMap.get(bid);
      const qMap = new Map(((bank && bank.questions) || []).map(q => [q.id, q]));
      (entries || []).forEach(e => {
        if (!e || !e.id) return;
        const q = qMap.get(e.id) || (e.nativeQuestion && typeof e.nativeQuestion === 'object' ? e.nativeQuestion : null);
        if (!q) return;
        const lw = parseTs(e.lastWrongAt, parseTs(e.timestamp, Date.now()));
        wrong.push({
          bankId: bid,
          bankName: (bank && bank.name) || '',
          question: normalizeQuestionForMerge(q),
          lastAnswer: Array.isArray(e.lastAnswer) ? e.lastAnswer.slice() : [],
          source: e.source || 'web',
          timestamp: Number(e.timestamp || lw),
          reviewed: e.reviewed === true,
          wrongCount: Number(e.wrongCount || 1),
          rightCount: Number(e.rightCount || 0),
          reviewRightCount: Number(e.reviewRightCount || 0),
          streakCorrectCount: Number(e.streakCorrectCount || 0),
          lastWrongAt: lw,
          lastCorrectAt: e.lastCorrectAt ? parseTs(e.lastCorrectAt, null) : null,
          lastReviewedAt: e.lastReviewedAt ? parseTs(e.lastReviewedAt, null) : null,
          nextReviewAt: e.nextReviewAt ? parseTs(e.nextReviewAt, null) : null,
          reviewLevel: Number(e.reviewLevel || 0),
          status: e.status || '未掌握'
        });
      });
    });

    const favorites = [];
    const favMetaAll = (state.crossPlatformMeta && state.crossPlatformMeta.favoriteQuestions) || {};
    Object.entries(state.favorites || {}).forEach(([bid, ids]) => {
      const bank = bankMap.get(bid);
      const qMap = new Map(((bank && bank.questions) || []).map(q => [q.id, q]));
      const meta = favMetaAll[bid] || {};
      (ids || []).forEach(qid => {
        const q = qMap.get(qid) || (meta[qid] && meta[qid].question) || null;
        if (!q) return;
        favorites.push({
          bankId: bid,
          bankName: (bank && bank.name) || '',
          question: normalizeQuestionForMerge(q),
          favoritedAt: Number((meta[qid] && meta[qid].favoritedAt) || 0)
        });
      });
    });

    const slashed = [];
    (state.banks || []).forEach(b => {
      Object.entries(b.slashed || {}).forEach(([qk, ts]) => {
        slashed.push({ bankId: String(b.id), questionKey: String(qk), slashedAt: parseTs(ts, 0) });
      });
    });

    const records = (state.records || []).map(r => {
      const clone = cloneJson(r);
      clone.id = String(clone.id || '');
      clone.timestamp = parseTs(clone.timestamp || clone.date, 0);
      return clone;
    });

    return {
      banks,
      wrong,
      favorites,
      records,
      slashed,
      activeBankId: state.activeBankId || '',
      tombstones: normalizeTombstones(state.syncTombstones)
    };
  }

  function backupDataToSnapshot(data) {
    const root = data && typeof data === 'object' ? data : {};
    const cross = root.crossPlatform && typeof root.crossPlatform === 'object' ? root.crossPlatform : root;
    const banks = (Array.isArray(root.banks) ? root.banks : []).map(b => ({
      id: String(b.id || ''),
      name: String(b.name || b.title || ''),
      groupName: String(b.groupName || '未分组'),
      chapters: Array.isArray(b.chapters) ? cloneJson(b.chapters) : [],
      practicedIds: Array.isArray(b.practicedIds) ? b.practicedIds.map(String) : [],
      questions: (b.questions || []).map(normalizeQuestionForMerge),
      studyNotes: b.studyNotes && typeof b.studyNotes === 'object' ? cloneJson(b.studyNotes) : {}
    }));
    const wrong = (Array.isArray(cross.wrongBook) ? cross.wrongBook : []).map(e => {
      if (!e || !e.question || !e.question.id) return null;
      const lw = parseTs(e.lastWrongAt, parseTs(e.timestamp, Date.now()));
      return {
        bankId: String(e.bankId || ''),
        bankName: String(e.bankName || ''),
        question: normalizeQuestionForMerge(e.question),
        lastAnswer: Array.isArray(e.lastAnswer) ? e.lastAnswer.slice() : [],
        source: e.source || 'lan-sync',
        timestamp: Number(e.timestamp || lw),
        reviewed: e.reviewed === true,
        wrongCount: Number(e.wrongCount || 1),
        rightCount: Number(e.rightCount || 0),
        reviewRightCount: Number(e.reviewRightCount || 0),
        streakCorrectCount: Number(e.streakCorrectCount || 0),
        lastWrongAt: lw,
        lastCorrectAt: e.lastCorrectAt ? parseTs(e.lastCorrectAt, null) : null,
        lastReviewedAt: e.lastReviewedAt ? parseTs(e.lastReviewedAt, null) : null,
        nextReviewAt: e.nextReviewAt ? parseTs(e.nextReviewAt, null) : null,
        reviewLevel: Number(e.reviewLevel || 0),
        status: e.status || '未掌握'
      };
    }).filter(Boolean);

    const favorites = (Array.isArray(cross.favoriteQuestions) ? cross.favoriteQuestions : []).map(e => {
      if (!e || !e.question || !e.question.id) return null;
      return {
        bankId: String(e.bankId || ''),
        bankName: String(e.bankName || ''),
        question: normalizeQuestionForMerge(e.question),
        favoritedAt: Number(e.favoritedAt || 0)
      };
    }).filter(Boolean);

    const slashed = (Array.isArray(cross.slashedQuestions) ? cross.slashedQuestions : []).map(e => ({
      bankId: String(e.bankId || ''),
      questionKey: String(e.questionKey || ''),
      slashedAt: parseTs(e.slashedAt, 0)
    })).filter(e => e.bankId && e.questionKey);

    const rawRecords = Array.isArray(cross.studyRecords) ? cross.studyRecords : (Array.isArray(root.records) ? root.records : []);
    const records = rawRecords.map(r => {
      if (!r || typeof r !== 'object') return null;
      if (Array.isArray(r.details)) {
        return { ...cloneJson(r), id: String(r.id || ''), timestamp: parseTs(r.timestamp || r.date, 0) };
      }
      const ts = parseTs(r.timestamp || r.date, Date.now());
      const qResults = Array.isArray(r.questionResults) ? r.questionResults : [];
      const details = qResults.map(qr => {
        const q = qr.question || {};
        return {
          questionId: String(q.id || ''),
          question: String(q.question || '').slice(0, 120),
          type: String(q.type || 'single').toLowerCase(),
          category: String(q.category || ''),
          chosen: Array.isArray(qr.userAnswer) ? qr.userAnswer.slice() : [],
          userAnswer: Array.isArray(qr.userAnswer) ? qr.userAnswer.slice() : [],
          answer: Array.isArray(q.answer) ? q.answer.slice() : [],
          correct: !!qr.correct,
          score: qr.earnedScore ?? null,
          fullScore: qr.maxScore ?? null,
          elapsedMs: qr.elapsedMs ?? undefined,
          autoScored: qr.autoScored !== false,
          time: new Date(ts).toISOString(),
          sourceBankId: qr.sourceBankId || r.bankId || '',
          sourceBankName: qr.sourceBankName || r.bankName || '',
          nativeQuestion: normalizeQuestionForMerge(q)
        };
      });
      const total = Number(r.total || details.length || 0);
      const correct = Number(r.correct || 0);
      return {
        id: String(r.id || ''),
        mode: r.source || '练习',
        bankId: r.bankId || '',
        bankName: r.bankName || '',
        scopeType: r.scopeType || (r.bankId ? 'BANK' : 'GROUP'),
        scopeName: r.scopeName || r.bankName || '',
        name: r.title || r.source || '练习',
        total,
        answered: details.length || total,
        correct,
        wrong: Math.max(0, total - correct),
        accuracy: total ? Math.round((correct / total) * 100) : 0,
        score: r.earnedScore ?? null,
        totalScore: r.totalScore ?? null,
        date: new Date(ts).toISOString(),
        timestamp: ts,
        duration: r.durationSeconds != null ? Number(r.durationSeconds) : 0,
        details
      };
    }).filter(Boolean);

    return {
      banks,
      wrong,
      favorites,
      records,
      slashed,
      activeBankId: String(root.activeBankId || ''),
      tombstones: normalizeTombstones(root.syncTombstones)
    };
  }

  function applySnapshotToWebState(state, snapshot) {
    const slashedByBank = new Map();
    (snapshot.slashed || []).forEach(s => {
      if (!slashedByBank.has(s.bankId)) slashedByBank.set(s.bankId, {});
      slashedByBank.get(s.bankId)[s.questionKey] = s.slashedAt;
    });

    const oldBankMeta = new Map((state.banks || []).map(b => [String(b.id), b]));
    const nowIso = new Date().toISOString();
    state.banks = (snapshot.banks || []).map(b => {
      const old = oldBankMeta.get(b.id);
      return {
        id: b.id,
        name: b.name,
        groupName: b.groupName || '未分组',
        createdAt: (old && old.createdAt) || nowIso,
        updatedAt: nowIso,
        chapters: cloneJson(b.chapters || []),
        practicedIds: (b.practicedIds || []).slice(),
        slashed: slashedByBank.get(b.id) || {},
        studyNotes: cloneJson(b.studyNotes || {}),
        questions: (b.questions || []).map(cloneJson)
      };
    });

    const wrongBook = {};
    (snapshot.wrong || []).forEach(w => {
      if (!wrongBook[w.bankId]) wrongBook[w.bankId] = [];
      wrongBook[w.bankId].push({
        id: w.question.id,
        reviewed: w.reviewed === true,
        wrongCount: Number(w.wrongCount || 1),
        rightCount: Number(w.rightCount || 0),
        reviewRightCount: Number(w.reviewRightCount || 0),
        streakCorrectCount: Number(w.streakCorrectCount || 0),
        lastWrongAt: w.lastWrongAt ? new Date(w.lastWrongAt).toISOString() : '',
        lastCorrectAt: w.lastCorrectAt ? new Date(w.lastCorrectAt).toISOString() : '',
        lastReviewedAt: w.lastReviewedAt ? new Date(w.lastReviewedAt).toISOString() : '',
        nextReviewAt: w.nextReviewAt ? new Date(w.nextReviewAt).toISOString() : '',
        reviewLevel: Number(w.reviewLevel || 0),
        lastAnswer: Array.isArray(w.lastAnswer) ? w.lastAnswer.slice() : [],
        source: w.source || 'lan-sync',
        timestamp: Number(w.timestamp || w.lastWrongAt || Date.now()),
        status: w.status || '未掌握',
        nativeQuestion: cloneJson(w.question)
      });
    });
    state.wrongBook = wrongBook;

    const favorites = {};
    const favoriteMeta = {};
    (snapshot.favorites || []).forEach(f => {
      if (!favorites[f.bankId]) favorites[f.bankId] = [];
      if (!favoriteMeta[f.bankId]) favoriteMeta[f.bankId] = {};
      favorites[f.bankId].push(f.question.id);
      favoriteMeta[f.bankId][f.question.id] = {
        question: cloneJson(f.question),
        favoritedAt: Number(f.favoritedAt || 0)
      };
    });
    state.favorites = favorites;
    state.crossPlatformMeta = {
      ...(state.crossPlatformMeta || {}),
      favoriteQuestions: favoriteMeta
    };

    state.records = (snapshot.records || []).map(cloneJson);
    state.activeBankId = snapshot.activeBankId || (state.banks[0] ? state.banks[0].id : '');
    state.syncTombstones = normalizeTombstones(snapshot.tombstones);
    return state;
  }

  return {
    emptyTombstones,
    normalizeTombstones,
    isEmptyTombstones,
    mergeTombstones,
    withDeletedBank,
    withDeletedQuestion,
    withRemovedWrong,
    withRemovedFavorite,
    withRemovedSlashed,
    mergeSnapshots,
    contentFingerprint,
    webStateToSnapshot,
    backupDataToSnapshot,
    applySnapshotToWebState
  };
});
