/* Shiroha Quiz+ Web Extension: Positional image markers, zoomable lightbox, pin reference dock & paste helpers */
(function (root, factory) {
  const api = factory(root);
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = api;
  }
  if (root && typeof root === 'object') {
    root.ShirohaPlus = root.ShirohaPlus || {};
    root.ShirohaPlus.image = api;
  }
})(typeof window !== 'undefined' ? window : (typeof globalThis !== 'undefined' ? globalThis : this), function (root) {
  'use strict';

  const IMAGE_MARKER_SRC = '\\[\\[\\s*SHIROHA_IMAGE\\s*:\\s*([A-Za-z0-9_-]{1,64})\\s*\\]\\]';
  const MARKDOWN_IMAGE_SRC = '!\\[([^\\]]{0,120})\\]\\((data:image\\/(?:png|jpeg|jpg|gif|webp|bmp);base64,[^)]+)\\)';
  const DOCX_IMAGE_SRC = '\\[\\[DOCX_IMAGE_\\d+\\]\\]';
  const DATA_URI_RE = /^data:image\/(?:png|jpeg|jpg|gif|webp|bmp);base64,[A-Za-z0-9+/=\r\n]+$/i;
  const SUPPORTED_PASTE_MIMES = new Set(['image/png', 'image/jpeg', 'image/jpg', 'image/webp', 'image/bmp', 'image/gif']);

  const MIN_ZOOM = 0.5;
  const MAX_ZOOM = 5.0;
  const ZOOM_STEP = 0.25;

  const pinState = {
    pinned: false,
    mode: 'sticky', // 'sticky' | 'float' | 'split'
    images: [],
    index: 0,
    zoom: 1,
    panX: 0,
    panY: 0,
    inverted: false,
    whitePlate: true,
    collapsed: false,
    floatPos: null,
    containerSelector: ''
  };

  let initialized = false;
  let activeLightbox = null;
  let floatDockEl = null;
  let pinDockEl = null;
  let pinDockMode = '';
  let pinDockRefs = null;

  function escHtml(value) {
    return String(value == null ? '' : value)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function escapeRegex(value) {
    return String(value || '').replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  }

  function formatMarker(id) {
    const clean = String(id || '').trim();
    return clean ? `[[SHIROHA_IMAGE:${clean}]]` : '';
  }

  function hasImageMarker(text) {
    const re = new RegExp(IMAGE_MARKER_SRC, 'i');
    return re.test(String(text || ''));
  }

  function extractImageMarkers(text) {
    const rawText = String(text || '');
    const re = new RegExp(IMAGE_MARKER_SRC, 'gi');
    const out = [];
    let m;
    while ((m = re.exec(rawText))) {
      out.push({
        raw: m[0],
        id: m[1],
        start: m.index,
        end: m.index + m[0].length
      });
    }
    return out;
  }

  function collectImageTokenRanges(text) {
    const rawText = String(text || '');
    if (!rawText) return [];
    const ranges = [];
    const patterns = [
      new RegExp(IMAGE_MARKER_SRC, 'gi'),
      new RegExp(MARKDOWN_IMAGE_SRC, 'gi'),
      new RegExp(DOCX_IMAGE_SRC, 'gi')
    ];
    for (const re of patterns) {
      let m;
      while ((m = re.exec(rawText))) {
        ranges.push([m.index, m.index + m[0].length]);
      }
    }
    ranges.sort((a, b) => a[0] - b[0] || a[1] - b[1]);
    return ranges;
  }

  function nextImageId(images, text) {
    const used = new Set();
    let maxNum = 0;
    const recordId = rawId => {
      const id = String(rawId || '').trim();
      if (!id) return;
      used.add(id.toLowerCase());
      const m = id.match(/^img_(\d+)$/i);
      if (m) {
        const n = Number(m[1]);
        if (Number.isInteger(n) && n > maxNum) maxNum = n;
      }
    };
    if (Array.isArray(images)) {
      images.forEach(img => {
        if (img && typeof img === 'object') recordId(img.id);
      });
    }
    extractImageMarkers(text).forEach(hit => recordId(hit.id));
    let n = maxNum + 1;
    let candidate = `img_${String(n).padStart(4, '0')}`;
    while (used.has(candidate.toLowerCase())) {
      n++;
      candidate = `img_${String(n).padStart(4, '0')}`;
    }
    return candidate;
  }

  function stripImageMarkers(text, replacement) {
    const rep = replacement === undefined ? '[图片]' : String(replacement);
    const re = new RegExp(IMAGE_MARKER_SRC, 'gi');
    return String(text || '').replace(re, rep);
  }

  function removeImageMarkerById(text, id) {
    const clean = String(id || '').trim();
    if (!clean) return String(text || '');
    const idPat = `\\[\\[\\s*SHIROHA_IMAGE\\s*:\\s*${escapeRegex(clean)}\\s*\\]\\]`;
    const standaloneLineRe = new RegExp(`(?:^|\\r?\\n)[ \\t]*${idPat}[ \\t]*(?=\\r?\\n|$)`, 'gi');
    const inlineRe = new RegExp(idPat, 'gi');
    return String(text || '')
      .replace(standaloneLineRe, '')
      .replace(inlineRe, '')
      .replace(/[ \t]{2,}/g, ' ')
      .replace(/[ \t]+\n/g, '\n')
      .replace(/\n{3,}/g, '\n\n')
      .trim();
  }

  function normalizeImageEntry(img, idx) {
    if (!img || typeof img !== 'object') return null;
    const src = String(img.dataUrl || img.dataUri || img.src || img.localPath || '').trim();
    if (!src) return null;
    const id = String(img.id || `img_${String(idx + 1).padStart(4, '0')}`).trim();
    const alt = String(img.sourceName || img.name || img.alt || `题目图片${idx + 1}`).trim() || `题目图片${idx + 1}`;
    const order = Number(img.order || idx + 1) || (idx + 1);
    return {
      id,
      src,
      alt,
      order,
      width: img.width != null ? img.width : null,
      height: img.height != null ? img.height : null,
      sizeBytes: Number(img.sizeBytes || 0) || 0,
      valid: DATA_URI_RE.test(src)
    };
  }

  function buildImageLookup(images) {
    const list = [];
    const byId = new Map();
    const byOrder = new Map();
    if (Array.isArray(images)) {
      images.forEach((raw, idx) => {
        const entry = normalizeImageEntry(raw, idx);
        if (!entry) return;
        list.push(entry);
        byId.set(entry.id, entry);
        byId.set(entry.id.toLowerCase(), entry);
        if (!byOrder.has(entry.order)) byOrder.set(entry.order, entry);
      });
    }
    return { list, byId, byOrder };
  }

  function resolveImage(lookup, id) {
    if (!lookup || !id) return null;
    const key = String(id).trim();
    const exact = lookup.byId.get(key) || lookup.byId.get(key.toLowerCase());
    if (exact && exact.valid) return exact;
    const ordinalMatch = key.match(/^img_0*(\d+)$/i);
    if (ordinalMatch) {
      const n = Number(ordinalMatch[1]);
      if (Number.isInteger(n) && n >= 1) {
        const ordered = lookup.byOrder.get(n);
        if (ordered && ordered.valid) return ordered;
        const indexed = lookup.list[n - 1];
        if (indexed && indexed.valid) return indexed;
      }
    }
    return null;
  }

  const SAFE_MARKER_ID_RE = /^[A-Za-z0-9_-]{1,64}$/;

  function isSafeMarkerId(id) {
    return SAFE_MARKER_ID_RE.test(String(id == null ? '' : id));
  }

  // 题干里内联的 Markdown data URI 图若在 images 中已有同源条目，改写成 [[SHIROHA_IMAGE:id]]，
  // 避免同一张图同时以内联 base64 与 images 条目存两份（localStorage 配额翻倍）。
  function compactDuplicateInlineImages(text, images) {
    const rawText = String(text || '');
    if (!rawText || !rawText.includes('data:image/') || !Array.isArray(images) || !images.length) return rawText;
    const srcToId = new Map();
    images.forEach((img, idx) => {
      const entry = normalizeImageEntry(img, idx);
      if (entry && entry.valid && isSafeMarkerId(entry.id) && !srcToId.has(entry.src)) srcToId.set(entry.src, entry.id);
    });
    if (!srcToId.size) return rawText;
    const re = new RegExp(MARKDOWN_IMAGE_SRC, 'gi');
    return rawText.replace(re, (full, alt, src) => (srcToId.has(src) ? formatMarker(srcToId.get(src)) : full));
  }

  function renderFigureHtml(img, opts) {
    const options = opts || {};
    const src = String((img && (img.src || img.dataUrl || img.localPath)) || '').trim();
    if (!src || !DATA_URI_RE.test(src)) return '';
    const alt = String((img && (img.alt || img.sourceName)) || '题目图片').trim() || '题目图片';
    const id = String((img && img.id) || '').trim();
    // Preserve exact legacy HTML for option mode so choiceContent() regex in app.js stays intact
    if (options.mode === 'option') {
      return `<figure class="question-media question-rich-media"><img class="question-image" src="${escHtml(src)}" alt="${escHtml(alt)}" loading="lazy"></figure>`;
    }
    const idAttr = id ? ` data-plus-img-id="${escHtml(id)}"` : '';
    // 有原始像素宽高时输出 width/height，浏览器可提前确定纵横比，减少图片解码后的布局跳动
    const widthPx = Number(img && img.width);
    const heightPx = Number(img && img.height);
    const sizeAttrs = (Number.isFinite(widthPx) && widthPx > 0 && Number.isFinite(heightPx) && heightPx > 0)
      ? ` width="${Math.round(widthPx)}" height="${Math.round(heightPx)}"`
      : '';
    return `<figure class="question-media question-rich-media plus-img-figure"${idAttr} data-plus-img-alt="${escHtml(alt)}">` +
      `<div class="plus-img-stage">` +
      `<img class="question-image" src="${escHtml(src)}" alt="${escHtml(alt)}"${sizeAttrs} loading="lazy" decoding="async" tabindex="0" role="button" aria-label="${escHtml('放大查看：' + alt)}" data-plus-zoomable="1">` +
      `</div>` +
      `<div class="plus-img-toolbar" aria-label="图片操作">` +
      `<button type="button" class="plus-img-btn" data-plus-img-action="pin" title="固定对照看图（边看图边作答）">固定对照</button>` +
      `<button type="button" class="plus-img-btn" data-plus-img-action="zoom" title="放大缩放查看">放大</button>` +
      `</div>` +
      `</figure>`;
  }

  function ensureRenderContext(opts) {
    const ctx = opts && typeof opts === 'object' ? opts : {};
    if (!(ctx._renderedIds instanceof Set)) ctx._renderedIds = new Set();
    if (!(ctx._renderedSrcs instanceof Set)) ctx._renderedSrcs = new Set();
    if (!ctx._imageLookup) ctx._imageLookup = buildImageLookup(ctx.images);
    return ctx;
  }

  function renderInlineTextWithImages(raw, opts, renderTextSegmentFn) {
    const text = String(raw == null ? '' : raw);
    const ctx = ensureRenderContext(opts);
    const renderSeg = typeof renderTextSegmentFn === 'function' ? renderTextSegmentFn : escHtml;
    const combinedRe = new RegExp(`(?:${MARKDOWN_IMAGE_SRC})|(?:${IMAGE_MARKER_SRC})`, 'gi');
    let out = '';
    let last = 0;
    let m;
    while ((m = combinedRe.exec(text))) {
      if (m.index > last) {
        out += renderSeg(text.slice(last, m.index), ctx);
      }
      if (m[2] !== undefined) {
        // Inline Markdown data:image
        const alt = m[1] || '题目图片';
        const src = m[2];
        if (DATA_URI_RE.test(src)) {
          ctx._renderedSrcs.add(src);
          out += renderFigureHtml({ id: '', src, alt }, ctx);
        } else {
          out += `<span class="plus-img-missing">[图片无效]</span>`;
        }
      } else if (m[3] !== undefined) {
        // Canonical [[SHIROHA_IMAGE:<id>]] marker
        const markerId = m[3];
        const resolved = resolveImage(ctx._imageLookup, markerId);
        if (resolved) {
          ctx._renderedIds.add(markerId);
          ctx._renderedIds.add(markerId.toLowerCase());
          ctx._renderedIds.add(resolved.id);
          ctx._renderedIds.add(resolved.id.toLowerCase());
          ctx._renderedSrcs.add(resolved.src);
          out += renderFigureHtml(resolved, ctx);
        } else {
          out += `<span class="plus-img-missing" data-plus-img-missing="${escHtml(markerId)}">[图片缺失：${escHtml(markerId)}]</span>`;
        }
      }
      last = combinedRe.lastIndex;
    }
    if (last < text.length) {
      out += renderSeg(text.slice(last), ctx);
    }
    return out;
  }

  function collectExcludedImageRefs(questionText, excludeText, lookup) {
    const excludedIds = new Set();
    const excludedSrcs = new Set();
    const exText = String(excludeText || '');
    if (!exText) return { excludedIds, excludedSrcs };
    const qText = String(questionText || '');
    const qIds = new Set();
    extractImageMarkers(qText).forEach(hit => {
      qIds.add(hit.id.toLowerCase());
      const resolved = resolveImage(lookup, hit.id);
      if (resolved) qIds.add(resolved.id.toLowerCase());
    });
    extractImageMarkers(exText).forEach(hit => {
      const resolved = resolveImage(lookup, hit.id);
      const idLow = hit.id.toLowerCase();
      if (qIds.has(idLow)) return;
      if (resolved && qIds.has(resolved.id.toLowerCase())) return;
      excludedIds.add(idLow);
      if (resolved) {
        excludedIds.add(resolved.id.toLowerCase());
        if (!qText.includes(resolved.src)) excludedSrcs.add(resolved.src);
      }
    });
    if (lookup && Array.isArray(lookup.list)) {
      lookup.list.forEach(entry => {
        if (!entry || !entry.valid) return;
        if (qIds.has(entry.id.toLowerCase()) || qText.includes(entry.src)) return;
        if (exText.includes(entry.src)) {
          excludedIds.add(entry.id.toLowerCase());
          excludedSrcs.add(entry.src);
        }
      });
    }
    return { excludedIds, excludedSrcs };
  }

  function renderRemainingStructuredImages(questionText, images, opts) {
    const ctx = ensureRenderContext(opts);
    const lookup = ctx._imageLookup && Array.isArray(images) && images === ctx.images
      ? ctx._imageLookup
      : buildImageLookup(images);
    const list = lookup.list;
    if (!list.length) return '';
    const qText = String(questionText || '');
    const { excludedIds, excludedSrcs } = collectExcludedImageRefs(qText, ctx.excludeText, lookup);
    const rendered = [];
    list.forEach(entry => {
      if (!entry || !entry.valid) return;
      const idLow = entry.id.toLowerCase();
      if (ctx._renderedIds.has(entry.id) || ctx._renderedIds.has(idLow)) return;
      if (ctx._renderedSrcs.has(entry.src)) return;
      if (excludedIds.has(idLow) || excludedSrcs.has(entry.src)) return;
      if (qText && qText.includes(entry.src)) return;
      ctx._renderedIds.add(entry.id);
      ctx._renderedIds.add(idLow);
      ctx._renderedSrcs.add(entry.src);
      rendered.push(renderFigureHtml(entry, ctx));
    });
    return rendered.join('');
  }

  function extractQuestionImagesForDisplay(containerOrQuestion) {
    const out = [];
    const seen = new Set();
    const push = (id, src, alt) => {
      const cleanSrc = String(src || '').trim();
      if (!cleanSrc || seen.has(cleanSrc)) return;
      seen.add(cleanSrc);
      out.push({
        id: String(id || '').trim(),
        src: cleanSrc,
        alt: String(alt || `题目图片${out.length + 1}`).trim() || `题目图片${out.length + 1}`
      });
    };

    if (!containerOrQuestion) return out;

    // DOM Element case
    if (typeof containerOrQuestion.querySelectorAll === 'function') {
      const imgs = containerOrQuestion.querySelectorAll('img.question-image');
      imgs.forEach(img => {
        if (img.closest && (img.closest('.choice-media') || img.closest('#p-feedback') || img.closest('.feedback'))) return;
        const fig = img.closest ? img.closest('.plus-img-figure') : null;
        push(
          (fig && fig.getAttribute('data-plus-img-id')) || '',
          img.getAttribute('src') || img.src || '',
          img.getAttribute('alt') || (fig && fig.getAttribute('data-plus-img-alt')) || ''
        );
      });
      return out;
    }

    // Question object case
    if (typeof containerOrQuestion === 'object') {
      const q = containerOrQuestion;
      const lookup = buildImageLookup(q.images);
      const renderedIds = new Set();
      const qText = String(q.question || '');
      const { excludedIds, excludedSrcs } = collectExcludedImageRefs(qText, q.analysis, lookup);
      const combinedRe = new RegExp(`(?:${MARKDOWN_IMAGE_SRC})|(?:${IMAGE_MARKER_SRC})`, 'gi');
      let m;
      while ((m = combinedRe.exec(qText))) {
        if (m[2] !== undefined && DATA_URI_RE.test(m[2])) {
          push('', m[2], m[1] || '题目图片');
        } else if (m[3] !== undefined) {
          const resolved = resolveImage(lookup, m[3]);
          if (resolved) {
            renderedIds.add(resolved.id.toLowerCase());
            push(resolved.id, resolved.src, resolved.alt);
          }
        }
      }
      lookup.list.forEach(entry => {
        if (!entry.valid) return;
        const idLow = entry.id.toLowerCase();
        if (renderedIds.has(idLow) || excludedIds.has(idLow) || excludedSrcs.has(entry.src)) return;
        push(entry.id, entry.src, entry.alt);
      });
    }
    return out;
  }

  function bindDraftImagesToQuestions(questions, draftMap) {
    if (!Array.isArray(questions) || !draftMap || typeof draftMap.get !== 'function') return 0;
    let totalBound = 0;
    questions.forEach(q => {
      if (!q || typeof q !== 'object') return;
      const markerHits = [
        ...extractImageMarkers(q.question || ''),
        ...extractImageMarkers(q.analysis || '')
      ];
      if (!markerHits.length) return;
      if (!Array.isArray(q.images)) q.images = [];
      const existingIds = new Set(q.images.map(img => String(img && img.id || '').toLowerCase()).filter(Boolean));
      const existingSrcs = new Set(q.images.map(img => String(img && (img.dataUrl || img.localPath) || '')).filter(Boolean));
      let nextOrder = q.images.reduce((n, img) => Math.max(n, Number(img && img.order || 0)), 0) + 1;
      const uniqueIds = new Set();
      markerHits.forEach(hit => {
        const lower = hit.id.toLowerCase();
        if (uniqueIds.has(lower)) return;
        uniqueIds.add(lower);
        const found = draftMap.get(hit.id) || draftMap.get(lower);
        if (!found) return;
        const src = String(found.dataUrl || found.localPath || '').trim();
        if (!src || !DATA_URI_RE.test(src)) return;
        if (existingIds.has(String(found.id || hit.id).toLowerCase()) || existingSrcs.has(src)) return;
        q.images.push({
          ...found,
          id: found.id || hit.id,
          order: nextOrder++
        });
        existingIds.add(String(found.id || hit.id).toLowerCase());
        existingSrcs.add(src);
        totalBound++;
      });
    });
    return totalBound;
  }

  function insertTextAtCursor(textarea, text) {
    if (!textarea) return '';
    const value = String(textarea.value == null ? '' : textarea.value);
    const insert = String(text == null ? '' : text);
    const start = typeof textarea.selectionStart === 'number' ? textarea.selectionStart : value.length;
    const end = typeof textarea.selectionEnd === 'number' ? textarea.selectionEnd : start;
    const next = value.slice(0, start) + insert + value.slice(end);
    textarea.value = next;
    const nextPos = start + insert.length;
    try {
      if (typeof textarea.setSelectionRange === 'function') {
        textarea.setSelectionRange(nextPos, nextPos);
      }
      if (typeof textarea.focus === 'function') textarea.focus();
    } catch (_) {}
    try {
      if (typeof Event === 'function' && typeof textarea.dispatchEvent === 'function') {
        textarea.dispatchEvent(new Event('input', { bubbles: true }));
      }
    } catch (_) {}
    return next;
  }

  function extractClipboardImageFiles(clipboardData) {
    const out = [];
    if (!clipboardData) return out;
    if (clipboardData.items && clipboardData.items.length) {
      for (let i = 0; i < clipboardData.items.length; i++) {
        const item = clipboardData.items[i];
        if (!item || item.kind !== 'file') continue;
        const mime = String(item.type || '').toLowerCase();
        if (!SUPPORTED_PASTE_MIMES.has(mime)) continue;
        const file = typeof item.getAsFile === 'function' ? item.getAsFile() : null;
        if (file) out.push(file);
      }
    }
    if (!out.length && clipboardData.files && clipboardData.files.length) {
      for (let i = 0; i < clipboardData.files.length; i++) {
        const file = clipboardData.files[i];
        const mime = String((file && file.type) || '').toLowerCase();
        if (SUPPORTED_PASTE_MIMES.has(mime)) out.push(file);
      }
    }
    return out;
  }

  function clampZoom(z) {
    const n = Number(z);
    if (!Number.isFinite(n)) return 1;
    return Math.round(Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, n)) * 1000) / 1000;
  }

  // 平移边界：已缩放内容超出视口的尺寸一半，外加 16px 余量；测量值不完整时返回 Infinity 表示不限制
  function panBoundsForLayout(layoutW, layoutH, viewW, viewH, zoom) {
    const w = Number(layoutW) || 0;
    const h = Number(layoutH) || 0;
    const vw = Number(viewW) || 0;
    const vh = Number(viewH) || 0;
    const z = Number(zoom) || 1;
    if (!w || !h || !vw || !vh) return { maxX: Infinity, maxY: Infinity };
    return {
      maxX: Math.max(0, (w * z - vw) / 2) + 16,
      maxY: Math.max(0, (h * z - vh) / 2) + 16
    };
  }

  function resolveLightboxScope(imgEl) {
    if (!imgEl || !imgEl.closest) return null;
    return imgEl.closest('#edit-image-list-v391')
      || imgEl.closest('#p-feedback')
      || imgEl.closest('.feedback')
      || imgEl.closest('.choice-review')
      || imgEl.closest('.exam-q')
      || imgEl.closest('#practice-card')
      || imgEl.closest('.question-title')
      || imgEl.closest('.question-media')
      || (typeof document !== 'undefined' ? document : null);
  }

  function collectLightboxItemsForImg(imgEl) {
    if (!imgEl || !imgEl.closest) return { items: [], index: 0 };
    const scope = resolveLightboxScope(imgEl);
    const items = [];
    const seen = new Set();
    const targetSrc = String(imgEl.getAttribute?.('src') || imgEl.src || '').trim();
    const insideFeedback = !!(imgEl.closest('#p-feedback') || imgEl.closest('.feedback') || imgEl.closest('.choice-review'));
    if (scope && typeof scope.querySelectorAll === 'function') {
      const imgs = scope.querySelectorAll('img.question-image, .edit-image-row-v391 img');
      imgs.forEach(node => {
        if (node !== imgEl && node.closest) {
          if (node.closest('.choice-media')) return;
          // 题干区打开灯箱时，不把作答后才出现的解析配图（#p-feedback/.feedback/.choice-review）算进翻页列表
          if (!insideFeedback && (node.closest('#p-feedback') || node.closest('.feedback') || node.closest('.choice-review'))) return;
        }
        const src = String(node.getAttribute?.('src') || node.src || '').trim();
        if (!src || seen.has(src)) return;
        seen.add(src);
        const fig = node.closest ? node.closest('.plus-img-figure') : null;
        items.push({
          id: (fig && fig.getAttribute('data-plus-img-id')) || '',
          src,
          alt: node.getAttribute?.('alt') || (fig && fig.getAttribute('data-plus-img-alt')) || `题目图片${items.length + 1}`
        });
      });
    }
    if (!items.length && targetSrc) {
      items.push({
        id: '',
        src: targetSrc,
        alt: imgEl.getAttribute?.('alt') || '题目图片'
      });
    }
    let idx = items.findIndex(it => it.src === targetSrc);
    if (idx < 0) idx = 0;
    return { items, index: idx };
  }

  function openLightbox(imgOrItems, startIndex) {
    if (typeof document === 'undefined' || !document.createElement || !document.body) return null;
    let items = [];
    let index = Number(startIndex || 0) || 0;
    if (Array.isArray(imgOrItems)) {
      items = imgOrItems.filter(it => it && it.src);
    } else if (imgOrItems && (imgOrItems.tagName === 'IMG' || imgOrItems.src)) {
      const collected = collectLightboxItemsForImg(imgOrItems);
      items = collected.items;
      index = collected.index;
    }
    if (!items.length) return null;
    if (index < 0 || index >= items.length) index = 0;

    if (activeLightbox && typeof activeLightbox.close === 'function') {
      try { activeLightbox.close(); } catch (_) {}
    }

    const dialog = document.createElement('dialog');
    dialog.className = 'plus-img-lightbox';
    dialog.setAttribute('aria-label', '图片放大查看');

    let zoom = 1;
    let fitMode = true;
    let panX = 0;
    let panY = 0;
    let inverted = pinState.inverted;
    let whitePlate = pinState.whitePlate;
    let dragging = false;
    let dragStartX = 0;
    let dragStartY = 0;
    let panStartX = 0;
    let panStartY = 0;
    let pinchStartDist = 0;
    let pinchStartZoom = 1;

    dialog.innerHTML =
      `<div class="plus-lb-shell">` +
      `<header class="plus-lb-head">` +
      `<div class="plus-lb-title-wrap"><b class="plus-lb-title"></b><span class="plus-lb-counter"></span></div>` +
      `<div class="plus-lb-actions">` +
      `<button type="button" class="plus-lb-btn" data-lb="out" title="缩小 (-)">−</button>` +
      `<span class="plus-lb-zoom" aria-live="polite">100%</span>` +
      `<button type="button" class="plus-lb-btn" data-lb="in" title="放大 (+)">+</button>` +
      `<button type="button" class="plus-lb-btn" data-lb="fit" title="适应窗口 (0)">适应</button>` +
      `<button type="button" class="plus-lb-btn" data-lb="one" title="原始 1:1 尺寸">1:1</button>` +
      `<button type="button" class="plus-lb-btn" data-lb="plate" title="切换白底/深底托盘">白底</button>` +
      `<button type="button" class="plus-lb-btn" data-lb="invert" title="反色护眼（深色模式阅读黑线图）">反色</button>` +
      `<button type="button" class="plus-lb-btn is-close" data-lb="close" title="关闭 (Esc)">关闭</button>` +
      `</div>` +
      `</header>` +
      `<div class="plus-lb-viewport">` +
      `<button type="button" class="plus-lb-nav is-prev" data-lb="prev" aria-label="上一张">‹</button>` +
      `<div class="plus-lb-stage is-white-plate">` +
      `<img class="plus-lb-img" alt="" draggable="false">` +
      `</div>` +
      `<button type="button" class="plus-lb-nav is-next" data-lb="next" aria-label="下一张">›</button>` +
      `</div>` +
      `</div>`;

    const titleEl = dialog.querySelector('.plus-lb-title');
    const counterEl = dialog.querySelector('.plus-lb-counter');
    const zoomEl = dialog.querySelector('.plus-lb-zoom');
    const viewportEl = dialog.querySelector('.plus-lb-viewport');
    const stageEl = dialog.querySelector('.plus-lb-stage');
    const imgEl = dialog.querySelector('.plus-lb-img');
    const prevBtn = dialog.querySelector('[data-lb="prev"]');
    const nextBtn = dialog.querySelector('[data-lb="next"]');
    const plateBtn = dialog.querySelector('[data-lb="plate"]');
    const invertBtn = dialog.querySelector('[data-lb="invert"]');

    const syncTransform = () => {
      // 缩放与平移必须作用在整块白底托盘（.plus-lb-stage）上，而不是内部的 <img>：
      // 托盘背景是固定布局尺寸的，只缩放 <img> 会让透明 PNG 的图案放大溢出、白底停在原地。
      stageEl.style.transform = `translate(${panX}px, ${panY}px) scale(${zoom})`;
      imgEl.style.transform = '';
      imgEl.classList.toggle('is-natural', !fitMode);
      // 1:1 原图可能大于视口，托盘必须解除尺寸上限，否则白底仍被钳在视口内、图案溢出白底
      stageEl.classList.toggle('is-natural', !fitMode);
      stageEl.classList.toggle('is-white-plate', whitePlate);
      stageEl.classList.toggle('is-inverted', inverted);
      zoomEl.textContent = fitMode ? `${Math.round(zoom * 100)}%` : `1:1 · ${Math.round(zoom * 100)}%`;
      plateBtn.textContent = whitePlate ? '白底' : '深底';
      plateBtn.classList.toggle('is-active', whitePlate);
      invertBtn.classList.toggle('is-active', inverted);
      if (typeof plateBtn.setAttribute === 'function') plateBtn.setAttribute('aria-pressed', String(!!whitePlate));
      if (typeof invertBtn.setAttribute === 'function') invertBtn.setAttribute('aria-pressed', String(!!inverted));
      stageEl.classList.toggle('is-draggable', zoom > 1.01 || !fitMode);
    };

    // 平移边界：以「已缩放图片比视口多出来的部分」为上限，外加 16px 视觉余量，避免把图拖出视野找不回来
    const clampPan = () => {
      const bounds = panBoundsForLayout(stageEl.offsetWidth, stageEl.offsetHeight, viewportEl.clientWidth, viewportEl.clientHeight, zoom);
      if (!Number.isFinite(bounds.maxX) || !Number.isFinite(bounds.maxY)) return;
      panX = Math.max(-bounds.maxX, Math.min(bounds.maxX, panX));
      panY = Math.max(-bounds.maxY, Math.min(bounds.maxY, panY));
    };

    // 以指针位置为锚点缩放：缩放前后指针下的图像内容保持不动（未给坐标时围绕视图中心缩放）
    const setZoom = (nextZoom, anchorX, anchorY) => {
      const target = clampZoom(nextZoom);
      if (!Number.isFinite(target)) return;
      if (typeof anchorX === 'number' && typeof anchorY === 'number' && typeof stageEl.getBoundingClientRect === 'function') {
        const rect = stageEl.getBoundingClientRect();
        const layoutW = Number(stageEl.offsetWidth) || 0;
        if (rect.width > 0 && layoutW > 0) {
          const center0x = rect.left + rect.width / 2 - panX;
          const center0y = rect.top + rect.height / 2 - panY;
          const localX = (anchorX - center0x - panX) / zoom;
          const localY = (anchorY - center0y - panY) / zoom;
          panX = anchorX - center0x - target * localX;
          panY = anchorY - center0y - target * localY;
        }
      }
      zoom = target;
      if (zoom <= 1 && fitMode) {
        panX = 0;
        panY = 0;
      } else {
        clampPan();
      }
      syncTransform();
    };

    const resetFit = () => {
      fitMode = true;
      zoom = 1;
      panX = 0;
      panY = 0;
      syncTransform();
    };

    const renderItem = () => {
      const cur = items[index];
      imgEl.src = cur.src;
      imgEl.alt = cur.alt || '题目图片';
      titleEl.textContent = cur.alt || '题目图片';
      counterEl.textContent = items.length > 1 ? `${index + 1} / ${items.length}` : '';
      prevBtn.hidden = items.length <= 1;
      nextBtn.hidden = items.length <= 1;
      resetFit();
    };

    const switchBy = delta => {
      if (items.length <= 1) return;
      index = (index + delta + items.length) % items.length;
      renderItem();
    };

    const zoomBy = delta => {
      setZoom(zoom + delta);
    };

    dialog.addEventListener('click', e => {
      const btn = e.target.closest?.('[data-lb]');
      if (btn) {
        const act = btn.getAttribute('data-lb');
        if (act === 'close') dialog.close();
        else if (act === 'in') zoomBy(ZOOM_STEP);
        else if (act === 'out') zoomBy(-ZOOM_STEP);
        else if (act === 'fit') resetFit();
        else if (act === 'one') {
          fitMode = false;
          zoom = 1;
          panX = 0;
          panY = 0;
          syncTransform();
        } else if (act === 'plate') {
          whitePlate = !whitePlate;
          pinState.whitePlate = whitePlate;
          saveImagePrefs();
          syncTransform();
        } else if (act === 'invert') {
          inverted = !inverted;
          pinState.inverted = inverted;
          saveImagePrefs();
          syncTransform();
        } else if (act === 'prev') switchBy(-1);
        else if (act === 'next') switchBy(1);
        return;
      }
      if (e.target === dialog || e.target === viewportEl) {
        dialog.close();
      }
    });

    viewportEl.addEventListener('wheel', e => {
      e.preventDefault();
      // 按滚轮增量连续缩放（触控板/高精度滚轮也跟手），并以鼠标位置为锚点；
      // Ctrl+滚轮（触控板双指捏合）用更细的灵敏度。
      const pixelDelta = e.deltaMode === 1 ? e.deltaY * 16 : (e.deltaMode === 2 ? e.deltaY * 100 : e.deltaY);
      const delta = Number.isFinite(pixelDelta) ? pixelDelta : 0;
      const unit = e.ctrlKey ? 0.005 : 0.002;
      const factor = Math.max(0.5, Math.min(2, Math.exp(-delta * unit)));
      setZoom(zoom * factor, e.clientX, e.clientY);
    }, { passive: false });

    stageEl.addEventListener('dblclick', e => {
      e.preventDefault();
      if (zoom > 1.05 || !fitMode) {
        resetFit();
      } else {
        setZoom(2);
      }
    });

    stageEl.addEventListener('pointerdown', e => {
      if (e.button !== 0 || e.pointerType === 'touch') return;
      if (zoom <= 1.01 && fitMode) return;
      dragging = true;
      dragStartX = e.clientX;
      dragStartY = e.clientY;
      panStartX = panX;
      panStartY = panY;
      try { stageEl.setPointerCapture(e.pointerId); } catch (_) {}
    });

    stageEl.addEventListener('pointermove', e => {
      if (!dragging) return;
      panX = panStartX + (e.clientX - dragStartX);
      panY = panStartY + (e.clientY - dragStartY);
      clampPan();
      syncTransform();
    });

    const endDrag = () => { dragging = false; };
    stageEl.addEventListener('pointerup', endDrag);
    stageEl.addEventListener('pointercancel', endDrag);

    stageEl.addEventListener('touchstart', e => {
      if (e.touches.length === 2) {
        const dx = e.touches[0].clientX - e.touches[1].clientX;
        const dy = e.touches[0].clientY - e.touches[1].clientY;
        pinchStartDist = Math.hypot(dx, dy) || 1;
        pinchStartZoom = zoom;
      } else if (e.touches.length === 1 && (zoom > 1.01 || !fitMode)) {
        dragging = true;
        dragStartX = e.touches[0].clientX;
        dragStartY = e.touches[0].clientY;
        panStartX = panX;
        panStartY = panY;
      }
    }, { passive: true });

    stageEl.addEventListener('touchmove', e => {
      if (e.touches.length === 2) {
        e.preventDefault();
        const dx = e.touches[0].clientX - e.touches[1].clientX;
        const dy = e.touches[0].clientY - e.touches[1].clientY;
        const dist = Math.hypot(dx, dy) || 1;
        const midX = (e.touches[0].clientX + e.touches[1].clientX) / 2;
        const midY = (e.touches[0].clientY + e.touches[1].clientY) / 2;
        setZoom(pinchStartZoom * (dist / pinchStartDist), midX, midY);
      } else if (e.touches.length === 1 && dragging) {
        e.preventDefault();
        panX = panStartX + (e.touches[0].clientX - dragStartX);
        panY = panStartY + (e.touches[0].clientY - dragStartY);
        clampPan();
        syncTransform();
      }
    }, { passive: false });

    stageEl.addEventListener('touchend', () => { dragging = false; });

    dialog.addEventListener('keydown', e => {
      if (e.key === '+' || e.key === '=') {
        e.preventDefault();
        zoomBy(ZOOM_STEP);
      } else if (e.key === '-' || e.key === '_') {
        e.preventDefault();
        zoomBy(-ZOOM_STEP);
      } else if (e.key === '0') {
        e.preventDefault();
        resetFit();
      } else if (e.key === 'ArrowLeft') {
        e.preventDefault();
        switchBy(-1);
      } else if (e.key === 'ArrowRight') {
        e.preventDefault();
        switchBy(1);
      }
    });

    const previousFocus = typeof document !== 'undefined' && document.activeElement && typeof document.activeElement.focus === 'function'
      ? document.activeElement
      : null;

    dialog.addEventListener('close', () => {
      if (activeLightbox === dialog) activeLightbox = null;
      dialog.remove();
      // 关闭灯箱后把键盘焦点还给触发它的元素（通常是被点开的那张图）
      if (previousFocus && previousFocus.isConnected !== false) {
        try { previousFocus.focus(); } catch (_) {}
      }
    });

    renderItem();
    document.body.appendChild(dialog);
    activeLightbox = dialog;
    if (typeof dialog.showModal === 'function') dialog.showModal();
    else dialog.setAttribute('open', 'open');
    return dialog;
  }

  function removeFloatDock() {
    if (floatDockEl) {
      floatDockEl.remove();
      floatDockEl = null;
    }
  }

  function getStickyMount() {
    if (typeof document === 'undefined' || !document.getElementById) return null;
    return document.getElementById('plus-img-pin-mount');
  }

  const SPLIT_MIN_WIDTH = 1120; // 与 plus.css 分栏 @media (min-width:1120px) 保持一致
  const PIN_PREFS_KEY = 'shiroha_plus_image_prefs_v1';

  function canSplitMode() {
    if (typeof document === 'undefined' || !document.getElementById) return false;
    if (!getStickyMount()) return false;
    if (!document.getElementById('practice-card')) return false;
    if (typeof window !== 'undefined' && typeof window.innerWidth === 'number' && window.innerWidth < SPLIT_MIN_WIDTH) {
      return false;
    }
    return true;
  }

  function loadImagePrefs() {
    try {
      if (typeof localStorage === 'undefined' || !localStorage || typeof localStorage.getItem !== 'function') return;
      const raw = JSON.parse(localStorage.getItem(PIN_PREFS_KEY) || 'null');
      if (!raw || typeof raw !== 'object') return;
      if (typeof raw.whitePlate === 'boolean') pinState.whitePlate = raw.whitePlate;
      if (typeof raw.inverted === 'boolean') pinState.inverted = raw.inverted;
      if (raw.mode === 'sticky' || raw.mode === 'float' || raw.mode === 'split') pinState.mode = raw.mode;
    } catch (_) {}
  }

  function saveImagePrefs() {
    try {
      if (typeof localStorage === 'undefined' || !localStorage || typeof localStorage.setItem !== 'function') return;
      localStorage.setItem(PIN_PREFS_KEY, JSON.stringify({
        whitePlate: !!pinState.whitePlate,
        inverted: !!pinState.inverted,
        mode: pinState.mode
      }));
    } catch (_) {}
  }

  function pinDockImageKey(images) {
    return (Array.isArray(images) ? images : []).map(it => `${it && it.id || ''}:${it && it.src ? it.src.length : 0}`).join('|');
  }

  function syncPracticeSplitClass(active) {
    if (typeof document === 'undefined' || !document.getElementById) return;
    const card = document.getElementById('practice-card');
    if (card && card.classList && typeof card.classList.toggle === 'function') {
      card.classList.toggle('plus-img-split-active', !!active);
    }
    if (document.body && document.body.classList && typeof document.body.classList.toggle === 'function') {
      document.body.classList.toggle('plus-img-split-body', !!active);
    }
  }

  function syncPinToolbarButton() {
    if (typeof document === 'undefined' || !document.getElementById) return;
    const btn = document.getElementById('p-pin-img-plus');
    if (btn) {
      btn.classList.toggle('is-active', pinState.pinned);
      btn.setAttribute('aria-pressed', pinState.pinned ? 'true' : 'false');
    }
  }

  function closePinDock() {
    pinState.pinned = false;
    pinState.images = [];
    pinState.index = 0;
    pinState.zoom = 1;
    pinState.panX = 0;
    pinState.panY = 0;
    pinState.collapsed = false;
    pinDockEl = null;
    pinDockRefs = null;
    pinDockMode = '';
    const mount = getStickyMount();
    if (mount) mount.innerHTML = '';
    syncPracticeSplitClass(false);
    removeFloatDock();
    syncPinToolbarButton();
  }

  function pinDockTransformStyle() {
    const x = pinState.panX || 0;
    const y = pinState.panY || 0;
    if (Math.abs(pinState.zoom - 1) < 0.001 && !x && !y) return '';
    return `translate(${x}px, ${y}px) scale(${pinState.zoom})`;
  }

  function clampPinPan(refs) {
    const img = refs && refs.img;
    const body = refs && refs.bodyEl;
    if (!img || !body) return;
    const bounds = panBoundsForLayout(img.offsetWidth, img.offsetHeight, body.clientWidth, body.clientHeight, pinState.zoom);
    if (!Number.isFinite(bounds.maxX) || !Number.isFinite(bounds.maxY)) return;
    pinState.panX = Math.max(-bounds.maxX, Math.min(bounds.maxX, pinState.panX || 0));
    pinState.panY = Math.max(-bounds.maxY, Math.min(bounds.maxY, pinState.panY || 0));
  }

  // 增量刷新图钉面板内容：缩放/换图/反色/白底/收起只在原 DOM 上改样式与文本，避免整块重建闪烁
  function syncPinDockContent(dock, refs, effectiveMode) {
    const cur = pinState.images[pinState.index] || pinState.images[0] || {};
    const multi = pinState.images.length > 1;
    if (dock && dock.classList) dock.classList.toggle('is-collapsed', !!pinState.collapsed);
    if (refs.counterEl) refs.counterEl.textContent = multi ? `${pinState.index + 1}/${pinState.images.length}` : '';
    if (refs.prevBtn) refs.prevBtn.hidden = !multi;
    if (refs.nextBtn) refs.nextBtn.hidden = !multi;
    if (refs.zoomEl) refs.zoomEl.textContent = `${Math.round(pinState.zoom * 100)}%`;
    if (refs.invertBtn) refs.invertBtn.classList.toggle('is-active', !!pinState.inverted);
    if (refs.invertBtn && typeof refs.invertBtn.setAttribute === 'function') refs.invertBtn.setAttribute('aria-pressed', String(!!pinState.inverted));
    if (refs.plateBtn) {
      refs.plateBtn.classList.toggle('is-active', !!pinState.whitePlate);
      refs.plateBtn.textContent = pinState.whitePlate ? '白底' : '深底';
      if (typeof refs.plateBtn.setAttribute === 'function') refs.plateBtn.setAttribute('aria-pressed', String(!!pinState.whitePlate));
    }
    if (refs.collapseBtn) {
      refs.collapseBtn.textContent = pinState.collapsed ? '展开' : '收起';
      refs.collapseBtn.title = pinState.collapsed ? '展开' : '收起';
      if (typeof refs.collapseBtn.setAttribute === 'function') refs.collapseBtn.setAttribute('aria-expanded', String(!pinState.collapsed));
    }
    if (refs.bodyEl) {
      refs.bodyEl.classList.toggle('is-white-plate', !!pinState.whitePlate);
      refs.bodyEl.classList.toggle('is-inverted', !!pinState.inverted);
      refs.bodyEl.classList.toggle('is-pannable', pinState.zoom > 1.001);
    }
    if (refs.img) {
      if (refs.src !== cur.src) {
        refs.img.src = cur.src || '';
        refs.src = cur.src || '';
      }
      refs.img.alt = cur.alt || '题目图片';
      refs.img.style.transform = pinDockTransformStyle();
    }
  }

  function renderPinDock() {
    if (typeof document === 'undefined' || !document.body) return;
    const mount = getStickyMount();
    if (!pinState.pinned || !pinState.images.length) {
      if (mount) mount.innerHTML = '';
      syncPracticeSplitClass(false);
      removeFloatDock();
      pinDockEl = null;
      pinDockRefs = null;
      pinDockMode = '';
      syncPinToolbarButton();
      return;
    }
    if (pinState.index < 0 || pinState.index >= pinState.images.length) pinState.index = 0;
    const canSticky = !!mount;
    const canSplit = canSplitMode();
    let effectiveMode = 'float';
    if (pinState.mode === 'split' && canSplit) effectiveMode = 'split';
    else if (pinState.mode === 'split' && canSticky) effectiveMode = 'sticky';
    else if (pinState.mode === 'sticky' && canSticky) effectiveMode = 'sticky';

    // 同一模式且面板还在 DOM 里：只做增量更新（不重建、不重置滚动/焦点）
    if (pinDockEl && pinDockRefs && pinDockMode === effectiveMode && pinDockEl.isConnected !== false) {
      syncPinDockContent(pinDockEl, pinDockRefs, effectiveMode);
      syncPinToolbarButton();
      return;
    }

    const modeButtons = [];
    if (effectiveMode === 'sticky') {
      if (canSplit) modeButtons.push('<button type="button" class="plus-pin-btn" data-pin="mode-split" title="切换宽屏左图右题分栏">分栏</button>');
      modeButtons.push('<button type="button" class="plus-pin-btn" data-pin="mode-float" title="切换浮窗模式">浮窗</button>');
    } else if (effectiveMode === 'split') {
      modeButtons.push('<button type="button" class="plus-pin-btn" data-pin="mode-sticky" title="切换吸顶模式">吸顶</button>');
      modeButtons.push('<button type="button" class="plus-pin-btn" data-pin="mode-float" title="切换浮窗模式">浮窗</button>');
    } else {
      if (canSticky) modeButtons.push('<button type="button" class="plus-pin-btn" data-pin="mode-sticky" title="切换吸顶模式">吸顶</button>');
      if (canSplit) modeButtons.push('<button type="button" class="plus-pin-btn" data-pin="mode-split" title="切换宽屏左图右题分栏">分栏</button>');
    }

    const dock = document.createElement('div');
    dock.className = `plus-img-pin-dock is-${effectiveMode}`;
    dock.setAttribute('role', 'region');
    dock.setAttribute('aria-label', '固定看图对照面板');

    dock.innerHTML =
      `<div class="plus-pin-head">` +
      `<div class="plus-pin-meta"><b>对照看图</b><span class="plus-pin-counter"></span></div>` +
      `<div class="plus-pin-actions">` +
      `<button type="button" class="plus-pin-btn" data-pin="prev" title="上一张" aria-label="上一张">‹</button>` +
      `<button type="button" class="plus-pin-btn" data-pin="next" title="下一张" aria-label="下一张">›</button>` +
      `<button type="button" class="plus-pin-btn" data-pin="out" title="缩小" aria-label="缩小">−</button>` +
      `<span class="plus-pin-zoom" aria-live="polite">100%</span>` +
      `<button type="button" class="plus-pin-btn" data-pin="in" title="放大" aria-label="放大">+</button>` +
      `<button type="button" class="plus-pin-btn" data-pin="invert" title="反色护眼" aria-pressed="false">反色</button>` +
      `<button type="button" class="plus-pin-btn" data-pin="plate" title="切换白底/深底托盘" aria-pressed="true">白底</button>` +
      `<button type="button" class="plus-pin-btn" data-pin="zoom" title="全屏放大" aria-label="全屏放大">全屏</button>` +
      modeButtons.join('') +
      `<button type="button" class="plus-pin-btn" data-pin="collapse" title="收起" aria-expanded="false">收起</button>` +
      `<button type="button" class="plus-pin-btn is-close" data-pin="close" title="关闭对照" aria-label="关闭对照">×</button>` +
      `</div>` +
      `</div>` +
      `<div class="plus-pin-body"><img class="plus-pin-img is-fit" alt="" draggable="false"></div>`;

    const refs = {
      headEl: dock.querySelector('.plus-pin-head'),
      bodyEl: dock.querySelector('.plus-pin-body'),
      img: dock.querySelector('.plus-pin-img'),
      zoomEl: dock.querySelector('.plus-pin-zoom'),
      counterEl: dock.querySelector('.plus-pin-counter'),
      prevBtn: dock.querySelector('[data-pin="prev"]'),
      nextBtn: dock.querySelector('[data-pin="next"]'),
      invertBtn: dock.querySelector('[data-pin="invert"]'),
      plateBtn: dock.querySelector('[data-pin="plate"]'),
      collapseBtn: dock.querySelector('[data-pin="collapse"]'),
      src: null
    };

    dock.addEventListener('click', e => {
      const btn = e.target.closest?.('[data-pin]');
      if (!btn) return;
      const act = btn.getAttribute('data-pin');
      if (act === 'close') {
        closePinDock();
        return;
      }
      if (act === 'zoom') {
        openLightbox(pinState.images, pinState.index);
        return;
      }
      if (act === 'prev' || act === 'next') {
        const n = pinState.images.length;
        pinState.index = (pinState.index + (act === 'next' ? 1 : n - 1)) % n;
        pinState.zoom = 1;
        pinState.panX = 0;
        pinState.panY = 0;
      } else if (act === 'in') {
        pinState.zoom = clampZoom(pinState.zoom + ZOOM_STEP);
      } else if (act === 'out') {
        pinState.zoom = clampZoom(pinState.zoom - ZOOM_STEP);
      } else if (act === 'invert') {
        pinState.inverted = !pinState.inverted;
        saveImagePrefs();
      } else if (act === 'plate') {
        pinState.whitePlate = !pinState.whitePlate;
        saveImagePrefs();
      } else if (act === 'mode-sticky') {
        pinState.mode = 'sticky';
        saveImagePrefs();
      } else if (act === 'mode-split') {
        pinState.mode = 'split';
        pinState.collapsed = false;
        saveImagePrefs();
      } else if (act === 'mode-float' || act === 'mode') {
        pinState.mode = act === 'mode-float' ? 'float' : (effectiveMode === 'sticky' ? 'float' : 'sticky');
        saveImagePrefs();
      } else if (act === 'collapse') {
        pinState.collapsed = !pinState.collapsed;
      }
      if (pinState.zoom <= 1.0001) {
        pinState.panX = 0;
        pinState.panY = 0;
      } else {
        clampPinPan(refs);
      }
      if (act === 'mode-sticky' || act === 'mode-split' || act === 'mode-float' || act === 'mode') {
        renderPinDock();
        return;
      }
      syncPinDockContent(dock, refs, effectiveMode);
    });

    // 放大后可在图内拖动平移（仍受边界限制）
    if (refs.bodyEl && refs.bodyEl.addEventListener) {
      let panning = false;
      let sx = 0, sy = 0, px = 0, py = 0;
      refs.bodyEl.addEventListener('pointerdown', e => {
        if (pinState.zoom <= 1.001) return;
        if (e.target && e.target.closest && e.target.closest('button')) return;
        panning = true;
        sx = e.clientX;
        sy = e.clientY;
        px = pinState.panX || 0;
        py = pinState.panY || 0;
        try { refs.bodyEl.setPointerCapture(e.pointerId); } catch (_) {}
      });
      refs.bodyEl.addEventListener('pointermove', e => {
        if (!panning) return;
        pinState.panX = px + (e.clientX - sx);
        pinState.panY = py + (e.clientY - sy);
        clampPinPan(refs);
        if (refs.img) refs.img.style.transform = pinDockTransformStyle();
      });
      const stopPan = () => { panning = false; };
      refs.bodyEl.addEventListener('pointerup', stopPan);
      refs.bodyEl.addEventListener('pointercancel', stopPan);
    }

    pinDockEl = dock;
    pinDockRefs = refs;
    pinDockMode = effectiveMode;
    syncPinDockContent(dock, refs, effectiveMode);

    if (effectiveMode === 'float') {
      syncPracticeSplitClass(false);
      if (pinState.floatPos) {
        dock.style.left = `${pinState.floatPos.left}px`;
        dock.style.top = `${pinState.floatPos.top}px`;
        dock.style.right = 'auto';
        dock.style.bottom = 'auto';
      }
      const head = refs.headEl;
      if (head) {
        let moving = false;
        let hx = 0, hy = 0, sl = 0, st = 0;
        head.addEventListener('pointerdown', e => {
          if (e.target.closest?.('button')) return;
          const rect = dock.getBoundingClientRect();
          moving = true;
          hx = e.clientX;
          hy = e.clientY;
          sl = rect.left;
          st = rect.top;
          try { head.setPointerCapture(e.pointerId); } catch (_) {}
        });
        head.addEventListener('pointermove', e => {
          if (!moving) return;
          const maxLeft = Math.max(8, window.innerWidth - 160);
          const maxTop = Math.max(8, window.innerHeight - 60);
          const left = Math.max(8, Math.min(maxLeft, sl + (e.clientX - hx)));
          const top = Math.max(8, Math.min(maxTop, st + (e.clientY - hy)));
          pinState.floatPos = { left, top };
          dock.style.left = `${left}px`;
          dock.style.top = `${top}px`;
          dock.style.right = 'auto';
          dock.style.bottom = 'auto';
        });
        const stopMove = () => { moving = false; };
        head.addEventListener('pointerup', stopMove);
        head.addEventListener('pointercancel', stopMove);
      }
      if (mount) mount.innerHTML = '';
      removeFloatDock();
      floatDockEl = dock;
      document.body.appendChild(dock);
    } else {
      removeFloatDock();
      syncPracticeSplitClass(effectiveMode === 'split');
      mount.innerHTML = '';
      mount.appendChild(dock);
    }
    syncPinToolbarButton();
  }

  function openPinDock(container, images, startIndex, options) {
    const opts = options || {};
    let list = Array.isArray(images) ? images.filter(it => it && it.src) : [];
    if (!list.length && container) {
      list = extractQuestionImagesForDisplay(container);
    }
    if (!list.length) return false;
    pinState.pinned = true;
    pinState.images = list;
    pinState.index = Math.max(0, Math.min(list.length - 1, Number(startIndex || 0) || 0));
    pinState.zoom = 1;
    pinState.panX = 0;
    pinState.panY = 0;
    pinState.collapsed = false;
    if (opts.mode === 'float' || opts.mode === 'sticky' || opts.mode === 'split') {
      pinState.mode = opts.mode;
    } else if (pinState.mode !== 'sticky' && pinState.mode !== 'float' && pinState.mode !== 'split') {
      pinState.mode = getStickyMount() ? 'sticky' : 'float';
    }
    renderPinDock();
    return true;
  }

  function togglePinForContainer(containerSelector, q) {
    if (pinState.pinned) {
      closePinDock();
      return false;
    }
    const container = typeof containerSelector === 'string'
      ? (typeof document !== 'undefined' ? document.querySelector(containerSelector) : null)
      : containerSelector;
    let images = extractQuestionImagesForDisplay(q);
    if (!images.length && container) images = extractQuestionImagesForDisplay(container);
    return openPinDock(container, images, 0);
  }

  function syncPinForPractice(containerSelector, q) {
    if (!pinState.pinned) {
      syncPracticeSplitClass(false);
      syncPinToolbarButton();
      return;
    }
    const container = typeof containerSelector === 'string'
      ? (typeof document !== 'undefined' ? document.querySelector(containerSelector) : null)
      : containerSelector;
    let images = extractQuestionImagesForDisplay(q);
    if (!images.length && container) images = extractQuestionImagesForDisplay(container);
    if (!images.length) {
      // 切到无图题：收起对照并解除固定，避免下一道有图题又凭空弹出
      closePinDock();
      return;
    }
    // 同一组图（例如作答后整卡重渲染）保留原有缩放与翻到的图片
    if (pinDockImageKey(pinState.images) === pinDockImageKey(images)) {
      pinState.images = images;
      if (pinState.index < 0 || pinState.index >= images.length) pinState.index = 0;
      renderPinDock();
      return;
    }
    pinState.images = images;
    pinState.index = 0;
    pinState.zoom = 1;
    pinState.panX = 0;
    pinState.panY = 0;
    renderPinDock();
  }

  /* ---- Universal Rich-Text HTML -> Markdown + [[SHIROHA_IMAGE:id]] ---- */
  const SKIP_HTML_TAGS = new Set(['script', 'style', 'noscript', 'template', 'svg', 'head', 'meta', 'link']);
  const BLOCK_HTML_TAGS = new Set(['p', 'div', 'li', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'section', 'article', 'blockquote', 'pre', 'header', 'footer', 'figure', 'figcaption', 'ul', 'ol', 'dl', 'dt', 'dd']);
  const NON_TEXT_INPUT_TYPES = new Set(['hidden', 'checkbox', 'radio', 'button', 'submit', 'reset', 'image', 'file', 'color', 'range']);
  const VOID_HTML_TAGS = new Set(['area', 'base', 'br', 'col', 'embed', 'hr', 'img', 'input', 'link', 'meta', 'param', 'source', 'track', 'wbr']);

  function decodeHtmlEntities(str) {
    return String(str || '')
      .replace(/&nbsp;/gi, ' ')
      .replace(/&lt;/gi, '<')
      .replace(/&gt;/gi, '>')
      .replace(/&quot;/gi, '"')
      .replace(/&#39;|&apos;/gi, "'")
      .replace(/&#(\d+);/g, (_, n) => {
        const code = Number(n);
        return Number.isFinite(code) ? String.fromCodePoint(code) : '';
      })
      .replace(/&#x([0-9a-f]+);/gi, (_, hex) => {
        const code = parseInt(hex, 16);
        return Number.isFinite(code) ? String.fromCodePoint(code) : '';
      })
      .replace(/&amp;/gi, '&');
  }

  function hasRichHtmlStructure(html) {
    const raw = String(html || '');
    if (!raw || !raw.includes('<')) return false;
    if (/<table\b[^>]*>[\s\S]*?<tr\b/i.test(raw)) return true;
    if (/<img\b[^>]*\bsrc\s*=\s*(?:"[^"]+"|'[^']+'|[^\s>]+)/i.test(raw)) return true;
    const inputRe = /<input\b([^>]*)>/gi;
    let m;
    while ((m = inputRe.exec(raw))) {
      const typeMatch = m[1].match(/\btype\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))/i);
      const t = String((typeMatch && (typeMatch[1] || typeMatch[2] || typeMatch[3])) || 'text').toLowerCase();
      if (!NON_TEXT_INPUT_TYPES.has(t)) return true;
    }
    return false;
  }

  function parseHtmlAttrsFallback(attrStr) {
    const attrs = {};
    const re = /([A-Za-z_:][A-Za-z0-9_.:-]*)(?:\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+)))?/g;
    let m;
    while ((m = re.exec(String(attrStr || '')))) {
      const key = m[1].toLowerCase();
      attrs[key] = decodeHtmlEntities(m[2] != null ? m[2] : (m[3] != null ? m[3] : (m[4] != null ? m[4] : '')));
    }
    return attrs;
  }

  function parseHtmlFallbackTree(html) {
    const rootNode = { type: 'el', tag: 'body', attrs: {}, children: [] };
    const stack = [rootNode];
    const tokenRe = /<!--[\s\S]*?-->|<\/?([A-Za-z][A-Za-z0-9:-]*)([^<>]*?)(\/?)>|([^<]+)/g;
    let m;
    while ((m = tokenRe.exec(String(html || '')))) {
      const top = stack[stack.length - 1];
      if (m[0].startsWith('<!--')) continue;
      if (m[4] !== undefined) {
        top.children.push({ type: 'text', value: decodeHtmlEntities(m[4]) });
        continue;
      }
      const rawTag = m[0];
      const tag = m[1].toLowerCase();
      const isClose = rawTag.startsWith('</');
      const isSelfClose = m[3] === '/' || VOID_HTML_TAGS.has(tag);
      if (isClose) {
        for (let i = stack.length - 1; i > 0; i--) {
          if (stack[i].tag === tag) {
            stack.length = i;
            break;
          }
        }
      } else {
        const el = { type: 'el', tag, attrs: parseHtmlAttrsFallback(m[2]), children: [] };
        top.children.push(el);
        if (!isSelfClose) stack.push(el);
      }
    }
    return rootNode;
  }

  function wrapDomNodeAsTree(node) {
    if (!node) return null;
    if (node.nodeType === 3) {
      return { type: 'text', value: node.nodeValue || '' };
    }
    if (node.nodeType !== 1) return null;
    const tag = String(node.tagName || '').toLowerCase();
    const attrs = {};
    if (node.attributes && node.attributes.length) {
      for (let i = 0; i < node.attributes.length; i++) {
        const a = node.attributes[i];
        attrs[String(a.name || '').toLowerCase()] = String(a.value || '');
      }
    }
    const children = [];
    if (node.childNodes && node.childNodes.length) {
      for (let i = 0; i < node.childNodes.length; i++) {
        const wrapped = wrapDomNodeAsTree(node.childNodes[i]);
        if (wrapped) children.push(wrapped);
      }
    }
    return { type: 'el', tag, attrs, children };
  }

  function convertRichHtmlToStructuredText(html, options) {
    const opts = options || {};
    const allocated = Array.isArray(opts.existingImages) ? opts.existingImages.slice() : [];
    const existingText = String(opts.existingText || '');
    const inlineImages = [];
    const pendingImages = [];
    let tableCount = 0;
    let inputCount = 0;
    let imageCount = 0;
    let emittedSoFar = existingText;

    let tree = null;
    if (typeof DOMParser === 'function') {
      try {
        const doc = new DOMParser().parseFromString(String(html || ''), 'text/html');
        if (doc && doc.body) tree = wrapDomNodeAsTree(doc.body);
      } catch (_) {}
    }
    if (!tree) tree = parseHtmlFallbackTree(html);

    const allocateImg = (src, alt) => {
      const id = nextImageId(allocated, emittedSoFar);
      const cleanAlt = String(alt || '').trim() || id;
      allocated.push({ id });
      emittedSoFar += ` ${formatMarker(id)}`;
      imageCount++;
      if (DATA_URI_RE.test(src)) {
        inlineImages.push({
          id,
          dataUrl: src,
          localPath: src,
          sourceName: cleanAlt,
          order: 0,
          width: null,
          height: null,
          sizeBytes: 0
        });
      } else {
        pendingImages.push({ id, src, alt: cleanAlt });
      }
      return formatMarker(id);
    };

    const collectTableRows = (node, rows) => {
      if (!node || node.type !== 'el') return;
      if (SKIP_HTML_TAGS.has(node.tag)) return;
      if (node.tag === 'tr') {
        const cells = [];
        node.children.forEach(ch => {
          if (ch.type === 'el' && (ch.tag === 'th' || ch.tag === 'td')) {
            const rawCell = walk(ch, true)
              .replace(/\r?\n+/g, ' ')
              .replace(/[ \t\u00a0]+/g, ' ')
              .trim()
              .replace(/\|/g, '\\|');
            cells.push(rawCell);
          }
        });
        if (cells.length) rows.push(cells);
        return;
      }
      node.children.forEach(ch => collectTableRows(ch, rows));
    };

    const walk = (node, inTableCell) => {
      if (!node) return '';
      if (node.type === 'text') return node.value;
      if (node.type !== 'el') return '';
      const tag = node.tag;
      if (SKIP_HTML_TAGS.has(tag)) return '';
      if (tag === 'br') return inTableCell ? ' ' : '\n';
      if (tag === 'input') {
        const t = String(node.attrs.type || 'text').toLowerCase();
        if (NON_TEXT_INPUT_TYPES.has(t)) return '';
        inputCount++;
        return '____';
      }
      if (tag === 'img') {
        const src = String(node.attrs.src || '').trim();
        if (!src) return '';
        const w = Number(node.attrs.width || 0);
        const h = Number(node.attrs.height || 0);
        if (w > 0 && w <= 16 && h > 0 && h <= 16) return '';
        const marker = allocateImg(src, node.attrs.alt || node.attrs.title || '');
        return inTableCell ? ` ${marker} ` : `\n${marker}\n`;
      }
      if (tag === 'table') {
        const rows = [];
        collectTableRows(node, rows);
        if (!rows.length) return '';
        const maxCols = rows.reduce((n, r) => Math.max(n, r.length), 0);
        if (rows.length >= 2 && maxCols >= 2) {
          tableCount++;
          const pad = r => Array.from({ length: maxCols }, (_, i) => r[i] || '');
          const header = pad(rows[0]);
          const sep = Array.from({ length: maxCols }, () => '---');
          const lines = [
            `| ${header.join(' | ')} |`,
            `| ${sep.join(' | ')} |`,
            ...rows.slice(1).map(r => `| ${pad(r).join(' | ')} |`)
          ];
          return inTableCell ? lines.join(' ') : `\n${lines.join('\n')}\n`;
        }
        return '\n' + rows.map(r => r.filter(Boolean).join(' ')).filter(Boolean).join('\n') + '\n';
      }
      const inner = node.children.map(ch => walk(ch, inTableCell)).join('');
      if (!inTableCell && BLOCK_HTML_TAGS.has(tag)) {
        return `\n${inner}\n`;
      }
      return inner;
    };

    const text = walk(tree, false)
      .replace(/\r/g, '')
      .replace(/\u00a0/g, ' ')
      .replace(/[ \t]+\n/g, '\n')
      .replace(/\n[ \t]+/g, '\n')
      .replace(/\n{3,}/g, '\n\n')
      .trim();

    return { text, inlineImages, pendingImages, tableCount, inputCount, imageCount };
  }

  /* ---- Local Storage Usage Meter ---- */
  function formatBytes(bytes) {
    const n = Math.max(0, Number(bytes) || 0);
    if (n < 1024) return `${Math.round(n)} B`;
    if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`;
    return `${(n / (1024 * 1024)).toFixed(2)} MB`;
  }

  function measureStorageUsage(storage, stateObj, quotaBytes) {
    const quota = Math.max(1, Number(quotaBytes) || (5 * 1024 * 1024));
    let usedBytes = 0;
    try {
      if (storage && typeof storage.length === 'number' && typeof storage.key === 'function' && typeof storage.getItem === 'function') {
        for (let i = 0; i < storage.length; i++) {
          const k = storage.key(i);
          if (k == null) continue;
          const v = storage.getItem(k);
          usedBytes += (String(k).length + String(v == null ? '' : v).length) * 2;
        }
      }
    } catch (_) {}

    let imageBytes = 0;
    try {
      const seenSrcs = new Set();
      const dataUriRe = /data:image\/[^;,\s)]+;base64,[A-Za-z0-9+/=\r\n]+/gi;
      // 同一张图可能同时出现在 images、题干、解析与多个选项里：统一按源去重，避免重复计入占用
      const addDataUrisIn = val => {
        const s = String(val || '');
        if (!s.includes('data:image/')) return;
        dataUriRe.lastIndex = 0;
        let m;
        while ((m = dataUriRe.exec(s))) {
          if (seenSrcs.has(m[0])) continue;
          seenSrcs.add(m[0]);
          imageBytes += m[0].length * 2;
        }
      };
      const banks = stateObj && Array.isArray(stateObj.banks) ? stateObj.banks : [];
      banks.forEach(bank => {
        const qs = bank && Array.isArray(bank.questions) ? bank.questions : [];
        qs.forEach(q => {
          if (!q || typeof q !== 'object') return;
          if (Array.isArray(q.images)) {
            q.images.forEach(img => {
              const src = String((img && (img.dataUrl || img.dataUri || img.localPath || img.src)) || '');
              if (src.startsWith('data:image/') && !seenSrcs.has(src)) {
                seenSrcs.add(src);
                imageBytes += src.length * 2;
              }
            });
          }
          ['question', 'analysis'].forEach(field => addDataUrisIn(q[field]));
          if (Array.isArray(q.options)) {
            q.options.forEach(opt => addDataUrisIn(opt && opt.text));
          }
        });
      });
    } catch (_) {}

    const percent = Math.min(100, Math.round((usedBytes / quota) * 100));
    const level = percent >= 88 ? 'danger' : (percent >= 70 ? 'warn' : 'ok');
    return { usedBytes, imageBytes, quotaBytes: quota, percent, level };
  }

  function renderStorageMeterHtml(stats) {
    const s = stats || { usedBytes: 0, imageBytes: 0, quotaBytes: 5 * 1024 * 1024, percent: 0, level: 'ok' };
    const note = s.level === 'danger'
      ? '<span class="plus-storage-note is-danger">空间即将用尽，请尽快导出备份或清理大图</span>'
      : (s.level === 'warn'
        ? '<span class="plus-storage-note is-warn">空间占用偏高，建议定期导出备份</span>'
        : '');
    return `<div class="plus-storage-meter is-${escHtml(s.level)}">` +
      `<div class="plus-storage-meta">` +
      `<span>本地存储：<b>${escHtml(formatBytes(s.usedBytes))}</b> / ${escHtml(formatBytes(s.quotaBytes))}（${s.percent}%）</span>` +
      `<span>图片约 ${escHtml(formatBytes(s.imageBytes))}</span>` +
      `</div>` +
      `<div class="plus-storage-track" role="progressbar" aria-valuenow="${s.percent}" aria-valuemin="0" aria-valuemax="100">` +
      `<div class="plus-storage-fill is-${escHtml(s.level)}" style="width:${Math.max(2, s.percent)}%"></div>` +
      `</div>` +
      note +
      `</div>`;
  }

  function init() {
    if (initialized) return;
    if (typeof document === 'undefined' || typeof document.addEventListener !== 'function') return;
    initialized = true;
    document.addEventListener('click', event => {
      const target = event.target;
      if (!target || typeof target.closest !== 'function') return;

      const actionBtn = target.closest('[data-plus-img-action]');
      if (actionBtn) {
        event.preventDefault();
        event.stopPropagation();
        const act = actionBtn.getAttribute('data-plus-img-action');
        const fig = actionBtn.closest('.plus-img-figure');
        const img = fig && fig.querySelector('img.question-image');
        if (act === 'zoom' && img) {
          openLightbox(img);
        } else if (act === 'pin') {
          const examQ = actionBtn.closest('.exam-q');
          const practiceCard = actionBtn.closest('#practice-card');
          const scope = examQ || practiceCard || actionBtn.closest('.question-title') || fig;
          const items = extractQuestionImagesForDisplay(scope);
          const curSrc = img && (img.getAttribute('src') || img.src || '');
          const startIdx = Math.max(0, items.findIndex(it => it.src === curSrc));
          // 考试中强制浮窗以免改造试卷布局；练习/题目区沿用用户上次选择的对照模式（默认吸顶）
          openPinDock(scope, items, startIdx, examQ ? { mode: 'float' } : undefined);
        }
        return;
      }

      const img = target.closest('img.question-image');
      if (img && !img.closest('.choice-media') && !img.closest('.plus-img-lightbox')) {
        event.preventDefault();
        event.stopPropagation();
        openLightbox(img);
      }
    }, true);

    // 键盘可达：Tab 聚焦到带 data-plus-zoomable 的题图后，按 Enter/Space 打开灯箱
    document.addEventListener('keydown', event => {
      const target = event.target;
      if (!target || typeof target.closest !== 'function') return;
      const img = target.closest('img.question-image[data-plus-zoomable]');
      if (!img || img.closest('.choice-media') || img.closest('.plus-img-lightbox')) return;
      if (event.key === 'Enter' || event.key === ' ' || event.key === 'Spacebar') {
        event.preventDefault();
        event.stopPropagation();
        openLightbox(img);
      }
    }, true);

    // 跨过宽屏分栏断点时刷新图钉面板（与 plus.css 的 1120px 媒体查询同源）
    if (typeof window !== 'undefined' && typeof window.matchMedia === 'function') {
      try {
        const splitMq = window.matchMedia(`(min-width: ${SPLIT_MIN_WIDTH}px)`);
        const onSplitChange = () => {
          if (pinState.pinned && pinState.mode === 'split') renderPinDock();
        };
        if (typeof splitMq.addEventListener === 'function') splitMq.addEventListener('change', onSplitChange);
        else if (typeof splitMq.addListener === 'function') splitMq.addListener(onSplitChange);
      } catch (_) {}
    }
  }

  loadImagePrefs();

  return {
    IMAGE_MARKER_SRC,
    DATA_URI_RE,
    formatMarker,
    isSafeMarkerId,
    compactDuplicateInlineImages,
    panBoundsForLayout,
    loadImagePrefs,
    saveImagePrefs,
    hasImageMarker,
    extractImageMarkers,
    collectImageTokenRanges,
    nextImageId,
    stripImageMarkers,
    removeImageMarkerById,
    buildImageLookup,
    resolveImage,
    renderFigureHtml,
    renderInlineTextWithImages,
    renderRemainingStructuredImages,
    extractQuestionImagesForDisplay,
    bindDraftImagesToQuestions,
    insertTextAtCursor,
    extractClipboardImageFiles,
    hasRichHtmlStructure,
    convertRichHtmlToStructuredText,
    formatBytes,
    measureStorageUsage,
    renderStorageMeterHtml,
    resolveLightboxScope,
    collectLightboxItemsForImg,
    openLightbox,
    openPinDock,
    togglePinForContainer,
    syncPinForPractice,
    closePinDock,
    init
  };
});
