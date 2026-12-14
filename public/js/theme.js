(function () {
  var root = document.documentElement;
  var VALID_PRESETS = ['white', 'black', 'midnight', 'stealth_green', 'cyber_purple'];
  var PRESET_META_COLORS = {
    white: '#F8FAFC',
    black: '#000000',
    midnight: '#0B1120',
    stealth_green: '#04130B',
    cyber_purple: '#0D071A',
  };

  function normalizePreset(raw) {
    var v = String(raw || '').trim().toLowerCase();
    if (v === 'light' || v === 'white' || v === '') return 'white';
    if (v === 'dark' || v === 'black') return 'black';
    if (VALID_PRESETS.indexOf(v) !== -1) return v;
    return 'white';
  }

  function toCanonicalTheme(raw) {
    var preset = normalizePreset(raw);
    if (preset === 'white' || preset === 'black' || preset === 'midnight') {
      return preset;
    }
    return 'midnight';
  }

  function readSavedPreset() {
    try {
      var preset = localStorage.getItem('sb-theme-preset');
      if (preset && VALID_PRESETS.indexOf(preset) !== -1) {
        return preset;
      }
      var legacy = localStorage.getItem('sb-theme') || localStorage.getItem('sb_theme') || 'light';
      return normalizePreset(legacy);
    } catch (e) {
      return 'white';
    }
  }

  function readSavedUpdatedAt() {
    try {
      var raw = Number(localStorage.getItem('sb-theme-updated-at') || '0');
      return Number.isFinite(raw) && raw > 0 ? Math.trunc(raw) : 0;
    } catch (e) {
      return 0;
    }
  }

  function readLastDarkPreset() {
    try {
      var d = localStorage.getItem('sb-dark-preset');
      if (d && d !== 'white' && VALID_PRESETS.indexOf(d) !== -1) return d;
    } catch (e) {}
    return 'black';
  }

  function syncThemeDom(preset) {
    var isDark = preset !== 'white';
    document.querySelectorAll('[data-theme-label], #theme-toggle-label').forEach(function (el) {
      el.textContent = isDark ? 'White Theme' : 'Black Theme';
    });
    document.querySelectorAll('.theme-icon-moon').forEach(function (el) {
      el.style.display = isDark ? 'none' : 'inline-flex';
    });
    document.querySelectorAll('.theme-icon-sun').forEach(function (el) {
      el.style.display = isDark ? 'inline-flex' : 'none';
    });
    document.querySelectorAll('[data-theme-preset-btn]').forEach(function (btn) {
      var target = normalizePreset(btn.getAttribute('data-theme-preset-btn'));
      var active = target === preset;
      btn.classList.toggle('active', active);
      btn.setAttribute('aria-pressed', active ? 'true' : 'false');
    });
    var sysSelect = document.getElementById('sys-theme');
    if (sysSelect && sysSelect.value !== preset) {
      var hasOption = Array.prototype.some.call(sysSelect.options, function (o) {
        return o.value === preset;
      });
      if (hasOption) sysSelect.value = preset;
    }
    var metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme) {
      metaTheme.setAttribute('content', PRESET_META_COLORS[preset] || '#F8FAFC');
    }
  }

  function applyPreset(rawPreset, opts) {
    var preset = normalizePreset(rawPreset);
    var canonicalTheme = toCanonicalTheme(preset);
    var baseTheme = preset === 'white' ? 'light' : 'dark';
    var isSilent = Boolean(opts && opts.silent === true);
    var explicitTs = opts && typeof opts.updatedAt === 'number' && opts.updatedAt > 0
      ? Math.trunc(opts.updatedAt)
      : 0;
    var updatedAt = explicitTs || (!isSilent ? Date.now() : readSavedUpdatedAt());

    root.setAttribute('data-theme', baseTheme);
    root.setAttribute('data-theme-preset', preset);
    try {
      localStorage.setItem('sb-theme', baseTheme);
      localStorage.setItem('sb_theme', baseTheme);
      localStorage.setItem('sb-theme-preset', preset);
      if (updatedAt > 0) {
        localStorage.setItem('sb-theme-updated-at', String(updatedAt));
      }
      if (preset !== 'white') {
        localStorage.setItem('sb-dark-preset', preset);
      }
    } catch (e) {}

    syncThemeDom(preset);

    if (!isSilent) {
      try {
        window.dispatchEvent(
          new CustomEvent('sb:theme-changed', {
            detail: {
              preset: preset,
              canonicalTheme: canonicalTheme,
              theme: baseTheme,
              updatedAt: updatedAt || Date.now(),
            },
          })
        );
      } catch (e) {}
    }
    return preset;
  }

  window.SilentTheme = {
    PRESETS: VALID_PRESETS.slice(),
    normalizePreset: normalizePreset,
    toCanonicalTheme: toCanonicalTheme,
    getUpdatedAt: readSavedUpdatedAt,
    getPreset: function () {
      return normalizePreset(root.getAttribute('data-theme-preset') || readSavedPreset());
    },
    getCanonicalTheme: function () {
      return toCanonicalTheme(root.getAttribute('data-theme-preset') || readSavedPreset());
    },
    getTheme: function () {
      return root.getAttribute('data-theme') === 'dark' ? 'dark' : 'light';
    },
    applyPreset: applyPreset,
  };

  applyPreset(readSavedPreset(), { silent: true });

  document.addEventListener('DOMContentLoaded', function () {
    syncThemeDom(readSavedPreset());

    document.querySelectorAll('[data-theme-toggle], #theme-toggle-btn').forEach(function (btn) {
      if (btn.dataset.themeBound === '1') return;
      btn.dataset.themeBound = '1';
      btn.addEventListener('click', function () {
        var current = window.SilentTheme.getPreset();
        var next = current === 'white' ? readLastDarkPreset() : 'white';
        applyPreset(next);
      });
    });

    document.querySelectorAll('[data-theme-preset-btn]').forEach(function (btn) {
      if (btn.dataset.presetBound === '1') return;
      btn.dataset.presetBound = '1';
      btn.addEventListener('click', function () {
        applyPreset(btn.getAttribute('data-theme-preset-btn'));
      });
    });

    var menuBtn = document.getElementById('menu-toggle-btn');
    var navWrap = document.getElementById('primary-navigation');
    if (menuBtn && navWrap && menuBtn.dataset.menuBound !== '1') {
      menuBtn.dataset.menuBound = '1';
      menuBtn.addEventListener('click', function () {
        var isOpen = navWrap.classList.toggle('open');
        menuBtn.setAttribute('aria-expanded', isOpen ? 'true' : 'false');
      });
    }
  });
})();
