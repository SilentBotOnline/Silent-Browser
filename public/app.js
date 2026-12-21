(() => {
  const TOGGLE_2FA_URL = '/api.php?action=toggle_2fa';
  const PROFILE_API_URL = '/api.php?action=me';

  let currentTwoFactorEnabled = false;
  let currentAppVersion = '0.0.8';
  let modalInitialized = false;

  const SESSION_INACTIVITY_TIMEOUT_MS = 30 * 60 * 1000;

  function handleSessionExpired(message, reasonType) {
    if (window.SilentSessionTimeout && typeof window.SilentSessionTimeout.forceReauth === 'function') {
      window.SilentSessionTimeout.forceReauth(
        message || 'Your session timed out after 30 minutes of inactivity. Please sign in again.',
        { reason: reasonType || 'expired' }
      );
      return;
    }
    try {
      sessionStorage.removeItem('sb_portal_token');
      sessionStorage.removeItem('sb_portal_last_activity');
      sessionStorage.removeItem('sb_portal_session_active');
      sessionStorage.removeItem('silent_browser_token');
      localStorage.removeItem('silent_browser_token');
    } catch (_err) {}
    currentTwoFactorEnabled = false;
    closeModal();
    if (window.SilentAccountWorkspace && typeof window.SilentAccountWorkspace.clear === 'function') {
      window.SilentAccountWorkspace.clear();
    }
    if (typeof window.refreshPortalSession === 'function') {
      window.refreshPortalSession();
    }
  }

  function touchPortalActivity() {
    if (window.SilentSessionTimeout && typeof window.SilentSessionTimeout.touchActivity === 'function') {
      window.SilentSessionTimeout.touchActivity();
    }
  }

  function getAuthToken() {
    try {
      if (window.SilentSessionTimeout && typeof window.SilentSessionTimeout.checkExpiry === 'function') {
        if (!window.SilentSessionTimeout.checkExpiry()) {
          return '';
        }
      } else {
        const rawTok = (sessionStorage.getItem('sb_portal_token') || '').trim();
        const rawLast = Number(sessionStorage.getItem('sb_portal_last_activity') || '0');
        if (rawTok && rawLast > 0 && Date.now() - rawLast >= SESSION_INACTIVITY_TIMEOUT_MS) {
          handleSessionExpired('Your session timed out after 30 minutes of inactivity. Please sign in again.', 'expired');
          return '';
        }
      }
      const raw = (sessionStorage.getItem('sb_portal_token') || '').trim();
      return raw && raw !== 'null' && raw !== 'undefined' ? raw : '';
    } catch (_err) {
      return '';
    }
  }

  function requireAuthToken(actionLabel) {
    if (window.SilentSessionTimeout && typeof window.SilentSessionTimeout.requireToken === 'function') {
      return window.SilentSessionTimeout.requireToken(actionLabel);
    }
    const token = getAuthToken();
    if (!token) {
      handleSessionExpired(
        actionLabel
          ? `Your session token (sb_portal_token) is missing or expired. Please sign in again to ${actionLabel}.`
          : 'Your session token (sb_portal_token) is missing or expired. Please sign in again.',
        'missing'
      );
      return '';
    }
    return token;
  }

  function getUiElements() {
    return {
      modal: document.getElementById('accountProfileModal'),
      toggleInput: document.getElementById('tfaToggleInput'),
      statusLabel: document.getElementById('tfaStatusLabel'),
      versionBadge: document.getElementById('tfaVersionBadge'),
      passwordInput: document.getElementById('tfaCurrentPassword'),
      codeGroup: document.getElementById('tfaCodeGroup'),
      codeInput: document.getElementById('tfaVerificationCode'),
      saveBtn: document.getElementById('tfaSaveBtn'),
      feedback: document.getElementById('tfaFeedback'),
      openBtn: document.getElementById('toggle-2fa-modal-btn'),
      cardBadge: document.getElementById('settings-2fa-status-badge'),
      closeBtn: document.getElementById('tfaCloseBtn'),
      cancelBtn: document.getElementById('tfaCancelBtn'),
    };
  }

  function renderTwoFactorState(ui, rawState) {
    const opts =
      typeof rawState === 'boolean'
        ? { enabled: rawState }
        : rawState && typeof rawState === 'object'
          ? rawState
          : {};

    const hasEnabled = Object.prototype.hasOwnProperty.call(opts, 'enabled');
    const isEnabled = hasEnabled ? Boolean(opts.enabled) : currentTwoFactorEnabled;
    currentTwoFactorEnabled = isEnabled;

    if (opts.version) {
      currentAppVersion = String(opts.version);
    }

    if (ui.toggleInput) {
      ui.toggleInput.checked = isEnabled;
    }
    if (ui.statusLabel) {
      ui.statusLabel.textContent = isEnabled ? 'ON' : 'OFF';
      ui.statusLabel.dataset.state = isEnabled ? 'on' : 'off';
    }
    if (ui.codeGroup) {
      ui.codeGroup.hidden = !isEnabled;
    }
    if (ui.versionBadge) {
      ui.versionBadge.textContent = `Version: ${currentAppVersion}`;
    }
    if (ui.feedback && Object.prototype.hasOwnProperty.call(opts, 'message')) {
      ui.feedback.textContent = opts.message || '';
      ui.feedback.dataset.error = opts.isError ? 'true' : 'false';
    }

    // Synchronize Account Security card button and status badge
    const cardBtn = ui.openBtn || document.getElementById('toggle-2fa-modal-btn');
    if (cardBtn) {
      cardBtn.textContent = isEnabled ? 'Disable 2FA' : 'Enable 2FA';
      cardBtn.disabled = false;
      cardBtn.dataset.tfaEnabled = isEnabled ? 'true' : 'false';
      cardBtn.setAttribute('aria-pressed', isEnabled ? 'true' : 'false');
    }

    const cardBadge = ui.cardBadge || document.getElementById('settings-2fa-status-badge');
    if (cardBadge) {
      cardBadge.textContent = isEnabled ? 'ON' : 'OFF';
      cardBadge.style.color = isEnabled ? 'var(--brand)' : 'var(--muted)';
    }
  }

  function closeModal() {
    const ui = getUiElements();
    if (ui.modal) {
      ui.modal.classList.remove('open');
      ui.modal.style.display = 'none';
      ui.modal.setAttribute('aria-hidden', 'true');
    }
    if (ui.passwordInput) ui.passwordInput.value = '';
    if (ui.codeInput) ui.codeInput.value = '';
  }

  function openModal() {
    const ui = getUiElements();
    if (!ui.modal) return;

    if (ui.passwordInput) ui.passwordInput.value = '';
    if (ui.codeInput) ui.codeInput.value = '';

    const token = requireAuthToken('manage Two-Factor Authentication settings');
    if (!token) {
      closeModal();
      return;
    }
    touchPortalActivity();
    const cardBadgeOn =
      ui.cardBadge && ui.cardBadge.textContent.trim().toUpperCase() === 'ON';
    const isCurrentOn = Boolean(currentTwoFactorEnabled || cardBadgeOn);
    const targetEnabled = !isCurrentOn;

    currentTwoFactorEnabled = isCurrentOn;

    if (ui.toggleInput) {
      ui.toggleInput.checked = targetEnabled;
    }
    if (ui.statusLabel) {
      ui.statusLabel.textContent = isCurrentOn ? 'ON' : 'OFF';
      ui.statusLabel.dataset.state = isCurrentOn ? 'on' : 'off';
    }
    if (ui.codeGroup) {
      ui.codeGroup.hidden = !targetEnabled;
    }
    if (ui.versionBadge) {
      ui.versionBadge.textContent = `Version: ${currentAppVersion}`;
    }
    if (ui.feedback) {
      if (!token) {
        ui.feedback.textContent = 'Please sign in to your account first before updating 2FA.';
        ui.feedback.dataset.error = 'true';
      } else {
        ui.feedback.textContent = targetEnabled
          ? 'Enter your current password and click Save to turn 2FA ON.'
          : 'Enter your current password and click Save to turn 2FA OFF.';
        ui.feedback.dataset.error = 'false';
      }
    }

    ui.modal.classList.remove('terms-modal-backdrop');
    ui.modal.classList.add('open');
    ui.modal.style.display = 'flex';
    ui.modal.setAttribute('aria-hidden', 'false');

    if (ui.passwordInput) {
      setTimeout(() => ui.passwordInput.focus(), 80);
    }
  }

  async function syncTwoFactorStatusFromApi() {
    const ui = getUiElements();
    const token = getAuthToken();
    if (!token) {
      renderTwoFactorState(ui, { enabled: false, version: currentAppVersion });
      if (window.SilentAccountWorkspace) window.SilentAccountWorkspace.clear();
      return;
    }

    try {
      const response = await fetch(PROFILE_API_URL, {
        headers: {
          Authorization: `Bearer ${token}`,
        },
      });
      if (!response.ok) {
        if (response.status === 401) {
          renderTwoFactorState(ui, { enabled: false, version: currentAppVersion });
          handleSessionExpired('Your session expired. Please sign in again.');
        }
        return;
      }
      const data = await response.json().catch(() => null);
      if (data && (data.ok || data.status === 'success')) {
        renderTwoFactorState(ui, {
          enabled: Boolean(data.two_factor_enabled),
          version: data.version || currentAppVersion,
        });
        if (window.SilentAccountWorkspace) {
          window.SilentAccountWorkspace.hydrate(data);
        }
      }
    } catch (_err) {
      // Preserve existing UI state on transient network error
    }
  }

  async function toggleTwoFactor(ui, targetEnabled) {
    const token = requireAuthToken('update Two-Factor Authentication');
    const currentPassword = ui.passwordInput ? ui.passwordInput.value : '';
    const code = ui.codeInput ? ui.codeInput.value.trim() : '';

    if (!token) {
      renderTwoFactorState(ui, {
        enabled: !targetEnabled,
        message: 'Session missing or expired. Please sign in again.',
        isError: true,
      });
      closeModal();
      return;
    }

    if (!currentPassword) {
      renderTwoFactorState(ui, {
        enabled: currentTwoFactorEnabled,
        message: 'Enter your current password to update 2FA.',
        isError: true,
      });
      if (ui.toggleInput) ui.toggleInput.checked = Boolean(targetEnabled);
      if (ui.codeGroup) ui.codeGroup.hidden = !targetEnabled;
      if (ui.passwordInput) ui.passwordInput.focus();
      return;
    }

    if (targetEnabled && code && !/^\d{6}$/.test(code)) {
      renderTwoFactorState(ui, {
        enabled: currentTwoFactorEnabled,
        message: 'Enter a valid 6-digit verification code or leave it blank.',
        isError: true,
      });
      if (ui.toggleInput) ui.toggleInput.checked = Boolean(targetEnabled);
      if (ui.codeGroup) ui.codeGroup.hidden = false;
      if (ui.codeInput) ui.codeInput.focus();
      return;
    }

    const previousState = currentTwoFactorEnabled;

    if (ui.toggleInput) ui.toggleInput.disabled = true;
    if (ui.saveBtn) ui.saveBtn.disabled = true;
    if (ui.feedback) {
      ui.feedback.textContent = targetEnabled ? 'Enabling 2FA...' : 'Disabling 2FA...';
      ui.feedback.dataset.error = 'false';
    }

    try {
      const payload = {
        enabled: Boolean(targetEnabled),
        current_password: currentPassword,
      };
      if (targetEnabled && code) {
        payload.code = code;
      }

      const response = await fetch(TOGGLE_2FA_URL, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify(payload),
      });

      if (response.status === 401) {
        handleSessionExpired('Your session expired. Please sign in again before updating 2FA.');
        return;
      }

      const data = await response.json().catch(() => ({}));

      if (!response.ok || !data.ok) {
        throw new Error(data.error || data.message || `Request failed (${response.status})`);
      }
      touchPortalActivity();

      if (ui.passwordInput) ui.passwordInput.value = '';
      if (ui.codeInput) ui.codeInput.value = '';

      const updatedEnabled = Boolean(data.two_factor_enabled);
      renderTwoFactorState(ui, {
        enabled: updatedEnabled,
        version: data.version || currentAppVersion,
        message: updatedEnabled
          ? 'Two-factor authentication is now ON.'
          : 'Two-factor authentication is now OFF.',
        isError: false,
      });

      if (typeof window.refreshPortalSession === 'function') {
        window.refreshPortalSession();
      }

      setTimeout(() => {
        closeModal();
      }, 1200);
    } catch (err) {
      renderTwoFactorState(ui, {
        enabled: previousState,
        message: err instanceof Error ? err.message : 'Unable to update 2FA right now.',
        isError: true,
      });
    } finally {
      if (ui.toggleInput) ui.toggleInput.disabled = false;
      if (ui.saveBtn) ui.saveBtn.disabled = false;
    }
  }

  // Always expose global handlers immediately so inline scripts never race
  window.updateTwoFactorUI = (state) => {
    renderTwoFactorState(getUiElements(), state);
  };
  window.openAccountProfileModal = openModal;
  window.closeAccountProfileModal = closeModal;

  function initTwoFactorModal() {
    if (modalInitialized) return;
    const ui = getUiElements();
    if (!ui.modal) return;
    modalInitialized = true;

    // Ensure modal starts hidden
    ui.modal.classList.remove('open');
    ui.modal.style.display = 'none';
    ui.modal.setAttribute('aria-hidden', 'true');

    if (ui.openBtn && ui.openBtn.dataset.modalBound !== 'true') {
      ui.openBtn.dataset.modalBound = 'true';
      ui.openBtn.addEventListener('click', (e) => {
        e.preventDefault();
        openModal();
      });
    }

    if (ui.closeBtn) ui.closeBtn.addEventListener('click', closeModal);
    if (ui.cancelBtn) ui.cancelBtn.addEventListener('click', closeModal);

    ui.modal.addEventListener('click', (e) => {
      if (e.target === ui.modal) closeModal();
    });

    document.addEventListener('keydown', (e) => {
      const activeUi = getUiElements();
      if (e.key === 'Escape' && activeUi.modal && activeUi.modal.classList.contains('open')) {
        closeModal();
      }
    });

    if (ui.toggleInput) {
      ui.toggleInput.addEventListener('change', () => {
        const activeUi = getUiElements();
        const wantsEnabled = activeUi.toggleInput.checked;
        if (activeUi.codeGroup) {
          activeUi.codeGroup.hidden = !wantsEnabled;
        }
        if (activeUi.feedback) {
          activeUi.feedback.textContent = wantsEnabled
            ? 'Enter your current password and click Save to turn 2FA ON.'
            : 'Enter your current password and click Save to turn 2FA OFF.';
          activeUi.feedback.dataset.error = 'false';
        }
      });
    }

    if (ui.saveBtn) {
      ui.saveBtn.addEventListener('click', () => {
        const activeUi = getUiElements();
        if (activeUi.toggleInput) {
          toggleTwoFactor(activeUi, activeUi.toggleInput.checked);
        }
      });
    }

    syncTwoFactorStatusFromApi();
    initAccountWorkspace();
  }

  function initAccountWorkspace() {
    const workspace = document.getElementById('acct-workspace');
    if (!workspace || workspace.dataset.workspaceBound === 'true') return;
    workspace.dataset.workspaceBound = 'true';

    const titleEl = document.getElementById('acct-workspace-title');
    const metaEl = document.getElementById('acct-workspace-meta');
    const tabBtns = Array.from(workspace.querySelectorAll('.account-tab-btn'));
    const tabPanels = {
      profile: document.getElementById('acct-panel-profile'),
      password: document.getElementById('acct-panel-password'),
      settings: document.getElementById('acct-panel-settings'),
      sessions: document.getElementById('acct-panel-sessions'),
    };

    const profileDisplayName = document.getElementById('profile-display-name');
    const profileEmail = document.getElementById('profile-email');
    const profilePublicUid = document.getElementById('profile-public-uid');
    const profileLastLogin = document.getElementById('profile-last-login');
    const profilePasswordUpdated = document.getElementById('profile-password-updated');
    const profileSecurityAlerts = document.getElementById('profile-security-alerts');
    const profileBiometricEnabled = document.getElementById('profile-biometric-enabled');
    const profileSaveBtn = document.getElementById('profile-save-btn');
    const profileFeedback = document.getElementById('profile-feedback');

    const pwdCurrent = document.getElementById('pwd-current');
    const pwdNew = document.getElementById('pwd-new');
    const pwdConfirm = document.getElementById('pwd-confirm');
    const pwdRevokeOthers = document.getElementById('pwd-revoke-others');
    const pwdSaveBtn = document.getElementById('pwd-save-btn');
    const pwdFeedback = document.getElementById('pwd-feedback');

    const sysTheme = document.getElementById('sys-theme');
    const sysStartupBehavior = document.getElementById('sys-startup-behavior');
    const sysSearchEngine = document.getElementById('sys-search-engine');
    const sysIdentityProfile = document.getElementById('sys-identity-profile');
    const sysNewsRefreshMinutes = document.getElementById('sys-news-refresh-minutes');
    const sysResetNewsPromptBtn = document.getElementById('sys-reset-news-prompt-btn');
    const sysSyncAccountStatus = document.getElementById('sys-sync-account-status');
    const sysSync2faBadge = document.getElementById('sys-sync-2fa-badge');
    const sysSyncLastAt = document.getElementById('sys-sync-last-at');
    const sysSyncConflictBadge = document.getElementById('sys-sync-conflict-badge');
    const sysSyncNowBtn = document.getElementById('sys-settings-sync-now-btn');
    const sysNotifStatus = document.getElementById('sys-notif-status');
    const sysNotifCheckBtn = document.getElementById('sys-notif-check-btn');
    const sysResetDefaultsBtn = document.getElementById('sys-reset-defaults-btn');
    const sysResetConfirmBox = document.getElementById('sys-reset-confirm-box');
    const sysResetConfirmBtn = document.getElementById('sys-reset-confirm-btn');
    const sysResetCancelBtn = document.getElementById('sys-reset-cancel-btn');
    const settingsSectionBtns = Array.from(workspace.querySelectorAll('[data-settings-section]'));
    const settingsSectionPanels = Array.from(workspace.querySelectorAll('[data-settings-panel]'));
    const themeSwatchBtns = Array.from(workspace.querySelectorAll('[data-theme-swatch]'));
    const sysSwitches = {
      news_feed_enabled: document.getElementById('sys-news-feed-enabled'),
      show_home_panic_wipe: document.getElementById('sys-show-home-panic-wipe'),
      show_home_history: document.getElementById('sys-show-home-history'),
      show_secondary_toolbar: document.getElementById('sys-show-secondary-toolbar'),
      adblock_enabled: document.getElementById('sys-adblock'),
      dnt_enabled: document.getElementById('sys-dnt'),
      gpc_enabled: document.getElementById('sys-gpc'),
      fingerprint_shield: document.getElementById('sys-fingerprint'),
      https_everywhere: document.getElementById('sys-https'),
      block_third_party_cookies: document.getElementById('sys-cookies'),
      anti_scam_enabled: document.getElementById('sys-antiscam'),
      clean_stealth_mode: document.getElementById('sys-clean-stealth'),
      webrtc_leak_guard: document.getElementById('sys-webrtc'),
      always_incognito: document.getElementById('sys-always-incognito'),
      auto_purge_tab_closure: document.getElementById('sys-auto-purge'),
      biometric_enabled: document.getElementById('sys-biometric'),
      proximity_panic_enabled: document.getElementById('sys-panic'),
      autofill_enabled: document.getElementById('sys-autofill'),
    };
    const sysSaveBtn = document.getElementById('sys-settings-save-btn');
    const sysPullBtn = document.getElementById('sys-settings-pull-btn');
    const sysFeedback = document.getElementById('sys-settings-feedback');
    const sysClearHistoryBtn = document.getElementById('sys-clear-history-btn');
    const sysPanicWipeBtn = document.getElementById('sys-panic-wipe-btn');
    const sysPrivacyFeedback = document.getElementById('sys-privacy-feedback');
    const homePanicWipeBtn = document.getElementById('home-panic-wipe-btn');

    function syncHomeVisibilityFlags(showPanic, showHistory) {
      try {
        localStorage.setItem('sb-show-home-panic-wipe', showPanic ? 'true' : 'false');
        localStorage.setItem('sb-show-home-history', showHistory ? 'true' : 'false');
      } catch (_e) {}
      window.dispatchEvent(
        new CustomEvent('sb:home-visibility-changed', {
          detail: { showHomePanicWipe: Boolean(showPanic), showHomeHistory: Boolean(showHistory) },
        })
      );
    }

    if (sysSwitches.show_home_panic_wipe) {
      sysSwitches.show_home_panic_wipe.checked = (() => {
        try {
          return localStorage.getItem('sb-show-home-panic-wipe') === 'true';
        } catch (_e) {
          return false;
        }
      })();
      sysSwitches.show_home_panic_wipe.addEventListener('change', () => {
        syncHomeVisibilityFlags(
          Boolean(sysSwitches.show_home_panic_wipe.checked),
          Boolean(sysSwitches.show_home_history && sysSwitches.show_home_history.checked)
        );
      });
    }
    if (sysSwitches.show_home_history) {
      sysSwitches.show_home_history.checked = (() => {
        try {
          return localStorage.getItem('sb-show-home-history') === 'true';
        } catch (_e) {
          return false;
        }
      })();
      sysSwitches.show_home_history.addEventListener('change', () => {
        syncHomeVisibilityFlags(
          Boolean(sysSwitches.show_home_panic_wipe && sysSwitches.show_home_panic_wipe.checked),
          Boolean(sysSwitches.show_home_history.checked)
        );
      });
    }

    function applySecondaryToolbarFlag(showSecondary) {
      const enabled = Boolean(showSecondary);
      document.documentElement.setAttribute('data-secondary-toolbar', enabled ? 'true' : 'false');
      try {
        localStorage.setItem('sb-show-secondary-toolbar', enabled ? 'true' : 'false');
      } catch (_e) {}
    }

    const initialSecondaryToolbar = (() => {
      try {
        return localStorage.getItem('sb-show-secondary-toolbar') === 'true';
      } catch (_e) {
        return false;
      }
    })();
    applySecondaryToolbarFlag(initialSecondaryToolbar);
    if (sysSwitches.show_secondary_toolbar) {
      sysSwitches.show_secondary_toolbar.checked = initialSecondaryToolbar;
      sysSwitches.show_secondary_toolbar.addEventListener('change', () => {
        applySecondaryToolbarFlag(Boolean(sysSwitches.show_secondary_toolbar.checked));
      });
    }

    function clearPortalBrowsingHistory() {
      try {
        localStorage.removeItem('sb_recent_searches');
      } catch (_e) {}
      const listEl = document.getElementById('recent-searches-list');
      if (listEl) listEl.textContent = '';
      const dropdown = document.getElementById('recent-searches-dropdown');
      if (dropdown) dropdown.classList.remove('active');
      setFeedback(sysPrivacyFeedback, 'Browsing history & recent searches cleared.', false);
    }

    function triggerPortalPanicWipe() {
      clearPortalBrowsingHistory();
      try {
        sessionStorage.clear();
      } catch (_e) {}
      window.dispatchEvent(new CustomEvent('sb:panic-wipe'));
      setFeedback(sysPrivacyFeedback, 'Panic Wipe complete: active search tabs, recent queries & session storage purged.', false);
      setFeedback(sysFeedback, 'Panic Wipe executed cleanly.', false);
    }

    if (sysClearHistoryBtn) {
      sysClearHistoryBtn.addEventListener('click', clearPortalBrowsingHistory);
    }
    if (sysPanicWipeBtn) {
      sysPanicWipeBtn.addEventListener('click', triggerPortalPanicWipe);
    }
    if (homePanicWipeBtn) {
      homePanicWipeBtn.addEventListener('click', triggerPortalPanicWipe);
    }

    const sessionsRefreshBtn = document.getElementById('sessions-refresh-btn');
    const sessionsRevokeOthersBtn = document.getElementById('sessions-revoke-others-btn');
    const sessionsFeedback = document.getElementById('sessions-feedback');
    const sessionsList = document.getElementById('acct-sessions-list');
    const auditList = document.getElementById('acct-audit-list');

    function setFeedback(el, msg, isError) {
      if (!el) return;
      el.textContent = msg || '';
      el.style.color = isError ? '#dc2626' : 'var(--brand)';
    }

    function activateTab(tabName) {
      tabBtns.forEach((btn) => {
        const active = btn.dataset.acctTab === tabName;
        btn.classList.toggle('active', active);
        btn.setAttribute('aria-selected', active ? 'true' : 'false');
      });
      Object.entries(tabPanels).forEach(([key, panel]) => {
        if (panel) panel.hidden = key !== tabName;
      });
      if (tabName === 'sessions') {
        loadSessionsAndAudit();
      }
    }

    tabBtns.forEach((btn) => {
      btn.addEventListener('click', () => {
        activateTab(btn.dataset.acctTab || 'profile');
      });
    });

    let isApplyingRemoteSettings = false;

    function normalizeCanonicalTheme(rawTheme) {
      if (window.SilentTheme && typeof window.SilentTheme.toCanonicalTheme === 'function') {
        return window.SilentTheme.toCanonicalTheme(rawTheme);
      }
      const norm = String(rawTheme || '').trim().toLowerCase();
      if (norm === 'white' || norm === 'light') return 'white';
      if (norm === 'black' || norm === 'dark') return 'black';
      return 'midnight';
    }

    function syncGlobalThemePreset(rawTheme, opts) {
      if (!rawTheme) return '';
      if (window.SilentTheme && typeof window.SilentTheme.applyPreset === 'function') {
        return window.SilentTheme.applyPreset(rawTheme, opts);
      }
      const norm = String(rawTheme).trim().toLowerCase();
      const base = norm === 'white' || norm === 'light' ? 'light' : 'dark';
      const preset = norm === 'light' ? 'white' : norm;
      document.documentElement.setAttribute('data-theme', base);
      document.documentElement.setAttribute('data-theme-preset', preset);
      try {
        localStorage.setItem('sb-theme', base);
        localStorage.setItem('sb_theme', base);
        localStorage.setItem('sb-theme-preset', preset);
        if (!opts || opts.silent !== true) {
          localStorage.setItem('sb-theme-updated-at', String(Date.now()));
        }
      } catch (_e) {}
      return preset;
    }

    let activeCloudSyncCount = 0;

    function beginCloudSyncPill() {
      activeCloudSyncCount += 1;
      if (sysSyncConflictBadge) {
        if (!sysSyncConflictBadge.classList.contains('sync-pill-pulsing')) {
          const currentLabel = String(sysSyncConflictBadge.textContent || '').trim();
          if (currentLabel && currentLabel.toLowerCase() !== 'syncing...') {
            sysSyncConflictBadge.dataset.prevSyncLabel = currentLabel;
          }
          sysSyncConflictBadge.classList.add('sync-pill-pulsing');
        }
        sysSyncConflictBadge.textContent = 'syncing...';
      }
    }

    function endCloudSyncPill(nextLabel) {
      activeCloudSyncCount = Math.max(0, activeCloudSyncCount - 1);
      if (nextLabel && sysSyncConflictBadge) {
        sysSyncConflictBadge.dataset.prevSyncLabel = String(nextLabel);
      }
      if (activeCloudSyncCount === 0 && sysSyncConflictBadge) {
        sysSyncConflictBadge.classList.remove('sync-pill-pulsing');
        const finalLabel = nextLabel || sysSyncConflictBadge.dataset.prevSyncLabel || 'client_applied';
        sysSyncConflictBadge.textContent = String(finalLabel);
      }
    }

    async function syncThemePreferenceToAccount(rawPreset, updatedAt) {
      const token = getAuthToken();
      if (!token) return;
      const canonicalTheme = normalizeCanonicalTheme(rawPreset);
      const ts = Number(updatedAt) > 0 ? Math.trunc(Number(updatedAt)) : Date.now();
      let resolvedLabel = '';
      beginCloudSyncPill();
      try {
        const res = await fetch('/api.php?action=update_settings', {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            Authorization: `Bearer ${token}`,
          },
          body: JSON.stringify({
            theme: canonicalTheme,
            theme_preset: rawPreset,
            theme_updated_at: ts,
            client_timestamp: ts,
            platform: 'web',
          }),
        });
        if (res.status === 401) {
          handleSessionExpired('Your session expired. Please sign in again.');
          return;
        }
        const data = await res.json().catch(() => null);
        if (!res.ok || !data || !data.ok) return;
        touchPortalActivity();
        resolvedLabel = String(data.resolution || 'client_applied');
        if (sysSyncLastAt) sysSyncLastAt.textContent = new Date().toLocaleTimeString();
        if (data.resolution === 'remote_newer' && data.settings) {
          applySettingsToForm(data.settings);
          setFeedback(
            sysFeedback,
            `Applied newer cloud account theme (${String(data.theme || canonicalTheme).toUpperCase()}).`,
            false
          );
        } else {
          const confirmedTs = Number(data.theme_updated_at || (data.settings && data.settings.theme_updated_at) || ts);
          try {
            if (confirmedTs > 0) localStorage.setItem('sb-theme-updated-at', String(confirmedTs));
          } catch (_e) {}
          setFeedback(
            sysFeedback,
            `Theme "${String(data.theme || canonicalTheme).toUpperCase()}" saved & synced to your account.`,
            false
          );
        }
      } catch (_err) {
        // Retain local theme silently when network is temporarily unavailable
      } finally {
        endCloudSyncPill(resolvedLabel);
      }
    }

    function updateThemeSwatches(activePreset) {
      const canonical = normalizeCanonicalTheme(activePreset);
      themeSwatchBtns.forEach((btn) => {
        btn.classList.toggle('active', btn.dataset.themeSwatch === canonical);
      });
    }

    function activateSettingsSection(sectionId) {
      settingsSectionBtns.forEach((btn) => {
        btn.classList.toggle('active', btn.dataset.settingsSection === sectionId);
      });
      settingsSectionPanels.forEach((panel) => {
        panel.hidden = panel.dataset.settingsPanel !== sectionId;
      });
    }

    settingsSectionBtns.forEach((btn) => {
      btn.addEventListener('click', () => {
        activateSettingsSection(btn.dataset.settingsSection || 'general');
      });
    });

    themeSwatchBtns.forEach((btn) => {
      btn.addEventListener('click', () => {
        const swatch = btn.dataset.themeSwatch || 'midnight';
        if (sysTheme) sysTheme.value = swatch;
        syncGlobalThemePreset(swatch);
        updateThemeSwatches(swatch);
      });
    });

    function refreshNotificationStatus() {
      if (!sysNotifStatus) return;
      if (typeof Notification === 'undefined') {
        sysNotifStatus.textContent = 'unsupported';
      } else {
        sysNotifStatus.textContent = Notification.permission || 'default';
      }
    }
    refreshNotificationStatus();

    if (sysNotifCheckBtn) {
      sysNotifCheckBtn.addEventListener('click', async () => {
        if (typeof Notification !== 'undefined' && Notification.requestPermission) {
          try {
            await Notification.requestPermission();
          } catch (_e) {}
        }
        refreshNotificationStatus();
      });
    }

    async function syncNewsFeedPreferenceToAccount(enabled, updatedAt) {
      const token = getAuthToken();
      if (!token) return;
      const ts = Number(updatedAt) > 0 ? Math.trunc(Number(updatedAt)) : Date.now();
      const refreshMins =
        window.SilentFeedPermission && typeof window.SilentFeedPermission.getRefreshMinutes === 'function'
          ? window.SilentFeedPermission.getRefreshMinutes()
          : Number((sysNewsRefreshMinutes && sysNewsRefreshMinutes.value) || 5);
      const dismissed =
        window.SilentFeedPermission && typeof window.SilentFeedPermission.isDismissed === 'function'
          ? window.SilentFeedPermission.isDismissed()
          : false;
      let resolvedNewsLabel = '';
      beginCloudSyncPill();
      try {
        const res = await fetch('/api.php?action=update_settings', {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            Authorization: `Bearer ${token}`,
          },
          body: JSON.stringify({
            news_feed_enabled: Boolean(enabled),
            news_feed_updated_at: ts,
            news_prompt_dismissed: Boolean(dismissed),
            news_feed_refresh_minutes: refreshMins,
            client_timestamp: ts,
            platform: 'web',
          }),
        });
        if (res.status === 401) {
          handleSessionExpired('Your session expired. Please sign in again.');
          return;
        }
        const data = await res.json().catch(() => null);
        if (!res.ok || !data || !data.ok) return;
        touchPortalActivity();
        if (sysSyncLastAt) sysSyncLastAt.textContent = new Date().toLocaleTimeString();
        if (data.news_resolution) {
          resolvedNewsLabel = String(data.news_resolution);
        }
        if (data.news_resolution === 'remote_newer' && data.settings) {
          applySettingsToForm(data.settings);
          setFeedback(sysFeedback, 'Applied newer cloud news feed preference.', false);
        } else {
          const confirmedNewsTs = Number(
            data.news_feed_updated_at || (data.settings && data.settings.news_feed_updated_at) || ts
          );
          try {
            if (confirmedNewsTs > 0) localStorage.setItem('sb-news-feed-updated-at', String(confirmedNewsTs));
          } catch (_e) {}
        }
      } catch (_err) {
        // Retain local feed preference silently when network is temporarily unavailable
      } finally {
        endCloudSyncPill(resolvedNewsLabel);
      }
    }

    if (sysTheme) {
      sysTheme.addEventListener('change', () => {
        const chosen = syncGlobalThemePreset(sysTheme.value) || sysTheme.value;
        updateThemeSwatches(chosen);
        if (!getAuthToken()) {
          setFeedback(
            sysFeedback,
            `Theme preview switched to "${chosen}". Sign in and click Save & Sync System Settings to persist to cloud.`,
            false
          );
        }
      });
    }

    if (sysSwitches.news_feed_enabled) {
      sysSwitches.news_feed_enabled.addEventListener('change', () => {
        const checked = Boolean(sysSwitches.news_feed_enabled.checked);
        if (window.SilentFeedPermission && typeof window.SilentFeedPermission.setEnabled === 'function') {
          window.SilentFeedPermission.setEnabled(checked, {
            dismissed: checked ? false : true,
          });
        }
      });
    }

    if (sysNewsRefreshMinutes) {
      sysNewsRefreshMinutes.addEventListener('change', () => {
        if (window.SilentFeedPermission && typeof window.SilentFeedPermission.setRefreshMinutes === 'function') {
          window.SilentFeedPermission.setRefreshMinutes(Number(sysNewsRefreshMinutes.value));
        }
      });
    }

    if (sysResetNewsPromptBtn) {
      sysResetNewsPromptBtn.addEventListener('click', () => {
        if (window.SilentFeedPermission && typeof window.SilentFeedPermission.resetPrompt === 'function') {
          window.SilentFeedPermission.resetPrompt();
        }
        setFeedback(sysFeedback, 'Dashboard feed permission prompt restored.', false);
      });
    }

    if (sysIdentityProfile) {
      sysIdentityProfile.addEventListener('change', () => {
        if (window.SilentIdentityRouter && typeof window.SilentIdentityRouter.applyProfile === 'function') {
          const applied = window.SilentIdentityRouter.applyProfile(sysIdentityProfile.value, true);
          setFeedback(
            sysFeedback,
            `Identity switched to "${applied.title}". Click Save & Sync System Settings to persist across devices.`,
            false
          );
        }
      });
    }

    window.addEventListener('sb:theme-changed', (evt) => {
      const detail = (evt && evt.detail) || {};
      const preset = detail.preset ? String(detail.preset) : '';
      if (sysTheme && preset && sysTheme.value !== preset) {
        const hasOpt = Array.from(sysTheme.options).some((o) => o.value === preset);
        if (hasOpt) sysTheme.value = preset;
      }
      if (preset) updateThemeSwatches(preset);
      if (!isApplyingRemoteSettings && preset && getAuthToken()) {
        void syncThemePreferenceToAccount(preset, detail.updatedAt || Date.now());
      }
    });

    window.addEventListener('sb:news-feed-changed', (evt) => {
      const detail = (evt && evt.detail) || {};
      const enabled = Boolean(detail.enabled);
      if (sysSwitches.news_feed_enabled) {
        sysSwitches.news_feed_enabled.checked = enabled;
      }
      if (!isApplyingRemoteSettings && getAuthToken()) {
        void syncNewsFeedPreferenceToAccount(enabled, detail.updatedAt || Date.now());
      }
    });

    function applySettingsToForm(settings) {
      if (!settings || typeof settings !== 'object') return;
      isApplyingRemoteSettings = true;
      try {
        const incomingTheme = settings.theme_preset || settings.theme;
        const serverThemeTs = Number(settings.theme_updated_at || 0);
        if (incomingTheme) {
          const rawTheme = String(incomingTheme).toLowerCase();
          const val =
            window.SilentTheme && typeof window.SilentTheme.normalizePreset === 'function'
              ? window.SilentTheme.normalizePreset(rawTheme)
              : rawTheme;
          if (sysTheme) {
            const hasOption = Array.from(sysTheme.options).some((o) => o.value === val);
            if (hasOption) sysTheme.value = val;
          }
          syncGlobalThemePreset(val, { silent: true, updatedAt: serverThemeTs > 0 ? serverThemeTs : undefined });
          updateThemeSwatches(val);
        }
        if (sysStartupBehavior && settings.startup_behavior) {
          const hasSt = Array.from(sysStartupBehavior.options).some((o) => o.value === settings.startup_behavior);
          if (hasSt) sysStartupBehavior.value = settings.startup_behavior;
        }
        if (sysSearchEngine && settings.search_engine_id) {
          const rawEng = String(settings.search_engine_id).toLowerCase();
          const eng = rawEng === 'silent_stealth' || rawEng === 'silent_multi' ? 'silent' : rawEng;
          const hasOpt = Array.from(sysSearchEngine.options).some((o) => o.value === eng);
          if (hasOpt) {
            sysSearchEngine.value = eng;
            if (window.SilentSearchRouter && typeof window.SilentSearchRouter.setEnginePreference === 'function') {
              window.SilentSearchRouter.setEnginePreference(eng);
            }
          }
        }
        if (Object.prototype.hasOwnProperty.call(settings, 'news_feed_enabled')) {
          const newsOn = Boolean(settings.news_feed_enabled);
          const newsTs = Number(settings.news_feed_updated_at || 0);
          const dismissed =
            Object.prototype.hasOwnProperty.call(settings, 'news_prompt_dismissed')
              ? Boolean(settings.news_prompt_dismissed)
              : undefined;
          if (window.SilentFeedPermission && typeof window.SilentFeedPermission.setEnabled === 'function') {
            window.SilentFeedPermission.setEnabled(newsOn, {
              silent: true,
              updatedAt: newsTs > 0 ? newsTs : undefined,
              dismissed,
            });
          }
        }
        if (sysNewsRefreshMinutes && Object.prototype.hasOwnProperty.call(settings, 'news_feed_refresh_minutes')) {
          const mins = Number(settings.news_feed_refresh_minutes);
          if ([0, 5, 15, 30, 60].includes(mins)) {
            sysNewsRefreshMinutes.value = String(mins);
            if (window.SilentFeedPermission && typeof window.SilentFeedPermission.setRefreshMinutes === 'function') {
              window.SilentFeedPermission.setRefreshMinutes(mins);
            }
          }
        }
        const remoteIdentity = settings.identity_profile || settings.selected_user_agent;
        if (remoteIdentity && window.SilentIdentityRouter && typeof window.SilentIdentityRouter.applyProfile === 'function') {
          const applied = window.SilentIdentityRouter.applyProfile(remoteIdentity, false);
          if (sysIdentityProfile) sysIdentityProfile.value = applied.id;
        }
        Object.entries(sysSwitches).forEach(([key, input]) => {
          if (input && Object.prototype.hasOwnProperty.call(settings, key)) {
            input.checked = Boolean(settings[key]);
          }
        });
        syncHomeVisibilityFlags(
          Boolean(sysSwitches.show_home_panic_wipe && sysSwitches.show_home_panic_wipe.checked),
          Boolean(sysSwitches.show_home_history && sysSwitches.show_home_history.checked)
        );
        if (sysSwitches.show_secondary_toolbar) {
          applySecondaryToolbarFlag(Boolean(sysSwitches.show_secondary_toolbar.checked));
        }
      } finally {
        isApplyingRemoteSettings = false;
      }
    }

    function collectSettingsPayload() {
      const activeIdentity =
        window.SilentIdentityRouter && typeof window.SilentIdentityRouter.getCurrentProfile === 'function'
          ? window.SilentIdentityRouter.getCurrentProfile()
          : { id: 'DEFAULT_ANDROID', storageKey: 'default_android', title: 'Default Android' };
      const now = Date.now();
      const chosenPreset = sysTheme
        ? sysTheme.value
        : window.SilentTheme && typeof window.SilentTheme.getPreset === 'function'
          ? window.SilentTheme.getPreset()
          : 'white';
      const localThemeTs =
        window.SilentTheme && typeof window.SilentTheme.getUpdatedAt === 'function'
          ? window.SilentTheme.getUpdatedAt()
          : 0;
      const localNewsTs =
        window.SilentFeedPermission && typeof window.SilentFeedPermission.getUpdatedAt === 'function'
          ? window.SilentFeedPermission.getUpdatedAt()
          : 0;
      const newsDismissed =
        window.SilentFeedPermission && typeof window.SilentFeedPermission.isDismissed === 'function'
          ? window.SilentFeedPermission.isDismissed()
          : false;
      const newsRefreshMins = sysNewsRefreshMinutes
        ? Number(sysNewsRefreshMinutes.value || 5)
        : 5;

      const payload = {
        theme: normalizeCanonicalTheme(chosenPreset),
        theme_preset: chosenPreset,
        theme_updated_at: localThemeTs > 0 ? localThemeTs : now,
        news_feed_enabled: sysSwitches.news_feed_enabled
          ? Boolean(sysSwitches.news_feed_enabled.checked)
          : false,
        news_feed_updated_at: localNewsTs > 0 ? localNewsTs : now,
        news_prompt_dismissed: Boolean(newsDismissed),
        news_feed_refresh_minutes: [0, 5, 15, 30, 60].includes(newsRefreshMins) ? newsRefreshMins : 5,
        startup_behavior: sysStartupBehavior ? sysStartupBehavior.value : 'home',
        search_engine_id: sysSearchEngine ? sysSearchEngine.value : 'silent',
        identity_profile: activeIdentity.storageKey,
        selected_user_agent: activeIdentity.title,
        platform: 'web',
        client_timestamp: now,
      };
      Object.entries(sysSwitches).forEach(([key, input]) => {
        if (input) payload[key] = Boolean(input.checked);
      });
      return payload;
    }

    function renderSessionsList(sessions) {
      if (!sessionsList) return;
      sessionsList.textContent = '';
      if (!Array.isArray(sessions) || !sessions.length) {
        const empty = document.createElement('div');
        empty.className = 'meta-item';
        const span = document.createElement('span');
        span.textContent = 'Sessions';
        const strong = document.createElement('strong');
        strong.textContent = 'No active sessions found.';
        empty.appendChild(span);
        empty.appendChild(strong);
        sessionsList.appendChild(empty);
        return;
      }

      sessions.forEach((s) => {
        const row = document.createElement('div');
        row.className = 'session-row';

        const left = document.createElement('div');
        const title = document.createElement('strong');
        title.style.display = 'block';
        title.style.fontSize = '13.5px';
        title.textContent = `${s.device_name || 'Silent Browser Client'} (${String(s.platform || 'web').toUpperCase()})`;

        const sub = document.createElement('div');
        sub.className = 'mono';
        sub.style.fontSize = '11.5px';
        sub.style.color = 'var(--muted)';
        sub.textContent = `IP: ${s.ip_address || 'Unknown'} · Last active: ${s.last_used_at || s.created_at || 'Now'}`;

        left.appendChild(title);
        left.appendChild(sub);

        const right = document.createElement('div');
        right.style.display = 'flex';
        right.style.alignItems = 'center';
        right.style.gap = '8px';

        if (s.is_current) {
          const pill = document.createElement('span');
          pill.className = 'session-badge-current mono';
          pill.textContent = 'CURRENT DEVICE';
          right.appendChild(pill);
        } else {
          const revokeBtn = document.createElement('button');
          revokeBtn.type = 'button';
          revokeBtn.className = 'btn btn-secondary btn-sm';
          revokeBtn.textContent = 'Sign Out Device';
          revokeBtn.addEventListener('click', () => revokeSession(s.id));
          right.appendChild(revokeBtn);
        }

        row.appendChild(left);
        row.appendChild(right);
        sessionsList.appendChild(row);
      });
    }

    function renderAuditList(events) {
      if (!auditList) return;
      auditList.textContent = '';
      if (!Array.isArray(events) || !events.length) {
        const empty = document.createElement('div');
        empty.className = 'meta-item';
        const strong = document.createElement('strong');
        strong.textContent = 'No recent security activity logged.';
        empty.appendChild(strong);
        auditList.appendChild(empty);
        return;
      }

      events.forEach((ev) => {
        const row = document.createElement('div');
        row.className = 'meta-item';
        const meta = document.createElement('span');
        meta.textContent = `${String(ev.platform || 'web').toUpperCase()} · ${ev.ip_address || '0.0.0.0'} · ${ev.created_at || ''}`;
        const label = document.createElement('strong');
        label.className = 'mono';
        label.textContent = ev.event_type || 'security.event';
        row.appendChild(meta);
        row.appendChild(label);
        auditList.appendChild(row);
      });
    }

    async function loadSessionsAndAudit() {
      const token = requireAuthToken('view active sessions and audit log');
      if (!token) return;
      touchPortalActivity();
      try {
        const res = await fetch('/api.php?action=sessions', {
          headers: { Authorization: `Bearer ${token}` },
        });
        if (res.status === 401) {
          handleSessionExpired('Your session expired. Please sign in again.');
          return;
        }
        const data = await res.json().catch(() => null);
        if (res.ok && data && data.ok) {
          renderSessionsList(data.sessions || []);
          renderAuditList(data.audit_events || []);
        }
      } catch (_err) {
        setFeedback(sessionsFeedback, 'Unable to fetch active sessions right now.', true);
      }
    }

    async function revokeSession(sessionId) {
      const token = requireAuthToken('revoke active sessions');
      if (!token) return;
      setFeedback(sessionsFeedback, 'Revoking session...', false);
      try {
        const res = await fetch('/api.php?action=revoke_other_sessions', {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            Authorization: `Bearer ${token}`,
          },
          body: JSON.stringify(sessionId ? { session_id: sessionId, platform: 'web' } : { platform: 'web' }),
        });
        if (res.status === 401) {
          handleSessionExpired('Your session expired. Please sign in again.');
          return;
        }
        const data = await res.json().catch(() => ({}));
        if (!res.ok || !data.ok) {
          setFeedback(sessionsFeedback, data.message || data.error || 'Could not revoke sessions.', true);
          return;
        }
        touchPortalActivity();
        setFeedback(sessionsFeedback, data.message || 'Sessions updated.', false);
        loadSessionsAndAudit();
        if (typeof window.refreshPortalSession === 'function') {
          window.refreshPortalSession();
        }
      } catch (_err) {
        setFeedback(sessionsFeedback, 'Network error while revoking sessions.', true);
      }
    }

    if (profileSaveBtn) {
      profileSaveBtn.addEventListener('click', async () => {
        const token = requireAuthToken('save profile changes');
        if (!token) {
          setFeedback(profileFeedback, 'Session expired or missing. Re-authentication required.', true);
          return;
        }
        const displayName = profileDisplayName ? profileDisplayName.value.trim() : '';
        if (!displayName) {
          setFeedback(profileFeedback, 'Display name cannot be empty.', true);
          if (profileDisplayName) profileDisplayName.focus();
          return;
        }
        profileSaveBtn.disabled = true;
        setFeedback(profileFeedback, 'Saving profile changes...', false);
        try {
          const res = await fetch('/api.php?action=update_profile', {
            method: 'POST',
            headers: {
              'Content-Type': 'application/json',
              Authorization: `Bearer ${token}`,
            },
            body: JSON.stringify({
              display_name: displayName,
              security_alerts: profileSecurityAlerts ? Boolean(profileSecurityAlerts.checked) : true,
              biometric_enabled: profileBiometricEnabled ? Boolean(profileBiometricEnabled.checked) : true,
              platform: 'web',
            }),
          });
          if (res.status === 401) {
            handleSessionExpired('Your session expired. Please sign in again.');
            return;
          }
          const data = await res.json().catch(() => ({}));
          if (!res.ok || !data.ok) {
            setFeedback(profileFeedback, data.message || data.error || 'Unable to save profile.', true);
            return;
          }
          touchPortalActivity();
          setFeedback(profileFeedback, data.message || 'Profile saved.', false);
          if (typeof window.refreshPortalSession === 'function') {
            window.refreshPortalSession();
          }
        } catch (_err) {
          setFeedback(profileFeedback, 'Network error while saving profile.', true);
        } finally {
          profileSaveBtn.disabled = false;
        }
      });
    }

    if (pwdSaveBtn) {
      pwdSaveBtn.addEventListener('click', async () => {
        const token = requireAuthToken('update your password');
        if (!token) {
          setFeedback(pwdFeedback, 'Session expired or missing. Re-authentication required.', true);
          return;
        }
        const currentPassword = pwdCurrent ? pwdCurrent.value : '';
        const newPassword = pwdNew ? pwdNew.value : '';
        const confirmPassword = pwdConfirm ? pwdConfirm.value : '';

        if (!currentPassword || newPassword.length < 6) {
          setFeedback(pwdFeedback, 'Enter current password and a new password (min 6 chars).', true);
          return;
        }
        if (newPassword !== confirmPassword) {
          setFeedback(pwdFeedback, 'New password and confirmation do not match.', true);
          return;
        }
        if (newPassword === currentPassword) {
          setFeedback(pwdFeedback, 'New password must be different from current password.', true);
          return;
        }

        pwdSaveBtn.disabled = true;
        setFeedback(pwdFeedback, 'Updating password...', false);
        try {
          const res = await fetch('/api.php?action=change_password', {
            method: 'POST',
            headers: {
              'Content-Type': 'application/json',
              Authorization: `Bearer ${token}`,
            },
            body: JSON.stringify({
              current_password: currentPassword,
              new_password: newPassword,
              confirm_password: confirmPassword,
              revoke_other_sessions: pwdRevokeOthers ? Boolean(pwdRevokeOthers.checked) : true,
              platform: 'web',
            }),
          });
          if (res.status === 401) {
            handleSessionExpired('Your session expired. Please sign in again.');
            return;
          }
          const data = await res.json().catch(() => ({}));
          if (!res.ok || !data.ok) {
            setFeedback(pwdFeedback, data.message || data.error || 'Failed to update password.', true);
            return;
          }
          touchPortalActivity();
          if (pwdCurrent) pwdCurrent.value = '';
          if (pwdNew) pwdNew.value = '';
          if (pwdConfirm) pwdConfirm.value = '';
          setFeedback(pwdFeedback, data.message || 'Password updated.', false);
          loadSessionsAndAudit();
          if (typeof window.refreshPortalSession === 'function') {
            window.refreshPortalSession();
          }
        } catch (_err) {
          setFeedback(pwdFeedback, 'Network error while changing password.', true);
        } finally {
          pwdSaveBtn.disabled = false;
        }
      });
    }

    if (sysSaveBtn) {
      sysSaveBtn.addEventListener('click', async () => {
        const token = requireAuthToken('sync system settings');
        if (!token) {
          setFeedback(sysFeedback, 'Session expired or missing. Re-authentication required.', true);
          return;
        }
        sysSaveBtn.disabled = true;
        beginCloudSyncPill();
        let nextResolutionLabel = '';
        setFeedback(sysFeedback, 'Syncing system settings to cloud...', false);
        try {
          const payload = collectSettingsPayload();
          const res = await fetch('/api.php?action=update_settings', {
            method: 'POST',
            headers: {
              'Content-Type': 'application/json',
              Authorization: `Bearer ${token}`,
            },
            body: JSON.stringify(payload),
          });
          if (res.status === 401) {
            handleSessionExpired('Your session expired. Please sign in again.');
            return;
          }
          const data = await res.json().catch(() => ({}));
          if (!res.ok || !data.ok) {
            setFeedback(sysFeedback, data.message || data.error || 'Failed to save system settings.', true);
            return;
          }
          touchPortalActivity();
          applySettingsToForm(data.settings);
          if (sysSyncLastAt) sysSyncLastAt.textContent = new Date().toLocaleTimeString();
          nextResolutionLabel = String(data.news_resolution || data.resolution || 'client_applied');
          setFeedback(sysFeedback, data.message || 'System settings synchronized.', false);
          if (profileBiometricEnabled && sysSwitches.biometric_enabled) {
            profileBiometricEnabled.checked = sysSwitches.biometric_enabled.checked;
          }
        } catch (_err) {
          setFeedback(sysFeedback, 'Network error while saving settings.', true);
        } finally {
          sysSaveBtn.disabled = false;
          endCloudSyncPill(nextResolutionLabel);
        }
      });
    }

    if (sysSyncNowBtn) {
      sysSyncNowBtn.addEventListener('click', () => {
        if (sysSaveBtn) sysSaveBtn.click();
      });
    }

    if (sysResetDefaultsBtn && sysResetConfirmBox) {
      sysResetDefaultsBtn.addEventListener('click', () => {
        sysResetConfirmBox.hidden = false;
      });
    }
    if (sysResetCancelBtn && sysResetConfirmBox) {
      sysResetCancelBtn.addEventListener('click', () => {
        sysResetConfirmBox.hidden = true;
      });
    }
    if (sysResetConfirmBtn && sysResetConfirmBox) {
      sysResetConfirmBtn.addEventListener('click', () => {
        sysResetConfirmBox.hidden = true;
        const now = Date.now();
        applySettingsToForm({
          theme: 'white',
          theme_preset: 'white',
          theme_updated_at: now,
          news_feed_enabled: false,
          news_feed_updated_at: now,
          news_prompt_dismissed: false,
          news_feed_refresh_minutes: 5,
          show_home_panic_wipe: false,
          show_home_history: false,
          startup_behavior: 'home',
          search_engine_id: 'silent',
          identity_profile: 'default_android',
          adblock_enabled: true,
          dnt_enabled: true,
          gpc_enabled: true,
          fingerprint_shield: true,
          https_everywhere: true,
          block_third_party_cookies: true,
          anti_scam_enabled: true,
          clean_stealth_mode: true,
          webrtc_leak_guard: true,
          always_incognito: false,
          auto_purge_tab_closure: true,
          biometric_enabled: true,
          proximity_panic_enabled: true,
          autofill_enabled: true,
        });
        setFeedback(sysFeedback, 'All settings restored to Classic White defaults (Panic Wipe, History & Live Feed hidden on Home).', false);
        if (getAuthToken() && sysSaveBtn) {
          sysSaveBtn.click();
        }
      });
    }

    if (sysPullBtn) {
      sysPullBtn.addEventListener('click', async () => {
        const token = requireAuthToken('pull latest system settings');
        if (!token) return;
        sysPullBtn.disabled = true;
        beginCloudSyncPill();
        let nextPullResolution = '';
        setFeedback(sysFeedback, 'Pulling latest system settings...', false);
        try {
          const res = await fetch('/api.php?action=get_settings', {
            headers: { Authorization: `Bearer ${token}` },
          });
          if (res.status === 401) {
            handleSessionExpired('Your session expired. Please sign in again.');
            return;
          }
          const data = await res.json().catch(() => ({}));
          if (res.ok && data.ok && data.settings) {
            touchPortalActivity();
            applySettingsToForm(data.settings);
            if (sysSyncLastAt) sysSyncLastAt.textContent = new Date().toLocaleTimeString();
            nextPullResolution = String(data.resolution || 'server_authoritative');
            setFeedback(sysFeedback, 'Loaded latest cloud system settings.', false);
          } else {
            setFeedback(sysFeedback, data.message || 'Unable to pull settings.', true);
          }
        } catch (_err) {
          setFeedback(sysFeedback, 'Network error pulling settings.', true);
        } finally {
          sysPullBtn.disabled = false;
          endCloudSyncPill(nextPullResolution);
        }
      });
    }

    if (sessionsRefreshBtn) {
      sessionsRefreshBtn.addEventListener('click', loadSessionsAndAudit);
    }
    if (sessionsRevokeOthersBtn) {
      sessionsRevokeOthersBtn.addEventListener('click', () => revokeSession(0));
    }

    function switchTab(targetName) {
      if (!requireAuthToken(`access the ${targetName} workspace`)) return;
      touchPortalActivity();
      activateTab(targetName);
    }

    document.querySelectorAll('[data-jump-acct]').forEach((trigger) => {
      trigger.addEventListener('click', (event) => {
        const target = trigger.getAttribute('data-jump-acct') || 'profile';
        if (trigger.tagName === 'A') event.preventDefault();
        const token = getAuthToken();
        if (!token) {
          const portal = document.getElementById('sync-portal');
          if (portal) portal.scrollIntoView({ behavior: 'smooth', block: 'start' });
          const acctFeedback = document.getElementById('acct-feedback');
          if (acctFeedback) {
            acctFeedback.style.color = 'var(--brand)';
            acctFeedback.textContent =
              target === 'settings'
                ? 'Sign in or create an account to save & sync System Settings across devices. You can also test any Theme Preset below right away.'
                : `Please sign in or create an account below to open ${target}.`;
          }
          const emailInput = document.getElementById('acct-email');
          if (emailInput) {
            setTimeout(() => emailInput.focus(), 220);
          }
          return;
        }
        touchPortalActivity();
        if (target === '2fa') {
          const portal = document.getElementById('sync-portal');
          if (portal) portal.scrollIntoView({ behavior: 'smooth', block: 'start' });
          openModal();
          return;
        }
        if (workspace.hidden) {
          const portal = document.getElementById('sync-portal');
          if (portal) portal.scrollIntoView({ behavior: 'smooth', block: 'start' });
          if (typeof window.refreshPortalSession === 'function') {
            window.refreshPortalSession();
          }
          return;
        }
        switchTab(target);
        workspace.scrollIntoView({ behavior: 'smooth', block: 'start' });
      });
    });

    window.SilentAccountWorkspace = {
      switchTab,
      hydrate(me) {
        if (!me || me.status !== 'success') {
          this.clear();
          return;
        }
        workspace.hidden = false;
        if (titleEl) {
          titleEl.textContent = `${me.display_name || me.email} · Account & System Controls`;
        }
        if (metaEl) {
          metaEl.textContent = `UID: ${me.public_uid || '—'} · Version ${me.version || '0.0.8'} · ${me.active_sessions_count || 1} active session(s)`;
        }
        if (profileDisplayName) profileDisplayName.value = me.display_name || '';
        if (profileEmail) profileEmail.value = me.email || '';
        if (profilePublicUid) profilePublicUid.textContent = me.public_uid || '—';
        if (profileLastLogin) profileLastLogin.textContent = me.last_login_at || 'Active now';
        if (profilePasswordUpdated) profilePasswordUpdated.textContent = me.password_changed_at || 'Original password';
        if (profileSecurityAlerts) profileSecurityAlerts.checked = me.security_alerts !== false;
        if (profileBiometricEnabled) profileBiometricEnabled.checked = me.biometric_enabled !== false;
        if (sysSyncAccountStatus) {
          sysSyncAccountStatus.textContent = `Signed in as ${me.email || me.display_name || 'Silent User'}`;
        }
        if (sysSync2faBadge) {
          sysSync2faBadge.textContent = me.two_factor_enabled ? '2FA Enabled (Email OTP)' : '2FA Disabled';
        }
        if (sysSyncLastAt) {
          sysSyncLastAt.textContent = new Date().toLocaleTimeString();
        }
        if (me.settings || me.theme) {
          const serverThemeTs = Number(me.theme_updated_at || (me.settings && me.settings.theme_updated_at) || 0);
          const localThemeTs =
            window.SilentTheme && typeof window.SilentTheme.getUpdatedAt === 'function'
              ? window.SilentTheme.getUpdatedAt()
              : 0;
          const localPreset =
            window.SilentTheme && typeof window.SilentTheme.getPreset === 'function'
              ? window.SilentTheme.getPreset()
              : 'white';

          const serverNewsTs = Number(
            me.news_feed_updated_at || (me.settings && me.settings.news_feed_updated_at) || 0
          );
          const localNewsTs =
            window.SilentFeedPermission && typeof window.SilentFeedPermission.getUpdatedAt === 'function'
              ? window.SilentFeedPermission.getUpdatedAt()
              : 0;
          const localNewsEnabled =
            window.SilentFeedPermission && typeof window.SilentFeedPermission.isEnabled === 'function'
              ? window.SilentFeedPermission.isEnabled()
              : false;

          const mergedRemoteSettings = Object.assign(
            {},
            me.settings || {},
            me.theme ? { theme: me.theme, theme_updated_at: serverThemeTs } : {},
            Object.prototype.hasOwnProperty.call(me, 'news_feed_enabled')
              ? { news_feed_enabled: Boolean(me.news_feed_enabled), news_feed_updated_at: serverNewsTs }
              : {}
          );

          const themePatchNeeded = localThemeTs > serverThemeTs && localThemeTs > 0;
          const newsPatchNeeded = localNewsTs > serverNewsTs && localNewsTs > 0;

          if (themePatchNeeded || newsPatchNeeded) {
            const finalMerged = Object.assign({}, mergedRemoteSettings);
            if (themePatchNeeded) {
              finalMerged.theme = normalizeCanonicalTheme(localPreset);
              finalMerged.theme_preset = localPreset;
              finalMerged.theme_updated_at = localThemeTs;
              void syncThemePreferenceToAccount(localPreset, localThemeTs);
            }
            if (newsPatchNeeded) {
              finalMerged.news_feed_enabled = localNewsEnabled;
              finalMerged.news_feed_updated_at = localNewsTs;
              void syncNewsFeedPreferenceToAccount(localNewsEnabled, localNewsTs);
            }
            applySettingsToForm(finalMerged);
            if (sysSyncConflictBadge) sysSyncConflictBadge.textContent = 'client_applied';
          } else {
            applySettingsToForm(mergedRemoteSettings);
            if (sysSyncConflictBadge) sysSyncConflictBadge.textContent = 'server_authoritative';
          }
        }
        loadSessionsAndAudit();
      },
      clear() {
        workspace.hidden = true;
        if (profileDisplayName) profileDisplayName.value = '';
        if (profileEmail) profileEmail.value = '';
        if (pwdCurrent) pwdCurrent.value = '';
        if (pwdNew) pwdNew.value = '';
        if (pwdConfirm) pwdConfirm.value = '';
        if (sessionsList) sessionsList.textContent = '';
        if (auditList) auditList.textContent = '';
        setFeedback(profileFeedback, '', false);
        setFeedback(pwdFeedback, '', false);
        setFeedback(sysFeedback, '', false);
        setFeedback(sessionsFeedback, '', false);
      },
    };
  }

  function initFeedSectionControls() {
    document.querySelectorAll('[data-feed-refresh]').forEach((btn) => {
      if (btn.dataset.feedBound === '1') return;
      btn.dataset.feedBound = '1';
      btn.addEventListener('click', () => {
        if (window.SilentFeedPortal && typeof window.SilentFeedPortal.refreshAll === 'function') {
          window.SilentFeedPortal.refreshAll();
        }
      });
    });
  }

  function initPasswordVisibilityToggle() {
    const toggleBtn = document.getElementById('toggle-password-btn');
    const pwdInput = document.getElementById('acct-password');
    const eyeIcon = document.getElementById('eye-icon');
    if (!toggleBtn || !pwdInput || toggleBtn.dataset.pwdBound === '1') return;
    toggleBtn.dataset.pwdBound = '1';

    toggleBtn.addEventListener('click', () => {
      const showing = pwdInput.type === 'text';
      pwdInput.type = showing ? 'password' : 'text';
      toggleBtn.setAttribute('aria-label', showing ? 'Show password' : 'Hide password');
      toggleBtn.setAttribute('aria-pressed', showing ? 'false' : 'true');
      if (eyeIcon) {
        eyeIcon.innerHTML = showing
          ? '<path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle>'
          : '<path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"></path><line x1="1" y1="1" x2="23" y2="23"></line>';
      }
    });
  }

  function parseCsvRows(text) {
    const rows = [];
    let row = [];
    let field = '';
    let inQuotes = false;
    for (let i = 0; i < text.length; i += 1) {
      const ch = text[i];
      if (inQuotes) {
        if (ch === '"' && text[i + 1] === '"') {
          field += '"';
          i += 1;
        } else if (ch === '"') {
          inQuotes = false;
        } else {
          field += ch;
        }
      } else if (ch === '"') {
        inQuotes = true;
      } else if (ch === ',') {
        row.push(field.trim());
        field = '';
      } else if (ch === '\r' || ch === '\n') {
        if (ch === '\r' && text[i + 1] === '\n') i += 1;
        row.push(field.trim());
        if (row.some((cell) => cell.length > 0)) rows.push(row);
        row = [];
        field = '';
      } else {
        field += ch;
      }
    }
    if (field.length > 0 || row.length > 0) {
      row.push(field.trim());
      if (row.some((cell) => cell.length > 0)) rows.push(row);
    }
    return rows;
  }

  function parseImportedPasswords(rawText, fileName) {
    const trimmed = String(rawText || '').trim();
    if (!trimmed) return [];
    const lowerName = String(fileName || '').toLowerCase();
    if (lowerName.endsWith('.json') || trimmed.startsWith('{') || trimmed.startsWith('[')) {
      const parsed = JSON.parse(trimmed);
      const list = Array.isArray(parsed)
        ? parsed
        : Array.isArray(parsed.logins)
          ? parsed.logins
          : Array.isArray(parsed.passwords)
            ? parsed.passwords
            : Array.isArray(parsed.items)
              ? parsed.items
              : [];
      return list
        .map((item) => ({
          title: String(item.name || item.title || item.origin || item.url || 'Imported Entry').trim(),
          url: String(item.url || item.origin || item.hostname || '').trim(),
          username: String(item.username || item.user || item.email || '').trim(),
          password: String(item.password || item.pass || ''),
        }))
        .filter((entry) => entry.url || entry.username);
    }

    const rows = parseCsvRows(trimmed);
    if (rows.length < 2) return [];
    const headers = rows[0].map((h) => h.toLowerCase());
    const idxName = headers.findIndex((h) => h === 'name' || h === 'title' || h === 'site');
    const idxUrl = headers.findIndex((h) => h === 'url' || h === 'origin' || h === 'hostname' || h === 'website');
    const idxUser = headers.findIndex((h) => h === 'username' || h === 'user' || h === 'login' || h === 'email');
    const idxPass = headers.findIndex((h) => h === 'password' || h === 'pass');

    return rows
      .slice(1)
      .map((cols) => ({
        title: (idxName >= 0 ? cols[idxName] : '') || (idxUrl >= 0 ? cols[idxUrl] : '') || 'Imported Entry',
        url: idxUrl >= 0 ? cols[idxUrl] || '' : '',
        username: idxUser >= 0 ? cols[idxUser] || '' : '',
        password: idxPass >= 0 ? cols[idxPass] || '' : '',
      }))
      .filter((entry) => entry.url || entry.username);
  }

  async function sealVaultArchive(entries, passphrase) {
    if (!window.crypto || !window.crypto.subtle) {
      throw new Error('Web Crypto AES-GCM is unavailable in this browser context.');
    }
    const enc = new TextEncoder();
    const salt = window.crypto.getRandomValues(new Uint8Array(16));
    const iv = window.crypto.getRandomValues(new Uint8Array(12));
    const baseKey = await window.crypto.subtle.importKey(
      'raw',
      enc.encode(passphrase),
      { name: 'PBKDF2' },
      false,
      ['deriveKey']
    );
    const aesKey = await window.crypto.subtle.deriveKey(
      { name: 'PBKDF2', salt, iterations: 100000, hash: 'SHA-256' },
      baseKey,
      { name: 'AES-GCM', length: 256 },
      false,
      ['encrypt']
    );
    const plaintext = enc.encode(
      JSON.stringify({
        version: 1,
        type: 'silent-browser-vault-import',
        createdAt: new Date().toISOString(),
        entryCount: entries.length,
        entries,
      })
    );
    const cipherBuf = await window.crypto.subtle.encrypt({ name: 'AES-GCM', iv, tagLength: 128 }, aesKey, plaintext);
    const toB64 = (bytes) => {
      let bin = '';
      for (let i = 0; i < bytes.byteLength; i += 1) bin += String.fromCharCode(bytes[i]);
      return btoa(bin);
    };
    return JSON.stringify(
      {
        version: 1,
        cipher: 'AES-GCM',
        kdf: 'PBKDF2',
        iterations: 100000,
        salt: toB64(salt),
        iv: toB64(iv),
        ciphertext: toB64(new Uint8Array(cipherBuf)),
        app: 'Silent Browser',
        localOnly: true,
      },
      null,
      2
    );
  }

  function initBrowserPasswordImporter() {
    const fileInput = document.getElementById('browser-password-import');
    const feedbackEl = document.getElementById('backup-feedback');
    if (!fileInput || fileInput.dataset.pwdImportBound === '1') return;
    fileInput.dataset.pwdImportBound = '1';

    let pendingEntries = [];

    fileInput.addEventListener('change', (evt) => {
      const file = evt.target && evt.target.files && evt.target.files[0];
      if (!file) return;
      const reader = new FileReader();
      reader.onload = (loadEvt) => {
        try {
          const parsed = parseImportedPasswords(loadEvt.target && loadEvt.target.result, file.name);
          pendingEntries = parsed;
          if (!parsed.length) {
            if (feedbackEl) {
              feedbackEl.style.color = 'var(--warn)';
              feedbackEl.textContent = `No valid credential rows detected in ${file.name}. Expected CSV (name,url,username,password) or JSON logins array.`;
            }
            return;
          }

          const uniqueHosts = new Set(
            parsed.map((item) => {
              try {
                return new URL(item.url).hostname || item.url;
              } catch (_e) {
                return item.url || item.title;
              }
            })
          );

          if (feedbackEl) {
            feedbackEl.textContent = '';
            feedbackEl.style.color = 'var(--brand)';

            const summary = document.createElement('div');
            summary.style.marginBottom = '8px';
            summary.textContent = `✓ Parsed ${parsed.length} credential record(s) across ${uniqueHosts.size} site(s) strictly in memory (zero plaintext cloud upload).`;

            const controls = document.createElement('div');
            controls.style.display = 'flex';
            controls.style.flexWrap = 'wrap';
            controls.style.gap = '8px';
            controls.style.alignItems = 'center';

            const passInput = document.createElement('input');
            passInput.type = 'password';
            passInput.className = 'search-box';
            passInput.style.padding = '7px 12px';
            passInput.style.fontSize = '12.5px';
            passInput.style.minWidth = '210px';
            passInput.placeholder = 'Passphrase (min 6 chars) to seal AES-256-GCM';

            const sealBtn = document.createElement('button');
            sealBtn.type = 'button';
            sealBtn.className = 'btn btn-primary btn-sm';
            sealBtn.textContent = 'Seal Encrypted Vault (.json)';

            const clearBtn = document.createElement('button');
            clearBtn.type = 'button';
            clearBtn.className = 'btn btn-secondary btn-sm';
            clearBtn.textContent = 'Wipe Memory';

            sealBtn.addEventListener('click', async () => {
              const pass = passInput.value || '';
              if (pass.length < 6) {
                summary.style.color = 'var(--warn)';
                summary.textContent = 'Enter a passphrase of at least 6 characters to encrypt the imported vault.';
                passInput.focus();
                return;
              }
              try {
                sealBtn.disabled = true;
                const sealed = await sealVaultArchive(pendingEntries, pass);
                const blob = new Blob([sealed], { type: 'application/json' });
                const url = URL.createObjectURL(blob);
                const a = document.createElement('a');
                a.href = url;
                a.download = `silentbrowser-vault-import-${new Date().toISOString().slice(0, 10)}.json`;
                document.body.appendChild(a);
                a.click();
                document.body.removeChild(a);
                URL.revokeObjectURL(url);
                pendingEntries = [];
                passInput.value = '';
                feedbackEl.style.color = 'var(--brand)';
                feedbackEl.textContent = `✓ Sealed local AES-256-GCM vault archive (${blob.size} bytes) and wiped memory buffer.`;
              } catch (err) {
                sealBtn.disabled = false;
                summary.style.color = '#dc2626';
                summary.textContent = err instanceof Error ? err.message : 'Vault encryption failed.';
              }
            });

            clearBtn.addEventListener('click', () => {
              pendingEntries = [];
              passInput.value = '';
              feedbackEl.style.color = 'var(--muted)';
              feedbackEl.textContent = 'Imported credential memory buffer wiped.';
            });

            controls.appendChild(passInput);
            controls.appendChild(sealBtn);
            controls.appendChild(clearBtn);
            feedbackEl.appendChild(summary);
            feedbackEl.appendChild(controls);
          }
        } catch (err) {
          if (feedbackEl) {
            feedbackEl.style.color = '#dc2626';
            feedbackEl.textContent = `Failed to parse ${file.name}: ${err instanceof Error ? err.message : 'Invalid format'}`;
          }
        }
      };
      reader.readAsText(file);
      evt.target.value = '';
    });
  }

  const IDENTITY_STORAGE_KEY = 'sb-identity-profile';
  const IDENTITY_PROFILES = {
    DEFAULT_ANDROID: {
      id: 'DEFAULT_ANDROID',
      storageKey: 'default_android',
      title: 'Default Android',
      userAgent:
        'Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36',
      safariUi: false,
    },
    IPHONE_SAFARI: {
      id: 'IPHONE_SAFARI',
      storageKey: 'iphone_safari',
      title: 'iPhone Safari',
      userAgent:
        'Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1',
      safariUi: true,
    },
    DESKTOP_LINUX: {
      id: 'DESKTOP_LINUX',
      storageKey: 'desktop_linux',
      title: 'Desktop Linux',
      userAgent: 'Mozilla/5.0 (X11; Linux x86_64; rv:120.0) Gecko/20100101 Firefox/120.0',
      safariUi: false,
    },
    TOR_BROWSER_SPOOFED: {
      id: 'TOR_BROWSER_SPOOFED',
      storageKey: 'tor_browser_spoofed',
      title: 'Tor Browser (Spoofed)',
      userAgent: 'Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0',
      safariUi: false,
    },
  };

  function normalizeIdentityKey(raw) {
    const val = String(raw || '').trim();
    if (!val) return 'DEFAULT_ANDROID';
    const upper = val.toUpperCase();
    if (IDENTITY_PROFILES[upper]) return upper;
    const match = Object.values(IDENTITY_PROFILES).find(
      (p) => p.storageKey.toLowerCase() === val.toLowerCase() || p.title.toLowerCase() === val.toLowerCase()
    );
    return match ? match.id : 'DEFAULT_ANDROID';
  }

  function detectClientIdentity(uaInput, platformInput, maxTouchPointsInput) {
    const ua = String(uaInput != null ? uaInput : (navigator && navigator.userAgent) || '');
    const platform = String(platformInput != null ? platformInput : (navigator && navigator.platform) || '');
    const touchPoints = Number(
      maxTouchPointsInput != null ? maxTouchPointsInput : (navigator && navigator.maxTouchPoints) || 0
    );
    const isAppleMobile =
      /iPhone|iPad|iPod/i.test(ua) ||
      (/Mac/i.test(platform || ua) && touchPoints > 1);
    if (isAppleMobile) {
      return 'IPHONE_SAFARI';
    }
    if (/Android/i.test(ua)) {
      return 'DEFAULT_ANDROID';
    }
    return 'DEFAULT_ANDROID';
  }

  let currentIdentityProfileId = 'DEFAULT_ANDROID';

  function applyIdentityProfile(rawProfile, persistOverride) {
    const resolvedKey = normalizeIdentityKey(rawProfile);
    const profile = IDENTITY_PROFILES[resolvedKey] || IDENTITY_PROFILES.DEFAULT_ANDROID;
    currentIdentityProfileId = profile.id;

    document.documentElement.setAttribute('data-identity-profile', profile.id);
    document.documentElement.setAttribute('data-safari-ui', profile.safariUi ? 'true' : 'false');

    if (persistOverride) {
      try {
        localStorage.setItem(IDENTITY_STORAGE_KEY, profile.id);
      } catch (_e) {}
    }

    const activeBadgeEl = document.getElementById('sys-active-identity-badge');
    if (activeBadgeEl) {
      activeBadgeEl.textContent = profile.safariUi
        ? 'Primary Isolated Identity · iPhone / iOS'
        : `Primary Isolated Identity · ${profile.title}`;
    }

    const sysSelect = document.getElementById('sys-identity-profile');
    if (sysSelect && sysSelect.value !== profile.id) {
      sysSelect.value = profile.id;
    }

    document.querySelectorAll('[data-identity-preset]').forEach((btn) => {
      const presetId = btn.getAttribute('data-identity-preset');
      const isActive = presetId === profile.id;
      btn.classList.toggle('active', isActive);
      btn.setAttribute('aria-pressed', isActive ? 'true' : 'false');
    });

    const capsuleEl = document.getElementById('safari-portal-capsule');
    if (capsuleEl) {
      capsuleEl.hidden = !profile.safariUi;
    }
    const capsuleHost = document.getElementById('safari-capsule-host');
    if (capsuleHost) {
      capsuleHost.textContent = (window.location && window.location.host) || 'browser.silentbot.online';
    }

    return profile;
  }

  function initIdentityRouter() {
    let saved = '';
    try {
      saved = localStorage.getItem(IDENTITY_STORAGE_KEY) || '';
    } catch (_e) {}

    const initialKey = saved ? normalizeIdentityKey(saved) : detectClientIdentity();
    applyIdentityProfile(initialKey, false);

    document.querySelectorAll('[data-identity-preset]').forEach((btn) => {
      if (btn.dataset.identityPresetBound === '1') return;
      btn.dataset.identityPresetBound = '1';
      btn.addEventListener('click', () => {
        const presetId = btn.getAttribute('data-identity-preset');
        if (!presetId) return;
        const applied = applyIdentityProfile(presetId, true);
        const feedbackEl = document.getElementById('sys-privacy-feedback');
        if (feedbackEl) {
          feedbackEl.textContent = `Active identity switched to ${applied.title}.`;
        }
      });
    });

    const readerBtn = document.getElementById('safari-capsule-reader-btn');
    if (readerBtn && readerBtn.dataset.safariBound !== '1') {
      readerBtn.dataset.safariBound = '1';
      readerBtn.addEventListener('click', () => {
        const active = document.documentElement.classList.toggle('safari-reader-active');
        readerBtn.setAttribute('aria-pressed', active ? 'true' : 'false');
      });
    }

    const searchBtn = document.getElementById('safari-capsule-search-btn');
    if (searchBtn && searchBtn.dataset.safariBound !== '1') {
      searchBtn.dataset.safariBound = '1';
      searchBtn.addEventListener('click', () => {
        const searchInput = document.getElementById('hero-search-input');
        if (searchInput) {
          searchInput.scrollIntoView({ behavior: 'smooth', block: 'center' });
          setTimeout(() => searchInput.focus(), 200);
        }
      });
    }

    const feedBtn = document.getElementById('safari-capsule-feed-btn');
    if (feedBtn && feedBtn.dataset.safariBound !== '1') {
      feedBtn.dataset.safariBound = '1';
      feedBtn.addEventListener('click', () => {
        const feedSection = document.getElementById('live-feed');
        if (feedSection) {
          feedSection.scrollIntoView({ behavior: 'smooth', block: 'start' });
        }
      });
    }

    const settingsBtn = document.getElementById('safari-capsule-settings-btn');
    if (settingsBtn && settingsBtn.dataset.safariBound !== '1') {
      settingsBtn.dataset.safariBound = '1';
      settingsBtn.addEventListener('click', () => {
        const jumpEl = document.querySelector('[data-jump-acct="settings"]');
        if (jumpEl) {
          jumpEl.click();
        } else {
          const portal = document.getElementById('sync-portal');
          if (portal) portal.scrollIntoView({ behavior: 'smooth', block: 'start' });
        }
      });
    }
  }

  window.SilentIdentityRouter = {
    profiles: IDENTITY_PROFILES,
    detectClientIdentity,
    normalizeIdentityKey,
    applyProfile: applyIdentityProfile,
    getCurrentProfile: () => IDENTITY_PROFILES[currentIdentityProfileId] || IDENTITY_PROFILES.DEFAULT_ANDROID,
  };

  // =========================================================================
  // Silent Search — Intelligent Zero-Latency Keyword Intent Router & Launchpad
  // =========================================================================
  const SEARCH_ENGINE_STORAGE_KEY = 'silent_browser_search_engine';
  const SEARCH_ENGINE_CATALOG = {
    silent: { id: 'silent', name: 'Silent Browser', badge: '⚡', template: 'https://duckduckgo.com/?q={query}&kae=d&kp=-1' },
    duckduckgo: { id: 'duckduckgo', name: 'DuckDuckGo', badge: '🦆', template: 'https://duckduckgo.com/?q={query}' },
    brave: { id: 'brave', name: 'Brave Search', badge: '🦁', template: 'https://search.brave.com/search?q={query}' },
    startpage: { id: 'startpage', name: 'Startpage', badge: 'SP', template: 'https://www.startpage.com/sp/search?query={query}' },
    google: { id: 'google', name: 'Google', badge: 'G', template: 'https://www.google.com/search?q={query}' },
    bing: { id: 'bing', name: 'Microsoft Edge', badge: 'B', template: 'https://www.bing.com/search?q={query}&form=EDGE' },
    ecosia: { id: 'ecosia', name: 'Ecosia', badge: '🌱', template: 'https://www.ecosia.org/search?q={query}' },
    mojeek: { id: 'mojeek', name: 'Mojeek', badge: 'M', template: 'https://www.mojeek.com/search?q={query}' },
    yahoo: { id: 'yahoo', name: 'Yahoo Search', badge: 'Y!', template: 'https://search.yahoo.com/search?p={query}' },
  };

  function getSearchEngineShortLabel(name) {
    const firstWord = String(name || '').trim().split(/\s+/)[0];
    return firstWord || name || 'Silent';
  }

  const DEV_KEYWORDS = [
    'github', 'kotlin', 'android', 'gradle', 'php', 'mysql', 'javascript', 'typescript',
    'python', 'rust', 'docker', 'linux', 'api', 'json', 'regex', 'error', 'exception',
    'stacktrace', 'npm', 'ssh',
  ];
  const PRIVACY_KEYWORDS = [
    'privacy', 'security', 'encryption', 'vpn', 'tor', 'pgp', '2fa', 'password',
    'breach', 'malware', 'zero-day', 'legal', 'medical', 'health',
  ];
  const REALTIME_KEYWORDS = [
    'near me', 'weather', 'forecast', 'map', 'directions', 'flight', 'hotel',
    'price', 'buy', 'score', 'live', 'stock', 'news today',
  ];
  const MEDIA_KEYWORDS = [
    'image', 'images', 'wallpaper', '4k', 'png', 'svg', 'icon', 'logo', 'photo', 'video', 'gif',
  ];
  const ECO_KEYWORDS = [
    'climate', 'solar', 'renewable', 'carbon', 'sustainability', 'eco', 'forest', 'wildlife',
  ];
  const INDIE_KEYWORDS = [
    'indie web', 'rss', 'federated', 'mastodon', 'self-hosted', 'decentralized',
  ];

  function escapeRegex(value) {
    return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  }

  function containsAnyKeyword(normalized, keywords) {
    return keywords.some((kw) => {
      if (kw.includes(' ') || kw.includes('-')) {
        return normalized.includes(kw);
      }
      const re = new RegExp(`(^|[^a-z0-9])${escapeRegex(kw)}([^a-z0-9]|$)`);
      return re.test(normalized);
    });
  }

  function isDirectWebAddress(input) {
    if (!input || /\s/.test(input)) return false;
    const lower = input.toLowerCase();
    if (lower.startsWith('http://') || lower.startsWith('https://')) return true;
    if (lower === 'localhost' || lower.startsWith('localhost:') || lower.startsWith('localhost/')) return true;
    if (/^(\d{1,3}\.){3}\d{1,3}(:\d+)?(\/.*)?$/.test(input)) return true;
    const hostPort = input.split('/')[0];
    const host = hostPort.split(':')[0].toLowerCase();
    if (host.includes('.')) {
      const tld = host.slice(host.lastIndexOf('.') + 1);
      if (tld.length >= 2 && /^[a-z]+$/.test(tld) && /^[a-z0-9.-]+$/.test(host)) {
        return true;
      }
    }
    return false;
  }

  function normalizeDirectAddress(input) {
    const trimmed = String(input || '').trim();
    const lower = trimmed.toLowerCase();
    if (lower.startsWith('http://') || lower.startsWith('https://')) return trimmed;
    const isLocal =
      lower === 'localhost' ||
      lower.startsWith('localhost:') ||
      lower.startsWith('localhost/') ||
      /^(\d{1,3}\.){3}\d{1,3}/.test(lower);
    return `${isLocal ? 'http://' : 'https://'}${trimmed}`;
  }

  function encodeQueryForSearch(query) {
    return encodeURIComponent(String(query || '').trim()).replace(/%20/g, '+');
  }

  function resolveSilentSearchRoute(rawQuery) {
    const trimmed = String(rawQuery || '').trim();
    if (isDirectWebAddress(trimmed)) {
      return {
        routedEngineId: null,
        routedEngineName: 'Direct URL',
        url: normalizeDirectAddress(trimmed),
        reason: 'Direct Address',
        isDirectUrl: true,
      };
    }

    const normalized = trimmed.toLowerCase().replace(/\s+/g, ' ');
    const encoded = encodeQueryForSearch(trimmed);

    if (containsAnyKeyword(normalized, DEV_KEYWORDS)) {
      return {
        routedEngineId: 'brave',
        routedEngineName: 'Brave Search',
        url: SEARCH_ENGINE_CATALOG.brave.template.replace('{query}', encoded),
        reason: 'Developer & Code',
        isDirectUrl: false,
      };
    }
    if (containsAnyKeyword(normalized, PRIVACY_KEYWORDS)) {
      return {
        routedEngineId: 'startpage',
        routedEngineName: 'Startpage',
        url: SEARCH_ENGINE_CATALOG.startpage.template.replace('{query}', encoded),
        reason: 'Privacy & Security',
        isDirectUrl: false,
      };
    }
    if (containsAnyKeyword(normalized, REALTIME_KEYWORDS)) {
      return {
        routedEngineId: 'google',
        routedEngineName: 'Google',
        url: SEARCH_ENGINE_CATALOG.google.template.replace('{query}', encoded),
        reason: 'Real-Time Local & Live',
        isDirectUrl: false,
      };
    }
    if (containsAnyKeyword(normalized, MEDIA_KEYWORDS)) {
      return {
        routedEngineId: 'bing',
        routedEngineName: 'Bing',
        url: SEARCH_ENGINE_CATALOG.bing.template.replace('{query}', encoded),
        reason: 'Visual & Media',
        isDirectUrl: false,
      };
    }
    if (containsAnyKeyword(normalized, ECO_KEYWORDS)) {
      return {
        routedEngineId: 'ecosia',
        routedEngineName: 'Ecosia',
        url: SEARCH_ENGINE_CATALOG.ecosia.template.replace('{query}', encoded),
        reason: 'Climate & Sustainability',
        isDirectUrl: false,
      };
    }
    if (containsAnyKeyword(normalized, INDIE_KEYWORDS)) {
      return {
        routedEngineId: 'mojeek',
        routedEngineName: 'Mojeek',
        url: SEARCH_ENGINE_CATALOG.mojeek.template.replace('{query}', encoded),
        reason: 'Independent Web',
        isDirectUrl: false,
      };
    }

    return {
      routedEngineId: 'duckduckgo',
      routedEngineName: 'DuckDuckGo',
      url: SEARCH_ENGINE_CATALOG.silent.template.replace('{query}', encoded),
      reason: 'General Knowledge',
      isDirectUrl: false,
    };
  }

  function normalizeEngineId(rawId) {
    const clean = String(rawId || 'silent').trim().toLowerCase();
    if (clean === 'silent_stealth' || clean === 'silent_multi') return 'silent';
    return SEARCH_ENGINE_CATALOG[clean] ? clean : 'silent';
  }

  function getSearchEnginePreference() {
    try {
      return normalizeEngineId(localStorage.getItem(SEARCH_ENGINE_STORAGE_KEY) || 'silent');
    } catch (_e) {
      return 'silent';
    }
  }

  function updateHeroEnginePillUi(engineId) {
    const spec = SEARCH_ENGINE_CATALOG[engineId] || SEARCH_ENGINE_CATALOG.silent;
    const badgeEl = document.getElementById('hero-engine-pill-badge');
    const labelEl = document.getElementById('hero-engine-pill-label');
    if (badgeEl) badgeEl.textContent = spec.badge || '⚡';
    if (labelEl) labelEl.textContent = getSearchEngineShortLabel(spec.name);
    document.querySelectorAll('[data-engine-option]').forEach((btn) => {
      const active = btn.getAttribute('data-engine-option') === spec.id;
      btn.classList.toggle('active', active);
      btn.setAttribute('aria-selected', active ? 'true' : 'false');
    });
  }

  function setSearchEnginePreference(engineId) {
    const normalized = normalizeEngineId(engineId);
    try {
      localStorage.setItem(SEARCH_ENGINE_STORAGE_KEY, normalized);
    } catch (_e) {}
    const heroSelect = document.getElementById('hero-search-engine');
    if (heroSelect && heroSelect.value !== normalized) heroSelect.value = normalized;
    const sysSelect = document.getElementById('sys-search-engine');
    if (sysSelect && sysSelect.value !== normalized) sysSelect.value = normalized;
    updateHeroEnginePillUi(normalized);
    document.querySelectorAll('[data-quick-engine]').forEach((chip) => {
      chip.classList.toggle('active', chip.getAttribute('data-quick-engine') === normalized);
    });
    window.dispatchEvent(new CustomEvent('sb:search-engine-changed', { detail: { engineId: normalized } }));
    return normalized;
  }

  function resolveSearchInput(rawInput, engineId) {
    const chosenEngine = normalizeEngineId(engineId || getSearchEnginePreference());
    const trimmed = String(rawInput || '').trim();
    if (chosenEngine === 'silent') {
      return resolveSilentSearchRoute(trimmed);
    }
    if (isDirectWebAddress(trimmed)) {
      return {
        routedEngineId: null,
        routedEngineName: 'Direct URL',
        url: normalizeDirectAddress(trimmed),
        reason: 'Direct Address',
        isDirectUrl: true,
      };
    }
    const spec = SEARCH_ENGINE_CATALOG[chosenEngine] || SEARCH_ENGINE_CATALOG.silent;
    return {
      routedEngineId: spec.id,
      routedEngineName: spec.name,
      url: spec.template.replace('{query}', encodeQueryForSearch(trimmed)),
      reason: 'Selected Engine',
      isDirectUrl: false,
    };
  }

  window.SilentSearchRouter = {
    catalog: SEARCH_ENGINE_CATALOG,
    getShortLabel: getSearchEngineShortLabel,
    resolveSilentSearchRoute,
    resolveSearchInput,
    getEnginePreference: getSearchEnginePreference,
    setEnginePreference: setSearchEnginePreference,
  };

  function initHeroSearchLaunchpad() {
    const form = document.getElementById('hero-search-form');
    const input = document.getElementById('hero-search-input');
    const engineSelect = document.getElementById('hero-search-engine');
    const enginePillBtn = document.getElementById('hero-search-engine-pill');
    const engineDropdown = document.getElementById('hero-engine-dropdown');
    const sysEngineSelect = document.getElementById('sys-search-engine');
    const routeBadgeEl = document.getElementById('hero-search-route-badge');
    const routeIconEl = document.getElementById('hero-search-route-icon');
    const routeTextEl = document.getElementById('hero-search-route-text');
    const spawnedTabsList = document.getElementById('sb-spawned-tabs-list');
    const tabCountBadge = document.getElementById('sb-tabs-count-badge');
    const homeTabBtn = document.getElementById('sb-home-tab-btn');
    const newTabBtn = document.getElementById('sb-new-tab-btn');

    if (!form || !input || form.dataset.silentSearchBound === '1') return;
    form.dataset.silentSearchBound = '1';

    const spawnedTabs = [];
    let isSubmittingOutcome = false;
    const initialEngine = getSearchEnginePreference();
    if (engineSelect) engineSelect.value = initialEngine;
    if (sysEngineSelect) sysEngineSelect.value = initialEngine;
    updateHeroEnginePillUi(initialEngine);

    if (enginePillBtn && engineDropdown) {
      enginePillBtn.addEventListener('click', (evt) => {
        evt.stopPropagation();
        const isHidden = Boolean(engineDropdown.hidden);
        engineDropdown.hidden = !isHidden;
        enginePillBtn.setAttribute('aria-expanded', isHidden ? 'true' : 'false');
      });
      engineDropdown.querySelectorAll('[data-engine-option]').forEach((optionBtn) => {
        optionBtn.addEventListener('click', () => {
          const picked = optionBtn.getAttribute('data-engine-option') || 'silent';
          setSearchEnginePreference(picked);
          updateRoutePreviewBadge();
          engineDropdown.hidden = true;
          enginePillBtn.setAttribute('aria-expanded', 'false');
        });
      });
      document.addEventListener('click', (evt) => {
        if (!engineDropdown.hidden && !engineDropdown.contains(evt.target) && !enginePillBtn.contains(evt.target)) {
          engineDropdown.hidden = true;
          enginePillBtn.setAttribute('aria-expanded', 'false');
        }
      });
    }

    function renderRouteBadge({ state, primaryLabel, detailText, routedEngineId, targetUrl, tabNumber }) {
      if (routeBadgeEl) {
        routeBadgeEl.dataset.routeState = state || 'idle';
        routeBadgeEl.dataset.routedEngine = routedEngineId || 'silent';
        routeBadgeEl.classList.toggle('is-routed', state === 'submitted');
      }
      if (routeIconEl) {
        routeIconEl.textContent = state === 'submitted' ? '✓' : '⚡';
      }
      if (!routeTextEl) return;

      routeTextEl.textContent = '';
      const strongEl = document.createElement('strong');
      strongEl.textContent = primaryLabel || 'Silent Browser';
      routeTextEl.appendChild(strongEl);

      if (detailText) {
        routeTextEl.appendChild(document.createTextNode(` · ${detailText}`));
      }

      if (state === 'submitted' && targetUrl) {
        routeTextEl.appendChild(document.createTextNode(' '));
        const openLink = document.createElement('a');
        openLink.className = 'hero-search-route-link';
        openLink.href = targetUrl;
        openLink.target = '_blank';
        openLink.rel = 'noopener noreferrer';
        openLink.textContent = `Tab ${tabNumber} ↗`;
        openLink.title = `Open routed results (${primaryLabel})`;
        routeTextEl.appendChild(openLink);
      }
    }

    function updateRoutePreviewBadge() {
      if (isSubmittingOutcome) return;
      const engineId = normalizeEngineId(engineSelect ? engineSelect.value : getSearchEnginePreference());
      const q = input.value.trim();
      if (!q) {
        if (engineId === 'silent') {
          renderRouteBadge({
            state: 'idle',
            primaryLabel: 'Silent Browser',
            detailText: 'Private multi-engine routing',
            routedEngineId: 'silent',
          });
        } else {
          const spec = SEARCH_ENGINE_CATALOG[engineId] || SEARCH_ENGINE_CATALOG.silent;
          renderRouteBadge({
            state: 'idle',
            primaryLabel: spec.name,
            detailText: 'Private direct routing',
            routedEngineId: spec.id,
          });
        }
        return;
      }

      const route = resolveSearchInput(q, engineId);
      if (route.isDirectUrl) {
        const cleanHost = route.url.replace(/^https?:\/\//, '').slice(0, 42);
        renderRouteBadge({
          state: 'preview',
          primaryLabel: engineId === 'silent' ? 'Silent Browser → Direct Address' : 'Direct Address',
          detailText: `Will open ${cleanHost} in new tab`,
          routedEngineId: 'direct',
        });
      } else if (engineId === 'silent') {
        renderRouteBadge({
          state: 'preview',
          primaryLabel: `Silent Browser → ${route.routedEngineName}`,
          detailText: `${route.reason} (New Tab)`,
          routedEngineId: route.routedEngineId || 'duckduckgo',
        });
      } else {
        renderRouteBadge({
          state: 'preview',
          primaryLabel: route.routedEngineName,
          detailText: 'Opens in new tab',
          routedEngineId: route.routedEngineId || engineId,
        });
      }
    }

    function renderLaunchpadTabs() {
      const total = 1 + spawnedTabs.length;
      if (tabCountBadge) {
        tabCountBadge.textContent = `${total} ${total === 1 ? 'Tab' : 'Tabs'}`;
      }
      const topbarTabsCount = document.getElementById('topbar-tabs-count');
      const topbarTabsPill = document.getElementById('topbar-tabs-pill');
      const topbarTabsList = document.getElementById('topbar-tabs-list');
      if (topbarTabsCount) topbarTabsCount.textContent = String(total > 99 ? 99 : total);
      if (topbarTabsPill) topbarTabsPill.setAttribute('aria-label', `Open Tabs (${total})`);
      if (topbarTabsList) {
        topbarTabsList.textContent = '';
        const homeRow = document.createElement('button');
        homeRow.type = 'button';
        homeRow.className = 'topbar-popover-item';
        homeRow.textContent = '🏠 Start Browsing Home';
        homeRow.addEventListener('click', () => {
          const pop = document.getElementById('topbar-tabs-popover');
          if (pop) pop.hidden = true;
          focusSilentHomeInput();
        });
        topbarTabsList.appendChild(homeRow);
      }
      if (!spawnedTabsList && !topbarTabsList) return;
      if (spawnedTabsList) spawnedTabsList.textContent = '';
      spawnedTabs.forEach((t, idx) => {
        if (topbarTabsList) {
          const row = document.createElement('a');
          row.className = 'topbar-popover-item';
          row.href = t.url;
          row.target = '_blank';
          row.rel = 'noopener noreferrer';
          row.textContent = `Tab ${idx + 2}: ${t.query.slice(0, 22)}`;
          topbarTabsList.appendChild(row);
        }
        if (!spawnedTabsList) return;
        const chip = document.createElement('span');
        chip.className = 'sb-tab-chip';
        chip.title = `${t.query} — ${t.badgeLabel}\n${t.url}`;

        const link = document.createElement('a');
        link.href = t.url;
        link.target = '_blank';
        link.rel = 'noopener noreferrer';
        link.style.color = 'inherit';
        link.style.textDecoration = 'none';
        const snippet = t.query.length > 18 ? `${t.query.slice(0, 18)}…` : t.query;
        link.textContent = `Tab ${idx + 2}: ${snippet} (${t.badgeLabel})`;

        const closeBtn = document.createElement('button');
        closeBtn.type = 'button';
        closeBtn.className = 'sb-tab-close';
        closeBtn.setAttribute('aria-label', `Close tab ${idx + 2}`);
        closeBtn.textContent = '✕';
        closeBtn.addEventListener('click', (evt) => {
          evt.preventDefault();
          evt.stopPropagation();
          spawnedTabs.splice(idx, 1);
          renderLaunchpadTabs();
        });

        chip.appendChild(link);
        chip.appendChild(closeBtn);
        spawnedTabsList.appendChild(chip);
      });
    }

    function focusSilentHomeInput() {
      if (homeTabBtn) homeTabBtn.classList.add('active');
      updateRoutePreviewBadge();
      input.focus();
      input.select();
    }

    if (homeTabBtn) {
      homeTabBtn.addEventListener('click', focusSilentHomeInput);
    }
    if (newTabBtn) {
      newTabBtn.addEventListener('click', () => {
        input.value = '';
        updateRoutePreviewBadge();
        input.focus();
      });
    }

    if (engineSelect) {
      engineSelect.addEventListener('change', () => {
        setSearchEnginePreference(engineSelect.value);
        updateRoutePreviewBadge();
      });
    }
    if (sysEngineSelect && sysEngineSelect.dataset.engineSyncBound !== '1') {
      sysEngineSelect.dataset.engineSyncBound = '1';
      sysEngineSelect.addEventListener('change', () => {
        setSearchEnginePreference(sysEngineSelect.value);
        updateRoutePreviewBadge();
      });
    }
    window.addEventListener('sb:search-engine-changed', updateRoutePreviewBadge);
    input.addEventListener('input', updateRoutePreviewBadge);

    document.querySelectorAll('[data-quick-engine]').forEach((chip) => {
      const chipEngine = chip.getAttribute('data-quick-engine') || 'silent';
      chip.classList.toggle('active', chipEngine === initialEngine);
      chip.addEventListener('click', () => {
        setSearchEnginePreference(chipEngine);
        updateRoutePreviewBadge();
        if (input.value.trim()) {
          if (typeof form.requestSubmit === 'function') {
            form.requestSubmit();
          } else {
            form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
          }
        } else {
          input.focus();
        }
      });
    });

    const topbarAccountBtn = document.getElementById('topbar-account-btn');
    const topbarSettingsBtn = document.getElementById('topbar-settings-btn');
    const topbarShieldBtn = document.getElementById('topbar-shield-btn');
    const topbarShieldPopover = document.getElementById('topbar-shield-popover');
    const topbarShieldPrivacyBtn = document.getElementById('topbar-shield-privacy-btn');
    const topbarTabsPill = document.getElementById('topbar-tabs-pill');
    const topbarTabsPopover = document.getElementById('topbar-tabs-popover');
    const topbarNewTabBtn = document.getElementById('topbar-new-tab-btn');
    const topbarMoreBtn = document.getElementById('topbar-more-menu-btn');
    const topbarCommandMenu = document.getElementById('topbar-command-menu');
    const topbarOmniboxForm = document.getElementById('topbar-omnibox-form');
    const topbarOmniboxInput = document.getElementById('topbar-omnibox-input');
    const topbarBackBtn = document.getElementById('topbar-back-btn');
    const topbarForwardBtn = document.getElementById('topbar-forward-btn');
    const topbarReloadBtn = document.getElementById('topbar-reload-btn');
    const topbarBookmarkBtn = document.getElementById('topbar-bookmark-btn');
    const topbarHubBtn = document.getElementById('topbar-hub-btn');

    function closeTopbarPopovers() {
      [
        [topbarShieldPopover, topbarShieldBtn],
        [topbarTabsPopover, topbarTabsPill],
        [topbarCommandMenu, topbarMoreBtn],
      ].forEach(([pop, trigger]) => {
        if (pop) pop.hidden = true;
        if (trigger) trigger.setAttribute('aria-expanded', 'false');
      });
    }

    function toggleTopbarPopover(pop, trigger) {
      if (!pop || !trigger) return;
      const opening = Boolean(pop.hidden);
      closeTopbarPopovers();
      pop.hidden = !opening;
      trigger.setAttribute('aria-expanded', opening ? 'true' : 'false');
    }

    if (topbarShieldBtn && topbarShieldPopover) {
      topbarShieldBtn.addEventListener('click', (evt) => {
        evt.stopPropagation();
        toggleTopbarPopover(topbarShieldPopover, topbarShieldBtn);
      });
    }
    if (topbarTabsPill && topbarTabsPopover) {
      topbarTabsPill.addEventListener('click', (evt) => {
        evt.stopPropagation();
        toggleTopbarPopover(topbarTabsPopover, topbarTabsPill);
      });
    }
    if (topbarMoreBtn && topbarCommandMenu) {
      topbarMoreBtn.addEventListener('click', (evt) => {
        evt.stopPropagation();
        toggleTopbarPopover(topbarCommandMenu, topbarMoreBtn);
      });
    }
    document.addEventListener('click', (evt) => {
      const target = evt.target;
      const inShield = topbarShieldPopover && topbarShieldPopover.contains(target);
      const inTabs = topbarTabsPopover && topbarTabsPopover.contains(target);
      const inMenu = topbarCommandMenu && topbarCommandMenu.contains(target);
      if (!inShield && !inTabs && !inMenu) {
        closeTopbarPopovers();
      }
    });

    if (topbarOmniboxForm && topbarOmniboxInput) {
      topbarOmniboxForm.addEventListener('submit', (evt) => {
        evt.preventDefault();
        const q = topbarOmniboxInput.value.trim();
        if (!q) return;
        input.value = q;
        updateRoutePreviewBadge();
        if (typeof form.requestSubmit === 'function') {
          form.requestSubmit();
        } else {
          form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
        }
      });
    }

    if (topbarNewTabBtn) {
      topbarNewTabBtn.addEventListener('click', () => {
        closeTopbarPopovers();
        input.value = '';
        focusSilentHomeInput();
      });
    }
    if (topbarBackBtn) {
      topbarBackBtn.addEventListener('click', () => {
        closeTopbarPopovers();
        window.history.back();
      });
    }
    if (topbarForwardBtn) {
      topbarForwardBtn.addEventListener('click', () => {
        closeTopbarPopovers();
        window.history.forward();
      });
    }
    if (topbarReloadBtn) {
      topbarReloadBtn.addEventListener('click', () => {
        closeTopbarPopovers();
        window.location.reload();
      });
    }
    if (topbarBookmarkBtn) {
      topbarBookmarkBtn.addEventListener('click', () => {
        closeTopbarPopovers();
        const portal = document.getElementById('sync-portal');
        if (portal) portal.scrollIntoView({ behavior: 'smooth', block: 'start' });
      });
    }
    if (topbarHubBtn) {
      topbarHubBtn.addEventListener('click', () => {
        closeTopbarPopovers();
        const settingsTrigger = document.querySelector('[data-jump-acct="settings"]');
        if (settingsTrigger) settingsTrigger.click();
      });
    }
    if (topbarShieldPrivacyBtn) {
      topbarShieldPrivacyBtn.addEventListener('click', () => {
        closeTopbarPopovers();
        const settingsTrigger = document.querySelector('[data-jump-acct="settings"]');
        if (settingsTrigger) settingsTrigger.click();
        const privBtn = document.querySelector('[data-settings-section="privacy"]');
        if (privBtn) privBtn.click();
      });
    }

    if (topbarAccountBtn) {
      topbarAccountBtn.addEventListener('click', () => {
        closeTopbarPopovers();
        const portal = document.getElementById('sync-portal');
        if (portal) portal.scrollIntoView({ behavior: 'smooth', block: 'start' });
      });
    }
    if (topbarSettingsBtn) {
      topbarSettingsBtn.addEventListener('click', () => {
        closeTopbarPopovers();
        const settingsTrigger = document.querySelector('[data-jump-acct="settings"]');
        if (settingsTrigger) {
          settingsTrigger.click();
        } else {
          const portal = document.getElementById('sync-portal');
          if (portal) portal.scrollIntoView({ behavior: 'smooth', block: 'start' });
        }
      });
    }

    window.addEventListener('sb:panic-wipe', () => {
      spawnedTabs.length = 0;
      input.value = '';
      renderLaunchpadTabs();
      updateRoutePreviewBadge();
    });

    window.addEventListener('sb:qr-spawn-tabs', (evt) => {
      const incoming = (evt && evt.detail && Array.isArray(evt.detail.tabs)) ? evt.detail.tabs : [];
      if (!incoming.length) return;
      const existing = new Set(spawnedTabs.map((t) => String(t.url || '').trim().toLowerCase()));
      incoming.forEach((tab) => {
        const cleanUrl = String(tab && tab.url ? tab.url : '').trim();
        if (!/^https?:\/\//i.test(cleanUrl)) return;
        const norm = cleanUrl.toLowerCase();
        if (existing.has(norm)) return;
        existing.add(norm);
        spawnedTabs.push({
          id: `tab-qr-${Date.now()}-${spawnedTabs.length + 2}`,
          query: String(tab.title || cleanUrl).slice(0, 60),
          url: cleanUrl,
          badgeLabel: 'QR Sync',
        });
      });
      renderLaunchpadTabs();
    });

    form.addEventListener('submit', (evt) => {
      evt.preventDefault();
      const rawQuery = input.value.trim();
      if (!rawQuery) return;

      const recentDropdown = document.getElementById('recent-searches-dropdown');
      if (recentDropdown) recentDropdown.classList.remove('active');

      const selectedEngine = normalizeEngineId(engineSelect ? engineSelect.value : getSearchEnginePreference());
      const resolved = resolveSearchInput(rawQuery, selectedEngine);
      const badgeLabel =
        selectedEngine === 'silent'
          ? `Silent Browser → ${resolved.routedEngineName}`
          : resolved.routedEngineName;

      isSubmittingOutcome = true;
      try {
        setSearchEnginePreference(selectedEngine);
      } finally {
        isSubmittingOutcome = false;
      }

      spawnedTabs.push({
        id: `tab-${Date.now()}-${spawnedTabs.length + 2}`,
        query: rawQuery,
        url: resolved.url,
        badgeLabel,
      });
      renderLaunchpadTabs();

      const tabNumber = 1 + spawnedTabs.length;
      const detailText = resolved.isDirectUrl
        ? `Opened direct address in Tab ${tabNumber}`
        : `Routed via ${resolved.reason} · Opened Tab ${tabNumber}`;

      renderRouteBadge({
        state: 'submitted',
        primaryLabel: badgeLabel,
        detailText,
        routedEngineId: resolved.isDirectUrl ? 'direct' : resolved.routedEngineId || selectedEngine,
        targetUrl: resolved.url,
        tabNumber,
      });

      window.open(resolved.url, '_blank', 'noopener,noreferrer');
    });

    renderLaunchpadTabs();
    updateRoutePreviewBadge();
  }

  function initQrSyncModal() {
    const modal = document.getElementById('qrSyncModal');
    if (!modal || modal.dataset.qrSyncBound === 'true') return;
    modal.dataset.qrSyncBound = 'true';

    const closeBtn = document.getElementById('qrSyncCloseBtn');
    const cameraBtn = document.getElementById('qrSyncCameraBtn');
    const stopCameraBtn = document.getElementById('qrSyncStopCameraBtn');
    const videoWrap = document.getElementById('qrSyncVideoWrap');
    const videoEl = document.getElementById('qrSyncVideo');
    const imageInput = document.getElementById('qrSyncImageInput');
    const uriInput = document.getElementById('qrSyncUriInput');
    const codeInput = document.getElementById('qrSyncCodeInput');
    const decryptBtn = document.getElementById('qrSyncDecryptBtn');
    const feedbackEl = document.getElementById('qrSyncFeedback');
    const previewCard = document.getElementById('qrSyncPreviewCard');
    const previewSummary = document.getElementById('qrSyncPreviewSummary');
    const previewItems = document.getElementById('qrSyncPreviewItems');
    const applyBtn = document.getElementById('qrSyncApplyBtn');

    let mediaStream = null;
    let scanTimer = null;
    let pendingPayload = null;

    function setQrFeedback(msg, isError) {
      if (!feedbackEl) return;
      feedbackEl.textContent = msg || '';
      feedbackEl.style.color = isError ? '#dc2626' : 'var(--brand)';
    }

    function stopScanner() {
      if (scanTimer) {
        clearInterval(scanTimer);
        scanTimer = null;
      }
      if (mediaStream) {
        mediaStream.getTracks().forEach((t) => t.stop());
        mediaStream = null;
      }
      if (videoEl) videoEl.srcObject = null;
      if (videoWrap) videoWrap.hidden = true;
    }

    function openQrModal() {
      modal.classList.remove('terms-modal-backdrop');
      modal.classList.add('open');
      modal.style.display = 'flex';
      modal.setAttribute('aria-hidden', 'false');
      setQrFeedback('', false);
      if (uriInput) setTimeout(() => uriInput.focus(), 60);
    }

    function closeQrModal() {
      stopScanner();
      modal.classList.remove('open');
      modal.style.display = 'none';
      modal.setAttribute('aria-hidden', 'true');
    }

    [
      document.getElementById('topbar-qr-sync-btn'),
      document.getElementById('open-qr-sync-portal-btn'),
      document.getElementById('sys-open-qr-sync-btn'),
    ].forEach((btn) => {
      if (btn) {
        btn.addEventListener('click', (e) => {
          e.preventDefault();
          openQrModal();
        });
      }
    });

    if (closeBtn) closeBtn.addEventListener('click', closeQrModal);
    modal.addEventListener('click', (e) => {
      if (e.target === modal) closeQrModal();
    });
    document.addEventListener('keydown', (e) => {
      if (e.key === 'Escape' && modal.classList.contains('open')) closeQrModal();
    });

    if (codeInput) {
      codeInput.addEventListener('input', () => {
        const cleaned = String(codeInput.value || '')
          .toUpperCase()
          .replace(/[^A-Z0-9]/g, '')
          .slice(0, 12);
        const groups = [];
        for (let i = 0; i < cleaned.length; i += 4) groups.push(cleaned.slice(i, i + 4));
        codeInput.value = groups.join('-');
      });
    }

    function b64UrlToBytes(b64) {
      const clean = String(b64 || '').trim().replace(/-/g, '+').replace(/_/g, '/');
      const pad = clean + '='.repeat((4 - (clean.length % 4)) % 4);
      const bin = atob(pad);
      const out = new Uint8Array(bin.length);
      for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
      return out;
    }

    function parseSyncInput(raw) {
      const trimmed = String(raw || '').trim();
      if (!trimmed) throw new Error('Enter a QR Sync URI or ephemeral Session ID.');
      if (!trimmed.includes('://') && !trimmed.includes('?')) {
        return { sessionId: trimmed, isRelayOnly: true };
      }
      const qIdx = trimmed.indexOf('?');
      if (qIdx < 0) throw new Error('Missing QR Sync query parameters.');
      const params = new URLSearchParams(trimmed.slice(qIdx + 1));
      const sid = (params.get('id') || params.get('sid') || '').trim();
      if (!sid) throw new Error('Missing session identifier in QR URI.');
      const exp = params.get('exp') ? Number(params.get('exp')) : null;
      const salt = params.get('salt');
      const iv = params.get('iv');
      const ct = params.get('ct');
      return {
        sessionId: sid,
        expSec: exp,
        saltB64: salt,
        ivB64: iv,
        ctB64: ct,
        isRelayOnly: !(salt && iv && ct && exp),
      };
    }

    async function gunzipIfNeeded(bytes) {
      if (bytes.length >= 2 && bytes[0] === 0x1f && bytes[1] === 0x8b) {
        if (typeof DecompressionStream === 'undefined') {
          throw new Error('Browser does not support GZIP DecompressionStream.');
        }
        const ds = new DecompressionStream('gzip');
        const writer = ds.writable.getWriter();
        await writer.write(bytes);
        await writer.close();
        const ab = await new Response(ds.readable).arrayBuffer();
        return new Uint8Array(ab);
      }
      return bytes;
    }

    async function decryptEnvelopeWeb(env, pairingCode) {
      if (!window.crypto || !window.crypto.subtle) {
        throw new Error('Web Crypto API is unavailable in this browser context.');
      }
      const nowSec = Math.floor(Date.now() / 1000);
      if (nowSec > Number(env.expSec)) {
        throw new Error('Temporary QR sync session has expired. Generate a fresh code.');
      }
      const cleanCode = String(pairingCode || '').trim().toUpperCase().replace(/[-\s]/g, '');
      if (cleanCode.length < 8) {
        throw new Error('Enter the 12-character one-time pairing code.');
      }
      const enc = new TextEncoder();
      const keyMaterial = enc.encode(`${cleanCode}|${env.sessionId}|${env.expSec}`);
      try {
        const baseKey = await window.crypto.subtle.importKey('raw', keyMaterial, { name: 'PBKDF2' }, false, ['deriveKey']);
        const aesKey = await window.crypto.subtle.deriveKey(
          {
            name: 'PBKDF2',
            salt: b64UrlToBytes(env.saltB64),
            iterations: 100000,
            hash: 'SHA-256',
          },
          baseKey,
          { name: 'AES-GCM', length: 256 },
          false,
          ['decrypt']
        );
        const aad = enc.encode(`SB_SYNC_V1|${env.sessionId}|${env.expSec}`);
        const plainBuf = await window.crypto.subtle.decrypt(
          {
            name: 'AES-GCM',
            iv: b64UrlToBytes(env.ivB64),
            additionalData: aad,
            tagLength: 128,
          },
          aesKey,
          b64UrlToBytes(env.ctB64)
        );
        const rawBytes = await gunzipIfNeeded(new Uint8Array(plainBuf));
        const decoded = JSON.parse(new TextDecoder().decode(rawBytes));
        rawBytes.fill(0);
        return decoded;
      } finally {
        keyMaterial.fill(0);
      }
    }

    async function handleDecrypt() {
      if (!uriInput || !codeInput) return;
      pendingPayload = null;
      if (previewCard) previewCard.hidden = true;
      setQrFeedback('Deriving AES-256-GCM key...', false);
      if (decryptBtn) decryptBtn.disabled = true;
      try {
        const parsed = parseSyncInput(uriInput.value);
        let env = parsed;
        if (parsed.isRelayOnly) {
          setQrFeedback('Pulling encrypted envelope from Burn-on-Read relay...', false);
          const res = await fetch('/api/sync.php', {
            method: 'POST',
            headers: {
              'Content-Type': 'application/json',
              Accept: 'application/json',
            },
            body: JSON.stringify({
              action: 'pull',
              sid: parsed.sessionId,
              session_id: parsed.sessionId,
            }),
          });
          const data = await res.json().catch(() => ({}));
          const src = data.session || data;
          const ctVal = src && (src.ciphertext || src.ct);
          if (!res.ok || data.ok === false || !src || !ctVal) {
            throw new Error(data.error || `Relay session unavailable or already burned (HTTP ${res.status}).`);
          }
          env = {
            sessionId: src.sid || src.session_id || parsed.sessionId,
            expSec: Number(src.exp),
            saltB64: src.salt,
            ivB64: src.iv,
            ctB64: ctVal,
          };
        }
        const payload = await decryptEnvelopeWeb(env, codeInput.value);
        pendingPayload = payload;
        const bms = Array.isArray(payload.bookmarks) ? payload.bookmarks : [];
        const tabs = Array.isArray(payload.openTabs) ? payload.openTabs : [];
        if (previewSummary) {
          previewSummary.textContent =
            `Origin: ${String(payload.origin || 'mobile').toUpperCase()} · ` +
            `${bms.length} bookmarks · ${tabs.length} open tabs` +
            (payload.privacySettings ? ' · Privacy settings included' : '');
        }
        if (previewItems) {
          previewItems.textContent = '';
          bms.slice(0, 5).forEach((b) => {
            const line = document.createElement('div');
            line.textContent = `★ ${b.title || b.url} — ${b.url}`;
            previewItems.appendChild(line);
          });
          tabs.slice(0, 5).forEach((t) => {
            const line = document.createElement('div');
            line.textContent = `◫ ${t.title || t.url} — ${t.url}`;
            previewItems.appendChild(line);
          });
        }
        if (previewCard) previewCard.hidden = false;
        setQrFeedback('Decrypted cleanly. Review & click Apply to Web Launchpad.', false);
      } catch (err) {
        setQrFeedback(err && err.message ? err.message : 'Unable to decrypt QR sync payload.', true);
      } finally {
        if (decryptBtn) decryptBtn.disabled = false;
      }
    }

    if (decryptBtn) {
      decryptBtn.addEventListener('click', () => {
        void handleDecrypt();
      });
    }

    if (applyBtn) {
      applyBtn.addEventListener('click', () => {
        if (!pendingPayload) return;
        let importedCount = 0;
        const bms = Array.isArray(pendingPayload.bookmarks) ? pendingPayload.bookmarks : [];
        if (bms.length > 0) {
          try {
            const rawExisting = localStorage.getItem('sb_qr_synced_bookmarks');
            const existing = rawExisting ? JSON.parse(rawExisting) : [];
            const seen = new Set(existing.map((b) => String(b.url || '').trim().toLowerCase()));
            bms.forEach((b) => {
              const cleanUrl = String(b.url || '').trim();
              if (!/^https?:\/\//i.test(cleanUrl)) return;
              if (seen.has(cleanUrl.toLowerCase())) return;
              seen.add(cleanUrl.toLowerCase());
              existing.push({ title: String(b.title || cleanUrl), url: cleanUrl, folder: String(b.folder || 'QR Sync') });
              importedCount++;
            });
            localStorage.setItem('sb_qr_synced_bookmarks', JSON.stringify(existing));
          } catch (_e) {}
        }

        const tabs = Array.isArray(pendingPayload.openTabs) ? pendingPayload.openTabs : [];
        if (tabs.length > 0) {
          window.dispatchEvent(new CustomEvent('sb:qr-spawn-tabs', { detail: { tabs } }));
        }

        if (pendingPayload.privacySettings) {
          const ps = pendingPayload.privacySettings;
          if (ps.searchEngineId && window.SilentSearchRouter && typeof window.SilentSearchRouter.setEnginePreference === 'function') {
            window.SilentSearchRouter.setEnginePreference(String(ps.searchEngineId).toLowerCase());
          }
        }

        setQrFeedback(
          `Applied! Saved ${importedCount} new bookmarks & opened ${tabs.length} synced launchpad tabs.`,
          false
        );
      });
    }

    async function scanBarcodeFromSource(source) {
      if (typeof window.BarcodeDetector === 'undefined') {
        throw new Error('Native camera QR decoding is unavailable in this browser. Paste the URI or Session ID below.');
      }
      const detector = new window.BarcodeDetector({ formats: ['qr_code'] });
      const codes = await detector.detect(source);
      if (codes && codes.length > 0 && codes[0].rawValue) {
        return String(codes[0].rawValue);
      }
      return '';
    }

    if (cameraBtn) {
      cameraBtn.addEventListener('click', async () => {
        if (typeof window.BarcodeDetector === 'undefined' || !navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
          setQrFeedback('Camera QR decoding requires a Chromium browser with BarcodeDetector. Paste the Sync URI or upload an image.', true);
          return;
        }
        try {
          stopScanner();
          mediaStream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
          if (videoEl) {
            videoEl.srcObject = mediaStream;
            await videoEl.play();
          }
          if (videoWrap) videoWrap.hidden = false;
          setQrFeedback('Point your camera at the mobile QR code...', false);
          scanTimer = setInterval(async () => {
            if (!videoEl || videoEl.readyState < 2) return;
            try {
              const raw = await scanBarcodeFromSource(videoEl);
              if (raw && uriInput) {
                uriInput.value = raw;
                stopScanner();
                setQrFeedback('QR detected. Enter pairing code & click Decrypt.', false);
              }
            } catch (_err) {}
          }, 350);
        } catch (err) {
          setQrFeedback(err && err.message ? err.message : 'Camera access denied.', true);
          stopScanner();
        }
      });
    }

    if (stopCameraBtn) {
      stopCameraBtn.addEventListener('click', stopScanner);
    }

    if (imageInput) {
      imageInput.addEventListener('change', async () => {
        const file = imageInput.files && imageInput.files[0];
        imageInput.value = '';
        if (!file) return;
        try {
          const bitmap = await createImageBitmap(file);
          const raw = await scanBarcodeFromSource(bitmap);
          bitmap.close();
          if (!raw) {
            setQrFeedback('No QR code detected inside that image.', true);
            return;
          }
          if (uriInput) uriInput.value = raw;
          setQrFeedback('QR decoded from image. Enter pairing code & click Decrypt.', false);
        } catch (err) {
          setQrFeedback(err && err.message ? err.message : 'Unable to decode uploaded QR image.', true);
        }
      });
    }
  }

  function registerSilentServiceWorker() {
    if (typeof navigator !== 'undefined' && 'serviceWorker' in navigator) {
      navigator.serviceWorker.register('/sw.js').catch(() => {});
    }
  }

  function bootstrapPortal() {
    registerSilentServiceWorker();
    initIdentityRouter();
    initHeroSearchLaunchpad();
    initTwoFactorModal();
    initQrSyncModal();
    initFeedSectionControls();
    initPasswordVisibilityToggle();
    initBrowserPasswordImporter();
    window.addEventListener('sb:session-expired', () => {
      currentTwoFactorEnabled = false;
      closeModal();
      renderTwoFactorState(getUiElements(), { enabled: false, version: currentAppVersion });
      if (window.SilentAccountWorkspace && typeof window.SilentAccountWorkspace.clear === 'function') {
        window.SilentAccountWorkspace.clear();
      }
    });
    window.addEventListener('sb:session-active', () => {
      syncTwoFactorStatusFromApi();
    });
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', bootstrapPortal);
  } else {
    bootstrapPortal();
  }
})();
