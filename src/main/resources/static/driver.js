// Map, voice assistant, stations, bookings, chat and driver tools.
const CITIES = { Coimbatore: [11.0168, 76.9558], Pollachi: [10.658, 77.008], Tiruppur: [11.1085, 77.3411], Erode: [11.341, 77.7172], Salem: [11.6643, 78.146], Chennai: [13.0827, 80.2707], Bengaluru: [12.9716, 77.5946], Hyderabad: [17.385, 78.4867], Mumbai: [19.076, 72.8777], Delhi: [28.6139, 77.209], Kochi: [9.9312, 76.2673] };
const geo = { lat: 11.0168, lng: 76.9558, gps: false };
let map, meMarker, stationLayer, routeLayer, watchId;
let results = [], pending = null;

function ensureMap() {
  if (map) return;
  map = L.map('map').setView([geo.lat, geo.lng], 12);
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 19, attribution: '© OpenStreetMap contributors' }).addTo(map);
  stationLayer = L.layerGroup().addTo(map);
  meMarker = L.marker([geo.lat, geo.lng], { icon: L.divIcon({ className: '', html: '<div class="me"></div>', iconSize: [18, 18] }), title: 'You', zIndexOffset: 1000 }).addTo(map);
}

function setLocation(lat, lng, gps) {
  Object.assign(geo, { lat, lng, gps });
  if (map) { meMarker.setLatLng([lat, lng]); map.setView([lat, lng], 12); }
  const first = $('#place').options[0];
  if (gps && first) { first.textContent = 'My GPS location'; $('#place').value = 'gps'; }
}

function locate(quiet) {
  return new Promise(resolve => {
    if (!navigator.geolocation) { if (!quiet) toast('GPS is not available', true); return resolve(false); }
    navigator.geolocation.getCurrentPosition(
      p => { setLocation(p.coords.latitude, p.coords.longitude, true); resolve(true); },
      () => { if (!quiet) toast('Location permission was not given', true); resolve(false); },
      { enableHighAccuracy: true, timeout: 8000 });
  });
}

screens.home = async () => {
  ensureMap();
  setTimeout(() => map.invalidateSize(), 50);
  await search();
};

async function search(keepView) {
  const q = new URLSearchParams({ lat: geo.lat, lng: geo.lng, radius: $('#fRadius').value, sort: $('#fSort').value,
    available: $('#fAvail').checked, fast: $('#fFast').checked });
  for (const [key, id] of [['connector', '#fConnector'], ['kind', '#fKind'], ['maxPrice', '#fPrice']]) {
    if ($(id).value) q.set(key, $(id).value);
  }
  showStations(await api('/stations?' + q), keepView);
}

function stationCard(s, n) {
  return `<div class="card tap" data-act="go" data-to="station" data-arg="${s.id}" tabindex="0" role="button">
    <div class="row between"><b>${n ? n + '. ' : ''}${esc(s.name)}</b><span class="price">${money(s.pricePerKwh)}/kWh</span></div>
    <div class="muted">${s.distanceKm != null ? `${s.distanceKm} km · about ${s.etaMin} min · ` : ''}${s.powerKw} kW · ${esc(s.connectors.join(', '))}</div>
    <div class="row"><span class="tag ${s.freePoints ? '' : 'bad'}">${s.freePoints ? s.freePoints + ' of ' + s.points + ' free' : 'Busy or closed'}</span>
    <span class="tag">${s.kind === 'PUBLIC' ? 'Public' : 'Private'}</span><span class="muted">${s.ratingCount ? '★ ' + s.rating + ' (' + s.ratingCount + ')' : 'No ratings yet'}</span></div></div>`;
}

function showStations(list, keepView) {
  results = list;
  stationLayer.clearLayers();
  list.forEach((s, i) => {
    const kind = !s.freePoints ? 'full' : s.kind === 'PUBLIC' ? 'public' : 'private';
    L.marker([s.lat, s.lng], { title: s.name, icon: L.divIcon({ className: '', html: `<div class="marker ${kind}"><i>${i + 1}</i></div>`, iconSize: [30, 30], iconAnchor: [15, 36] }) })
      .on('click', () => go('station', s.id)).addTo(stationLayer);
  });
  if (!keepView && list.length) map.fitBounds([[geo.lat, geo.lng], ...list.slice(0, 5).map(s => [s.lat, s.lng])], { padding: [30, 30], maxZoom: 14 });
  $('#results').innerHTML = list.map((s, i) => stationCard(s, i + 1)).join('') ||
    '<p class="muted">No chargers match. Increase the distance, clear filters or pick a city above. Sample data covers a few Indian cities.</p>';
}

// ---------- voice ----------
const Recognition = window.SpeechRecognition || window.webkitSpeechRecognition;
let listener;

actions.mic = () => {
  if (!Recognition) { $('#cmd').focus(); throw new Error('Voice input needs Chrome or Edge. Type your command instead.'); }
  if (listener) { listener.stop(); return; }
  speechSynthesis?.cancel();
  listener = new Recognition();
  listener.lang = $('#lang').value;
  listener.interimResults = true;
  listener.onresult = e => {
    const text = [...e.results].map(r => r[0].transcript).join('');
    $('#cmd').value = text;
    if (e.results[e.results.length - 1].isFinal) run(() => command(text));
  };
  listener.onerror = e => toast({ 'not-allowed': 'Allow microphone access to use voice', 'no-speech': 'I did not hear anything', network: 'Speech recognition needs an internet connection' }[e.error] || 'Voice error: ' + e.error, true);
  listener.onend = () => { listener = null; $('#mic').classList.remove('live'); };
  listener.start();
  $('#mic').classList.add('live');
};

function speak(text) {
  if (!text || !window.speechSynthesis) return;
  const u = new SpeechSynthesisUtterance(text);
  u.lang = $('#lang').value;
  u.voice = speechSynthesis.getVoices().find(v => v.lang.replace('_', '-') === u.lang) || null;
  speechSynthesis.cancel(); speechSynthesis.speak(u);
}

async function command(text) {
  const r = await post('/voice', { text, lang: $('#lang').value, lat: geo.lat, lng: geo.lng, resultIds: results.map(s => s.id), pending });
  pending = r.action === 'CONFIRM_BOOKING' ? r.pending : null;
  const box = $('#reply');
  box.hidden = false;
  box.innerHTML = `<div class="muted">You said: “${esc(r.transcript)}”</div><div>${esc(r.reply)}</div>
    ${pending ? '<div class="row"><button class="btn" data-act="say" data-text="yes confirm">Yes, confirm</button><button class="btn alt" data-act="say" data-text="no">No</button></div>' : ''}`;
  speak(r.reply);
  if (r.action === 'SHOW_RESULTS') { meMarker.setLatLng([r.center.lat, r.center.lng]); Object.assign(geo, r.center); showStations(r.stations); }
  if (r.action === 'OPEN_BOOKING') go('booking', r.bookingId);
  if (r.action === 'NAVIGATE') go('navigate', r.stationId);
  if (r.action === 'SHOW_BOOKINGS') go('bookings');
  if (r.action === 'EMERGENCY') go('emergency');
}
actions.say = el => command(el.dataset.text);
actions.gps = async () => { if (await locate()) await search(); };

// ---------- station ----------
screens.station = async id => {
  const s = await api('/stations/' + id);
  const own = s.hostId === state.me.id;
  const start = new Date(Date.now() + 20 * 60000); start.setMinutes(Math.ceil(start.getMinutes() / 15) * 15, 0, 0);
  return { after: () => updateQuote(), html: `
    <button class="pill" data-act="go" data-to="home">← Map</button>
    ${s.photoUrl ? `<img class="photo" src="${esc(s.photoUrl)}" alt="Charging station photo">` : ''}
    <h2>${esc(s.name)} ${s.verified ? '<span class="tag">Verified sample</span>' : ''}</h2>
    <div class="muted">${esc(s.address)} · ${esc(s.premises.toLowerCase())} · Host: ${esc(s.hostName)}</div>
    <div class="card"><div class="row between"><span>${s.powerKw} kW · ${esc(s.connectors.join(', '))}</span><span class="price">${money(s.pricePerKwh)}/kWh</span></div>
      <div class="muted">${s.freePoints} of ${s.points} free now · ${s.openFrom === s.openTo ? 'Open 24 hours' : esc(s.openFrom + ' to ' + s.openTo)} · ${esc(s.openDays)}</div>
      <div class="muted">${esc(s.amenities)}</div>
      ${s.connectors.includes(state.me.vehicleConnector) ? '' : `<span class="tag warn">Check connector: your vehicle uses ${esc(state.me.vehicleConnector)}</span>`}</div>
    <div class="row"><button class="btn" data-act="go" data-to="navigate" data-arg="${s.id}">🧭 Directions</button>
      ${own ? '' : `<button class="btn alt" data-act="chat" data-id="${s.id}">💬 Message and negotiate</button>`}
      <button class="btn alt" data-act="fav" data-id="${s.id}">${s.favorite ? '★ Saved' : '☆ Save'}</button></div>
    ${own ? '<p class="muted">This is your station.</p>' : `<form class="card" data-form="book" data-station="${s.id}"><h3>Book a slot</h3>
      <label>Start<input type="datetime-local" name="start" value="${localInput(start)}" required></label>
      <label>Duration<select name="minutes">${durations(60)}</select></label>
      <label>Special request<input name="note" maxlength="500" placeholder="Optional"></label>
      <div id="quote" class="card muted">Calculating…</div>
      <button class="btn wide">${s.instantBook ? 'Reserve slot' : 'Send booking request'}</button></form>`}
    <div class="row"><button class="btn alt" data-act="go" data-to="calculator" data-arg="${s.id}">🧮 Charging calculator</button>
      <button class="btn alt" data-act="go" data-to="support" data-arg="${s.id}">Report a problem</button></div>
    <h3>Reviews</h3>${s.reviews.map(r => `<div class="card">${'★'.repeat(r.stars)}${'☆'.repeat(5 - r.stars)} <b>${esc(r.by)}</b><div>${esc(r.body)}</div></div>`).join('') || '<p class="muted">No reviews yet.</p>'}` };
};
const durations = selected => options([[30, '30 minutes'], [60, '1 hour'], [90, '1.5 hours'], [120, '2 hours'], [180, '3 hours'], [240, '4 hours'], [480, '8 hours']], selected);

async function updateQuote() {
  const form = $('form[data-form="book"]');
  if (!form) return;
  const q = await api(`/bookings/quote?stationId=${form.dataset.station}&minutes=${form.elements.minutes.value}`);
  $('#quote').innerHTML = `Estimated ${q.energyKwh} kWh × ${money(q.pricePerKwh)} = <b class="price">${money(q.amount)}</b>
    ${q.pricePerKwh < q.listPrice ? '<span class="tag">Negotiated price applied</span>' : ''}`;
}
forms.book = async (v, form) => {
  const b = await post('/bookings', { stationId: Number(form.dataset.station), startTime: v.start, minutes: Number(v.minutes), note: v.note });
  toast('Booking ' + b.code + ' created');
  go('booking', b.id);
};
actions.fav = async el => { await post('/favorites/' + el.dataset.id); refresh(); };

// ---------- directions ----------
screens.navigate = async id => {
  const s = await api('/stations/' + id);
  ensureMap();
  const from = [geo.lat, geo.lng];
  let steps = null, summary = '', line = [from, [s.lat, s.lng]];
  try {
    const res = await fetch(`https://router.project-osrm.org/route/v1/driving/${geo.lng},${geo.lat};${s.lng},${s.lat}?overview=full&geometries=geojson&steps=true`);
    const route = (await res.json()).routes[0];
    line = route.geometry.coordinates.map(([x, y]) => [y, x]);
    summary = `${(route.distance / 1000).toFixed(1)} km by road · about ${Math.round(route.duration / 60)} min (without live traffic)`;
    steps = route.legs[0].steps.map(t => {
      const move = [t.maneuver.type, t.maneuver.modifier].filter(Boolean).join(' ');
      return `<li>${esc(move.charAt(0).toUpperCase() + move.slice(1))}${t.name ? ' on ' + esc(t.name) : ''} <span class="muted">${Math.round(t.distance)} m</span></li>`;
    });
  } catch { summary = 'Route service unreachable. The dashed line shows the straight direction only.'; }
  return { after: () => {
    const m = L.map('pickMap');
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { attribution: '© OpenStreetMap contributors' }).addTo(m);
    routeLayer = L.polyline(line, { color: '#0b7a4b', weight: 5, dashArray: steps ? null : '8' }).addTo(m);
    m.fitBounds(routeLayer.getBounds(), { padding: [20, 20] });
    L.marker(line[line.length - 1], { icon: L.divIcon({ className: '', html: '<div class="marker private"><i>⚡</i></div>', iconSize: [30, 30], iconAnchor: [15, 36] }) }).addTo(m);
    const you = L.circleMarker(from, { radius: 8, color: '#e53935', fillOpacity: 1 }).addTo(m);
    if (watchId != null) navigator.geolocation.clearWatch(watchId);
    if (geo.gps) watchId = navigator.geolocation.watchPosition(p => you.setLatLng([p.coords.latitude, p.coords.longitude]));
  }, html: `<button class="pill" data-act="go" data-to="station" data-arg="${s.id}">← Station</button>
    <h2>To ${esc(s.name)}</h2><p>${esc(summary)}</p><div id="pickMap"></div>
    <a class="btn wide" target="_blank" rel="noopener" href="https://www.google.com/maps/dir/?api=1&origin=${from[0]},${from[1]}&destination=${s.lat},${s.lng}&travelmode=driving">Start voice navigation in Google Maps</a>
    ${steps ? `<h3>Turn by turn</h3><ol>${steps.join('')}</ol>` : ''}` };
};

// ---------- bookings ----------
const statusTag = s => `<span class="tag ${['CANCELLED', 'REJECTED'].includes(s) ? 'bad' : ['REQUESTED', 'APPROVED'].includes(s) ? 'warn' : ''}">${
  { REQUESTED: 'Waiting for host', APPROVED: 'Payment due', CONFIRMED: 'Confirmed', CHECKED_IN: 'Charging', COMPLETED: 'Completed', CANCELLED: 'Cancelled', REJECTED: 'Declined' }[s]}</span>`;
const bookingCard = (b, extra = '') => `<div class="card tap" data-act="go" data-to="booking" data-arg="${b.id}" tabindex="0" role="button">
  <div class="row between"><b>${esc(b.stationName)}</b><span class="price">${money(b.amount)}</span></div>
  <div class="muted">${esc(b.code)} · ${fmt(b.startTime)}${extra}</div>${statusTag(b.status)}</div>`;

screens.bookings = async () => {
  const list = await api('/bookings');
  return `<h2>My bookings</h2>${list.map(b => bookingCard(b)).join('') || '<p class="muted">No bookings yet. Find a charger on the map.</p>'}`;
};

screens.booking = async id => {
  const b = await api('/bookings/' + id);
  const can = (...s) => s.includes(b.status);
  const minutes = Math.round((new Date(b.endTime) - new Date(b.startTime)) / 60000);
  return `<button class="pill" data-act="go" data-to="${b.isDriver ? 'bookings' : 'requests'}">← Bookings</button>
    <h2>Booking ${esc(b.code)}</h2>${statusTag(b.status)}
    <div class="card"><b>${esc(b.stationName)}</b><div class="muted">${esc(b.address)}</div>
      <div>${fmt(b.startTime)} to ${fmt(b.endTime)}</div>
      <div>About ${b.energyKwh} kWh × ${money(b.pricePerKwh)} = <b class="price">${money(b.amount)}</b></div>
      ${b.isDriver ? '' : `<div>Driver: ${esc(b.driverName)}</div>`}${b.note ? `<div class="muted">Request: ${esc(b.note)}</div>` : ''}</div>
    ${b.qrImage ? `<div class="card"><b>Show this at the charger</b><img class="qr" src="${b.qrImage}" alt="Booking QR code"><div class="muted code">${esc(b.qrText)}</div></div>` : ''}
    ${b.isDriver && can('APPROVED') ? `<form class="card" data-form="pay" data-id="${b.id}"><h3>Pay ${money(b.amount)}</h3>
      <p class="muted">Simulated payment: no money moves. Never enter real card or bank details.</p>
      <label>Method<select name="method">${options([['UPI', 'UPI'], ['DEBIT_CARD', 'Debit card'], ['CREDIT_CARD', 'Credit card'], ['WALLET', 'Digital wallet']], 'UPI')}</select></label>
      <label>UPI ID (UPI only)<input name="upiId" value="demo@bank"></label><button class="btn wide">Pay now</button></form>` : ''}
    ${b.receipt ? `<div class="card"><b>Digital receipt (demo)</b><div>${esc(b.receipt.receiptNo)} · ${money(b.receipt.amount)} · ${esc(b.receipt.method.replace('_', ' '))}</div>
      <div class="muted">${esc(b.receipt.status)} · ${fmt(b.receipt.paidAt)}</div><button class="btn alt" data-act="print">Print or save PDF</button></div>` : ''}
    ${!b.isDriver && can('REQUESTED') ? `<div class="row"><button class="btn" data-act="decide" data-id="${b.id}" data-ok="1">Approve</button><button class="btn danger" data-act="decide" data-id="${b.id}">Decline</button></div>` : ''}
    ${can('CHECKED_IN') ? `<button class="btn wide" data-act="complete" data-id="${b.id}">Charging finished</button>` : ''}
    ${b.isDriver && can('COMPLETED') && !b.reviewed ? `<form class="card" data-form="review" data-id="${b.id}"><h3>Rate your host</h3>
      <label>Stars<select name="stars">${options([[5, '★★★★★'], [4, '★★★★'], [3, '★★★'], [2, '★★'], [1, '★']], 5)}</select></label>
      <label>Review<textarea name="body" maxlength="1000"></textarea></label><button class="btn wide">Submit review</button></form>` : ''}
    <div class="row">${b.isDriver ? `<button class="btn alt" data-act="go" data-to="navigate" data-arg="${b.stationId}">🧭 Directions</button><button class="btn alt" data-act="chat" data-id="${b.stationId}">💬 Message host</button>` : ''}
      ${can('REQUESTED', 'APPROVED', 'CONFIRMED') ? `<button class="btn danger" data-act="cancel" data-id="${b.id}">Cancel booking</button>` : ''}</div>
    ${b.isDriver && can('REQUESTED', 'APPROVED', 'CONFIRMED') ? `<form class="card" data-form="modify" data-id="${b.id}"><h3>Change time</h3>
      <label>Start<input type="datetime-local" name="start" value="${b.startTime.slice(0, 16)}" required></label>
      <label>Duration<select name="minutes">${durations(minutes)}</select></label>
      <p class="muted">A paid booking is refunded (simulated) and must be paid again.</p><button class="btn alt wide">Update booking</button></form>` : ''}`;
};
forms.pay = async (v, f) => { await post(`/bookings/${f.dataset.id}/pay`, v); toast('Payment successful'); refresh(); };
forms.modify = async (v, f) => { await api('/bookings/' + f.dataset.id, { method: 'PUT', body: { startTime: v.start, minutes: Number(v.minutes) } }); toast('Booking updated'); refresh(); };
forms.review = async (v, f) => { await post(`/bookings/${f.dataset.id}/review`, { stars: Number(v.stars), body: v.body }); toast('Thank you'); refresh(); };
actions.cancel = async el => { if (confirm('Cancel this booking?')) { await post(`/bookings/${el.dataset.id}/cancel`); refresh(); } };
actions.complete = async el => { await post(`/bookings/${el.dataset.id}/complete`); refresh(); };
actions.decide = async el => { await post(`/bookings/${el.dataset.id}/decision`, { approve: !!el.dataset.ok }); refresh(); };
actions.print = () => window.print();

// ---------- chat and negotiation ----------
actions.chat = async el => { const c = await post('/chats', { stationId: Number(el.dataset.id) }); go('chat', c.id); };
screens.chats = async () => {
  const list = await api('/chats');
  return `<h2>Messages</h2>${list.map(c => `<div class="card tap" data-act="go" data-to="chat" data-arg="${c.id}" tabindex="0" role="button">
    <b>${esc(c.with)}</b> <span class="muted">${esc(c.stationName)}</span><div class="muted">${esc(c.last)}</div></div>`).join('') || '<p class="muted">No chats yet. Open a station and tap Message.</p>'}`;
};
function messageHtml(m) {
  let body = esc(m.body);
  if (m.kind === 'IMAGE') body = `<img src="${esc(m.imageUrl)}" alt="Shared photo">`;
  if (m.kind === 'LOCATION') body = `📍 <a target="_blank" rel="noopener" href="https://www.google.com/maps?q=${Number(m.lat)},${Number(m.lng)}">Open shared location</a>`;
  if (m.offer) {
    body += `<div><span class="tag warn">${esc(m.offer.status)}</span></div>`;
    if (m.offer.canRespond) body += `<div class="row"><button class="btn" data-act="offer" data-id="${m.offer.id}" data-do="ACCEPT">Accept</button>
      <button class="btn alt" data-act="offer" data-id="${m.offer.id}" data-do="COUNTER">Counter</button>
      <button class="btn danger" data-act="offer" data-id="${m.offer.id}" data-do="REJECT">Reject</button></div>`;
  }
  return `<div class="msg ${m.mine && !m.offer ? 'mine' : ''} ${m.offer ? 'offer' : ''}">${body}</div>`;
}
let chatStamp = '';
function drawMessages(c) {
  const stamp = JSON.stringify(c.messages);
  if (stamp === chatStamp || !$('#msgs')) return;
  chatStamp = stamp;
  $('#msgs').innerHTML = c.messages.map(messageHtml).join('') || '<p class="muted">Say hello. Phone numbers and e-mails typed here are hidden.</p>';
  $('#main').scrollTop = $('#main').scrollHeight;
}
screens.chat = async id => {
  const c = await api('/chats/' + id);
  chatStamp = '';
  const quick = ['Is the charger available now?', 'I need about 2 hours of charging.', 'Is parking available?', 'I will arrive in 15 minutes.', 'Do you have a Type 2 cable?'];
  return { after: () => drawMessages(c), html: `
    <button class="pill" data-act="go" data-to="chats">← Chats</button>
    <h2>${esc(c.with)}</h2><div class="muted">${esc(c.stationName)} · listed ${money(c.listPrice)}/kWh
      ${c.isDriver ? `· <a href="#" data-act="go" data-to="station" data-arg="${c.stationId}">Book</a>` : ''}</div>
    <div id="msgs" class="msgs"></div>
    <div class="composer">
      <div class="quick">${c.isDriver ? quick.map(q => `<button class="pill" data-act="quick" data-id="${c.id}">${q}</button>`).join('') : ['Yes, it is available.', 'Please come after 6 PM.', 'Parking is available.'].map(q => `<button class="pill" data-act="quick" data-id="${c.id}">${q}</button>`).join('')}</div>
      <form class="row between" data-form="send" data-id="${c.id}"><input name="body" placeholder="Message" maxlength="900" required><button class="btn">Send</button></form>
      <div class="row"><label class="pill">📷 Photo<input type="file" accept="image/png,image/jpeg,image/webp" data-upload="/chats/${c.id}/image" hidden></label>
        <button class="pill" data-act="shareLoc" data-id="${c.id}">📍 Location</button></div>
      ${c.isDriver ? `<form class="row between" data-form="propose" data-id="${c.id}"><input name="price" type="number" step="0.5" min="1" max="${c.listPrice}" placeholder="Your price per kWh" required><button class="btn alt">Make offer</button></form>` : ''}
    </div>` };
};
const reloadChat = async id => drawMessages(await api('/chats/' + id));
forms.send = async (v, f) => { await post(`/chats/${f.dataset.id}/text`, v); f.reset(); await reloadChat(f.dataset.id); };
forms.propose = async (v, f) => { await post(`/chats/${f.dataset.id}/offer`, { price: Number(v.price) }); f.reset(); await reloadChat(f.dataset.id); };
actions.quick = async el => { await post(`/chats/${el.dataset.id}/text`, { body: el.textContent }); await reloadChat(el.dataset.id); };
actions.shareLoc = async el => { await post(`/chats/${el.dataset.id}/location`, { lat: geo.lat, lng: geo.lng }); await reloadChat(el.dataset.id); };
actions.offer = async el => {
  let counterPrice = null;
  if (el.dataset.do === 'COUNTER') {
    const answer = prompt('Your counter price per kWh (₹)');
    if (!answer) return;
    counterPrice = Number(answer);
  }
  await post('/chats/offers/' + el.dataset.id, { action: el.dataset.do, counterPrice });
  await reloadChat(state.arg);
};

// ---------- saved, tools and support ----------
screens.saved = async () => {
  const [favs, recent] = await Promise.all([api('/favorites'), api('/recent-searches')]);
  return `<h2>Favourite stations</h2>${favs.map(s => stationCard(s)).join('') || '<p class="muted">Tap ☆ Save on a station.</p>'}
    <h3>Recent searches</h3><div class="row">${recent.map(q => `<button class="pill" data-act="again" data-text="${esc(q)}">${esc(q)}</button>`).join('') || '<span class="muted">None yet.</span>'}</div>
    <h3>Tools</h3><div class="row"><button class="btn alt" data-act="go" data-to="calculator">🧮 Calculator</button>
    <button class="btn danger" data-act="go" data-to="emergency">🆘 Emergency</button><button class="btn alt" data-act="go" data-to="support">Customer support</button></div>`;
};
actions.again = async el => { await go('home'); await command(el.dataset.text); };

screens.calculator = async id => {
  const s = id ? await api('/stations/' + id) : null;
  return { after: () => $('form[data-form="calc"]').requestSubmit(), html: `<h2>Charging time and cost</h2>
    <form class="card" data-form="calc"><div class="grid2">
    <label>Battery (kWh)<input name="battery" type="number" step="0.1" value="${state.me.batteryKwh}"></label>
    <label>Charger (kW)<input name="charger" type="number" step="0.1" value="${s?.powerKw ?? 7.4}"></label>
    <label>Now (%)<input name="from" type="number" value="20"></label><label>Target (%)<input name="to" type="number" value="80"></label>
    <label>Vehicle max (kW, 0 = no limit)<input name="vehicleMax" type="number" step="0.1" value="${state.me.vehicleMaxKw}"></label>
    <label>₹ per kWh<input name="price" type="number" step="0.5" value="${s?.pricePerKwh ?? 15}"></label></div>
    <button class="btn wide">Calculate</button></form><div id="calc" class="card"></div>` };
};
forms.calc = async v => {
  const r = await api('/calculator?' + new URLSearchParams(v));
  $('#calc').innerHTML = `About <b>${Math.floor(r.minutes / 60)} h ${r.minutes % 60} min</b> · ${r.energyKwh} kWh · <b class="price">${money(r.cost)}</b>
    <div class="muted">Assumes 90% charging efficiency. Real charging slows near full.</div>`;
};

screens.emergency = async () => {
  const q = new URLSearchParams({ lat: geo.lat, lng: geo.lng, radius: 500, available: true });
  const near = (await api('/stations?' + q)).slice(0, 3);
  return `<h2>🆘 Emergency help</h2><a class="btn danger wide" href="tel:112">Call 112 (India emergency number)</a>
    <p class="muted">Your location: <span class="code">${geo.lat.toFixed(5)}, ${geo.lng.toFixed(5)}</span> ${geo.gps ? '(GPS)' : '(selected place, not GPS)'}</p>
    <h3>Nearest free chargers</h3>${near.map(s => stationCard(s)).join('') || '<p class="muted">None found.</p>'}
    <p class="muted">The report form in Support is a demo and does not alert any responder.</p>`;
};

screens.support = async stationId => {
  const tickets = await api('/support');
  return `<h2>Support</h2><form class="card" data-form="ticket" data-station="${stationId ?? ''}">
    <label>Topic<select name="category">${options([['SUPPORT', 'Customer support'], ['PROBLEM', 'Report a problem'], ['EMERGENCY', 'Breakdown / roadside note']], stationId ? 'PROBLEM' : 'SUPPORT')}</select></label>
    <label>Details<textarea name="details" required maxlength="1900"></textarea></label><button class="btn wide">Submit</button></form>
    <p class="muted">Demo: tickets are saved in the database. No support team receives them.</p>
    ${tickets.map(t => `<div class="card">#${t.id} <span class="tag">${esc(t.status)}</span><div>${esc(t.details)}</div></div>`).join('')}`;
};
forms.ticket = async (v, f) => { await post('/support', { ...v, stationId: f.dataset.station ? Number(f.dataset.station) : null }); toast('Ticket saved'); refresh(); };
