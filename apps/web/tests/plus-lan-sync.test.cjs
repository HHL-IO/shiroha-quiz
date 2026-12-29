const assert = require('node:assert/strict');
const nodeCrypto = require('node:crypto');
const lanCrypto = require('../plus/plus-lan-crypto.js');
const lanMerge = require('../plus/plus-lan-merge.js');
const lanSync = require('../plus/plus-lan-sync.js');

async function main() {
  // 1. HMAC-SHA256 signing & verification (exact vector matching LanSyncCrypto.kt & LanSyncBridge.cs)
  const token = '0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef';
  const body = new TextEncoder().encode('hello');
  const ts = 1700000000000;
  const sig = await lanCrypto.signRequest({ pairToken: token, deviceId: 'dev-a', method: 'POST', path: '/lan-sync/exchange', timestampMs: ts, bodyBytes: body });
  const expectedBodyHash = nodeCrypto.createHash('sha256').update(body).digest('hex');
  const expectedSig = nodeCrypto.createHmac('sha256', token).update(`dev-a\nPOST\n/lan-sync/exchange\n${ts}\n${expectedBodyHash}`).digest('hex');
  assert.equal(sig, expectedSig);
  assert.equal(await lanCrypto.verifyRequest({ pairToken: token, deviceId: 'dev-a', method: 'POST', path: '/lan-sync/exchange', timestampHeader: String(ts), signatureHeader: sig, bodyBytes: body, nowMs: ts + 5000 }), true);
  assert.equal(await lanCrypto.verifyRequest({ pairToken: token, deviceId: 'dev-a', method: 'POST', path: '/lan-sync/exchange', timestampHeader: String(ts), signatureHeader: sig, bodyBytes: body, nowMs: ts + 130000 }), false);
  assert.equal(await lanCrypto.verifyRequest({ pairToken: token, deviceId: 'dev-a', method: 'POST', path: '/lan-sync/exchange', timestampHeader: String(ts), signatureHeader: sig, bodyBytes: new TextEncoder().encode('tampered'), nowMs: ts + 5000 }), false);
  assert.match(lanCrypto.generatePin(), /^\d{6}$/);
  assert.match(lanCrypto.generateToken(), /^[0-9a-f]{64}$/);
  console.log('ok - HMAC-SHA256 vector & skew verification');

  // 2. SyncTombstones anti-resurrection + newer re-add wins
  const q1 = { id: 'q1', type: 'single', question: 'Q1', options: [{ key: 'A', text: '1' }], answer: ['A'], analysis: 'old', version: 1 };
  const q2 = { id: 'q2', type: 'single', question: 'Q2', options: [{ key: 'A', text: '2' }], answer: ['A'], analysis: '', version: 1 };
  const q3 = { id: 'q3', type: 'single', question: 'Q3', options: [{ key: 'A', text: '3' }], answer: ['A'], analysis: '', version: 1 };

  const devA = {
    banks: [{ id: 'b1', name: 'Bank 1', groupName: 'G', chapters: [{ id: 'c1', title: 'Ch1' }], practicedIds: ['q1'], questions: [q1, q2], studyNotes: { q1: { text: 'note A', reasons: ['粗心'], excerpts: [] } } }],
    wrong: [{ bankId: 'b1', question: q1, wrongCount: 2, rightCount: 0, reviewRightCount: 0, streakCorrectCount: 0, lastWrongAt: 1000, timestamp: 1000, status: '未掌握' }],
    favorites: [{ bankId: 'b1', question: q2, favoritedAt: 500 }],
    records: [{ id: 'r1', timestamp: 1000, details: [] }],
    slashed: [{ bankId: 'b1', questionKey: 'q2', slashedAt: 600 }],
    activeBankId: 'b1',
    tombstones: lanMerge.withRemovedFavorite(lanMerge.withDeletedQuestion(lanMerge.emptyTombstones(), 'b1', 'q3', 2000), 'b1', 'q2', 1500)
  };
  const devB = {
    banks: [{ id: 'b1', name: 'Bank 1', groupName: 'G', chapters: [], practicedIds: ['q2'], questions: [{ ...q1, analysis: 'updated longer analysis', version: 2 }, q2, q3], studyNotes: { q1: { text: 'note B', reasons: ['概念不清'], excerpts: ['ex1'] } } }],
    wrong: [{ bankId: 'b1', question: q1, wrongCount: 3, rightCount: 1, reviewRightCount: 1, streakCorrectCount: 1, lastWrongAt: 2000, timestamp: 2000, status: '复习中' }],
    favorites: [{ bankId: 'b1', question: q2, favoritedAt: 1200 }, { bankId: 'b1', question: q1, favoritedAt: 3000 }],
    records: [{ id: 'r2', timestamp: 2000, details: [] }],
    slashed: [],
    activeBankId: 'b1',
    tombstones: lanMerge.emptyTombstones()
  };

  const ab = await lanMerge.mergeSnapshots(devA, devB);
  const ba = await lanMerge.mergeSnapshots(devB, devA);
  assert.equal(ab.fingerprint, ba.fingerprint, 'merge must be commutative and converge to identical fingerprint');
  assert.equal(ab.snapshot.banks[0].questions.map(q => q.id).join(','), 'q1,q2'); // q3 deleted by tombstone
  assert.equal(ab.snapshot.banks[0].questions[0].analysis, 'updated longer analysis'); // version 2 wins
  assert.deepEqual(ab.snapshot.favorites.map(f => f.question.id), ['q1']); // q2 unfavorited at 1500 > 1200
  assert.equal(ab.snapshot.wrong[0].wrongCount, 3);
  assert.equal(ab.snapshot.wrong[0].status, '复习中');
  assert.equal(ab.snapshot.records.length, 2);
  assert.equal(ab.snapshot.banks[0].studyNotes.q1.reasons.length, 2);

  // Idempotence: merging already merged result yields changed === false
  const again = await lanMerge.mergeSnapshots(ab.snapshot, devB);
  assert.equal(again.changed, false);

  // Newer re-favorite beats older tombstone
  const refav = { ...devB, favorites: [{ bankId: 'b1', question: q2, favoritedAt: 2500 }] };
  const refavRes = await lanMerge.mergeSnapshots(ab.snapshot, refav);
  assert.ok(refavRes.snapshot.favorites.some(f => f.question.id === 'q2'));
  console.log('ok - SyncTombstones & bidirectional QuizDataMerger convergence');

  // 3. Web state <-> snapshot <-> backup.json round-trip
  const webState = {
    banks: [], wrongBook: {}, favorites: {}, records: [], crossPlatformMeta: { favoriteQuestions: {} }, activeBankId: '', syncTombstones: lanMerge.emptyTombstones()
  };
  lanMerge.applySnapshotToWebState(webState, ab.snapshot);
  assert.equal(webState.banks.length, 1);
  assert.equal(webState.wrongBook.b1.length, 1);
  assert.equal(webState.favorites.b1.length, 1);
  const backSnap = lanMerge.webStateToSnapshot(webState);
  assert.equal(await lanMerge.contentFingerprint(backSnap), ab.fingerprint);

  const androidBackup = {
    kind: 'shiroha_quiz_full_backup',
    activeBankId: 'b1',
    banks: [{ id: 'b1', name: 'Android Bank', groupName: 'G', questions: [q1] }],
    wrongBook: [],
    favoriteQuestions: [],
    studyRecords: [{ id: 'ar1', source: '练习', bankId: 'b1', bankName: 'Android Bank', total: 1, correct: 1, timestamp: 5000, durationSeconds: 12, questionResults: [{ question: q1, userAnswer: ['A'], correct: true, elapsedMs: 12000 }] }],
    syncTombstones: { deletedBanks: { old_b: 999 }, deletedQuestions: {}, removedWrong: {}, removedFavorites: {}, removedSlashed: {} }
  };
  const parsedAndroid = lanMerge.backupDataToSnapshot(androidBackup);
  assert.equal(parsedAndroid.records.length, 1);
  assert.equal(parsedAndroid.records[0].details.length, 1);
  assert.equal(parsedAndroid.tombstones.deletedBanks.old_b, 999);
  console.log('ok - Web state & Android backup JSON round-trip');

  // 4. Atomic merge rollback on QuotaExceededError
  const failingState = { banks: [{ id: 'b_keep', name: 'Keep', groupName: 'G', questions: [q1], slashed: {}, practicedIds: [], studyNotes: {} }], wrongBook: {}, favorites: {}, records: [], crossPlatformMeta: { favoriteQuestions: {} }, activeBankId: 'b_keep', syncTombstones: lanMerge.emptyTombstones() };
  lanSync.setContextForTest({
    getState: () => failingState,
    saveSilent: () => { throw new Error('QuotaExceededError'); },
    renderAll: () => {},
    toast: () => {},
    readZipJson: async () => androidBackup,
    buildZipBytes: async () => new Uint8Array([1, 2, 3])
  }, { deviceId: 'web-test', deviceName: 'Test', autoSyncEnabled: false, pairedPeers: [] });
  await assert.rejects(() => lanSync.mergeIncomingBytesAtomically(new Uint8Array([0])), /已自动回滚/);
  assert.equal(failingState.banks.length, 1);
  assert.equal(failingState.banks[0].id, 'b_keep');
  console.log('ok - atomic merge QuotaExceededError rollback');

  console.log('Plus LAN sync tests passed');
}

main().catch(err => { console.error(err); process.exit(1); });
