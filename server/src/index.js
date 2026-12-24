// Nyx – serwer kosmetyków (Cloudflare Worker + D1).
// Gracze z Nyxem publikują swoje kosmetyki (peleryna, skrzydła, rzeczy 3D) i pobierają kosmetyki innych.
// Tożsamość: klucz gracza z certyfikatu Mojanga (ten sam co do podpisu czatu). Sprawdzamy podpis Mojanga
// na kluczu, a potem podpis gracza na wiadomości – bez pytania serwerów Mojanga, więc nikt nie zmieni cudzych kosmetyków.

import { MOJANG_KEYS } from "./mojang-keys.js";

const CAPES = ["nyx", "nyxgold", "galaxy", "blackhole", "aurora", "flame", "lava", "ocean", "storm", "matrix", "synthwave", "plasma", "sakura", "sunset", "rainbow", "ice", "carbon"];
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

/** Kosmetyki 3D: „id:kolor” po przecinku, najwyżej 5 (głowa, twarz, szyja, ręce, stopy). */
function gear(v) {
  return String(v || "").slice(0, 200).split(",").filter((s) => /^[a-z0-9]{1,16}:(\d|10)$/.test(s)).slice(0, 5).join(",");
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
    gear: gear(d.gear),
  };
}

const UUID = /^[0-9a-f]{32}$/;

function b64(s) {
  const bin = atob(String(s || ""));
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

let mojangKeys;
async function mojang() {
  if (!mojangKeys)
    mojangKeys = await Promise.all(
      MOJANG_KEYS.map((k) => crypto.subtle.importKey("spki", b64(k), { name: "RSASSA-PKCS1-v1_5", hash: "SHA-1" }, false, ["verify"]))
    );
  return mojangKeys;
}

/** Certyfikat gracza: Mojang podpisuje (UUID, ważność, klucz publiczny). */
async function certified(uuid, expires, pub, sig) {
  const buf = new Uint8Array(24 + pub.length);
  const v = new DataView(buf.buffer);
  v.setBigUint64(0, BigInt("0x" + uuid.slice(0, 16)));
  v.setBigUint64(8, BigInt("0x" + uuid.slice(16)));
  v.setBigInt64(16, BigInt(expires));
  buf.set(pub, 24);
  for (const k of await mojang()) if (await crypto.subtle.verify("RSASSA-PKCS1-v1_5", k, sig, buf)) return true;
  return false;
}

async function publish(req, env) {
  let body;
  try {
    body = await req.json();
  } catch {
    return json({ error: "bad json" }, 400);
  }
  const uuid = String(body.uuid || "").replace(/-/g, "").toLowerCase();
  const expires = Number(body.expires);
  const payload = String(body.payload || "");
  if (!UUID.test(uuid) || !Number.isSafeInteger(expires) || payload.length > 2000) return json({ error: "bad request" }, 400);
  const now = Date.now();
  if (expires < now) return json({ error: "key expired" }, 403);
  let msg;
  try {
    msg = JSON.parse(payload);
  } catch {
    return json({ error: "bad payload" }, 400);
  }
  const nonce = String(msg.nonce || "");
  if (msg.uuid !== uuid || !/^[0-9a-f]{16,40}$/.test(nonce) || Math.abs(now - Number(msg.time)) > 5 * 60 * 1000)
    return json({ error: "bad payload" }, 400);
  let pub, keySig, sig;
  try {
    pub = b64(body.key);
    keySig = b64(body.keySignature);
    sig = b64(body.signature);
  } catch {
    return json({ error: "bad request" }, 400);
  }
  if (!(await certified(uuid, expires, pub, keySig))) return json({ error: "not verified" }, 403);
  let key;
  try {
    key = await crypto.subtle.importKey("spki", pub, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]);
  } catch {
    return json({ error: "bad key" }, 400);
  }
  if (!(await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, sig, new TextEncoder().encode(payload))))
    return json({ error: "not verified" }, 403);
  // wiadomość tylko raz
  const used = await env.DB.prepare("SELECT 1 FROM nonces WHERE id = ?").bind(nonce).first();
  if (used) return json({ error: "replay" }, 409);
  await env.DB.batch([
    env.DB.prepare("INSERT INTO nonces (id, t) VALUES (?, ?)").bind(nonce, now),
    env.DB.prepare("DELETE FROM nonces WHERE t < ?").bind(now - 10 * 60 * 1000),
    env.DB.prepare(
      "INSERT INTO cosmetics (uuid, data, updated) VALUES (?, ?, ?) ON CONFLICT(uuid) DO UPDATE SET data = excluded.data, updated = excluded.updated"
    ).bind(uuid, JSON.stringify(clean(msg.data)), now),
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
