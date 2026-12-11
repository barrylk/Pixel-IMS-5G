const CSS = `
:root{color-scheme:light;--page:#f9f9f9;--card:#fff;--ink:#191919;--ink2:#666;--grid:#e7e7e7;--track:#efefef;--yes:#257de0;--no:#f47230;--donate:#00b894;--bad:#b3261e}
@media (prefers-color-scheme:dark){:root{color-scheme:dark;--page:#0b0b0b;--card:#191919;--ink:#efefef;--ink2:#9c9c9c;--grid:#303030;--track:#2a2a2a;--yes:#338ced;--no:#e76624;--donate:#00a888;--bad:#f28b82}}
*{box-sizing:border-box;margin:0}body{background:var(--page);color:var(--ink);font:15px/1.5 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;padding:24px 16px 48px}
main{max-width:1040px;margin:0 auto}header{display:flex;flex-wrap:wrap;gap:8px 16px;align-items:center;justify-content:space-between;margin-bottom:20px}
h1{font-size:22px;letter-spacing:-.01em}h2{font-size:15px;font-weight:600;margin-bottom:2px}.muted{color:var(--ink2);font-size:13px}
button{font:inherit;font-weight:600;color:var(--ink);background:var(--card);border:1px solid var(--grid);border-radius:999px;padding:7px 16px;cursor:pointer}button:hover{border-color:var(--ink2)}
:focus-visible{outline:2px solid var(--yes);outline-offset:2px}
.tiles,.grid{display:grid;gap:14px;margin-bottom:14px}.tiles{grid-template-columns:repeat(auto-fit,minmax(200px,1fr))}.grid{grid-template-columns:repeat(auto-fit,minmax(min(100%,440px),1fr));align-items:start}
.card{background:var(--card);border:1px solid var(--grid);border-radius:16px;padding:18px}.big{font-size:34px;font-weight:650;letter-spacing:-.02em;line-height:1.2}
.legend{display:flex;flex-wrap:wrap;gap:4px 16px;margin:10px 0 12px;font-size:13px;color:var(--ink2)}.legend i{display:inline-block;width:10px;height:10px;border-radius:3px;margin-right:6px}
.split{display:flex;gap:2px;height:22px;margin:14px 0 10px}.split div,.bar div{border-radius:4px;min-width:3px}
.row{display:grid;grid-template-columns:minmax(96px,34%) 1fr 46px;gap:10px;align-items:center;padding:5px 0;border-radius:6px}.row:hover .bar div,.row:focus .bar div{filter:brightness(1.12)}
.row span:first-child{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.row span:last-child{text-align:right;font-variant-numeric:tabular-nums}.bar{display:flex;gap:2px;height:12px}
.answers{display:grid;grid-template-columns:auto 1fr auto auto;gap:6px 12px;font-variant-numeric:tabular-nums}.answers i{width:10px;height:10px;border-radius:3px;align-self:center}
.yes{background:var(--yes)}.no{background:var(--no)}.donate{background:var(--donate)}
#tip{position:fixed;pointer-events:none;background:var(--ink);color:var(--page);border-radius:8px;padding:7px 10px;font-size:13px;opacity:0;z-index:9;max-width:240px}#tip b{display:block}
svg{display:block;width:100%;height:auto;margin-top:8px}svg text{fill:var(--ink2);font-size:12px}
.error{color:var(--bad)}.login{max-width:340px;margin:14vh auto 0}.login form{display:grid;gap:12px;margin-top:14px}
input{font:inherit;width:100%;padding:10px 12px;border:1px solid var(--grid);border-radius:10px;background:var(--page);color:var(--ink)}.login button{background:var(--yes);color:#fff;border-color:transparent;padding:10px}
`;

const shell = (nonce, title, body) => `<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex"><title>${title}</title><style nonce="${nonce}">${CSS}</style></head><body>${body}</body></html>`;

export const loginPage = (nonce, error = '') => shell(nonce, 'Sign in', `<main class="login"><div class="card"><h1>Pixel IMS 5G stats</h1><p class="muted">Private page</p>
<form method="post" action="/stats/login"><input type="password" name="password" aria-label="Password" placeholder="Password" autocomplete="current-password" required autofocus><button>Sign in</button></form>${error ? `<p class="error" role="alert">${error}</p>` : ''}</div></main>`);

export const statsPage = (nonce) => shell(nonce, 'Pixel IMS 5G stats', `<main>
<header><div><h1>Pixel IMS 5G stats</h1><p class="muted" id="when">Loading…</p></div><form method="post" action="/stats/logout"><button type="button" id="reload">Refresh</button> <button>Sign out</button></form></header>
<div id="app"></div></main><div id="tip" role="status"></div><script nonce="${nonce}">(${client})()</script>`);

/** Runs in the browser. Everything from the server goes in as text, never as HTML. */
function client() {
  const NAMES = {yes: 'Yes, $2.99 is fine', no: 'No, keep it free', donate: 'Free, with donations'};
  const KEYS = Object.keys(NAMES);
  const $ = (id) => document.getElementById(id);
  const fmt = (n) => n.toLocaleString('en-US');
  const pct = (n, total) => (total ? Math.round((n / total) * 100) : 0) + '%';
  function el(tag, props = {}, ...children) {
    const node = document.createElement(tag);
    for (const [key, value] of Object.entries(props)) key in node ? (node[key] = value) : node.setAttribute(key, value);
    node.append(...children.filter((c) => c != null));
    return node;
  }
  const card = (title, note, ...content) => el('section', {className: 'card'}, el('h2', {textContent: title}), note ? el('p', {className: 'muted', textContent: note}) : null, ...content);
  const tile = (title, value, note) => el('section', {className: 'card'}, el('p', {className: 'muted', textContent: title}), el('p', {className: 'big', textContent: value}), el('p', {className: 'muted', textContent: note}));
  const empty = (text) => el('p', {className: 'muted', textContent: text, style: 'padding:18px 0'});

  function tip(target, lead, lines) {
    const show = (x, y) => {
      const t = $('tip');
      t.replaceChildren(el('b', {textContent: lead}), ...lines.map((l) => el('span', {textContent: l, style: 'display:block'})));
      t.style.opacity = 1;
      t.style.left = Math.max(8, Math.min(x + 14, innerWidth - t.offsetWidth - 8)) + 'px';
      t.style.top = Math.max(8, y - t.offsetHeight - 12) + 'px';
    };
    const hide = () => ($('tip').style.opacity = 0);
    target.addEventListener('pointermove', (e) => show(e.clientX, e.clientY));
    target.addEventListener('pointerleave', hide);
    target.addEventListener('focus', () => { const r = target.getBoundingClientRect(); show(r.left, r.top); });
    target.addEventListener('blur', hide);
  }
  const legend = () => el('div', {className: 'legend'}, ...KEYS.map((k) => el('span', {}, el('i', {className: k}), NAMES[k])));

  function groups(rows) {
    const map = new Map();
    for (const {name, choice, n} of rows) {
      const g = map.get(name) ?? {name, total: 0, yes: 0, no: 0, donate: 0};
      g[choice] += n; g.total += n; map.set(name, g);
    }
    return [...map.values()].sort((a, b) => b.total - a.total);
  }
  function voteBars(rows) {
    const all = groups(rows);
    if (!all.length) return [empty('No votes yet.')];
    const top = Math.max(...all.map((g) => g.total));
    return [legend(), ...all.map((g) => {
      const bar = el('div', {className: 'bar', style: `width:${(g.total / top) * 100}%`}, ...KEYS.filter((k) => g[k]).map((k) => el('div', {className: k, style: `flex:${g[k]}`})));
      const row = el('div', {className: 'row', tabIndex: 0}, el('span', {textContent: g.name}), bar, el('span', {textContent: fmt(g.total)}));
      tip(row, `${g.name}: ${fmt(g.total)}`, KEYS.map((k) => `${fmt(g[k])} · ${NAMES[k]}`));
      return row;
    })];
  }
  function releaseBars(releases) {
    if (!releases.length) return [empty('GitHub has not been read yet. Refresh in a minute.')];
    const top = Math.max(...releases.map((r) => r.total), 1);
    return releases.map((r) => {
      const row = el('div', {className: 'row', tabIndex: 0}, el('span', {textContent: r.tag}), el('div', {className: 'bar'}, el('div', {className: 'yes', style: `width:${(r.total / top) * 100}%`})), el('span', {textContent: fmt(r.total)}));
      tip(row, `${fmt(r.total)} downloads`, [r.tag, 'Released ' + r.published.slice(0, 10)]);
      return row;
    });
  }
  function line(points, unit) {
    if (points.length < 2) return empty(points.length ? `${fmt(points[0].n)} ${unit} so far. The chart starts tomorrow, when there are two days to compare.` : 'Nothing to show yet.');
    const W = 460, H = 190, L = 48, R = 14, T = 12, B = 26, NS = 'http://www.w3.org/2000/svg';
    const s = (tag, attrs, text) => { const n = document.createElementNS(NS, tag); for (const k in attrs) n.setAttribute(k, attrs[k]); if (text != null) n.textContent = text; return n; };
    const lo = Math.min(...points.map((p) => p.n)), hi = Math.max(...points.map((p) => p.n)), base = unit === 'votes' ? 0 : lo, span = Math.max(hi - base, 1);
    const x = (i) => L + (i / (points.length - 1)) * (W - L - R), y = (v) => T + (1 - (v - base) / span) * (H - T - B);
    const svg = s('svg', {viewBox: `0 0 ${W} ${H}`, role: 'img', 'aria-label': `${unit} per day, latest ${points.at(-1).n}`});
    for (const v of [...new Set([base, Math.round(base + span / 2), base + span])]) svg.append(s('line', {x1: L, x2: W - R, y1: y(v), y2: y(v), stroke: 'var(--grid)'}), s('text', {x: L - 8, y: y(v) + 4, 'text-anchor': 'end'}, fmt(v)));
    svg.append(s('text', {x: L, y: H - 6}, points[0].day.slice(5)), s('text', {x: W - R, y: H - 6, 'text-anchor': 'end'}, points.at(-1).day.slice(5)));
    svg.append(s('polyline', {points: points.map((p, i) => `${x(i)},${y(p.n)}`).join(' '), fill: 'none', stroke: 'var(--yes)', 'stroke-width': 2, 'stroke-linejoin': 'round'}));
    const hair = s('line', {y1: T, y2: H - B, stroke: 'var(--ink2)', opacity: 0}), dot = s('circle', {r: 5, fill: 'var(--yes)', stroke: 'var(--card)', 'stroke-width': 2, cx: x(points.length - 1), cy: y(points.at(-1).n)});
    svg.append(hair, dot);
    svg.addEventListener('pointermove', (e) => {
      const box = svg.getBoundingClientRect(), i = Math.max(0, Math.min(points.length - 1, Math.round((((e.clientX - box.left) / box.width) * W - L) / (W - L - R) * (points.length - 1)))), p = points[i];
      hair.setAttribute('x1', x(i)); hair.setAttribute('x2', x(i)); hair.setAttribute('opacity', 0.5); dot.setAttribute('cx', x(i)); dot.setAttribute('cy', y(p.n));
      const t = $('tip'); t.replaceChildren(el('b', {textContent: `${fmt(p.n)} ${unit}`}), document.createTextNode(p.day)); t.style.opacity = 1; t.style.left = Math.min(e.clientX + 14, innerWidth - t.offsetWidth - 8) + 'px'; t.style.top = e.clientY - 48 + 'px';
    });
    svg.addEventListener('pointerleave', () => { hair.setAttribute('opacity', 0); $('tip').style.opacity = 0; });
    return svg;
  }
  async function load() {
    $('app').style.opacity = 0.5;
    const response = await fetch('/stats/data');
    if (response.status === 401) return location.reload();
    if (!response.ok) throw new Error('HTTP ' + response.status);
    const d = await response.json();
    const count = Object.fromEntries(KEYS.map((k) => [k, d.choices.find((c) => c.choice === k)?.n ?? 0]));
    const votes = KEYS.reduce((sum, k) => sum + count[k], 0), downloads = d.releases.reduce((sum, r) => sum + r.total, 0), today = new Date().toISOString().slice(0, 10);
    let running = 0;
    const cumulative = d.days.map(({day, n}) => ({day, n: (running += n)}));
    const split = el('div', {className: 'split', role: 'img', 'aria-label': KEYS.map((k) => `${NAMES[k]}: ${pct(count[k], votes)}`).join(', ')}, ...KEYS.filter((k) => count[k]).map((k) => { const s = el('div', {className: k, style: `flex:${count[k]}`}); tip(s, `${fmt(count[k])} votes · ${pct(count[k], votes)}`, [NAMES[k]]); return s; }));
    const answers = el('div', {className: 'answers'}, ...KEYS.flatMap((k) => [el('i', {className: k}), el('span', {textContent: NAMES[k]}), el('b', {textContent: fmt(count[k])}), el('span', {className: 'muted', textContent: pct(count[k], votes)})]));
    $('app').replaceChildren(
      el('div', {className: 'tiles'},
        tile('Total downloads', fmt(downloads), `All ${d.releases.length} releases. Includes updates and repeat downloads`),
        tile('People who voted', fmt(votes), 'One vote per phone'),
        tile('Would pay $2.99', votes ? pct(count.yes, votes) : '–', `${fmt(count.yes)} of ${fmt(votes)} votes`),
        tile('New votes today', fmt(d.days.find((x) => x.day === today)?.n ?? 0), today + ' (UTC)')),
      el('div', {className: 'grid'},
        card('Should Pixel IMS 5G become a paid app?', null, votes ? split : empty('No votes yet.'), answers),
        card('Votes over time', 'Running total', line(cumulative, 'votes')),
        card('Devices', 'Votes by phone model', ...voteBars(d.models)),
        card('Android version', 'Votes by Android version', ...voteBars(d.androids)),
        card('Downloads over time', 'Total of all releases, one reading per day', line(d.history, 'downloads')),
        card('App version', 'Votes by app version', ...voteBars(d.apps)),
        card('Downloads by release', 'From GitHub', ...releaseBars(d.releases))));
    $('app').style.opacity = 1;
    $('when').textContent = (d.downloadsAt ? 'Downloads read ' + new Date(d.downloadsAt).toLocaleString() : 'Downloads not read yet') + (d.downloadsError ? ' (GitHub did not answer just now)' : '');
  }
  const run = () => load().catch((e) => { $('app').style.opacity = 1; $('when').textContent = 'Could not load: ' + e.message; });
  $('reload').addEventListener('click', run);
  run();
}
