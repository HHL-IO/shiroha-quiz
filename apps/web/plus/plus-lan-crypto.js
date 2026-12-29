/* Shiroha Quiz+ Web Extension: HMAC-SHA256 & crypto helpers matching Android LanSyncCrypto.kt */
(function (root, factory) {
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = api;
  }
  if (root && typeof root === 'object') {
    root.ShirohaPlus = root.ShirohaPlus || {};
    root.ShirohaPlus.lanCrypto = api;
  }
})(typeof window !== 'undefined' ? window : (typeof globalThis !== 'undefined' ? globalThis : this), function () {
  'use strict';

  const MAX_TIMESTAMP_SKEW_MS = 120000;

  function getSubtle() {
    const c = typeof globalThis !== 'undefined' && globalThis.crypto;
    if (c && c.subtle) return c.subtle;
    return null;
  }

  function getRandomBytes(length) {
    const out = new Uint8Array(length);
    const c = typeof globalThis !== 'undefined' && globalThis.crypto;
    if (c && typeof c.getRandomValues === 'function') {
      c.getRandomValues(out);
      return out;
    }
    if (typeof require === 'function') {
      const buf = require('node:crypto').randomBytes(length);
      out.set(buf);
      return out;
    }
    for (let i = 0; i < length; i++) out[i] = Math.floor(Math.random() * 256);
    return out;
  }

  function toHex(bytes) {
    let hex = '';
    for (let i = 0; i < bytes.length; i++) {
      hex += bytes[i].toString(16).padStart(2, '0');
    }
    return hex;
  }

  function toUint8Array(data) {
    if (data == null) return new Uint8Array(0);
    if (data instanceof Uint8Array) return data;
    if (data instanceof ArrayBuffer) return new Uint8Array(data);
    if (ArrayBuffer.isView(data)) return new Uint8Array(data.buffer, data.byteOffset, data.byteLength);
    const enc = new TextEncoder();
    return enc.encode(String(data));
  }

  async function sha256Hex(data) {
    const bytes = toUint8Array(data);
    const subtle = getSubtle();
    if (subtle) {
      const digest = await subtle.digest('SHA-256', bytes);
      return toHex(new Uint8Array(digest));
    }
    const nodeCrypto = require('node:crypto');
    return nodeCrypto.createHash('sha256').update(bytes).digest('hex');
  }

  async function hmacSha256Hex(secret, message) {
    const keyBytes = toUint8Array(secret);
    const msgBytes = toUint8Array(message);
    const subtle = getSubtle();
    if (subtle) {
      const key = await subtle.importKey('raw', keyBytes, { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
      const sig = await subtle.sign('HMAC', key, msgBytes);
      return toHex(new Uint8Array(sig));
    }
    const nodeCrypto = require('node:crypto');
    return nodeCrypto.createHmac('sha256', keyBytes).update(msgBytes).digest('hex');
  }

  function constantTimeEquals(a, b) {
    const sa = toUint8Array(a);
    const sb = toUint8Array(b);
    if (sa.length !== sb.length) return false;
    let diff = 0;
    for (let i = 0; i < sa.length; i++) diff |= sa[i] ^ sb[i];
    return diff === 0;
  }

  async function signRequest(opts) {
    const pairToken = String(opts?.pairToken || '');
    const deviceId = String(opts?.deviceId || '');
    const method = String(opts?.method || 'GET').toUpperCase();
    const path = String(opts?.path || '');
    const timestampMs = Number(opts?.timestampMs);
    const bodyHash = await sha256Hex(opts?.bodyBytes);
    const canonical = `${deviceId}\n${method}\n${path}\n${timestampMs}\n${bodyHash}`;
    return hmacSha256Hex(pairToken, canonical);
  }

  async function verifyRequest(opts) {
    const pairToken = String(opts?.pairToken || '');
    const deviceId = String(opts?.deviceId || '');
    const ts = Number(opts?.timestampHeader);
    const sig = String(opts?.signatureHeader || '').trim().toLowerCase();
    const nowMs = Number.isFinite(opts?.nowMs) ? opts.nowMs : Date.now();
    if (!pairToken || !deviceId || !Number.isFinite(ts) || sig.length !== 64) return false;
    if (Math.abs(nowMs - ts) > MAX_TIMESTAMP_SKEW_MS) return false;
    const expected = await signRequest({
      pairToken,
      deviceId,
      method: opts?.method,
      path: opts?.path,
      timestampMs: ts,
      bodyBytes: opts?.bodyBytes
    });
    return constantTimeEquals(expected, sig);
  }

  function generatePin() {
    const bytes = getRandomBytes(4);
    const num = ((bytes[0] << 24) | (bytes[1] << 16) | (bytes[2] << 8) | bytes[3]) >>> 0;
    return String(num % 1000000).padStart(6, '0');
  }

  function generateToken() {
    return toHex(getRandomBytes(32));
  }

  function generateDeviceId() {
    return 'web-' + toHex(getRandomBytes(8));
  }

  return {
    MAX_TIMESTAMP_SKEW_MS,
    toUint8Array,
    toHex,
    sha256Hex,
    hmacSha256Hex,
    constantTimeEquals,
    signRequest,
    verifyRequest,
    generatePin,
    generateToken,
    generateDeviceId
  };
});
