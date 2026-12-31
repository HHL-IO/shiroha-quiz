/* Shiroha Quiz+ Web Extension: Undo submission, shortcut help popover & session splash skip */
(function (root, factory) {
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = api;
  }
  if (root && typeof root === 'object') {
    root.ShirohaPlus = root.ShirohaPlus || {};
    root.ShirohaPlus.ux = api;
  }
})(typeof window !== 'undefined' ? window : (typeof globalThis !== 'undefined' ? globalThis : this), function () {
  'use strict';

  const SPLASH_SEEN_KEY = 'shiroha_plus_splash_seen';

  function shouldSkipSplash() {
    try {
      if (typeof sessionStorage === 'undefined') return false;
      if (sessionStorage.getItem(SPLASH_SEEN_KEY) === '1') return true;
      sessionStorage.setItem(SPLASH_SEEN_KEY, '1');
      return false;
    } catch (_) {
      return false;
    }
  }

  function undoPracticeQuestion(practice, key, questionId, getState, setState) {
    if (!practice || practice.recite) return { undone: false, wasAnswered: false };
    const st = getState(key);
    if (!st || (!st.answered && !st.revealed && !st.pendingGrade)) {
      return { undone: false, wasAnswered: false };
    }

    const wasAnswered = !!st.answered;
    if (wasAnswered) {
      practice.answered = Math.max(0, Number(practice.answered || 0) - 1);
      if (st.correct === true) {
        practice.correct = Math.max(0, Number(practice.correct || 0) - 1);
      } else if (st.correct === false) {
        practice.wrong = Math.max(0, Number(practice.wrong || 0) - 1);
      }
      if (Array.isArray(practice.details) && questionId) {
        for (let i = practice.details.length - 1; i >= 0; i--) {
          if (practice.details[i] && practice.details[i].questionId === questionId) {
            practice.details.splice(i, 1);
            break;
          }
        }
      }
    }

    setState(key, {
      chosen: [],
      answered: false,
      revealed: false,
      correct: null,
      pendingGrade: false,
      answeredAt: undefined
    });

    return { undone: true, wasAnswered };
  }

  function buildShortcutHelpHtml() {
    const rows = [
      ['1 – 8', '选择对应选项（非填空/完形）'],
      ['Enter', '提交答案 / 下一题 / 填空跳转下一空'],
      ['← / →', '上一题 / 下一题'],
      ['V', '查看参考答案'],
      ['U', '回退重选（已提交后）'],
      ['F', '收藏 / 取消收藏'],
      ['N', '记笔记 / 查看笔记'],
      ['D', '打开 / 收起演算草稿纸'],
      ['Space', '背题闪卡：翻面看答案'],
      ['1 / 2 / 3', '背题闪卡：未记住 / 模糊 / 已记住'],
      ['?', '打开 / 关闭本速查面板'],
      ['Esc', '关闭速查面板']
    ];
    const items = rows.map(([k, desc]) =>
      `<div class="plus-hotkey-row"><kbd class="plus-kbd">${k}</kbd><span>${desc}</span></div>`
    ).join('');
    return `<div class="plus-hotkey-backdrop" id="plus-hotkey-popover" role="dialog" aria-modal="true" aria-label="快捷键速查">`
      + `<div class="plus-hotkey-dialog">`
      + `<div class="plus-hotkey-head"><b>刷题快捷键</b><button type="button" class="ghost mini-btn" id="plus-hotkey-close" aria-label="关闭">关闭</button></div>`
      + `<div class="plus-hotkey-list">${items}</div>`
      + `<p class="plus-hotkey-tip">在输入框内打字时自动停用单键快捷键。</p>`
      + `</div></div>`;
  }

  function closeShortcutHelp() {
    if (typeof document === 'undefined') return false;
    const existing = document.getElementById('plus-hotkey-popover');
    if (!existing) return false;
    existing.remove();
    return true;
  }

  function toggleShortcutHelp() {
    if (typeof document === 'undefined') return false;
    if (closeShortcutHelp()) return false;
    const wrap = document.createElement('div');
    wrap.innerHTML = buildShortcutHelpHtml();
    const overlay = wrap.firstElementChild;
    if (!overlay) return false;
    document.body.appendChild(overlay);
    const closeBtn = overlay.querySelector('#plus-hotkey-close');
    if (closeBtn) closeBtn.onclick = closeShortcutHelp;
    overlay.addEventListener('click', event => {
      if (event.target === overlay) closeShortcutHelp();
    });
    return true;
  }

  const AI_QUICK_PROMPTS = [
    '讲清解题思路',
    '对比干扰项为什么错',
    '总结记忆口诀',
    '列出本题易错点',
    '举一反三出一道同类题'
  ];

  function escHtml(value) {
    return String(value == null ? '' : value)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function renderAiQuickPromptsHtml() {
    const chips = AI_QUICK_PROMPTS.map(prompt =>
      `<button type="button" class="plus-ai-prompt-chip" data-plus-ai-prompt="${escHtml(prompt)}" title="点击直接发送（Shift+点击仅填入）">${escHtml(prompt)}</button>`
    ).join('');
    return `<div class="plus-ai-quick-prompts" aria-label="追问快捷语">${chips}</div>`;
  }

  const DASHBOARD_STAT_ROUTES = [
    { id: 'stat-total', view: 'practice', title: '前往刷题练习' },
    { id: 'stat-wrong', view: 'wrongbook', title: '前往错题本' },
    { id: 'stat-records', view: 'records', title: '前往练习与考试记录' },
    { id: 'stat-review-due', view: 'wrongbook', title: '前往错题本查看到期错题' },
    { id: 'stat-today-count', view: 'insights', title: '前往学习分析' },
    { id: 'stat-today-rate', view: 'insights', title: '前往学习分析' },
    { id: 'stat-total-practice', view: 'insights', title: '前往学习分析' }
  ];

  function bindDashboardStatLinks(navigateFn) {
    if (typeof document === 'undefined' || typeof navigateFn !== 'function') return 0;
    let count = 0;
    DASHBOARD_STAT_ROUTES.forEach(({ id, view, title }) => {
      const valueEl = document.getElementById(id);
      const card = valueEl && valueEl.parentElement;
      if (!card || card.dataset.plusStatBound === '1') return;
      card.dataset.plusStatBound = '1';
      card.classList.add('plus-stat-link');
      card.setAttribute('role', 'button');
      card.setAttribute('tabindex', '0');
      card.setAttribute('title', title);
      card.setAttribute('aria-label', title);
      card.addEventListener('click', () => navigateFn(view));
      card.addEventListener('keydown', event => {
        if (event.key === 'Enter' || event.key === ' ') {
          event.preventDefault();
          navigateFn(view);
        }
      });
      count++;
    });
    return count;
  }

  return {
    SPLASH_SEEN_KEY,
    AI_QUICK_PROMPTS,
    DASHBOARD_STAT_ROUTES,
    shouldSkipSplash,
    undoPracticeQuestion,
    buildShortcutHelpHtml,
    closeShortcutHelp,
    toggleShortcutHelp,
    renderAiQuickPromptsHtml,
    bindDashboardStatLinks
  };
});
