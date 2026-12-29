/* FunkStille – Aufbau wie WetterWerk / Tourwerk / MuskelWerk */
'use strict';
const N = window.N || null;
const $ = s => document.querySelector(s), $$ = s => [...document.querySelectorAll(s)];
const esc = t => String(t == null ? '' : t).replace(/[&<>"]/g, c => ({'&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;'}[c]));
const VER = N ? N.version() : '1.8';
const LS = {
  get(k, d) { try { const v = localStorage.getItem('fs_' + k); return v == null ? d : JSON.parse(v); } catch (e) { return d; } },
  set(k, v) { try { localStorage.setItem('fs_' + k, JSON.stringify(v)); } catch (e) {} }
};
const cfg = Object.assign({sort: 'name', openAfter: true, showSystem: false, usageOn: false, bubble: true}, LS.get('cfg', {}));
const saveCfg = () => LS.set('cfg', cfg);
let toastT;
function toast(t) { const e = $('#toast'); e.textContent = t; e.classList.add('show'); clearTimeout(toastT); toastT = setTimeout(() => e.classList.remove('show'), 2400); }
$$('.vlabel').forEach(e => e.textContent = VER);

/* ---------- Zustand ---------- */
let favs = new Set(), apps = [], blocked = new Set(), master = true, usage = {}, log = [], filter = 'all', query = '';
function loadState() {
  try { blocked = new Set(JSON.parse(N ? N.blocked() : '[]')); } catch (e) {}
  master = N ? N.master() : true;
  try { favs = new Set(JSON.parse(N && N.favs ? N.favs() : '[]')); } catch (e) {}
  try { log = JSON.parse(N ? N.log() : '[]'); } catch (e) { log = []; }
}
/* App-Liste: sofort aus dem Zwischenspeicher zeigen, im Hintergrund frisch laden */
const collator = new Intl.Collator('de', {sensitivity: 'base'});
function setApps(list) { apps = list || []; apps.sort((a, b) => collator.compare(a.l, b.l)); }
function loadApps() {
  setApps(LS.get('appCache', []));
  if (N) N.loadApps(); else setApps([]);
}
window.onApps = list => {
  setApps(list);
  try { localStorage.setItem('fs_appCache', JSON.stringify(list)); } catch (e) {}
  renderList(); if (view === 'log') renderLog();
};
const label = p => (apps.find(a => a.p === p) || {}).l || (p === '?' ? 'Unbekannte App' : p);
const fmtB = b => b < 1048576 ? Math.round(b / 1024) + ' KB' : b < 1073741824 ? (b / 1048576).toFixed(1).replace('.', ',') + ' MB' : (b / 1073741824).toFixed(2).replace('.', ',') + ' GB';
const midnight = () => { const d = new Date(); d.setHours(0, 0, 0, 0); return d.getTime(); };
const attempts = () => { const m = {}; log.forEach(e => m[e[1]] = (m[e[1]] || 0) + 1); return m; };

/* ---------- Funki ---------- */
const TIPS = [
  'Tipp auf einen App-Namen, dann öffne ich sie für dich.',
  'Gesperrte Apps haben weder WLAN noch Mobilfunk.',
  'Systemapps sind versteckt. In den Einstellungen holst du sie zurück.',
  'Die Kachel in den Schnelleinstellungen schaltet alles aus und an.',
  'Nach einem Neustart sperre ich von selbst weiter.',
  'Weniger Netz, mehr Ruhe.',
  'Im Sperrlog siehst du, wer trotzdem klopft.'
];
function renderHero(msg) {
  const n = blocked.size, today = log.filter(e => +e[0] >= midnight()).length;
  const f = $('#funki');
  f.classList.remove('happy', 'sleepy');
  if (!master) {
    f.classList.add('sleepy');
    $('#sayT').textContent = 'Pause';
    $('#sayS').textContent = 'Alle Apps dürfen gerade ins Netz.';
    $('#mouth').setAttribute('d', 'M55 75h10');
  } else if (!n) {
    $('#sayT').textContent = 'Alles frei';
    $('#sayS').textContent = 'Schalte rechts eine App aus.';
    $('#mouth').setAttribute('d', 'M51 74q9 6 18 0');
  } else {
    f.classList.add('happy');
    $('#sayT').textContent = n + (n === 1 ? ' App still' : ' Apps still');
    $('#sayS').textContent = today ? 'Heute ' + today + (today === 1 ? ' Versuch' : ' Versuche') + ' abgefangen.' : 'Kein WLAN, kein Mobilfunk.';
    $('#mouth').setAttribute('d', 'M49 72q11 10 22 0');
  }
  $('#masterBtn').classList.toggle('off', !master);
  $('#masterBtn').classList.toggle('live', master && n > 0);
  if (msg !== undefined) $('#bubble').textContent = msg;
}
$('#funki').addEventListener('click', () => {
  const f = $('#funki'); f.classList.remove('poke'); void f.getBoundingClientRect(); f.classList.add('poke');
  $('#bubble').textContent = TIPS[Math.floor(Math.random() * TIPS.length)];
});

/* ---------- App-Liste ---------- */
const STAR = '<svg viewBox="0 0 24 24"><path d="M12 3.6l2.6 5.3 5.8.8-4.2 4.1 1 5.8-5.2-2.8-5.2 2.8 1-5.8-4.2-4.1 5.8-.8z"/></svg>';
function renderList() {
  const at = attempts();
  const q = query.toLowerCase();
  const rows = apps.filter(a => {
    const b = blocked.has(a.p);
    if (a.s && !cfg.showSystem && !b) return false;
    if (filter === 'fav' && !favs.has(a.p)) return false;
    if (filter === 'blk' && !b) return false;
    if (filter === 'free' && b) return false;
    if (filter === 'data' && !usage[a.p]) return false;
    if (q && !a.l.toLowerCase().includes(q) && !a.p.toLowerCase().includes(q)) return false;
    return true;
  });
  const useSort = cfg.usageOn ? (filter === 'data' && cfg.sort === 'name' ? 'total' : cfg.sort) : 'name';
  const val = a => { const u = usage[a.p]; if (!u) return -1; return useSort === 'wifi' ? u[0] : useSort === 'mobile' ? u[1] : u[0] + u[1]; };
  if (useSort !== 'name') rows.sort((x, y) => val(y) - val(x) || collator.compare(x.l, y.l));
  $('#sortRow').hidden = !cfg.usageOn;
  $$('#sorts .chip').forEach(c => c.classList.toggle('on', c.dataset.s === useSort));
  if (!rows.length) {
    $('#sortRow').hidden = !cfg.usageOn;
    $('#list').innerHTML = '<div class="empty">' + (filter === 'fav' ? 'Noch keine Favoriten.<br>Tipp auf den Stern neben einer App – Favoriten erscheinen im Widget.' : filter === 'blk' ? 'Noch keine App gesperrt.' : filter === 'data' ? (cfg.usageOn ? 'Noch keine Verbrauchsdaten.' : 'Datenverbrauch ist in den Einstellungen ausgeschaltet.') : 'Keine App gefunden.') + '</div>';
    return;
  }
  const html = rows.map(a => {
    const b = blocked.has(a.p), u = cfg.usageOn && usage[a.p];
    const sub = [];
    if (u) {
      const w = 'WLAN ' + fmtB(u[0]), m = 'Mobil ' + fmtB(u[1]), t = 'Σ ' + fmtB(u[0] + u[1]);
      const hi = useSort === 'wifi' ? 0 : useSort === 'mobile' ? 1 : useSort === 'total' ? 2 : -1;
      sub.push([w, m, t].map((x, i) => i === hi ? '<i>' + x + '</i>' : x).join(' · '));
    }
    if (b && at[a.p]) sub.push('<b>' + at[a.p] + (at[a.p] === 1 ? ' Versuch' : ' Versuche') + ' abgefangen</b>');
    return `<div class="app${b ? ' blk' : ''}" data-p="${esc(a.p)}"><div class="l" data-open="1"><div class="n">${esc(a.l)}</div><div class="p">${sub.length ? sub.join(' · ') : esc(a.p)}</div></div>` +
      `<button class="star${favs.has(a.p) ? ' on' : ''}" data-star="1" aria-label="Favorit">${STAR}</button>` +
      `<label class="sw"><input type="checkbox" ${b ? 'checked' : ''}><span></span></label></div>`;
  }).join('');
  $('#list').innerHTML = html;
}
$('#list').addEventListener('click', e => {
  const row = e.target.closest('.app'); if (!row) return;
  if (e.target.closest('[data-star]')) {
    const p = row.dataset.p, on = !favs.has(p);
    if (on) favs.add(p); else favs.delete(p);
    N && N.setFav && N.setFav(p, on);
    e.target.closest('[data-star]').classList.toggle('on', on);
    if (filter === 'fav') renderList();
    return toast(on ? label(p) + ' ist jetzt Favorit' + (N && N.widgetCount && !N.widgetCount() ? ' – Widget unter Einstellungen' : '') : label(p) + ' ist kein Favorit mehr');
  }
  if (e.target.closest('[data-open]')) openApp(row.dataset.p);
});
$('#list').addEventListener('change', e => {
  const row = e.target.closest('.app'); if (!row) return;
  setBlock(row.dataset.p, e.target.checked);
});
function openApp(p) {
  if (!N) return toast('Öffnen geht nur auf dem Handy');
  if (!N.openApp(p)) toast('Diese App lässt sich nicht öffnen');
}
let pendingOpen = null;
function setBlock(p, on) {
  if (on && master) return vpnConsent(() => doBlock(p, on), () => { renderList(); renderHero('Ohne deine Zustimmung sperre ich nichts.'); });
  doBlock(p, on);
}
function doBlock(p, on) {
  if (on) blocked.add(p); else blocked.delete(p);
  const r = N ? N.setBlocked(p, on) : 'ok';
  if (r === 'vpn') { pendingOpen = on ? p : null; renderHero('Android fragt einmalig nach der VPN-Erlaubnis. Das VPN bleibt auf dem Handy.'); return; }
  afterBlock(on ? p : null, p, on);
}
function afterBlock(openP, p, on) {
  renderList();
  renderHero(on ? label(p) + ' hat jetzt kein Netz.' : label(p) + ' darf wieder ins Netz.');
  if (openP && cfg.openAfter && master) setTimeout(() => openApp(openP), 650);
}
window.onVpn = ok => {
  loadState();
  if (!ok) {
    if (pendingOpen) { blocked.delete(pendingOpen); N && N.setBlocked(pendingOpen, false); }
    renderList(); renderHero('Ohne die VPN-Erlaubnis kann ich nichts sperren.');
  } else if (pendingOpen) afterBlock(pendingOpen, pendingOpen, true);
  else { renderList(); renderHero(''); }
  pendingOpen = null; renderSettings();
};
$('#sorts').addEventListener('click', e => {
  const c = e.target.closest('[data-s]'); if (!c) return;
  cfg.sort = c.dataset.s; saveCfg(); renderList();
  $('#list').scrollIntoView && document.querySelector('#v-apps').scrollTo({top: $('#search').offsetTop - 80, behavior: 'smooth'});
});
$('#search').addEventListener('input', e => { query = e.target.value.trim(); renderList(); });
$('#filters').addEventListener('click', e => {
  const c = e.target.closest('[data-f]'); if (!c) return;
  filter = c.dataset.f; $$('#filters .chip').forEach(x => x.classList.toggle('on', x === c));
  if (filter === 'data' && !cfg.usageOn) { cfg.usageOn = true; saveCfg(); if (N && !N.usageAllowed()) { toast('Bitte „Nutzungszugriff“ für FunkStille erlauben'); N.openUsageAccess(); } }
  if (filter === 'data') refreshUsage();
  renderList();
});
function setMaster(on) {
  if (on && blocked.size) return vpnConsent(() => doMaster(on), () => { renderSettings(); renderHero('Ohne deine Zustimmung sperre ich nichts.'); });
  doMaster(on);
}
function doMaster(on) {
  master = on;
  const r = N ? N.setMaster(on) : 'ok';
  renderHero(on ? (r === 'vpn' ? 'Android fragt einmalig nach der VPN-Erlaubnis.' : 'Sperre ist wieder aktiv.') : 'Pause. Tipp oben rechts, um wieder zu sperren.');
  renderSettings();
}
$('#masterBtn').addEventListener('click', () => setMaster(!master));

/* ---------- Datenverbrauch ---------- */
let usageAt = 0;
function refreshUsage(force) {
  if (!N || !cfg.usageOn) return;
  if (!force && Date.now() - usageAt < 60000) return;
  if (!N.usageAllowed()) return;
  usageAt = Date.now();
  N.loadUsage();
}
window.onUsage = m => { usage = m || {}; LS.set('usageCache', usage); renderList(); };

/* ---------- Sperrlog ---------- */
function renderLog() {
  const today = log.filter(e => +e[0] >= midnight()).length;
  const apps7 = new Set(log.filter(e => +e[0] >= Date.now() - 7 * 864e5).map(e => e[1])).size;
  $('#logStats').innerHTML = `<div>${today}<small>heute abgefangen</small></div><div>${log.length}<small>insgesamt</small></div><div>${apps7}<small>Apps in 7 Tagen</small></div>`;
  if (!log.length) { $('#logList').innerHTML = '<div class="empty">Noch nichts abgefangen.<br>Sobald eine gesperrte App ins Netz will, steht es hier.</div>'; return; }
  let h = '', day = '';
  log.slice(0, 200).forEach(e => {
    const d = new Date(+e[0]);
    const ds = d.toDateString() === new Date().toDateString() ? 'Heute' : d.toLocaleDateString('de-DE', {weekday: 'long', day: 'numeric', month: 'long'});
    if (ds !== day) { day = ds; h += `<div class="logday">${ds}</div>`; }
    h += `<div class="lg"><div class="t">${d.toLocaleTimeString('de-DE', {hour: '2-digit', minute: '2-digit'})}</div><div><div class="a">${esc(label(e[1]))}</div><div class="d">→ ${esc(e[2])}</div></div></div>`;
  });
  $('#logList').innerHTML = h;
}

/* ---------- Navigation ---------- */
let view = 'apps';
function show(v) {
  if (v === 'fb') return openFeedback();
  view = v;
  $$('.view').forEach(x => x.classList.toggle('active', x.id === 'v-' + v));
  $$('#nav button').forEach(b => b.classList.toggle('on', b.dataset.v === v));
  if (v === 'log') { loadState(); renderLog(); }
  if (v === 'set') renderSettings();
  if (v === 'apps') { loadState(); renderList(); renderHero(); }
}
$('#nav').addEventListener('click', e => { const b = e.target.closest('[data-v]'); if (b) show(b.dataset.v); });

/* ---------- Einstellungen ---------- */
function sw(id, on) { return `<label class="sw"><input type="checkbox" data-set="${id}" ${on ? 'checked' : ''}><span></span></label>`; }
function row(l, s, right) { return `<div class="set"><div class="l">${l}${s ? '<small>' + s + '</small>' : ''}</div>${right}</div>`; }
function renderSettings() {
  const ua = N ? N.usageAllowed() : false;
  let h = '';
  h += '<div class="sec-t">Sperre</div>';
  h += row('Sperre aktiv', master ? blocked.size + (blocked.size === 1 ? ' App' : ' Apps') + ' ohne WLAN und Mobilfunk' : 'Pausiert – alle Apps dürfen ins Netz', sw('master', master));
  h += row('Nach dem Sperren App öffnen', 'Wechselt direkt zur gesperrten App', sw('openAfter', cfg.openAfter));
  h += row('Systemapps anzeigen', 'Standardmäßig ausgeblendet, damit nichts Wichtiges versehentlich gesperrt wird', sw('showSystem', cfg.showSystem));
  h += row('Alle Sperren aufheben', 'Gibt alle Apps wieder frei', '<button class="btn" data-act="unblockAll">Aufheben</button>');
  h += row('VPN-Einstellungen', 'Für „Durchgehend aktives VPN“ – dann sperrt FunkStille auch direkt nach dem Hochfahren', '<button class="btn" data-act="vpnSet">Öffnen</button>');
  const wc = N && N.widgetCount ? N.widgetCount() : 0;
  h += '<div class="sec-t">Widget</div>';
  h += row('Favoriten', favs.size ? favs.size + (favs.size === 1 ? ' App' : ' Apps') + ' mit Stern – nur diese zeigt das Widget' : 'Tipp in der App-Liste auf den Stern, um Apps fürs Widget auszuwählen', '<button class="btn" data-act="favs">Zeigen</button>');
  h += row('Widget auf den Startbildschirm', wc ? 'Ist ' + (wc === 1 ? 'einmal' : wc + '×') + ' platziert. Tipp auf eine App sperrt oder gibt sie frei.' : 'Favoriten mit einem Tipp sperren und freigeben, oben der Hauptschalter', '<button class="btn" data-act="pinWidget">' + (wc ? 'Noch eins' : 'Hinzufügen') + '</button>');
  h += '<div class="sec-t">Datenverbrauch</div>';
  h += row('Verbrauch pro App anzeigen', cfg.usageOn ? (ua ? 'WLAN und Mobil der letzten 30 Tage' : 'Nutzungszugriff fehlt noch') : 'WLAN und Mobil der letzten 30 Tage', sw('usageOn', cfg.usageOn));
  if (cfg.usageOn && !ua) {
    h += row('Nutzungszugriff erlauben', 'In der Liste „FunkStille“ antippen und „Zugriff auf Nutzungsdaten“ einschalten', '<button class="btn" data-act="usage">Erlauben</button>');
    h += row('Schalter dort grau?', 'Android schützt diese Einstellung bei manchen Installationen. App-Info öffnen → oben rechts ⋮ → „Eingeschränkte Einstellungen zulassen“, dann nochmal „Erlauben“.', '<button class="btn" data-act="appInfo">App-Info</button>');
  }
  h += '<div class="sec-t">Sperrlog</div>';
  h += row('Sperrlog leeren', log.length + ' Einträge – nur auf diesem Gerät', '<button class="btn" data-act="clearLog">Leeren</button>');
  h += '<div class="sec-t">Info &amp; Hilfe</div>';
  h += row('Neuigkeiten', 'Was sich in den letzten Versionen getan hat', '<button class="btn" data-act="news">Ansehen</button>');
  h += row('Einführung', 'Was FunkStille alles kann', '<button class="btn" data-act="intro">Ansehen</button>');
  h += row('Feedback', 'Lob, Fehler oder Wünsche teilen', '<button class="btn" data-act="fb">Senden</button>');
  h += row('Datenschutz', 'Kein Konto, kein Tracking, keine Datenweitergabe', '<button class="btn" data-act="priv">Lesen</button>');
  h += `<div class="foot">FunkStille ${VER}<br>${N ? esc(N.deviceInfo()) : ''}</div>`;
  $('#settings').innerHTML = h;
}
$('#settings').addEventListener('change', e => {
  const k = e.target.dataset.set; if (!k) return;
  const v = e.target.checked;
  if (k === 'master') return setMaster(v);
  cfg[k] = v; saveCfg();
  if (k === 'usageOn' && v) { if (N && !N.usageAllowed()) { toast('Bitte „Nutzungszugriff“ für FunkStille erlauben'); N.openUsageAccess(); } else refreshUsage(true); }
  if (k === 'usageOn' && !v) usage = {};
  renderSettings(); renderList();
});
$('#settings').addEventListener('click', e => {
  const b = e.target.closest('[data-act]'); if (!b) return;
  switch (b.dataset.act) {
    case 'unblockAll':
      if (!blocked.size) return toast('Es ist nichts gesperrt');
      [...blocked].forEach(p => N && N.setBlocked(p, false)); blocked.clear();
      renderSettings(); renderList(); renderHero('Alle Apps sind wieder frei.'); return toast('Alle Sperren aufgehoben');
    case 'vpnSet': return N && N.vpnSettings();
    case 'favs':
      filter = 'fav'; $$('#filters .chip').forEach(x => x.classList.toggle('on', x.dataset.f === 'fav')); return show('apps');
    case 'pinWidget':
      if (!N || !N.pinWidget || !N.pinWidget()) return openSheet('Widget hinzufügen', '<p>Lange auf eine freie Stelle des Startbildschirms drücken → „Widgets“ → „FunkStille“ suchen und auf den Startbildschirm ziehen.</p>');
      return toast('Bestätige das Widget auf dem Startbildschirm');
    case 'usage': return N && N.openUsageAccess();
    case 'appInfo': return N && N.openAppInfo();
    case 'clearLog': N && N.clearLog(); log = []; renderSettings(); renderLog(); return toast('Sperrlog geleert');
    case 'news': return openNews(NEWS.slice(0, 6), 'Neuigkeiten');
    case 'intro': return openNews(INTRO, 'Einführung');
    case 'fb': return openFeedback();
    case 'priv': return openSheet('Datenschutz', PRIVACY);
  }
});
function openSheet(t, html) { $('#sheetTitle').textContent = t; $('#sheetBody').innerHTML = html; $('#sheet').hidden = false; }
let sheetCancel = null;
function closeSheet() { $('#sheet').hidden = true; const c = sheetCancel; sheetCancel = null; if (c) c(); }
$('#sheetClose').addEventListener('click', closeSheet);
$('#sheet').addEventListener('click', e => { if (e.target.id === 'sheet') closeSheet(); });
/* Hinweis und Zustimmung, bevor Android nach der VPN-Erlaubnis fragt (Vorgabe von Google Play) */
function vpnConsent(go, cancel) {
  if (!N || !N.vpnMissing()) return go();
  openSheet('FunkStille nutzt ein VPN', '<div class="ds"><ul><li>Das VPN läuft nur auf deinem Handy, ohne Server. Es dient allein dazu, die von dir gewählten Apps zu sperren.</li><li>Datenpakete gesperrter Apps werden verworfen und nicht weitergeleitet. Alle anderen Apps bleiben unberührt.</li><li>Für das Sperrlog merkt sich FunkStille App, Uhrzeit und Zieladresse gesperrter Versuche. Das bleibt auf dem Gerät und lässt sich jederzeit leeren.</li></ul></div><button class="btn solid wide" id="vpnOk">Einverstanden</button>');
  sheetCancel = cancel;
  $('#vpnOk').addEventListener('click', () => { sheetCancel = null; closeSheet(); go(); });
}
const PRIVACY = '<div class="ds"><h4>Kurz gesagt</h4><ul><li>Kein Konto, keine Werbung, kein Tracking.</li><li>Das VPN läuft nur auf deinem Handy. Es leitet nichts weiter – die Pakete gesperrter Apps werden einfach verworfen.</li><li>Das Sperrlog merkt sich, welche gesperrte App wann welche Adresse erreichen wollte. Es bleibt wie alle Einstellungen auf dem Gerät.</li></ul><h4>Was ins Internet geht</h4><ul><li>FunkStille selbst sendet nichts. Updates kommen über Google Play.</li><li>Feedback nur, wenn du es selbst über das Teilen-Menü verschickst.</li></ul><h4>Berechtigungen</h4><ul><li>VPN: für die Sperre.</li><li>Nutzungszugriff (optional): für den Datenverbrauch.</li><li>Benachrichtigungen (optional): Hinweis, solange die Sperre läuft.</li><li>Start nach Neustart: damit die Sperre weiterläuft.</li></ul></div>';

/* ---------- Einführung & Neuigkeiten (Vollbild beim Öffnen) ---------- */
const ART = {
  ring: '<svg viewBox="0 0 120 120"><path d="M96 38.4A42 42 0 1 1 81.6 24" stroke-width="1.6"/><circle class="m wave" cx="89.7" cy="30.3" r="9"/><circle class="fa pulse" cx="89.7" cy="30.3" r="3.4"/><path class="m" d="M46 62l28 0" stroke-width="1"/></svg>',
  block: '<svg viewBox="0 0 200 200"><rect x="62" y="28" width="76" height="144" rx="14"/><path class="m" d="M86 40h28"/><path d="M80 80q20-20 40 0M88 92q12-11 24 0" class="m"/><circle class="ft" cx="100" cy="104" r="3"/><path class="a" d="M78 70l44 44" stroke-width="2"/><rect x="78" y="134" width="44" height="22" rx="11"/><circle class="ft" cx="110" cy="145" r="7"/></svg>',
  list: '<svg viewBox="0 0 200 200"><path class="m" d="M40 60h80M40 100h80M40 140h80"/><rect x="138" y="50" width="32" height="20" rx="10"/><circle class="fm" cx="148" cy="60" r="6"/><rect x="138" y="90" width="32" height="20" rx="10" class="a"/><circle class="fa" cx="160" cy="100" r="6"/><rect x="138" y="130" width="32" height="20" rx="10"/><circle class="fm" cx="148" cy="140" r="6"/><g class="float"><path d="M70 172l12-12 12 12" class="m"/></g></svg>',
  open: '<svg viewBox="0 0 200 200"><rect x="34" y="40" width="64" height="120" rx="12"/><rect x="118" y="40" width="64" height="120" rx="12"/><g class="float"><path class="a" d="M86 100h44M118 88l12 12-12 12" stroke-width="1.8"/></g><circle class="fa" cx="66" cy="76" r="4"/><path class="m" d="M134 70h32M134 84h20"/></svg>',
  log: '<svg viewBox="0 0 200 200"><rect x="48" y="30" width="104" height="140" rx="14"/><path class="m" d="M66 62h20M66 92h20M66 122h20"/><path d="M96 62h40M96 92h30M96 122h36"/><circle class="fa pulse" cx="146" cy="36" r="6"/><path class="m" d="M66 150h68"/></svg>',
  data: '<svg viewBox="0 0 200 200"><path class="m" d="M36 160h128"/><rect x="50" y="110" width="18" height="50" rx="3"/><rect x="82" y="80" width="18" height="80" rx="3"/><rect x="114" y="54" width="18" height="106" rx="3" class="a"/><rect x="146" y="126" width="18" height="34" rx="3"/><g class="float"><path class="m" d="M48 44q8-8 16 0M44 36q12-12 24 0"/></g></svg>',
  tile: '<svg viewBox="0 0 200 200"><rect x="30" y="56" width="140" height="88" rx="18"/><rect x="48" y="74" width="52" height="52" rx="26" class="a"/><path class="a" d="M74 88v12M66 93a10 10 0 1 0 16 0"/><path class="m" d="M114 90h38M114 108h24"/></svg>',
  funki: '<svg viewBox="0 0 120 120"><g class="float"><path d="M96 38.4A42 42 0 1 1 81.6 24" stroke-width="2.2"/><circle class="fa pulse" cx="89.7" cy="30.3" r="4.5"/><path d="M40 58q6-8 12 0M68 58q6-8 12 0" stroke-width="1.8"/><path d="M49 72q11 10 22 0" stroke-width="1.8"/></g></svg>',
  feedback: '<svg viewBox="0 0 200 200"><path d="M46 52h108a14 14 0 0 1 14 14v52a14 14 0 0 1-14 14H96l-30 24v-24H46a14 14 0 0 1-14-14V66a14 14 0 0 1 14-14z"/><path class="m" d="M60 80h80M60 98h52"/><circle class="fa pulse" cx="150" cy="58" r="6"/></svg>',
  update: '<svg viewBox="0 0 200 200"><path d="M150 100a50 50 0 1 1-14.6-35.4"/><path d="M150 46v22h-22"/><g class="float"><path class="a" d="M100 78v40M86 104l14 14 14-14" stroke-width="1.8"/></g></svg>',
  widget: '<svg viewBox="0 0 200 200"><rect x="30" y="40" width="140" height="120" rx="20"/><path class="m" d="M48 64h50"/><circle cx="150" cy="62" r="8"/><path class="m" d="M48 92h70M48 118h60M48 144h66"/><rect x="132" y="85" width="24" height="14" rx="7" class="a"/><circle class="fa" cx="149" cy="92" r="4"/><rect x="132" y="111" width="24" height="14" rx="7"/><circle class="fm" cx="139" cy="118" r="4"/><g class="pulse"><path class="fa" d="M40 26l2.6 5.3 5.8.8-4.2 4.1 1 5.8-5.2-2.8-5.2 2.8 1-5.8-4.2-4.1 5.8-.8z"/></g></svg>',
  nav: '<svg viewBox="0 0 200 200"><rect x="28" y="40" width="144" height="120" rx="16"/><path class="m" d="M28 132h144"/><path class="m" d="M48 146h20M86 146h28M132 146h24"/><circle class="fa pulse" cx="144" cy="154" r="2.5"/><path class="m" d="M48 64h70M48 82h50"/></svg>'
};
const INTRO = [
  {art: 'ring', t: 'Willkommen bei FunkStille', p: 'Hier nimmst du einzelnen Apps das Internet weg – WLAN und Mobilfunk gleichzeitig. Alle anderen Apps laufen ganz normal weiter.'},
  {art: 'block', t: 'So funktioniert die Sperre', p: 'FunkStille baut ein kleines VPN nur auf deinem Handy. Gesperrte Apps landen darin und kommen nicht mehr raus. Nichts wird weitergeleitet, kein Root nötig.'},
  {art: 'list', t: 'Schalter rechts = still', p: 'In der Liste schaltest du jede App einzeln aus. Systemapps sind ausgeblendet, damit nichts Wichtiges versehentlich gesperrt wird.'},
  {art: 'open', t: 'Direkt zur App', p: 'Nach dem Sperren öffnet FunkStille die App sofort. Ein Tipp auf den Namen öffnet sie jederzeit. Abschaltbar unter Einstellungen.'},
  {art: 'log', t: 'Sperrlog', p: 'Will eine gesperrte App trotzdem ins Netz, steht es im Sperrlog – mit Uhrzeit und Ziel. Funki zählt die Versuche des Tages.'},
  {art: 'data', t: 'Datenverbrauch', p: 'Auf Wunsch siehst du bei jeder App, wie viel WLAN und Mobilfunk sie in 30 Tagen gebraucht hat. Einschalten unter Einstellungen.'},
  {art: 'tile', t: 'Kachel & Hauptschalter', p: 'Oben rechts oder in den Schnelleinstellungen pausierst du alle Sperren mit einem Tipp. Nach einem Neustart sperrt FunkStille von selbst weiter.'},
  {art: 'widget', t: 'Widget mit Favoriten', p: 'Markiere deine wichtigsten Apps mit dem Stern. Das Widget auf dem Startbildschirm zeigt nur diese – ein Tipp sperrt oder gibt sie frei.'},
  {art: 'funki', t: 'Das ist Funki', p: 'Funki zeigt dir, wie ruhig dein Handy ist: fröhlich, wenn Apps still sind, verschlafen in der Pause. Tipp ihn an für einen Hinweis.'},
  {art: 'feedback', t: 'Feedback & Updates', p: 'Unten in der Leiste: Feedback mit Vorauswahl und Einstellungen. Neue Versionen kommen über den Play Store.'}
];
const NEWS = [
  {v: '1.8', art: 'open', t: 'Freigeben wirkt sofort', p: 'Gibst du die letzte gesperrte App frei oder schaltest auf Pause, endet die Sperre jetzt sofort. Bisher konnten Apps ohne Netz bleiben.'},
  {v: '1.7', art: 'update', t: 'Jetzt über Google Play', p: 'Updates kommen ab sofort aus dem Play Store. Dafür braucht FunkStille weniger Berechtigungen.'},
  {v: '1.7', art: 'list', t: 'Nur noch Apps mit Symbol', p: 'Die Liste zeigt alle Apps, die du auch öffnen kannst. Reine Systemdienste ohne Symbol tauchen nicht mehr auf.'},
  {v: '1.6', art: 'widget', t: 'Widget für den Startbildschirm', p: 'Markiere Apps mit dem Stern als Favorit. Das neue Widget zeigt nur deine Favoriten – ein Tipp sperrt oder gibt sie frei, oben sitzt der Hauptschalter. Hinzufügen unter Einstellungen → Widget.'},
  {v: '1.5', art: 'update', t: 'Startet deutlich schneller', p: 'Die App-Liste lädt jetzt im Hintergrund und erscheint sofort aus dem Zwischenspeicher. Der Datenverbrauch wird mit zwei statt hunderten Abfragen ermittelt, der Start ist kürzer.'},
  {v: '1.4', art: 'data', t: 'Nach Verbrauch sortieren', p: 'Ist der Datenverbrauch an, sortierst du die App-Liste nach Name, Gesamt, WLAN oder Mobil – die größten Datenfresser stehen oben.'},
  {v: '1.3', art: 'data', t: 'Schalter repariert', p: 'Alle Schalter in den Einstellungen reagieren wieder – auch „Verbrauch pro App anzeigen“. Ist der Nutzungszugriff gesperrt, zeigt FunkStille jetzt, wie du ihn freigibst.'},
  {v: '1.2', art: 'nav', t: 'Neuer Aufbau', p: 'FunkStille sieht jetzt aus wie WetterWerk, Tourwerk und MuskelWerk: unten Apps, Sperrlog, Feedback und Einstellungen.'},
  {v: '1.2', art: 'ring', t: 'Ein ruhiger Start', p: 'Beim Öffnen zeichnet sich der Ring, der Punkt leuchtet auf und die Funkwellen verklingen.'},
  {v: '1.2', art: 'feedback', t: 'Feedback in Sekunden', p: 'Art, Bereich und Bewertung antippen, auf Wunsch ein Satz dazu – und über das Teilen-Menü verschicken.'},
  {v: '1.2', art: 'update', t: 'Updates wie gewohnt', p: 'Bei jedem Öffnen sucht FunkStille nach neuen Versionen. Mit „Über anderen Apps einblenden“ startet sie danach von selbst neu.'},
  {v: '1.1', art: 'log', t: 'Sperrlog', p: 'Zeigt, welche gesperrte App ins Netz wollte – mit Uhrzeit und Ziel.'},
  {v: '1.1', art: 'data', t: 'Datenverbrauch', p: 'WLAN und Mobil pro App für die letzten 30 Tage.'},
  {v: '1.0', art: 'block', t: 'FunkStille ist da', p: 'Einzelnen Apps das Internet sperren – WLAN und Mobilfunk gleichzeitig.'}
];
const vNum = v => String(v || '0').split('.').reduce((a, x, i) => a + (+x || 0) / Math.pow(100, i), 0);
let newsIdx = 0, newsList = [];
function maybeShowNews() {
  const seen = LS.get('newsSeen', null);
  LS.set('newsSeen', VER);
  if (!seen) {
    const neu = NEWS.filter(n => n.v === VER);
    return openNews(INTRO.concat(neu.length ? [{art: neu[0].art === 'nav' ? 'nav' : 'ring', t: 'Neu in ' + VER, p: neu.map(n => n.t).join(' · ')}] : []), 'Willkommen · Version ' + VER);
  }
  if (seen === VER) return;
  const list = NEWS.filter(n => vNum(n.v) > vNum(seen) && vNum(n.v) <= vNum(VER));
  if (list.length) openNews(list, 'Neu seit Version ' + seen);
}
function openNews(list, kicker) {
  newsList = list; newsIdx = 0;
  $('#newsKicker').textContent = kicker || 'Neuigkeiten';
  $('#newsTrack').innerHTML = list.map(n => `<div class="slide"><div class="art">${ART[n.art] || ''}</div><div class="tag">${n.v ? 'Version ' + n.v : 'FunkStille'}</div><h3>${n.t}</h3><p>${n.p}</p></div>`).join('');
  $('#newsDots').innerHTML = list.map((_, i) => `<i class="${i ? '' : 'on'}"></i>`).join('');
  $('#news').hidden = false; $('#newsTrack').scrollLeft = 0; newsMark(0);
}
function newsMark(i) {
  newsIdx = i;
  $$('#newsDots i').forEach((d, k) => d.classList.toggle('on', k === i));
  $$('#newsTrack .slide').forEach((d, k) => d.classList.toggle('vis', k === i));
  $('#newsNext').textContent = i === newsList.length - 1 ? 'Los geht’s' : 'Weiter';
}
function closeNews() { $('#news').hidden = true; }
$('#newsTrack').addEventListener('scroll', e => { const t = e.target, i = Math.round(t.scrollLeft / t.clientWidth); if (i !== newsIdx) newsMark(i); });
$('#newsNext').addEventListener('click', () => {
  if (newsIdx >= newsList.length - 1) return closeNews();
  const t = $('#newsTrack'); t.scrollTo({left: (newsIdx + 1) * t.clientWidth, behavior: 'smooth'}); newsMark(newsIdx + 1);
});
$('#newsClose').addEventListener('click', closeNews);

/* ---------- Feedback ---------- */
const FB = {
  type: ['Lob', 'Fehler', 'Idee / Wunsch', 'Frage'],
  area: ['Sperre', 'App-Liste', 'Direkt öffnen', 'Sperrlog', 'Datenverbrauch', 'Kachel', 'Funki', 'Design', 'Sonstiges'],
  quick: ['Sperre wirkt nicht', 'App hat trotzdem Internet', 'Andere Apps haben kein Netz mehr', 'App öffnet sich nicht', 'Sperrlog bleibt leer', 'Verbrauch fehlt', 'Akku wird stärker belastet', 'Gefällt mir sehr']
};
const fbSel = {type: 'Lob', area: new Set(), quick: new Set(), rate: 0};
function fbRender() {
  $('#fbType').innerHTML = FB.type.map(t => `<button class="chip ${fbSel.type === t ? 'on' : ''}" data-fbt="${t}">${t}</button>`).join('');
  $('#fbArea').innerHTML = FB.area.map(t => `<button class="chip ${fbSel.area.has(t) ? 'on' : ''}" data-fba="${t}">${t}</button>`).join('');
  $('#fbQuick').innerHTML = FB.quick.map(t => `<button class="chip ${fbSel.quick.has(t) ? 'on' : ''}" data-fbq="${t}">${t}</button>`).join('');
  const words = ['', 'geht so', 'okay', 'gut', 'sehr gut', 'großartig'];
  $('#fbRate').innerHTML = [1, 2, 3, 4, 5].map(i => `<button class="${i <= fbSel.rate ? 'on' : ''}" data-fbr="${i}" aria-label="${i} von 5"></button>`).join('') + `<span>${fbSel.rate ? fbSel.rate + ' / 5 · ' + words[fbSel.rate] : 'antippen'}</span>`;
}
const devInfo = () => { try { return N ? N.deviceInfo() : navigator.userAgent; } catch (e) { return ''; } };
function openFeedback() { fbRender(); $('#fbDevInfo').textContent = 'FunkStille ' + VER + ' · ' + devInfo(); $('#fb').hidden = false; }
function closeFeedback() { $('#fb').hidden = true; }
function fbCompose() {
  const L = ['FunkStille ' + VER + ' – Feedback', '', 'Art: ' + fbSel.type];
  if (fbSel.area.size) L.push('Bereich: ' + [...fbSel.area].join(', '));
  if (fbSel.rate) L.push('Bewertung: ' + '●'.repeat(fbSel.rate) + '○'.repeat(5 - fbSel.rate) + ' (' + fbSel.rate + '/5)');
  if (fbSel.quick.size) L.push('', ...[...fbSel.quick].map(q => '• ' + q));
  const txt = $('#fbText').value.trim(); if (txt) L.push('', txt);
  if ($('#fbDev').checked) {
    L.push('', '—', 'App: FunkStille ' + VER, 'Gerät: ' + devInfo(),
      'Sperre: ' + (master ? 'aktiv' : 'pausiert') + ' · ' + blocked.size + ' gesperrte Apps · Sperrlog ' + log.length + ' Einträge');
  }
  return L.join('\n');
}
$('#fb').addEventListener('click', e => {
  if (e.target.id === 'fb') return closeFeedback();
  const b = e.target.closest('[data-fbt],[data-fba],[data-fbq],[data-fbr]'); if (!b) return;
  if (b.dataset.fbt) fbSel.type = b.dataset.fbt;
  const tog = (set, v) => set.has(v) ? set.delete(v) : set.add(v);
  if (b.dataset.fba) tog(fbSel.area, b.dataset.fba);
  if (b.dataset.fbq) tog(fbSel.quick, b.dataset.fbq);
  if (b.dataset.fbr) fbSel.rate = +b.dataset.fbr === fbSel.rate ? 0 : +b.dataset.fbr;
  fbRender();
});
$('#fbClose').addEventListener('click', closeFeedback);
$('#fbSend').addEventListener('click', () => {
  const text = fbCompose();
  if (N) N.share('FunkStille ' + VER + ' – Feedback', text);
  else { try { navigator.clipboard.writeText(text); toast('In die Zwischenablage kopiert'); } catch (e) {} }
  closeFeedback(); $('#fbText').value = ''; fbSel.area.clear(); fbSel.quick.clear(); fbSel.rate = 0;
});

/* ---------- Zurück-Taste ---------- */
window.onBack = () => {
  for (const id of ['#fb', '#sheet', '#news']) if (!$(id).hidden) { if (id === '#sheet') closeSheet(); else $(id).hidden = true; return true; }
  if (view !== 'apps') { show('apps'); return true; }
  return false;
};
window.onResume = () => {
  loadState(); renderHero(); renderList();
  if (view === 'set') renderSettings();
  if (view === 'log') renderLog();
  if (cfg.usageOn && N && N.usageAllowed() && !Object.keys(usage).length) toast('Datenverbrauch wird geladen');
  refreshUsage();
};

/* ---------- Start ---------- */
loadState(); if (cfg.usageOn) usage = LS.get('usageCache', {}); loadApps(); renderHero(''); renderList();
setTimeout(() => refreshUsage(true), 1200);
(() => {
  const sp = $('#splash'); if (!sp) return;
  const hide = () => { sp.classList.add('out'); setTimeout(() => { sp.remove(); maybeShowNews(); }, 300); };
  setTimeout(hide, 1150);
  sp.addEventListener('click', hide, {once: true});
})();
setTimeout(() => { if (N && !N.notifAllowed()) N.requestNotif(); }, 3500);
