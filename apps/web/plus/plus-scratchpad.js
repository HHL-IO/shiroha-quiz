/* Shiroha Quiz+ Web Extension: Interactive HiDPI dot-grid scratchpad (session-scoped, zero backup pollution) */
(function (root, factory) {
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = api;
  }
  if (root && typeof root === 'object') {
    root.ShirohaPlus = root.ShirohaPlus || {};
    root.ShirohaPlus.scratchpad = api;
  }
})(typeof window !== 'undefined' ? window : (typeof globalThis !== 'undefined' ? globalThis : this), function () {
  'use strict';

  const HEIGHT_PRESETS = { sm: 180, md: 260, lg: 380 };
  const MIN_HEIGHT = 140;
  const MAX_HEIGHT = 520;
  const SIZE_PRESETS = [2, 4, 7];

  const SWATCHES = [
    { id: 'ink', label: '墨色', light: '#1e293b', dark: '#f1f5f9' },
    { id: 'blue', label: '海蓝', light: '#2563eb', dark: '#60a5fa' },
    { id: 'red', label: '朱红', light: '#dc2626', dark: '#f87171' },
    { id: 'green', label: '翠绿', light: '#16a34a', dark: '#4ade80' },
    { id: 'amber', label: '琥珀', light: '#d97706', dark: '#fbbf24' }
  ];

  const session = {
    open: false,
    tool: 'pen', // 'pen' | 'marker' | 'eraser'
    sizeIndex: 1,
    swatchId: 'ink',
    heightPreset: 'md',
    customHeight: HEIGHT_PRESETS.md
  };

  function clampHeight(height) {
    const n = Number(height);
    if (!Number.isFinite(n)) return HEIGHT_PRESETS.md;
    return Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, Math.round(n)));
  }

  function resolveSwatchColor(swatchId, darkMode) {
    const found = SWATCHES.find(s => s.id === swatchId) || SWATCHES[0];
    return darkMode ? found.dark : found.light;
  }

  function createStrokeStore() {
    const map = new Map();
    return {
      getStrokes(key) {
        const k = String(key || '__default__');
        return map.get(k) || [];
      },
      addStroke(key, stroke) {
        if (!stroke || !Array.isArray(stroke.points) || !stroke.points.length) return;
        const k = String(key || '__default__');
        const arr = map.get(k) || [];
        arr.push(stroke);
        map.set(k, arr);
      },
      undo(key) {
        const k = String(key || '__default__');
        const arr = map.get(k);
        if (!arr || !arr.length) return null;
        return arr.pop();
      },
      clear(key) {
        const k = String(key || '__default__');
        map.delete(k);
      },
      count(key) {
        const k = String(key || '__default__');
        return (map.get(k) || []).length;
      }
    };
  }

  const defaultStore = createStrokeStore();

  function buildPanelHtml(options) {
    const opts = options || {};
    const tool = opts.tool || session.tool;
    const sizeIndex = Number.isInteger(opts.sizeIndex) ? opts.sizeIndex : session.sizeIndex;
    const swatchId = opts.swatchId || session.swatchId;
    const height = clampHeight(opts.height != null ? opts.height : session.customHeight);
    const heightPreset = opts.heightPreset || session.heightPreset;
    const darkMode = !!opts.darkMode;

    const toolBtn = (id, label) =>
      `<button type="button" class="plus-sc-btn${tool === id ? ' is-active' : ''}" data-sc-tool="${id}" aria-pressed="${tool === id}">${label}</button>`;

    const sizeDots = SIZE_PRESETS.map((sz, idx) =>
      `<button type="button" class="plus-sc-size${sizeIndex === idx ? ' is-active' : ''}" data-sc-size="${idx}" title="粗细 ${sz}px" aria-label="粗细档位 ${idx + 1}"><i style="width:${sz + 5}px;height:${sz + 5}px"></i></button>`
    ).join('');

    const swatches = SWATCHES.map(sw => {
      const hex = darkMode ? sw.dark : sw.light;
      return `<button type="button" class="plus-sc-swatch${swatchId === sw.id ? ' is-active' : ''}" data-sc-swatch="${sw.id}" title="${sw.label}" aria-label="${sw.label}" style="--sc-dot:${hex}"></button>`;
    }).join('');

    const presets = [
      ['sm', '小'],
      ['md', '中'],
      ['lg', '大']
    ].map(([k, lbl]) =>
      `<button type="button" class="plus-sc-btn is-compact${heightPreset === k ? ' is-active' : ''}" data-sc-height="${k}">${lbl}</button>`
    ).join('');

    return `<div class="plus-scratch-panel" id="plus-scratch-panel" aria-label="演算草稿纸">`
      + `<div class="plus-scratch-toolbar">`
      + `<div class="plus-sc-group">${toolBtn('pen', '钢笔')}${toolBtn('marker', '荧光')}${toolBtn('eraser', '橡皮')}</div>`
      + `<div class="plus-sc-group">${sizeDots}</div>`
      + `<div class="plus-sc-group">${swatches}</div>`
      + `<div class="plus-sc-group plus-sc-right">${presets}`
      + `<button type="button" class="plus-sc-btn is-compact" data-sc-action="undo" title="撤销上一笔">撤销</button>`
      + `<button type="button" class="plus-sc-btn is-compact" data-sc-action="clear" title="清空当前题草稿">清空</button>`
      + `<button type="button" class="plus-sc-btn is-compact is-close" data-sc-action="close" title="收起草稿纸 (D)">收起</button>`
      + `</div></div>`
      + `<div class="plus-scratch-stage" style="height:${height}px"><canvas class="plus-scratch-canvas" aria-label="草稿画布"></canvas></div>`
      + `<div class="plus-scratch-resize" role="separator" aria-orientation="horizontal" title="拖动调整草稿纸高度"><span></span></div>`
      + `</div>`;
  }

  function isOpen() {
    return !!session.open;
  }

  function setOpen(next) {
    session.open = !!next;
    return session.open;
  }

  function toggleOpen() {
    session.open = !session.open;
    return session.open;
  }

  function drawStroke(ctx, stroke, darkMode) {
    if (!stroke || !Array.isArray(stroke.points) || !stroke.points.length) return;
    const pts = stroke.points;
    const baseSize = SIZE_PRESETS[stroke.sizeIndex] || SIZE_PRESETS[1];

    ctx.save();
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';

    if (stroke.tool === 'eraser') {
      ctx.globalCompositeOperation = 'destination-out';
      ctx.strokeStyle = 'rgba(0,0,0,1)';
      ctx.lineWidth = baseSize * 4;
      ctx.globalAlpha = 1;
    } else if (stroke.tool === 'marker') {
      ctx.globalCompositeOperation = 'source-over';
      ctx.strokeStyle = resolveSwatchColor(stroke.swatchId, darkMode);
      ctx.lineWidth = baseSize * 3.2;
      ctx.globalAlpha = 0.28;
    } else {
      ctx.globalCompositeOperation = 'source-over';
      ctx.strokeStyle = resolveSwatchColor(stroke.swatchId, darkMode);
      ctx.lineWidth = baseSize;
      ctx.globalAlpha = 1;
    }

    ctx.beginPath();
    if (pts.length === 1) {
      ctx.moveTo(pts[0].x, pts[0].y);
      ctx.lineTo(pts[0].x + 0.1, pts[0].y + 0.1);
    } else {
      ctx.moveTo(pts[0].x, pts[0].y);
      for (let i = 1; i < pts.length - 1; i++) {
        const midX = (pts[i].x + pts[i + 1].x) * 0.5;
        const midY = (pts[i].y + pts[i + 1].y) * 0.5;
        ctx.quadraticCurveTo(pts[i].x, pts[i].y, midX, midY);
      }
      const last = pts[pts.length - 1];
      ctx.lineTo(last.x, last.y);
    }
    ctx.stroke();
    ctx.restore();
  }

  function mount(hostEl, questionKey, options) {
    if (!hostEl || typeof document === 'undefined') return null;
    const opts = options || {};
    const store = opts.store || defaultStore;
    const darkMode = !!opts.darkMode;
    const key = String(questionKey || '__default__');

    hostEl.innerHTML = buildPanelHtml({
      tool: session.tool,
      sizeIndex: session.sizeIndex,
      swatchId: session.swatchId,
      height: session.customHeight,
      heightPreset: session.heightPreset,
      darkMode
    });

    const panel = hostEl.querySelector('#plus-scratch-panel');
    const stage = hostEl.querySelector('.plus-scratch-stage');
    const canvas = hostEl.querySelector('.plus-scratch-canvas');
    const resizer = hostEl.querySelector('.plus-scratch-resize');
    if (!panel || !stage || !canvas) return null;

    const ctx = canvas.getContext && canvas.getContext('2d');
    let dpr = (typeof window !== 'undefined' && window.devicePixelRatio) || 1;
    let activeStroke = null;
    let drawingPointerId = null;

    function syncCanvasSize() {
      if (!ctx) return;
      dpr = Math.max(1, Math.min(3, (typeof window !== 'undefined' && window.devicePixelRatio) || 1));
      const rect = stage.getBoundingClientRect();
      const w = Math.max(1, Math.floor(rect.width || 600));
      const h = Math.max(MIN_HEIGHT, Math.floor(rect.height || session.customHeight));
      canvas.width = Math.floor(w * dpr);
      canvas.height = Math.floor(h * dpr);
      canvas.style.width = `${w}px`;
      canvas.style.height = `${h}px`;
      redraw();
    }

    function redraw() {
      if (!ctx) return;
      ctx.setTransform(1, 0, 0, 1, 0, 0);
      ctx.clearRect(0, 0, canvas.width, canvas.height);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      const strokes = store.getStrokes(key);
      for (let i = 0; i < strokes.length; i++) {
        drawStroke(ctx, strokes[i], darkMode);
      }
      if (activeStroke) {
        drawStroke(ctx, activeStroke, darkMode);
      }
    }

    function getPoint(event) {
      const rect = canvas.getBoundingClientRect();
      return {
        x: event.clientX - rect.left,
        y: event.clientY - rect.top
      };
    }

    function syncToolbarActive() {
      panel.querySelectorAll('[data-sc-tool]').forEach(btn => {
        const active = btn.dataset.scTool === session.tool;
        btn.classList.toggle('is-active', active);
        btn.setAttribute('aria-pressed', active ? 'true' : 'false');
      });
      panel.querySelectorAll('[data-sc-size]').forEach(btn => {
        btn.classList.toggle('is-active', Number(btn.dataset.scSize) === session.sizeIndex);
      });
      panel.querySelectorAll('[data-sc-swatch]').forEach(btn => {
        btn.classList.toggle('is-active', btn.dataset.scSwatch === session.swatchId);
      });
      panel.querySelectorAll('[data-sc-height]').forEach(btn => {
        btn.classList.toggle('is-active', btn.dataset.scHeight === session.heightPreset);
      });
    }

    panel.querySelectorAll('[data-sc-tool]').forEach(btn => {
      btn.onclick = () => {
        session.tool = btn.dataset.scTool;
        syncToolbarActive();
      };
    });
    panel.querySelectorAll('[data-sc-size]').forEach(btn => {
      btn.onclick = () => {
        session.sizeIndex = Number(btn.dataset.scSize) || 0;
        syncToolbarActive();
      };
    });
    panel.querySelectorAll('[data-sc-swatch]').forEach(btn => {
      btn.onclick = () => {
        session.swatchId = btn.dataset.scSwatch;
        if (session.tool === 'eraser') session.tool = 'pen';
        syncToolbarActive();
      };
    });
    panel.querySelectorAll('[data-sc-height]').forEach(btn => {
      btn.onclick = () => {
        const preset = btn.dataset.scHeight;
        if (HEIGHT_PRESETS[preset]) {
          session.heightPreset = preset;
          session.customHeight = HEIGHT_PRESETS[preset];
          stage.style.height = `${session.customHeight}px`;
          syncToolbarActive();
          syncCanvasSize();
        }
      };
    });

    const undoBtn = panel.querySelector('[data-sc-action="undo"]');
    if (undoBtn) undoBtn.onclick = () => { store.undo(key); redraw(); };
    const clearBtn = panel.querySelector('[data-sc-action="clear"]');
    if (clearBtn) clearBtn.onclick = () => { store.clear(key); redraw(); };
    const closeBtn = panel.querySelector('[data-sc-action="close"]');
    if (closeBtn) {
      closeBtn.onclick = () => {
        session.open = false;
        hostEl.innerHTML = '';
        if (typeof opts.onClose === 'function') opts.onClose();
      };
    }

    // Pointer drawing with capture (mouse / touch / stylus)
    canvas.addEventListener('pointerdown', event => {
      if (event.button !== 0 && event.pointerType === 'mouse') return;
      event.preventDefault();
      drawingPointerId = event.pointerId;
      try { canvas.setPointerCapture(event.pointerId); } catch (_) {}
      activeStroke = {
        tool: session.tool,
        sizeIndex: session.sizeIndex,
        swatchId: session.swatchId,
        points: [getPoint(event)]
      };
      redraw();
    });

    canvas.addEventListener('pointermove', event => {
      if (!activeStroke || event.pointerId !== drawingPointerId) return;
      event.preventDefault();
      const pt = getPoint(event);
      const pts = activeStroke.points;
      const last = pts[pts.length - 1];
      const dx = pt.x - last.x;
      const dy = pt.y - last.y;
      if (dx * dx + dy * dy >= 1.5) {
        pts.push(pt);
        redraw();
      }
    });

    const finishStroke = event => {
      if (!activeStroke || (event && event.pointerId !== drawingPointerId)) return;
      store.addStroke(key, activeStroke);
      activeStroke = null;
      drawingPointerId = null;
      redraw();
    };
    canvas.addEventListener('pointerup', finishStroke);
    canvas.addEventListener('pointercancel', finishStroke);

    // Resize handle drag
    if (resizer) {
      let dragStartY = 0;
      let startHeight = session.customHeight;
      let dragging = false;

      resizer.addEventListener('pointerdown', event => {
        event.preventDefault();
        dragging = true;
        dragStartY = event.clientY;
        startHeight = stage.getBoundingClientRect().height || session.customHeight;
        try { resizer.setPointerCapture(event.pointerId); } catch (_) {}
      });
      resizer.addEventListener('pointermove', event => {
        if (!dragging) return;
        event.preventDefault();
        const nextH = clampHeight(startHeight + (event.clientY - dragStartY));
        session.customHeight = nextH;
        session.heightPreset = '';
        stage.style.height = `${nextH}px`;
        syncToolbarActive();
      });
      const stopDrag = () => {
        if (!dragging) return;
        dragging = false;
        syncCanvasSize();
      };
      resizer.addEventListener('pointerup', stopDrag);
      resizer.addEventListener('pointercancel', stopDrag);
    }

    syncCanvasSize();
    if (typeof requestAnimationFrame === 'function') {
      requestAnimationFrame(syncCanvasSize);
    }

    return { redraw, syncCanvasSize, store };
  }

  let examDrawerCloseCb = null;

  function isExamDrawerOpen() {
    if (typeof document === 'undefined') return false;
    return !!document.getElementById('plus-exam-scratchpad-drawer');
  }

  function closeExamDrawer() {
    if (typeof document === 'undefined') return false;
    const el = document.getElementById('plus-exam-scratchpad-drawer');
    if (!el) return false;
    el.remove();
    const cb = examDrawerCloseCb;
    examDrawerCloseCb = null;
    if (typeof cb === 'function') cb();
    return true;
  }

  function openExamDrawer(examKey, options) {
    if (typeof document === 'undefined') return null;
    const opts = options || {};
    closeExamDrawer();
    const drawer = document.createElement('div');
    drawer.id = 'plus-exam-scratchpad-drawer';
    drawer.className = 'plus-exam-scratchpad-drawer';
    drawer.setAttribute('role', 'region');
    drawer.setAttribute('aria-label', '考试演算草稿抽屉');
    const host = document.createElement('div');
    host.className = 'plus-exam-scratchpad-inner';
    drawer.appendChild(host);
    document.body.appendChild(drawer);
    examDrawerCloseCb = typeof opts.onClose === 'function' ? opts.onClose : null;
    const prevOpen = session.open;
    session.open = true;
    const handle = mount(host, `exam:${examKey || 'current'}`, {
      darkMode: !!opts.darkMode,
      store: opts.store || defaultStore,
      onClose: () => {
        session.open = prevOpen;
        closeExamDrawer();
      }
    });
    session.open = prevOpen;
    return handle;
  }

  function toggleExamDrawer(examKey, options) {
    if (isExamDrawerOpen()) {
      closeExamDrawer();
      return false;
    }
    openExamDrawer(examKey, options);
    return true;
  }

  return {
    HEIGHT_PRESETS,
    MIN_HEIGHT,
    MAX_HEIGHT,
    SIZE_PRESETS,
    SWATCHES,
    clampHeight,
    resolveSwatchColor,
    createStrokeStore,
    defaultStore,
    buildPanelHtml,
    isOpen,
    setOpen,
    toggleOpen,
    mount,
    isExamDrawerOpen,
    openExamDrawer,
    closeExamDrawer,
    toggleExamDrawer
  };
});
