document.addEventListener('DOMContentLoaded', () => {
  if (!window.electronUpdater) return;

  const banner = document.getElementById('sb-update-banner');
  const titleEl = document.getElementById('sb-update-title');
  const subtitleEl = document.getElementById('sb-update-subtitle');
  const progressTrack = document.getElementById('sb-progress-track');
  const progressFill = document.getElementById('sb-progress-fill');
  const actionsEl = document.getElementById('sb-update-actions');
  const dismissBtn = document.getElementById('sb-update-dismiss');
  const laterBtn = document.getElementById('sb-update-later');
  const restartBtn = document.getElementById('sb-update-restart');

  let dismissed = false;

  const hideBanner = () => {
    dismissed = true;
    banner.classList.add('sb-hidden');
  };

  dismissBtn.addEventListener('click', hideBanner);
  laterBtn.addEventListener('click', hideBanner);

  restartBtn.addEventListener('click', () => {
    window.electronUpdater.installUpdate();
  });

  window.electronUpdater.onUpdateStatus((data) => {
    if (data.status === 'available') {
      if (dismissed) return;
      banner.classList.remove('sb-hidden');
      progressTrack.classList.remove('sb-hidden');
      actionsEl.classList.add('sb-hidden');

      titleEl.textContent = `Downloading Update${data.version ? ` v${data.version}` : ''}...`;
      subtitleEl.textContent = 'Preparing download...';
      progressFill.style.width = '0%';
    } else if (data.status === 'downloading') {
      if (dismissed) return;
      const pct = data.percent || 0;
      banner.classList.remove('sb-hidden');
      progressTrack.classList.remove('sb-hidden');
      actionsEl.classList.add('sb-hidden');

      subtitleEl.textContent = `${pct}% complete`;
      progressFill.style.width = `${pct}%`;
    } else if (data.status === 'downloaded') {
      // Always re-surface the banner once the update is ready to install
      dismissed = false;
      banner.classList.remove('sb-hidden');
      progressTrack.classList.add('sb-hidden');
      actionsEl.classList.remove('sb-hidden');

      titleEl.textContent = `Silent Browser v${data.version} Ready`;
      subtitleEl.textContent = 'Restart now to apply the latest security and speed improvements.';
    }
  });
});
