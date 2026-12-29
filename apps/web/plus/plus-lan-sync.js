/* Shiroha Quiz+ Web Extension: LAN Sync coordinator & Settings UI */
(function (root, factory) {
  const cryptoMod = (typeof module !== 'undefined' && module.exports && typeof require === 'function')
    ? require('./plus-lan-crypto.js')
    : (root && root.ShirohaPlus && root.ShirohaPlus.lanCrypto);
  const mergeMod = (typeof module !== 'undefined' && module.exports && typeof require === 'function')
    ? require('./plus-lan-merge.js')
    : (root && root.ShirohaPlus && root.ShirohaPlus.lanMerge);
  const api = factory(cryptoMod, mergeMod);
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = api;
  }
  if (root && typeof root === 'object') {
    root.ShirohaPlus = root.ShirohaPlus || {};
    root.ShirohaPlus.lanSync = api;
  }
})(typeof window !== 'undefined' ? window : (typeof globalThis !== 'undefined' ? globalThis : this), function (lanCrypto, lanMerge) {
  'use strict';

  const STORAGE_KEY = 'shiroha_plus_lan_sync_v1';
  const PIN_TTL_MS = 5 * 60 * 1000;
  const LOCAL_MUTATION_DEBOUNCE_MS = 8000;
  const AUTO_SYNC_COOLDOWN_MS = 10000;

  let ctx = null;
  let config = null;
  let bridgeInfo = { available: false, lanIp: '', lanPort: -1, lanRunning: false, mDnsRunning: false, discoveredPeers: [] };
  let activePin = '';
  let pinExpiresAt = 0;
  let statusMsg = '';
  let statusError = false;
  let syncingNow = false;
  let applyingRemoteMerge = false;
  let lastSyncAttemptByPeer = new Map();
  let debounceTimer = null;
  let pollTimer = null;
  let pinTickTimer = null;
  let inFlightJobId = null;

  function esc(v) {
    return String(v == null ? '' : v)
      .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
  }

  function formatTime(ts) {
    if (!ts) return '尚未同步';
    try { return new Date(ts).toLocaleString('zh-CN', { hour12: false }); } catch (_) { return ''; }
  }

  function loadStore() {
    let raw = null;
    try {
      raw = typeof localStorage !== 'undefined' ? localStorage.getItem(STORAGE_KEY) : null;
    } catch (_) {}
    let parsed = null;
    try { parsed = raw ? JSON.parse(raw) : null; } catch (_) {}
    const out = {
      deviceId: (parsed && parsed.deviceId) ? String(parsed.deviceId) : lanCrypto.generateDeviceId(),
      deviceName: (parsed && parsed.deviceName) ? String(parsed.deviceName) : 'Shiroha Web',
      autoSyncEnabled: parsed ? parsed.autoSyncEnabled !== false : true,
      pairedPeers: Array.isArray(parsed?.pairedPeers) ? parsed.pairedPeers.filter(p => p && p.peerId && p.pairToken) : []
    };
    saveStore(out);
    return out;
  }

  function saveStore(next) {
    config = next;
    try {
      if (typeof localStorage !== 'undefined') localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
    } catch (_) {}
  }

  function upsertPeer(peer) {
    const list = (config.pairedPeers || []).slice();
    const idx = list.findIndex(p => p.peerId === peer.peerId);
    if (idx >= 0) list[idx] = { ...list[idx], ...peer };
    else list.unshift(peer);
    saveStore({ ...config, pairedPeers: list });
  }

  function removePeer(peerId) {
    const list = (config.pairedPeers || []).filter(p => p.peerId !== peerId);
    saveStore({ ...config, pairedPeers: list });
    pushConfigToBridge();
    renderPanel();
  }

  function setStatus(msg, isError) {
    statusMsg = msg || '';
    statusError = !!isError;
    renderPanel();
  }

  function ensurePin() {
    if (!activePin || Date.now() > pinExpiresAt) {
      regeneratePin(false);
    }
  }

  function regeneratePin(shouldPush = true) {
    activePin = lanCrypto.generatePin();
    pinExpiresAt = Date.now() + PIN_TTL_MS;
    if (shouldPush) pushConfigToBridge();
    renderPanel();
  }

  function peerTokensMap() {
    const map = {};
    (config.pairedPeers || []).forEach(p => { if (p.peerId && p.pairToken) map[p.peerId] = p.pairToken; });
    return map;
  }

  async function computeLocalSummary() {
    if (!ctx) return { contentHash: '', bankCount: 0, wrongCount: 0 };
    const st = ctx.getState();
    const snap = lanMerge.webStateToSnapshot(st);
    const contentHash = await lanMerge.contentFingerprint(snap);
    return {
      contentHash,
      bankCount: (st.banks || []).length,
      wrongCount: Object.values(st.wrongBook || {}).reduce((n, arr) => n + (Array.isArray(arr) ? arr.length : 0), 0)
    };
  }

  async function pushConfigToBridge() {
    if (!bridgeInfo.available || typeof fetch !== 'function') return;
    try {
      ensurePin();
      const summary = await computeLocalSummary();
      await fetch('/__shiroha/lan/config', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'X-Shiroha-Lan': '1' },
        body: JSON.stringify({
          deviceId: config.deviceId,
          deviceName: config.deviceName,
          activePin,
          pinExpiresAt,
          contentHash: summary.contentHash,
          bankCount: summary.bankCount,
          wrongCount: summary.wrongCount,
          peerTokens: peerTokensMap()
        })
      });
    } catch (_) {}
  }

  async function fetchBridgeInfo() {
    if (typeof fetch !== 'function') return bridgeInfo;
    try {
      const res = await fetch('/__shiroha/lan/info', { cache: 'no-store' });
      if (!res.ok) {
        bridgeInfo = { ...bridgeInfo, available: false };
      } else {
        const data = await res.json();
        bridgeInfo = {
          available: !!data.available,
          lanIp: data.lanIp || '',
          lanPort: Number(data.lanPort || -1),
          lanRunning: !!data.lanRunning,
          mDnsRunning: !!data.mDnsRunning,
          discoveredPeers: Array.isArray(data.discoveredPeers) ? data.discoveredPeers : []
        };
      }
    } catch (_) {
      bridgeInfo = { ...bridgeInfo, available: false };
    }
    return bridgeInfo;
  }

  async function lanProxyFetch(opts) {
    const fetchFn = opts.fetchFn || fetch;
    const url = `http://${opts.host}:${opts.port}${opts.path}`;
    const headers = {
      'X-Shiroha-Lan': '1',
      'X-Lan-Method': opts.method,
      'X-Lan-Url': url,
      ...(opts.headers || {})
    };
    const res = await fetchFn('/__shiroha/lan/proxy', {
      method: 'POST',
      headers,
      body: opts.method === 'POST' ? (opts.body || new Uint8Array(0)) : new Uint8Array(0)
    });
    return res;
  }

  async function pairWithPeer(host, port, pin, fetchFn) {
    const cleanHost = String(host || '').trim();
    const cleanPin = String(pin || '').trim();
    const pNum = Number(port);
    if (!cleanHost || !Number.isInteger(pNum) || pNum < 1 || pNum > 65535 || cleanPin.length !== 6) {
      throw new Error('请填写有效的局域网地址、端口和 6 位配对码。');
    }
    const payload = JSON.stringify({
      pin: cleanPin,
      deviceId: config.deviceId,
      deviceName: config.deviceName,
      port: bridgeInfo.lanPort > 0 ? bridgeInfo.lanPort : 0
    });
    const res = await lanProxyFetch({
      host: cleanHost,
      port: pNum,
      method: 'POST',
      path: '/lan-sync/pair',
      headers: { 'Content-Type': 'application/json; charset=utf-8' },
      body: new TextEncoder().encode(payload),
      fetchFn
    });
    const text = await res.text();
    let json = {};
    try { json = JSON.parse(text); } catch (_) {}
    if (!res.ok) throw new Error(json.error || `配对失败 (HTTP ${res.status})`);
    const peer = {
      peerId: json.deviceId,
      peerName: json.deviceName || '未知设备',
      lastHost: cleanHost,
      lastPort: pNum,
      pairToken: json.pairToken,
      lastSyncAt: 0,
      lastSyncSummary: '配对成功'
    };
    upsertPeer(peer);
    await pushConfigToBridge();
    return peer;
  }

  async function fetchPeerStatus(peer, host, port, fetchFn) {
    const path = '/lan-sync/status';
    const ts = Date.now();
    const sig = await lanCrypto.signRequest({
      pairToken: peer.pairToken,
      deviceId: config.deviceId,
      method: 'GET',
      path,
      timestampMs: ts,
      bodyBytes: new Uint8Array(0)
    });
    const res = await lanProxyFetch({
      host, port, method: 'GET', path,
      headers: {
        'X-Shiroha-Device-Id': config.deviceId,
        'X-Shiroha-Timestamp': String(ts),
        'X-Shiroha-Signature': sig
      },
      fetchFn
    });
    if (!res.ok) throw new Error(`状态检查失败 (HTTP ${res.status})`);
    return res.json();
  }

  async function exchangeWithPeer(peer, host, port, zipBytes, fetchFn) {
    const path = '/lan-sync/exchange';
    const ts = Date.now();
    const sig = await lanCrypto.signRequest({
      pairToken: peer.pairToken,
      deviceId: config.deviceId,
      method: 'POST',
      path,
      timestampMs: ts,
      bodyBytes: zipBytes
    });
    const res = await lanProxyFetch({
      host, port, method: 'POST', path,
      headers: {
        'Content-Type': 'application/zip',
        'X-Shiroha-Device-Id': config.deviceId,
        'X-Shiroha-Timestamp': String(ts),
        'X-Shiroha-Signature': sig
      },
      body: zipBytes,
      fetchFn
    });
    if (!res.ok) throw new Error(`同步交换失败 (HTTP ${res.status})`);
    const mergedBuf = new Uint8Array(await res.arrayBuffer());
    const rawSummary = res.headers.get('X-Shiroha-Summary') || '';
    let summary = rawSummary;
    try { summary = decodeURIComponent(rawSummary.replace(/\+/g, ' ')); } catch (_) {}
    return {
      mergedBytes: mergedBuf,
      remoteHash: res.headers.get('X-Shiroha-Content-Hash') || '',
      remoteSummary: summary
    };
  }

  async function mergeIncomingBytesAtomically(incomingBytes) {
    const incomingData = await ctx.readZipJson(incomingBytes);
    const st = ctx.getState();
    const localSnap = lanMerge.webStateToSnapshot(st);
    const remoteSnap = lanMerge.backupDataToSnapshot(incomingData);
    const result = await lanMerge.mergeSnapshots(localSnap, remoteSnap);

    if (result.changed) {
      const backupState = {
        banks: st.banks,
        wrongBook: st.wrongBook,
        favorites: st.favorites,
        crossPlatformMeta: st.crossPlatformMeta,
        records: st.records,
        activeBankId: st.activeBankId,
        syncTombstones: st.syncTombstones
      };
      applyingRemoteMerge = true;
      try {
        lanMerge.applySnapshotToWebState(st, result.snapshot);
        ctx.saveSilent();
      } catch (err) {
        Object.assign(st, backupState);
        throw new Error('合并结果超出浏览器本地存储上限，已自动回滚：' + (err?.message || err));
      } finally {
        applyingRemoteMerge = false;
      }
      ctx.renderAll();
    }
    return result;
  }

  async function syncPeer(peer, opts) {
    const options = opts || {};
    const discovered = (bridgeInfo.discoveredPeers || []).find(d => d.deviceId === peer.peerId);
    const host = options.host || (discovered && discovered.host) || peer.lastHost;
    const port = Number(options.port || (discovered && discovered.port) || peer.lastPort);
    const forceExchange = options.forceExchange !== false;
    if (!host || !port) {
      setStatus(`未找到 ${peer.peerName} 的局域网地址，请确认对方已打开应用。`, true);
      return;
    }
    if (syncingNow) return;
    syncingNow = true;
    lastSyncAttemptByPeer.set(peer.peerId, Date.now());
    try {
      const remoteStatus = await fetchPeerStatus(peer, host, port, options.fetchFn);
      const localSummary = await computeLocalSummary();
      if (!forceExchange && remoteStatus.contentHash && remoteStatus.contentHash === localSummary.contentHash) {
        upsertPeer({
          ...peer,
          peerName: remoteStatus.deviceName || peer.peerName,
          lastHost: host,
          lastPort: port,
          lastSyncAt: Date.now(),
          lastSyncSummary: '已是最新'
        });
        renderPanel();
        return;
      }
      setStatus(`正在与 ${peer.peerName} 双向合并…`, false);
      const localZip = await ctx.buildZipBytes();
      const ex = await exchangeWithPeer(peer, host, port, localZip, options.fetchFn);
      const merged = await mergeIncomingBytesAtomically(ex.mergedBytes);
      upsertPeer({
        ...peer,
        peerName: remoteStatus.deviceName || peer.peerName,
        lastHost: host,
        lastPort: port,
        lastSyncAt: Date.now(),
        lastSyncSummary: merged.summary
      });
      await pushConfigToBridge();
      setStatus(`已完成与 ${peer.peerName} 的同步：${merged.summary}`, false);
      if (ctx.toast) ctx.toast(`局域网同步完成：${merged.summary}`, 'ok');
    } catch (err) {
      setStatus(`同步 ${peer.peerName} 失败：${err?.message || '请确认双方处于同一局域网'}`, true);
    } finally {
      syncingNow = false;
    }
  }

  async function handleInboundExchangeJob(job) {
    if (!job || !job.jobId || inFlightJobId === job.jobId) return;
    inFlightJobId = job.jobId;
    try {
      const reqRes = await fetch(`/__shiroha/lan/job?id=${encodeURIComponent(job.jobId)}`, { cache: 'no-store' });
      if (!reqRes.ok) throw new Error('读取同步数据包失败');
      const incomingBytes = new Uint8Array(await reqRes.arrayBuffer());
      const merged = await mergeIncomingBytesAtomically(incomingBytes);
      const mergedZip = await ctx.buildZipBytes();
      await fetch(`/__shiroha/lan/job-result?id=${encodeURIComponent(job.jobId)}`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/zip',
          'X-Shiroha-Lan': '1',
          'X-Shiroha-Content-Hash': merged.fingerprint,
          'X-Shiroha-Summary': encodeURIComponent(merged.summary)
        },
        body: mergedZip
      });
      const peer = (config.pairedPeers || []).find(p => p.peerId === job.peerId);
      if (peer) {
        upsertPeer({ ...peer, lastSyncAt: Date.now(), lastSyncSummary: merged.summary });
      }
      setStatus(`收到同步：${merged.summary}`, false);
      if (ctx.toast) ctx.toast(`收到局域网同步：${merged.summary}`, 'ok');
    } catch (err) {
      try {
        await fetch(`/__shiroha/lan/job-result?id=${encodeURIComponent(job.jobId)}`, {
          method: 'POST',
          headers: {
            'X-Shiroha-Lan': '1',
            'X-Shiroha-Error': encodeURIComponent(String(err?.message || 'merge failed'))
          },
          body: new Uint8Array(0)
        });
      } catch (_) {}
      setStatus(`入站同步失败：${err?.message || err}`, true);
    } finally {
      inFlightJobId = null;
    }
  }

  async function pollOnce() {
    if (!bridgeInfo.available || typeof fetch !== 'function') return;
    try {
      const res = await fetch('/__shiroha/lan/pending', { cache: 'no-store' });
      if (!res.ok) return;
      const data = await res.json();
      if (Array.isArray(data.pairedEvents) && data.pairedEvents.length) {
        data.pairedEvents.forEach(ev => {
          upsertPeer({
            peerId: ev.peerId,
            peerName: ev.peerName || '未知设备',
            lastHost: ev.host || '',
            lastPort: Number(ev.port || 0),
            pairToken: ev.pairToken,
            lastSyncAt: 0,
            lastSyncSummary: '已配对'
          });
          setStatus(`已与 ${ev.peerName || '新设备'} 完成配对。`, false);
        });
      }
      if (data.pendingExchangeJob) {
        await handleInboundExchangeJob(data.pendingExchangeJob);
      }
    } catch (_) {}
  }

  function schedulePoll() {
    clearTimeout(pollTimer);
    const delay = (typeof document !== 'undefined' && document.hidden) ? 4000 : 1500;
    pollTimer = setTimeout(async () => {
      await pollOnce();
      schedulePoll();
    }, delay);
  }

  function canAutoSyncPeer(peerId) {
    const last = lastSyncAttemptByPeer.get(peerId) || 0;
    return Date.now() - last >= AUTO_SYNC_COOLDOWN_MS;
  }

  function triggerAutoSyncAll() {
    if (!bridgeInfo.available || !config.autoSyncEnabled) return;
    (config.pairedPeers || []).forEach(peer => {
      if (canAutoSyncPeer(peer.peerId)) syncPeer(peer, { forceExchange: false });
    });
  }

  function onLocalContentChanged() {
    if (applyingRemoteMerge || !ctx || !config) return;
    pushConfigToBridge();
    if (!config.autoSyncEnabled || !(config.pairedPeers || []).length) return;
    clearTimeout(debounceTimer);
    debounceTimer = setTimeout(() => triggerAutoSyncAll(), LOCAL_MUTATION_DEBOUNCE_MS);
  }

  function renderPanel() {
    if (typeof document === 'undefined') return;
    const mount = document.getElementById('plus-lan-sync-mount');
    if (!mount) return;
    ensurePin();
    const remainSec = Math.max(0, Math.ceil((pinExpiresAt - Date.now()) / 1000));
    const remainTxt = `${Math.floor(remainSec / 60)}:${String(remainSec % 60).padStart(2, '0')}`;
    const addr = bridgeInfo.lanIp && bridgeInfo.lanPort > 0 ? `${bridgeInfo.lanIp}:${bridgeInfo.lanPort}` : '等待获取…';

    const bridgeBanner = bridgeInfo.available
      ? `<span class="pill">服务已就绪${bridgeInfo.mDnsRunning ? ' · mDNS 已开启' : ' · 仅手动配对'}</span>`
      : `<span class="pill">未检测到本机同步服务</span>`;

    const discoveredHtml = (bridgeInfo.discoveredPeers || []).length
      ? bridgeInfo.discoveredPeers.map(d =>
        `<div class="plus-lan-row"><div><b>${esc(d.deviceName)}</b><small>${esc(d.host)}:${esc(d.port)}</small></div>` +
        `<button type="button" class="ghost mini-btn" data-lan-fill="${esc(d.host)}" data-lan-port="${esc(d.port)}">填入配对</button></div>`
      ).join('')
      : `<p class="muted">暂未发现其他设备，也可直接输入手机/另一台电脑显示的 IP 与端口。</p>`;

    const pairedHtml = (config.pairedPeers || []).length
      ? config.pairedPeers.map(p =>
        `<div class="plus-lan-row"><div><b>${esc(p.peerName)}</b><small>${esc(p.lastHost)}:${esc(p.lastPort || '—')} · ${esc(p.lastSyncSummary || '已配对')} · ${esc(formatTime(p.lastSyncAt))}</small></div>` +
        `<div class="row-actions"><button type="button" class="primary mini-btn" data-lan-sync="${esc(p.peerId)}">立即同步</button>` +
        `<button type="button" class="ghost danger mini-btn" data-lan-unpair="${esc(p.peerId)}">解除</button></div></div>`
      ).join('')
      : `<p class="muted">尚未配对任何设备。首次输入 6 位配对码后，同局域网自动双向同步。</p>`;

    mount.innerHTML = `<div class="card plus-lan-card">
      <div class="section-head"><div><p class="kicker">LAN Sync</p><h3>局域网无服务器同步</h3></div>${bridgeBanner}</div>
      ${bridgeInfo.available ? '' : '<p class="notice warn">请通过新版「打开Shiroha Quiz.cmd」启动 Web 版（若已开着旧窗口请先关闭重启），以启用局域网同步与跨设备发现。</p>'}
      <div class="form-grid">
        <label>本机设备名<input id="plus-lan-device-name" value="${esc(config.deviceName)}" maxlength="24"></label>
        <label>本机局域网地址<div class="plus-lan-inline"><input readonly value="${esc(addr)}"><button type="button" class="ghost mini-btn" id="plus-lan-copy-addr">复制</button></div></label>
      </div>
      <div class="plus-lan-pin-box">
        <div><small>本机 6 位配对码（剩余 ${remainTxt}）</small><div class="plus-lan-pin-code">${esc(activePin)}</div></div>
        <div class="row-actions">
          <label class="plus-overwrite-check"><input type="checkbox" id="plus-lan-auto" ${config.autoSyncEnabled ? 'checked' : ''}>同网自动同步</label>
          <button type="button" class="ghost mini-btn" id="plus-lan-refresh-pin">刷新配对码</button>
        </div>
      </div>
      <div class="plus-lan-section">
        <div class="section-head"><b>自动发现的设备</b><button type="button" class="ghost mini-btn" id="plus-lan-scan">刷新扫描</button></div>
        <div class="plus-lan-list">${discoveredHtml}</div>
      </div>
      <div class="plus-lan-section">
        <b>手动配对新设备</b>
        <div class="form-grid plus-lan-pair-grid">
          <label>对方 IP<input id="plus-lan-peer-host" placeholder="例如 192.168.1.23"></label>
          <label>端口<input id="plus-lan-peer-port" type="number" min="1" max="65535" placeholder="例如 51736"></label>
          <label>6 位配对码<input id="plus-lan-peer-pin" maxlength="6" inputmode="numeric" placeholder="000000"></label>
        </div>
        <div class="actions"><button type="button" class="primary" id="plus-lan-pair-btn" ${bridgeInfo.available ? '' : 'disabled'}>配对并首次同步</button></div>
      </div>
      <div class="plus-lan-section">
        <b>已配对设备</b>
        <div class="plus-lan-list">${pairedHtml}</div>
      </div>
      ${statusMsg ? `<p class="notice ${statusError ? 'warn' : 'ok'} plus-lan-status">${esc(statusMsg)}</p>` : ''}
    </div>`;

    const nameEl = document.getElementById('plus-lan-device-name');
    if (nameEl) nameEl.onchange = () => {
      const next = nameEl.value.trim() || 'Shiroha Web';
      saveStore({ ...config, deviceName: next });
      pushConfigToBridge();
    };
    const autoEl = document.getElementById('plus-lan-auto');
    if (autoEl) autoEl.onchange = () => {
      saveStore({ ...config, autoSyncEnabled: autoEl.checked });
      if (autoEl.checked) triggerAutoSyncAll();
    };
    const copyBtn = document.getElementById('plus-lan-copy-addr');
    if (copyBtn) copyBtn.onclick = () => {
      if (navigator.clipboard && bridgeInfo.lanIp && bridgeInfo.lanPort > 0) {
        navigator.clipboard.writeText(`${bridgeInfo.lanIp}:${bridgeInfo.lanPort}`).catch(() => {});
        if (ctx && ctx.toast) ctx.toast('已复制局域网地址', 'ok');
      }
    };
    const pinBtn = document.getElementById('plus-lan-refresh-pin');
    if (pinBtn) pinBtn.onclick = () => regeneratePin(true);
    const scanBtn = document.getElementById('plus-lan-scan');
    if (scanBtn) scanBtn.onclick = async () => {
      try {
        await fetch('/__shiroha/lan/mdns-refresh', { method: 'POST', headers: { 'X-Shiroha-Lan': '1' } });
      } catch (_) {}
      await fetchBridgeInfo();
      renderPanel();
    };
    mount.querySelectorAll('[data-lan-fill]').forEach(btn => {
      btn.onclick = () => {
        const h = document.getElementById('plus-lan-peer-host');
        const p = document.getElementById('plus-lan-peer-port');
        if (h) h.value = btn.getAttribute('data-lan-fill') || '';
        if (p) p.value = btn.getAttribute('data-lan-port') || '';
        document.getElementById('plus-lan-peer-pin')?.focus();
      };
    });
    const pairBtn = document.getElementById('plus-lan-pair-btn');
    if (pairBtn) pairBtn.onclick = async () => {
      const host = document.getElementById('plus-lan-peer-host')?.value || '';
      const port = document.getElementById('plus-lan-peer-port')?.value || '';
      const pin = document.getElementById('plus-lan-peer-pin')?.value || '';
      try {
        setStatus('正在配对…', false);
        const peer = await pairWithPeer(host, port, pin);
        setStatus(`已配对：${peer.peerName}，正在执行首次同步…`, false);
        await syncPeer(peer, { host: host.trim(), port: Number(port), forceExchange: true });
      } catch (err) {
        setStatus(err?.message || '配对失败', true);
      }
    };
    mount.querySelectorAll('[data-lan-sync]').forEach(btn => {
      btn.onclick = () => {
        const peer = (config.pairedPeers || []).find(p => p.peerId === btn.getAttribute('data-lan-sync'));
        if (peer) syncPeer(peer, { forceExchange: true });
      };
    });
    mount.querySelectorAll('[data-lan-unpair]').forEach(btn => {
      btn.onclick = () => {
        if (confirm('解除该设备的配对？之后如需同步需重新输入配对码。')) {
          removePeer(btn.getAttribute('data-lan-unpair'));
        }
      };
    });
  }

  async function init(context) {
    ctx = context;
    config = loadStore();
    ensurePin();
    renderPanel();
    await fetchBridgeInfo();
    if (bridgeInfo.available) {
      await pushConfigToBridge();
      schedulePoll();
      if (config.autoSyncEnabled && config.pairedPeers.length) {
        setTimeout(() => triggerAutoSyncAll(), 1500);
      }
    }
    renderPanel();
    clearInterval(pinTickTimer);
    pinTickTimer = setInterval(() => {
      if (typeof document !== 'undefined' && document.getElementById('settings')?.classList.contains('active')) {
        if (Date.now() > pinExpiresAt) regeneratePin(true);
        else renderPanel();
      }
    }, 15000);
  }

  return {
    STORAGE_KEY,
    init,
    renderPanel,
    onLocalContentChanged,
    pairWithPeer,
    fetchPeerStatus,
    exchangeWithPeer,
    mergeIncomingBytesAtomically,
    syncPeer,
    handleInboundExchangeJob,
    regeneratePin,
    getConfig: () => config,
    setContextForTest: (c, cfg) => { ctx = c; config = cfg; }
  };
});
