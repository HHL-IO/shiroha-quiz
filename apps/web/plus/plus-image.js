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
    mode: 'sticky', // 'sticky' | 'float'
    images: [],
    index: 0,
    zoom: 1,
    inverted: false,
    whitePlate: true,
    collapsed: false,
    floatPos: null,
    containerSelector: ''
  };

  let initialized = false;
  let activeLightbox = null;
  let floatDockEl = null;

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
    return `<figure class="question-media question-rich-media plus-img-figure"${idAttr} data-plus-img-alt="${escHtml(alt)}">` +
      `<div class="plus-img-stage">` +
      `<img class="question-image" src="${escHtml(src)}" alt="${escHtml(alt)}" loading="lazy" data-plus-zoomable="1">` +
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

  function renderRemainingStructuredImages(questionText, images, opts) {
    const ctx = ensureRenderContext(opts);
    const list = ctx._imageLookup && Array.isArray(images) && images === ctx.images
      ? ctx._imageLookup.list
      : buildImageLookup(images).list;
    if (!list.length) return '';
    const qText = String(questionText || '');
    const rendered = [];
    list.forEach(entry => {
      if (!entry || !entry.valid) return;
      if (ctx._renderedIds.has(entry.id) || ctx._renderedIds.has(entry.id.toLowerCase())) return;
      if (ctx._renderedSrcs.has(entry.src)) return;
      if (qText && qText.includes(entry.src)) return;
      ctx._renderedIds.add(entry.id);
      ctx._renderedIds.add(entry.id.toLowerCase());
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
        if (img.closest && img.closest('.choice-media')) return;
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
        if (renderedIds.has(entry.id.toLowerCase())) return;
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
    return Math.round(Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, n)) * 100) / 100;
  }

  function collectLightboxItemsForImg(imgEl) {
    if (!imgEl || !imgEl.closest) return { items: [], index: 0 };
    const scope = imgEl.closest('#edit-image-list-v391')
      || imgEl.closest('.exam-q')
      || imgEl.closest('#practice-card')
      || imgEl.closest('.question-title')
      || imgEl.closest('.question-media')
      || (typeof document !== 'undefined' ? document : null);
    const items = [];
    const seen = new Set();
    const targetSrc = String(imgEl.getAttribute?.('src') || imgEl.src || '').trim();
    if (scope && typeof scope.querySelectorAll === 'function') {
      const imgs = scope.querySelectorAll('img.question-image, .edit-image-row-v391 img');
      imgs.forEach(node => {
        if (node.closest && node.closest('.choice-media') && node !== imgEl) return;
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
      `<span class="plus-lb-zoom">100%</span>` +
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
      imgEl.style.transform = `translate(${panX}px, ${panY}px) scale(${zoom})`;
      imgEl.classList.toggle('is-natural', !fitMode);
      stageEl.classList.toggle('is-white-plate', whitePlate);
      stageEl.classList.toggle('is-inverted', inverted);
      zoomEl.textContent = fitMode ? `${Math.round(zoom * 100)}%` : `1:1 · ${Math.round(zoom * 100)}%`;
      plateBtn.textContent = whitePlate ? '白底' : '深底';
      plateBtn.classList.toggle('is-active', whitePlate);
      invertBtn.classList.toggle('is-active', inverted);
      stageEl.classList.toggle('is-draggable', zoom > 1.01 || !fitMode);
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
      zoom = clampZoom(zoom + delta);
      if (zoom <= 1 && fitMode) {
        panX = 0;
        panY = 0;
      }
      syncTransform();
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
          syncTransform();
        } else if (act === 'invert') {
          inverted = !inverted;
          pinState.inverted = inverted;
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
      zoomBy(e.deltaY < 0 ? ZOOM_STEP : -ZOOM_STEP);
    }, { passive: false });

    stageEl.addEventListener('dblclick', e => {
      e.preventDefault();
      if (zoom > 1.05 || !fitMode) {
        resetFit();
      } else {
        zoom = 2;
        syncTransform();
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
        zoom = clampZoom(pinchStartZoom * (dist / pinchStartDist));
        syncTransform();
      } else if (e.touches.length === 1 && dragging) {
        e.preventDefault();
        panX = panStartX + (e.touches[0].clientX - dragStartX);
        panY = panStartY + (e.touches[0].clientY - dragStartY);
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

    dialog.addEventListener('close', () => {
      if (activeLightbox === dialog) activeLightbox = null;
      dialog.remove();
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
    pinState.collapsed = false;
    const mount = getStickyMount();
    if (mount) mount.innerHTML = '';
    removeFloatDock();
    syncPinToolbarButton();
  }

  function renderPinDock() {
    if (typeof document === 'undefined' || !document.body) return;
    const mount = getStickyMount();
    if (!pinState.pinned || !pinState.images.length) {
      if (mount) mount.innerHTML = '';
      removeFloatDock();
      syncPinToolbarButton();
      return;
    }
    if (pinState.index < 0 || pinState.index >= pinState.images.length) pinState.index = 0;
    const canSticky = !!mount;
    const effectiveMode = pinState.mode === 'sticky' && canSticky ? 'sticky' : 'float';
    const cur = pinState.images[pinState.index];
    const multi = pinState.images.length > 1;

    const dock = document.createElement('div');
    dock.className = `plus-img-pin-dock is-${effectiveMode}${pinState.collapsed ? ' is-collapsed' : ''}`;
    dock.setAttribute('role', 'region');
    dock.setAttribute('aria-label', '固定看图对照面板');

    dock.innerHTML =
      `<div class="plus-pin-head">` +
      `<div class="plus-pin-meta"><b>对照看图</b>${multi ? `<span class="plus-pin-counter">${pinState.index + 1}/${pinState.images.length}</span>` : ''}</div>` +
      `<div class="plus-pin-actions">` +
      (multi ? `<button type="button" class="plus-pin-btn" data-pin="prev" title="上一张">‹</button><button type="button" class="plus-pin-btn" data-pin="next" title="下一张">›</button>` : '') +
      `<button type="button" class="plus-pin-btn" data-pin="out" title="缩小">−</button>` +
      `<span class="plus-pin-zoom">${Math.round(pinState.zoom * 100)}%</span>` +
      `<button type="button" class="plus-pin-btn" data-pin="in" title="放大">+</button>` +
      `<button type="button" class="plus-pin-btn${pinState.inverted ? ' is-active' : ''}" data-pin="invert" title="反色护眼">反色</button>` +
      `<button type="button" class="plus-pin-btn" data-pin="zoom" title="全屏放大">全屏</button>` +
      (canSticky ? `<button type="button" class="plus-pin-btn" data-pin="mode" title="切换吸顶/浮窗">${effectiveMode === 'sticky' ? '浮窗' : '吸顶'}</button>` : '') +
      `<button type="button" class="plus-pin-btn" data-pin="collapse" title="${pinState.collapsed ? '展开' : '收起'}">${pinState.collapsed ? '展开' : '收起'}</button>` +
      `<button type="button" class="plus-pin-btn is-close" data-pin="close" title="关闭对照">×</button>` +
      `</div>` +
      `</div>` +
      `<div class="plus-pin-body${pinState.whitePlate ? ' is-white-plate' : ''}${pinState.inverted ? ' is-inverted' : ''}">` +
      `<img class="plus-pin-img" src="${escHtml(cur.src)}" alt="${escHtml(cur.alt || '题目图片')}" style="width:${Math.round(pinState.zoom * 100)}%">` +
      `</div>`;

    dock.addEventListener('click', e => {
      const btn = e.target.closest?.('[data-pin]');
      if (!btn) return;
      const act = btn.getAttribute('data-pin');
      if (act === 'close') {
        closePinDock();
      } else if (act === 'prev') {
        pinState.index = (pinState.index - 1 + pinState.images.length) % pinState.images.length;
        pinState.zoom = 1;
        renderPinDock();
      } else if (act === 'next') {
        pinState.index = (pinState.index + 1) % pinState.images.length;
        pinState.zoom = 1;
        renderPinDock();
      } else if (act === 'in') {
        pinState.zoom = clampZoom(pinState.zoom + ZOOM_STEP);
        renderPinDock();
      } else if (act === 'out') {
        pinState.zoom = clampZoom(pinState.zoom - ZOOM_STEP);
        renderPinDock();
      } else if (act === 'invert') {
        pinState.inverted = !pinState.inverted;
        renderPinDock();
      } else if (act === 'mode') {
        pinState.mode = effectiveMode === 'sticky' ? 'float' : 'sticky';
        renderPinDock();
      } else if (act === 'collapse') {
        pinState.collapsed = !pinState.collapsed;
        renderPinDock();
      } else if (act === 'zoom') {
        openLightbox(pinState.images, pinState.index);
      }
    });

    if (effectiveMode === 'float') {
      if (pinState.floatPos) {
        dock.style.left = `${pinState.floatPos.left}px`;
        dock.style.top = `${pinState.floatPos.top}px`;
        dock.style.right = 'auto';
        dock.style.bottom = 'auto';
      }
      const head = dock.querySelector('.plus-pin-head');
      if (head) {
        let moving = false;
        let sx = 0, sy = 0, sl = 0, st = 0;
        head.addEventListener('pointerdown', e => {
          if (e.target.closest?.('button')) return;
          const rect = dock.getBoundingClientRect();
          moving = true;
          sx = e.clientX;
          sy = e.clientY;
          sl = rect.left;
          st = rect.top;
          try { head.setPointerCapture(e.pointerId); } catch (_) {}
        });
        head.addEventListener('pointermove', e => {
          if (!moving) return;
          const maxLeft = Math.max(8, window.innerWidth - 160);
          const maxTop = Math.max(8, window.innerHeight - 60);
          const left = Math.max(8, Math.min(maxLeft, sl + (e.clientX - sx)));
          const top = Math.max(8, Math.min(maxTop, st + (e.clientY - sy)));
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
    pinState.collapsed = false;
    if (opts.mode === 'float' || opts.mode === 'sticky') {
      pinState.mode = opts.mode;
    } else {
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
    return openPinDock(container, images, 0, { mode: getStickyMount() ? 'sticky' : 'float' });
  }

  function syncPinForPractice(containerSelector, q) {
    if (!pinState.pinned) {
      syncPinToolbarButton();
      return;
    }
    const container = typeof containerSelector === 'string'
      ? (typeof document !== 'undefined' ? document.querySelector(containerSelector) : null)
      : containerSelector;
    let images = extractQuestionImagesForDisplay(q);
    if (!images.length && container) images = extractQuestionImagesForDisplay(container);
    if (!images.length) {
      const mount = getStickyMount();
      if (mount) mount.innerHTML = '';
      removeFloatDock();
      syncPinToolbarButton();
      return;
    }
    pinState.images = images;
    pinState.index = 0;
    pinState.zoom = 1;
    renderPinDock();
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
          const mode = examQ ? 'float' : (getStickyMount() ? 'sticky' : 'float');
          openPinDock(scope, items, startIdx, { mode });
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
  }

  return {
    IMAGE_MARKER_SRC,
    DATA_URI_RE,
    formatMarker,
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
    openLightbox,
    openPinDock,
    togglePinForContainer,
    syncPinForPractice,
    closePinDock,
    init
  };
});
