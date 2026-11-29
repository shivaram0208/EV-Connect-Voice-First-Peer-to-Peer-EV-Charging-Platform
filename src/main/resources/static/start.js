// Wiring that runs once all screens are registered.
$('#place').innerHTML = '<option value="gps">Choose location</option>' + Object.keys(CITIES).map(c => `<option>${c}</option>`).join('');
$('#place').value = 'Coimbatore';
$('#place').addEventListener('change', e => run(async () => {
  if (e.target.value === 'gps') { await locate(); } else setLocation(...CITIES[e.target.value], false);
  await search();
}));
$('#cmdForm').addEventListener('submit', () => { const text = $('#cmd').value.trim(); if (text) run(() => command(text)); });
$('#filters').addEventListener('change', () => run(() => search()));
$('#fRadius').value = '25';
document.addEventListener('change', e => {
  if (e.target.matches('form[data-form="book"] select[name="minutes"]')) run(updateQuote);
  const path = e.target.dataset?.upload;
  if (path && e.target.files[0]) run(async () => {
    await api(path, { method: 'POST', file: e.target.files[0] });
    toast('Photo uploaded');
    if (state.screen === 'chat') await reloadChat(state.arg); else refresh();
  });
});
document.addEventListener('keydown', e => { if (e.key === 'Enter' && e.target.matches('[role="button"]')) e.target.click(); });

// Live updates: notifications and chat every 5 s, map availability every 30 s.
let ticks = 0, busy = false;
setInterval(async () => {
  if (!state.token || busy) return;
  busy = true;
  try {
    await poll();
    if (state.screen === 'chat') await reloadChat(state.arg);
    if (state.screen === 'home' && ++ticks % 6 === 0) await search(true);
  } catch { /* the next tick tries again */ }
  busy = false;
}, 5000);

(async () => {
  if (state.token) {
    try { await signedIn(state.token); } catch { signOut(); }
  } else await go('login');
  if (await locate(true) && state.screen === 'home') await run(() => search());
})();
