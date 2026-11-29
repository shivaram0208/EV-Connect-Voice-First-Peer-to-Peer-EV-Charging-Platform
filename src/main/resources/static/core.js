// Shared helpers, sign-in, navigation and notifications.
const $ = s => document.querySelector(s);
const esc = v => String(v ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const store = {
  get: k => { try { return sessionStorage.getItem(k); } catch { return null; } },
  set: (k, v) => { try { v == null ? sessionStorage.removeItem(k) : sessionStorage.setItem(k, v); } catch { /* private window */ } }
};
const state = { token: store.get('token'), me: null, mode: 'driver', screen: 'home', arg: null, lastNote: null, seq: 0 };
const screens = {};   // name -> async render(arg)
const actions = {};   // data-act -> handler(element)
const forms = {};     // form data-form -> handler(values, form)

async function api(path, { method = 'GET', body, file } = {}) {
  const headers = {};
  let payload;
  if (state.token) headers.Authorization = 'Bearer ' + state.token;
  if (file) { payload = new FormData(); payload.append('file', file); }
  else if (body !== undefined) { headers['Content-Type'] = 'application/json'; payload = JSON.stringify(body); }
  let res;
  try { res = await fetch('/api' + path, { method, headers, body: payload }); }
  catch { throw new Error('Cannot reach the server. Is the app running?'); }
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch { /* not JSON */ }
  if (res.status === 401 && state.token) signOut();
  if (!res.ok) throw new Error(data?.error || 'Something went wrong (' + res.status + ')');
  return data;
}
const post = (path, body = {}) => api(path, { method: 'POST', body });

let toastTimer;
function toast(message, bad) {
  const t = $('#toast');
  t.textContent = message; t.className = bad ? 'bad' : ''; t.hidden = false;
  clearTimeout(toastTimer); toastTimer = setTimeout(() => t.hidden = true, 4000);
}
const run = async fn => { try { await fn(); } catch (e) { toast(e.message, true); } };

const fmt = iso => new Date(iso).toLocaleString('en-IN', { day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' });
const money = n => '₹' + Number(n).toLocaleString('en-IN', { maximumFractionDigits: 2 });
const localInput = d => new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
const options = (list, selected) => list.map(([v, label]) => `<option value="${esc(v)}" ${String(v) === String(selected) ? 'selected' : ''}>${esc(label)}</option>`).join('');

// ---------- navigation ----------
const TABS = {
  driver: [['home', '🗺️', 'Explore'], ['bookings', '📅', 'Bookings'], ['chats', '💬', 'Chats'], ['saved', '⭐', 'Saved'], ['profile', '👤', 'Profile']],
  host: [['dashboard', '📊', 'Dashboard'], ['requests', '📥', 'Bookings'], ['mystations', '🔌', 'Stations'], ['chats', '💬', 'Chats'], ['profile', '👤', 'Profile']]
};

async function go(screen, arg) {
  state.screen = screen; state.arg = arg;
  const seq = ++state.seq;
  const home = screen === 'home';
  $('#home').hidden = !home;
  $('#page').hidden = home;
  $('#nav').innerHTML = TABS[state.mode].map(([id, icon, label]) =>
    `<button data-act="go" data-to="${id}" class="${id === screen ? 'on' : ''}"><b>${icon}</b>${label}</button>`).join('');
  $('#modeBtn').hidden = !state.me || state.me.role === 'DRIVER';
  $('#modeBtn').textContent = state.mode === 'driver' ? 'Switch to hosting' : 'Switch to driving';
  if (!home) $('#page').innerHTML = '<p class="muted">Loading…</p>';
  $('#main').scrollTop = 0;
  await run(async () => {
    const html = await screens[screen](arg);
    // Ignore a slow screen if the user has already moved on.
    if (seq !== state.seq || html === undefined) return;
    $('#page').innerHTML = html.html ?? html;
    html.after?.();
  });
}
const refresh = () => go(state.screen, state.arg);
actions.go = el => go(el.dataset.to, el.dataset.arg);
actions.mode = () => { state.mode = state.mode === 'driver' ? 'host' : 'driver'; go(state.mode === 'driver' ? 'home' : 'dashboard'); };

document.addEventListener('click', e => {
  const el = e.target.closest('[data-act]');
  if (el && actions[el.dataset.act]) { e.preventDefault(); run(() => actions[el.dataset.act](el)); }
});
document.addEventListener('submit', e => {
  e.preventDefault();
  const form = e.target, handler = forms[form.dataset.form];
  if (handler) run(() => handler(Object.fromEntries(new FormData(form)), form, e.submitter));
});

// ---------- sign in and register ----------
screens.login = async () => `
  <h2>Welcome to EV Connect</h2>
  <p class="muted">Find, negotiate and book EV charging across India, by voice.</p>
  <form class="card" data-form="login">
    <h3>Sign in</h3>
    <label>Mobile number or e-mail<input name="target" required></label>
    <button type="button" class="btn alt wide" data-act="otp" data-field="target">Send OTP</button>
    <label>OTP<input name="otp" inputmode="numeric" maxlength="6" required></label>
    <button class="btn wide">Sign in</button>
  </form>
  <div class="card"><b>Demo accounts</b>
    <div class="row"><button class="btn" data-act="demo" data-m="9000000001">Try as EV driver</button>
    <button class="btn alt" data-act="demo" data-m="9000000002">Try as host</button></div>
    <p class="muted">Open a second browser tab to use both at once.</p></div>
  <button class="btn alt wide" data-act="go" data-to="register">Create a new account</button>`;

screens.register = async () => `
  <h2>Create account</h2>
  <form class="card" data-form="register">
    <label>Full name<input name="name" required maxlength="80"></label>
    <label>Mobile number<input name="mobile" inputmode="tel" required></label>
    <button type="button" class="btn alt" data-act="otp" data-field="mobile">Send mobile OTP</button>
    <label>Mobile OTP<input name="mobileOtp" inputmode="numeric" maxlength="6" required></label>
    <label>E-mail<input name="email" type="email" required></label>
    <button type="button" class="btn alt" data-act="otp" data-field="email">Send e-mail OTP</button>
    <label>E-mail OTP<input name="emailOtp" inputmode="numeric" maxlength="6" required></label>
    <label>I am a<select name="role">${options([['DRIVER', 'EV owner'], ['HOST', 'Charging provider'], ['BOTH', 'Both']], 'DRIVER')}</select></label>
    <label>Preferred language<select name="language">${options(LANGS, 'en')}</select></label>
    <button class="btn wide">Register</button>
  </form>
  <button class="btn alt wide" data-act="go" data-to="login">Back to sign in</button>`;
const LANGS = [['en', 'English'], ['ta', 'Tamil'], ['hi', 'Hindi'], ['te', 'Telugu'], ['kn', 'Kannada'], ['ml', 'Malayalam']];

actions.otp = async el => {
  const form = el.closest('form'), field = el.dataset.field;
  const r = await post('/auth/otp', { target: form.elements[field].value });
  if (r.demoOtp) {
    form.elements[field === 'target' ? 'otp' : field + 'Otp'].value = r.demoOtp;
    toast('Demo mode: OTP ' + r.demoOtp + ' filled in (no SMS is sent)');
  } else toast('OTP sent');
};
actions.demo = async el => {
  const target = el.dataset.m;
  const { demoOtp } = await post('/auth/otp', { target });
  if (!demoOtp) throw new Error('Demo accounts work only in demo mode');
  await signedIn((await post('/auth/login', { target, otp: demoOtp })).token);
  if (target === '9000000002') actions.mode();
};
forms.login = async v => signedIn((await post('/auth/login', v)).token);
forms.register = async v => signedIn((await post('/auth/register', v)).token);

async function signedIn(token) {
  state.token = token; store.set('token', token);
  state.me = await api('/me');
  state.mode = state.me.role === 'HOST' ? 'host' : 'driver';
  state.lastNote = null;
  $('#top').hidden = false; $('#nav').hidden = false;
  $('#lang').value = (state.me.language || 'en') + '-IN';
  await go(state.mode === 'host' ? 'dashboard' : 'home');
  await poll();
}
function signOut() {
  state.token = null; state.me = null; store.set('token', null);
  $('#top').hidden = true; $('#nav').hidden = true;
  go('login');
}

// ---------- notifications (checked every 5 seconds) ----------
async function poll() {
  if (!state.token) return;
  const list = await api('/notifications');
  const unread = list.filter(n => !n.seen).length;
  $('#badge').hidden = !unread; $('#badge').textContent = unread;
  const newest = list[0]?.id ?? 0;
  if (state.lastNote !== null && newest > state.lastNote) {
    toast(list[0].message);
    if ('Notification' in window && Notification.permission === 'granted' && document.hidden) {
      new Notification('EV Connect', { body: list[0].message });
    }
  }
  state.lastNote = newest;
}
screens.alerts = async () => {
  const list = await api('/notifications');
  await post('/notifications/read'); $('#badge').hidden = true;
  return `<h2>Notifications</h2>
    <button class="btn alt" data-act="allowAlerts">Allow browser notifications</button>
    ${list.map(n => `<div class="card"><span class="tag">${esc(n.category)}</span> ${esc(n.message)}<div class="muted">${fmt(n.createdAt)}</div></div>`).join('') || '<p class="muted">Nothing yet.</p>'}`;
};
actions.allowAlerts = async () => {
  if (!('Notification' in window)) throw new Error('This browser does not support notifications');
  toast('Notifications: ' + await Notification.requestPermission());
};
