// Nyx – serwer kosmetyków (Cloudflare Worker + D1).
// Gracze z Nyxem publikują swoje kosmetyki (peleryna, skrzydła) i pobierają kosmetyki innych.
// Tożsamość: klient woła sessionserver Mojang /join z losowym serverId, a my sprawdzamy /hasJoined –
// tak samo jak serwer Minecrafta, więc nikt nie zmieni cudzych kosmetyków.

const CAPES = ["nyx", "galaxy", "flame", "ocean", "aurora", "sunset", "carbon", "rainbow", "ice"];
const MAX_LOOKUP = 100;

function json(body, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
}

function int(v, lo, hi, def) {
  const n = Number(v);
  return Number.isFinite(n) ? Math.max(lo, Math.min(hi, Math.trunc(n))) : def;
}

function num(v, lo, hi, def) {
  const n = Number(v);
  return Number.isFinite(n) ? Math.max(lo, Math.min(hi, n)) : def;
}

/** Tylko znane pola, przycięte do dozwolonych zakresów. */
function clean(d) {
  d = d && typeof d === "object" ? d : {};
  return {
    cape: CAPES.includes(d.cape) ? d.cape : "",
    wings: d.wings === true,
    wgModel: int(d.wgModel, 0, 15, 0),
    wgColor: int(d.wgColor, -2147483648, 2147483647, -8635667),
    wgColor2: int(d.wgColor2, -2147483648, 2147483647, -14494738),
    wgSize: num(d.wgSize, 0, 1, 0.5),
    wgGlow: d.wgGlow === true,
  };
}

const UUID = /^[0-9a-f]{32}$/;

async function publish(req, env) {
  let body;
  try {
    body = await req.json();
  } catch {
    return json({ error: "bad json" }, 400);
  }
  const name = String(body.name || "");
  const serverId = String(body.serverId || "");
  if (!/^[A-Za-z0-9_]{1,16}$/.test(name) || !/^[0-9a-f]{16,40}$/.test(serverId)) return json({ error: "bad request" }, 400);
  // serverId tylko raz
  const used = await env.DB.prepare("SELECT 1 FROM nonces WHERE id = ?").bind(serverId).first();
  if (used) return json({ error: "replay" }, 409);
  const r = await fetch(
    `https://sessionserver.mojang.com/session/minecraft/hasJoined?username=${encodeURIComponent(name)}&serverId=${serverId}`
  );
  if (r.status !== 200) return json({ error: "not verified" }, 403);
  const profile = await r.json();
  const uuid = String(profile.id || "").toLowerCase();
  if (!UUID.test(uuid)) return json({ error: "not verified" }, 403);
  const now = Date.now();
  await env.DB.batch([
    env.DB.prepare("INSERT INTO nonces (id, t) VALUES (?, ?)").bind(serverId, now),
    env.DB.prepare("DELETE FROM nonces WHERE t < ?").bind(now - 10 * 60 * 1000),
    env.DB.prepare(
      "INSERT INTO cosmetics (uuid, data, updated) VALUES (?, ?, ?) ON CONFLICT(uuid) DO UPDATE SET data = excluded.data, updated = excluded.updated"
    ).bind(uuid, JSON.stringify(clean(body.data)), now),
  ]);
  return json({ ok: true, uuid });
}

async function lookup(req, env) {
  let body;
  try {
    body = await req.json();
  } catch {
    return json({ error: "bad json" }, 400);
  }
  const ids = [...new Set((Array.isArray(body.uuids) ? body.uuids : []).map((u) => String(u).replace(/-/g, "").toLowerCase()))]
    .filter((u) => UUID.test(u))
    .slice(0, MAX_LOOKUP);
  if (!ids.length) return json({});
  const q = `SELECT uuid, data FROM cosmetics WHERE uuid IN (${ids.map(() => "?").join(",")})`;
  const { results } = await env.DB.prepare(q).bind(...ids).all();
  const out = {};
  for (const row of results) {
    try {
      out[row.uuid] = JSON.parse(row.data);
    } catch {}
  }
  return json(out);
}

export default {
  async fetch(req, env) {
    const url = new URL(req.url);
    if (req.method === "POST" && url.pathname === "/v1/publish") return publish(req, env);
    if (req.method === "POST" && url.pathname === "/v1/lookup") return lookup(req, env);
    if (url.pathname === "/") return json({ name: "nyx-cosmetics", ok: true });
    return json({ error: "not found" }, 404);
  },
};
