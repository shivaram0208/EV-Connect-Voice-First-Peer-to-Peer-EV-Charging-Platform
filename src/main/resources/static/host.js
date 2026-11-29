// Provider dashboard, station management and the shared profile screen.
screens.dashboard = async () => {
  const e = await api('/host/earnings');
  const max = Math.max(1, ...e.daily.map(d => d.amount));
  return `<h2>Provider dashboard</h2><div class="stats">
    <div class="card"><span class="muted">Revenue</span><b>${money(e.revenue)}</b></div><div class="card"><span class="muted">Completed</span><b>${e.completed}</b></div>
    <div class="card"><span class="muted">Waiting for you</span><b>${e.pending}</b></div><div class="card"><span class="muted">Stations</span><b>${e.stationCount}</b></div></div>
    <h3>Last 7 days</h3><div class="card bars">${e.daily.map(d => `<div title="${money(d.amount)}"><span style="height:${d.amount / max * 80}px"></span>${d.date.slice(8)}/${d.date.slice(5, 7)}</div>`).join('')}</div>
    <h3>Check in a driver</h3><form class="card" data-form="checkin"><label>Booking ID or QR text<input name="code" id="scanCode" required placeholder="EVC-XXXXXX"></label>
    <div class="row"><button class="btn">Verify and check in</button>${'BarcodeDetector' in window ? '<button type="button" class="btn alt" data-act="scan">📷 Scan QR</button>' : ''}</div><video id="cam" class="photo" hidden playsinline></video></form>
    <h3>Transactions</h3>${e.transactions.map(t => `<div class="card"><div class="row between"><span>${esc(t.receiptNo)}</span><span class="price">${money(t.amount)}</span></div>
      <div class="muted">${esc(t.method.replace('_', ' '))} · ${esc(t.status)} · ${fmt(t.at)}</div></div>`).join('') || '<p class="muted">No payments yet.</p>'}`;
};
forms.checkin = async v => { const b = await post('/bookings/check-in', v); toast(b.driverName + ' checked in'); go('booking', b.id); };
actions.scan = async () => {
  const video = $('#cam'), detector = new BarcodeDetector({ formats: ['qr_code'] });
  const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
  video.srcObject = stream; video.hidden = false; await video.play();
  const stop = () => { stream.getTracks().forEach(t => t.stop()); video.hidden = true; };
  const tick = async () => {
    if (!video.isConnected || state.screen !== 'dashboard') return stop();
    const [found] = await detector.detect(video).catch(() => []);
    if (found) { $('#scanCode').value = found.rawValue; stop(); } else requestAnimationFrame(tick);
  };
  tick();
};

screens.requests = async () => {
  const list = await api('/bookings?host=true');
  return `<h2>Bookings at your stations</h2>${list.map(b => bookingCard(b, ' · ' + esc(b.driverName))).join('') || '<p class="muted">No bookings yet.</p>'}`;
};

let myStations = [];
screens.mystations = async () => {
  myStations = await api('/host/stations');
  return `<h2>My charging stations</h2><button class="btn wide" data-act="go" data-to="stationForm">+ Register a charging facility</button>
    ${myStations.map(s => `<div class="card">${s.photoUrl ? `<img class="photo" src="${esc(s.photoUrl)}" alt="">` : ''}
      <div class="row between"><b>${esc(s.name)}</b><span class="price">${money(s.pricePerKwh)}/kWh</span></div><div class="muted">${esc(s.address)}</div>
      <span class="tag ${s.online ? '' : 'bad'}">${s.online ? 'Accepting bookings' : 'Paused'}</span>
      <div class="row"><button class="btn alt" data-act="go" data-to="stationForm" data-arg="${s.id}">Edit</button>
      <button class="btn alt" data-act="toggle" data-id="${s.id}">${s.online ? 'Pause' : 'Resume'}</button>
      <label class="pill">📷 Upload photo<input type="file" accept="image/png,image/jpeg,image/webp" data-upload="/host/stations/${s.id}/photo" hidden></label></div></div>`).join('')}`;
};
actions.toggle = async el => { await post(`/host/stations/${el.dataset.id}/toggle`); refresh(); };

screens.stationForm = async id => {
  if (id && !myStations.length) myStations = await api('/host/stations');
  const s = myStations.find(x => String(x.id) === String(id)) || { connectors: ['TYPE2'], openDays: 'MON,TUE,WED,THU,FRI,SAT,SUN', lat: geo.lat, lng: geo.lng, powerKw: 7.4, pricePerKwh: 15, points: 1, openFrom: '00:00', openTo: '00:00', instantBook: false, autoReply: false, premises: 'HOME' };
  const boxes = (name, values, chosen) => `<div class="row">${values.map(v => `<label class="check"><input type="checkbox" name="${name}" value="${v}" ${chosen.includes(v) ? 'checked' : ''}>${v}</label>`).join('')}</div>`;
  return { after: () => {
    const form = $('form[data-form="station"]');
    const m = L.map('pickMap').setView([s.lat, s.lng], 13);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { attribution: '© OpenStreetMap contributors' }).addTo(m);
    const pin = L.circleMarker([s.lat, s.lng], { radius: 9, color: '#0b7a4b', fillOpacity: 1 }).addTo(m);
    m.on('click', e => { pin.setLatLng(e.latlng); form.elements.lat.value = e.latlng.lat.toFixed(6); form.elements.lng.value = e.latlng.lng.toFixed(6); });
  }, html: `<h2>${id ? 'Edit' : 'Register'} charging facility</h2><form class="card" data-form="station" data-id="${id ?? ''}">
    <label>Name<input name="name" required maxlength="120" value="${esc(s.name)}"></label>
    <label>Address<input name="address" required maxlength="400" value="${esc(s.address)}"></label>
    <label>City<input name="city" value="${esc(s.city)}"></label>
    <label>Tap the map to set the location</label><div id="pickMap"></div>
    <div class="grid2"><label>Latitude<input name="lat" type="number" step="any" value="${s.lat}" required></label><label>Longitude<input name="lng" type="number" step="any" value="${s.lng}" required></label>
    <label>Premises<select name="premises">${options([['HOME', 'Home'], ['APARTMENT', 'Apartment'], ['OFFICE', 'Office'], ['COMMERCIAL', 'Commercial space']], s.premises)}</select></label>
    <label>Charging points<input name="points" type="number" min="1" max="20" value="${s.points}"></label>
    <label>Power (kW)<input name="powerKw" type="number" step="0.1" value="${s.powerKw}"></label>
    <label>Price ₹/kWh<input name="pricePerKwh" type="number" step="0.5" value="${s.pricePerKwh}"></label>
    <label>Opens<input name="openFrom" type="time" value="${s.openFrom}" required></label><label>Closes<input name="openTo" type="time" value="${s.openTo}" required></label></div>
    <p class="muted">Same opening and closing time means open 24 hours.</p>
    <label>Connectors</label>${boxes('connectors', ['CCS2', 'TYPE2', 'CHADEMO', 'GBT', 'BHARAT_AC001', 'SOCKET_15A'], s.connectors)}
    <label>Open days</label>${boxes('openDays', ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'], s.openDays.split(','))}
    <label>Amenities<input name="amenities" value="${esc(s.amenities)}" maxlength="400"></label>
    <label class="check"><input type="checkbox" name="instantBook" ${s.instantBook ? 'checked' : ''}> Approve bookings automatically</label>
    <label class="check"><input type="checkbox" name="autoReply" ${s.autoReply ? 'checked' : ''}> Auto-reply to price offers</label>
    <button class="btn wide">Save station</button></form>` };
};
forms.station = async (v, f) => {
  const data = new FormData(f), id = f.dataset.id;
  const body = { ...v, lat: Number(v.lat), lng: Number(v.lng), powerKw: Number(v.powerKw), pricePerKwh: Number(v.pricePerKwh), points: Number(v.points),
    connectors: data.getAll('connectors'), openDays: data.getAll('openDays'), instantBook: data.has('instantBook'), autoReply: data.has('autoReply') };
  await api('/host/stations' + (id ? '/' + id : ''), { method: id ? 'PUT' : 'POST', body });
  toast('Station saved'); go('mystations');
};

screens.profile = async () => {
  const u = state.me = await api('/me');
  return `<h2>My profile</h2><div class="row">${u.photoUrl ? `<img class="avatar" src="${esc(u.photoUrl)}" alt="Profile picture">` : '<div class="avatar">👤</div>'}
    <label class="pill">Change photo<input type="file" accept="image/png,image/jpeg,image/webp" data-upload="/me/photo" hidden></label></div>
    <form class="card" data-form="profile"><label>Name<input name="name" value="${esc(u.name)}" required></label>
    <div class="muted">Mobile ${esc(u.mobile)} · ${esc(u.email)} (private, never shown to others)</div>
    <label>Account type<select name="role">${options([['DRIVER', 'EV owner'], ['HOST', 'Charging provider'], ['BOTH', 'Both']], u.role)}</select></label>
    <label>Preferred language<select name="language">${options(LANGS, u.language)}</select></label>
    <label>Vehicle model<input name="vehicleModel" value="${esc(u.vehicleModel)}"></label>
    <div class="grid2"><label>Battery (kWh)<input name="batteryKwh" type="number" step="0.1" value="${u.batteryKwh}"></label>
    <label>Max charging (kW)<input name="vehicleMaxKw" type="number" step="0.1" value="${u.vehicleMaxKw}"></label></div>
    <label>Connector<select name="vehicleConnector">${options(['CCS2', 'TYPE2', 'CHADEMO', 'GBT', 'BHARAT_AC001', 'SOCKET_15A'].map(c => [c, c]), u.vehicleConnector)}</select></label>
    <button class="btn wide">Save profile</button></form>
    <div class="row"><button class="btn alt" data-act="go" data-to="support">Support</button><button class="btn danger" data-act="go" data-to="emergency">Emergency</button>
    <button class="btn alt" data-act="logout">Sign out</button></div>`;
};
forms.profile = async v => {
  state.me = await api('/me', { method: 'PUT', body: { ...v, batteryKwh: Number(v.batteryKwh), vehicleMaxKw: Number(v.vehicleMaxKw) } });
  $('#lang').value = state.me.language + '-IN';
  if (state.me.role === 'DRIVER') state.mode = 'driver';
  if (state.me.role === 'HOST') state.mode = 'host';
  toast('Profile saved'); go('profile');
};
actions.logout = async () => { await post('/auth/logout').catch(() => {}); signOut(); };
