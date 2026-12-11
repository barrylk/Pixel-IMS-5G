import {loginPage, statsPage} from './pages.js';

const REPO = 'barrylk/Pixel-IMS-5G';
const CHOICES = new Set(['yes', 'no', 'donate']);
const SESSION_DAYS = 30;
const REFRESH_MS = 10 * 60 * 1000;

const json = (body, status = 200) => Response.json(body, {status, headers: {'Cache-Control': 'no-store'}});

/** Accepts exactly the fields the app sends and nothing else; returns null when anything is off. */
export function parseVote(body) {
  if (!body || typeof body !== 'object') return null;
  const {id, choice, model, android, app} = body;
  if (typeof id !== 'string' || !/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/.test(id)) return null;
  if (!CHOICES.has(choice)) return null;
  if (typeof model !== 'string' || typeof android !== 'string' || typeof app !== 'string') return null;
  // The app is for Pixels. Any other name is counted, but not stored as typed.
  const name = /^Pixel [A-Za-z0-9 ]{1,24}$/.test(model) ? model : 'Other';
  if (!/^[0-9]{1,2}( Beta)?$/.test(android) || !/^[0-9]+\.[0-9]+\.[0-9]+$/.test(app)) return null;
  return {id, choice, model: name, android, app};
}

async function vote(request, env) {
  const ip = request.headers.get('CF-Connecting-IP') ?? 'unknown';
  // The address is used for this limit and never stored.
  if (!(await env.VOTE_LIMIT.limit({key: ip})).success) return json({ok: false, error: 'Too many requests'}, 429);
  const text = await request.text();
  if (text.length > 600) return json({ok: false, error: 'Too large'}, 413);
  let parsed = null;
  try {
    parsed = parseVote(JSON.parse(text));
  } catch {
    // Falls through to the answer below.
  }
  if (!parsed) return json({ok: false, error: 'Not a valid vote'}, 400);
  const now = new Date().toISOString();
  await env.DB.prepare(
    `INSERT INTO votes (id, choice, model, android, app, first_at, updated_at) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?6)
     ON CONFLICT (id) DO UPDATE SET choice = ?2, model = ?3, android = ?4, app = ?5, updated_at = ?6`,
  ).bind(parsed.id, parsed.choice, parsed.model, parsed.android, parsed.app, now).run();
  return json({ok: true});
}

const encoder = new TextEncoder();
const hex = (buffer) => [...new Uint8Array(buffer)].map((b) => b.toString(16).padStart(2, '0')).join('');

async function sign(secret, message) {
  const key = await crypto.subtle.importKey('raw', encoder.encode(secret), {name: 'HMAC', hash: 'SHA-256'}, false, ['sign']);
  return hex(await crypto.subtle.sign('HMAC', key, encoder.encode(message)));
}

function same(a, b) {
  const x = encoder.encode(a);
  const y = encoder.encode(b);
  return x.byteLength === y.byteLength && crypto.subtle.timingSafeEqual(x, y);
}

/** The session is signed with the password, so changing the password signs everyone out. */
async function signedIn(request, env) {
  const value = /(?:^|;\s*)session=(\d+)\.([0-9a-f]{64})(?:;|$)/.exec(request.headers.get('Cookie') ?? '');
  if (!value || Number(value[1]) < Date.now()) return false;
  return same(value[2], await sign(env.STATS_PASSWORD, `session:${value[1]}`));
}

const cookie = (value, seconds) => `session=${value}; Path=/stats; Max-Age=${seconds}; HttpOnly; Secure; SameSite=Strict`;

function page(html, nonce, status = 200, headers = {}) {
  return new Response(html, {
    status,
    headers: {
      'Content-Type': 'text/html; charset=utf-8',
      'Cache-Control': 'no-store',
      'X-Robots-Tag': 'noindex, nofollow',
      'X-Content-Type-Options': 'nosniff',
      'Referrer-Policy': 'no-referrer',
      'Content-Security-Policy':
        `default-src 'none'; script-src 'nonce-${nonce}'; style-src 'nonce-${nonce}'; connect-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'`,
      ...headers,
    },
  });
}

async function login(request, env) {
  const ip = request.headers.get('CF-Connecting-IP') ?? 'unknown';
  const nonce = crypto.randomUUID();
  if (!(await env.LOGIN_LIMIT.limit({key: ip})).success) return page(loginPage(nonce, 'Too many tries. Wait a minute.'), nonce, 429);
  const given = String((await request.formData()).get('password') ?? '');
  // Compare fixed-length digests, so neither length nor content shows in the timing.
  if (!same(await sign('login', given), await sign('login', env.STATS_PASSWORD))) {
    return page(loginPage(nonce, 'That password is not right.'), nonce, 401);
  }
  const expires = Date.now() + SESSION_DAYS * 86_400_000;
  return new Response(null, {
    status: 303,
    headers: {
      Location: '/stats',
      'Set-Cookie': cookie(`${expires}.${await sign(env.STATS_PASSWORD, `session:${expires}`)}`, SESSION_DAYS * 86_400),
    },
  });
}

export async function snapshotDownloads(env) {
  const releases = [];
  for (let n = 1; n <= 5; n += 1) {
    const response = await fetch(`https://api.github.com/repos/${REPO}/releases?per_page=100&page=${n}`, {
      headers: {Accept: 'application/vnd.github+json', 'User-Agent': 'release-download-counter'},
      signal: AbortSignal.timeout(8000),
    });
    if (!response.ok) throw new Error(`GitHub answered ${response.status}`);
    const batch = await response.json();
    releases.push(...batch);
    if (batch.length < 100) break;
  }
  const now = new Date().toISOString();
  const statement = env.DB.prepare(
    `INSERT INTO downloads (day, tag, published, total, seen_at) VALUES (?1, ?2, ?3, ?4, ?5)
     ON CONFLICT (day, tag) DO UPDATE SET total = ?4, seen_at = ?5`,
  );
  const rows = releases
    .filter((r) => !r.draft && r.assets.length)
    .map((r) => statement.bind(now.slice(0, 10), r.tag_name, r.published_at, r.assets.reduce((sum, a) => sum + a.download_count, 0), now));
  if (rows.length) await env.DB.batch(rows);
}

async function stats(env) {
  const seen = await env.DB.prepare('SELECT MAX(seen_at) AS at FROM downloads').first('at');
  let downloadsError = null;
  if (!seen || Date.now() - Date.parse(seen) > REFRESH_MS) {
    try {
      await snapshotDownloads(env);
    } catch (error) {
      // GitHub limits requests per address and workers share theirs; the last snapshot is still good.
      downloadsError = String(error.message ?? error);
    }
  }
  const [choices, models, androids, apps, days, releases, history, at] = await env.DB.batch([
    env.DB.prepare('SELECT choice, COUNT(*) AS n FROM votes GROUP BY choice'),
    env.DB.prepare('SELECT model AS name, choice, COUNT(*) AS n FROM votes GROUP BY model, choice'),
    env.DB.prepare('SELECT android AS name, choice, COUNT(*) AS n FROM votes GROUP BY android, choice'),
    env.DB.prepare('SELECT app AS name, choice, COUNT(*) AS n FROM votes GROUP BY app, choice'),
    env.DB.prepare('SELECT substr(first_at, 1, 10) AS day, COUNT(*) AS n FROM votes GROUP BY day ORDER BY day'),
    env.DB.prepare('SELECT tag, published, total FROM downloads WHERE day = (SELECT MAX(day) FROM downloads) ORDER BY published DESC'),
    env.DB.prepare('SELECT day, SUM(total) AS n FROM downloads GROUP BY day ORDER BY day'),
    env.DB.prepare('SELECT MAX(seen_at) AS at FROM downloads'),
  ]);
  return {
    choices: choices.results,
    models: models.results,
    androids: androids.results,
    apps: apps.results,
    days: days.results,
    releases: releases.results,
    history: history.results,
    downloadsAt: at.results[0]?.at ?? null,
    downloadsError,
  };
}

export default {
  async fetch(request, env) {
    const {pathname} = new URL(request.url);
    const route = `${request.method} ${pathname}`;
    try {
      if (route === 'POST /v1/vote') return await vote(request, env);
      if (route === 'POST /stats/login') return await login(request, env);
      if (route === 'POST /stats/logout') {
        return new Response(null, {status: 303, headers: {Location: '/stats', 'Set-Cookie': cookie('', 0)}});
      }
      if (route === 'GET /stats') {
        const nonce = crypto.randomUUID();
        return (await signedIn(request, env)) ? page(statsPage(nonce), nonce) : page(loginPage(nonce), nonce);
      }
      if (route === 'GET /stats/data') {
        return (await signedIn(request, env)) ? json(await stats(env)) : json({error: 'Sign in first'}, 401);
      }
    } catch (error) {
      console.error(route, error);
      return json({ok: false, error: 'Something went wrong'}, 500);
    }
    return new Response('Not found', {status: 404});
  },

  async scheduled(_event, env) {
    await snapshotDownloads(env);
  },
};
