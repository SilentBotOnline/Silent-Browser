import React, { useEffect, useState } from 'react';

export default function UpdateBanner() {
  const [updateState, setUpdateState] = useState({ status: 'idle' });
  const [dismissed, setDismissed] = useState(false);

  useEffect(() => {
    if (!window.electronUpdater) return;

    const unsubscribe = window.electronUpdater.onUpdateStatus((data) => {
      setUpdateState(data);
      if (data.status === 'downloaded') {
        setDismissed(false); // Re-open banner when ready to restart
      }
    });

    return unsubscribe;
  }, []);

  if (
    dismissed ||
    !['available', 'downloading', 'downloaded'].includes(updateState.status)
  ) {
    return null;
  }

  return (
    <div className="fixed bottom-4 right-4 z-50 w-80 rounded-xl border border-cyan-500/40 bg-[#080C14] p-4 text-slate-100 shadow-2xl">
      <div className="flex items-start justify-between gap-2">
        <div>
          <p className="text-sm font-semibold text-cyan-400">
            {updateState.status === 'downloaded'
              ? `Silent Browser v${updateState.version} Ready`
              : `Downloading Update${updateState.version ? ` v${updateState.version}` : ''}...`}
          </p>
          <p className="mt-1 text-xs text-slate-400">
            {updateState.status === 'downloaded'
              ? 'Restart now to apply the latest security and speed improvements.'
              : `${updateState.percent || 0}% complete`}
          </p>
        </div>

        <button
          onClick={() => setDismissed(true)}
          className="text-xs text-slate-500 hover:text-slate-300"
          aria-label="Dismiss update notification"
        >
          ✕
        </button>
      </div>

      {updateState.status === 'downloading' && (
        <div className="mt-3 h-1.5 w-full overflow-hidden rounded-full bg-slate-800">
          <div
            className="h-full bg-cyan-400 transition-all duration-300"
            style={{ width: `${updateState.percent || 0}%` }}
          />
        </div>
      )}

      {updateState.status === 'downloaded' && (
        <div className="mt-3 flex justify-end gap-2">
          <button
            onClick={() => setDismissed(true)}
            className="rounded-lg px-3 py-1.5 text-xs text-slate-400 hover:bg-slate-800"
          >
            Later
          </button>
          <button
            onClick={() => window.electronUpdater.installUpdate()}
            className="rounded-lg bg-cyan-500 px-3 py-1.5 text-xs font-semibold text-slate-950 hover:bg-cyan-400"
          >
            Restart Now
          </button>
        </div>
      )}
    </div>
  );
}
