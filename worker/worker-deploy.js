const JSON_HEADERS = {
  "content-type": "application/json; charset=utf-8",
  "cache-control": "no-store",
  "access-control-allow-origin": "*",
  "access-control-allow-methods": "GET,POST,OPTIONS",
  "access-control-allow-headers": "Content-Type,X-Admin-Secret,X-Reseller-Key",
};

const json = (data, status = 200) => new Response(JSON.stringify(data), { status, headers: JSON_HEADERS });
const error = (status, message) => json({ error: message }, status);
const encoder = new TextEncoder();

function constantTimeEqual(left, right) {
  if (!left || !right) return false;
  const a = encoder.encode(left);
  const b = encoder.encode(right);
  let mismatch = a.length ^ b.length;
  for (let index = 0; index < Math.max(a.length, b.length); index += 1) mismatch |= (a[index] || 0) ^ (b[index] || 0);
  return mismatch === 0;
}

function adminAuth(request, env) {
  if (!env.ADMIN_SECRET) return 503;
  return constantTimeEqual(request.headers.get("X-Admin-Secret"), env.ADMIN_SECRET) ? 0 : 401;
}

function limitFrom(value, fallback = 100) {
  const parsed = Number(value ?? fallback);
  return Number.isInteger(parsed) && parsed > 0 ? Math.min(parsed, 500) : fallback;
}

function configuredResellerId(request, env) {
  const suppliedKey = request.headers.get("X-Reseller-Key");
  if (!suppliedKey) return null;
  if (env.RESELLER_KEYS) {
    try {
      for (const [id, key] of Object.entries(JSON.parse(env.RESELLER_KEYS) || {})) {
        if (typeof key === "string" && constantTimeEqual(suppliedKey, key)) return id;
      }
    } catch { return null; }
  }
  if (env.RESELLER_KEY && constantTimeEqual(suppliedKey, env.RESELLER_KEY)) return env.RESELLER_ID || "reseller_01";
  return null;
}

async function ensureResellerTable(db) {
  await db.prepare(`CREATE TABLE IF NOT EXISTS admin_resellers (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL,
    token_hash TEXT NOT NULL UNIQUE,
    is_active INTEGER NOT NULL DEFAULT 1,
    created_at TEXT NOT NULL DEFAULT (datetime('now'))
  )`).run();
}

async function sha256Hex(value) {
  const digest = await crypto.subtle.digest("SHA-256", encoder.encode(value));
  return Array.from(new Uint8Array(digest), (byte) => byte.toString(16).padStart(2, "0")).join("");
}

function newResellerToken() {
  const bytes = crypto.getRandomValues(new Uint8Array(32));
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replaceAll("+", "-").replaceAll("/", "_").replaceAll("=", "");
}

function resellerJson(row) {
  return { id: Number(row.id), name: row.name, isActive: Boolean(row.is_active), createdAt: row.created_at };
}

async function findResellerId(request, env) {
  const configured = configuredResellerId(request, env);
  if (configured !== null) return configured;
  const suppliedKey = request.headers.get("X-Reseller-Key");
  if (!suppliedKey) return null;
  await ensureResellerTable(env.DB);
  const tokenHash = await sha256Hex(suppliedKey);
  const row = await env.DB.prepare("SELECT id FROM admin_resellers WHERE token_hash=? AND is_active=1").bind(tokenHash).first();
  return row ? String(row.id) : null;
}

async function listDevices(url, env) {
  const cursor = url.searchParams.get("cursor");
  const limit = limitFrom(url.searchParams.get("limit"));
  const statement = cursor
    ? env.DB.prepare("SELECT device_id,plan_name,expires_at,activated_by,created_at FROM vip_devices WHERE device_id>? ORDER BY device_id LIMIT ?").bind(cursor, limit)
    : env.DB.prepare("SELECT device_id,plan_name,expires_at,activated_by,created_at FROM vip_devices ORDER BY device_id LIMIT ?").bind(limit);
  const result = await statement.all();
  return json(result.results || []);
}

async function listResellers(env) {
  await ensureResellerTable(env.DB);
  const result = await env.DB.prepare("SELECT id,name,is_active,created_at FROM admin_resellers ORDER BY id").all();
  return json({ resellers: (result.results || []).map(resellerJson) });
}

async function createReseller(request, env) {
  const body = await request.json();
  const name = String(body.name || "").trim();
  if (!name || name.length > 100) return error(400, "name is required and must be at most 100 characters");
  await ensureResellerTable(env.DB);
  const token = newResellerToken();
  const tokenHash = await sha256Hex(token);
  const row = await env.DB.prepare("INSERT INTO admin_resellers(name,token_hash) VALUES(?,?) RETURNING id,name,is_active,created_at").bind(name, tokenHash).first();
  return json({ reseller: resellerJson(row), token }, 201);
}

async function setResellerActive(request, env) {
  const body = await request.json();
  const id = Number(body.resellerId);
  if (!Number.isInteger(id) || id < 1 || typeof body.isActive !== "boolean") return error(400, "resellerId and boolean isActive are required");
  await ensureResellerTable(env.DB);
  const row = await env.DB.prepare("UPDATE admin_resellers SET is_active=? WHERE id=? RETURNING id,name,is_active,created_at").bind(body.isActive ? 1 : 0, id).first();
  return row ? json({ reseller: resellerJson(row) }) : error(404, "Reseller not found");
}

async function rotateReseller(request, env) {
  const body = await request.json();
  const id = Number(body.resellerId);
  if (!Number.isInteger(id) || id < 1) return error(400, "resellerId is required");
  await ensureResellerTable(env.DB);
  const token = newResellerToken();
  const tokenHash = await sha256Hex(token);
  const row = await env.DB.prepare("UPDATE admin_resellers SET token_hash=? WHERE id=? RETURNING id,name,is_active,created_at").bind(tokenHash, id).first();
  return row ? json({ reseller: resellerJson(row), token }) : error(404, "Reseller not found");
}

async function activationLogs(url, env, filters = {}) {
  const clauses = [];
  const values = [];
  const deviceId = filters.deviceId ?? url.searchParams.get("device_id");
  const resellerId = filters.resellerId ?? url.searchParams.get("reseller_id");
  const cursor = filters.cursor ?? url.searchParams.get("cursor");
  if (deviceId) { clauses.push("device_id=?"); values.push(String(deviceId)); }
  if (resellerId !== undefined && resellerId !== null && String(resellerId) !== "") { clauses.push("reseller_id=?"); values.push(String(resellerId)); }
  if (/^\d+$/.test(String(cursor || ""))) { clauses.push("id>?"); values.push(Number(cursor)); }
  values.push(limitFrom(filters.limit ?? url.searchParams.get("limit")));
  const where = clauses.length ? ` WHERE ${clauses.join(" AND ")}` : "";
  const result = await env.DB.prepare(`SELECT id,device_id,reseller_id,months,expires_at,created_at FROM activation_logs${where} ORDER BY id LIMIT ?`).bind(...values).all();
  return result.results || [];
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    let path = url.pathname;
    const method = request.method;
    if (path.startsWith("/api/v1/")) path = path.slice("/api/v1".length);
    if (method === "OPTIONS") return new Response(null, { status: 204, headers: JSON_HEADERS });

    try {
      if (method === "GET" && path === "/api/health") {
        if (!env.DB) return error(503, "DB unavailable");
        await env.DB.prepare("SELECT 1").first();
        return json({ ok: true, service: "a4-vip-api", database: "ok", timestamp: new Date().toISOString() });
      }

      // Existing public VIP entitlement endpoint and response contract.
      if (method === "GET" && path === "/api/vip/status") {
        const deviceId = url.searchParams.get("device_id");
        if (!deviceId) return error(400, "device_id required");
        const row = await env.DB.prepare("SELECT device_id,plan_name,expires_at,expires_at>datetime('now') active FROM vip_devices WHERE device_id=?").bind(deviceId).first();
        return json(row ? { ...row, active: Boolean(row.active) } : { device_id: deviceId, active: false, plan_name: null, expires_at: null });
      }

      if (method === "POST" && path === "/api/vip/activate") {
        const resellerId = await findResellerId(request, env);
        if (resellerId === null) return error(env.RESELLER_KEY || env.RESELLER_KEYS ? 401 : 503, "Unauthorized");
        const body = await request.json();
        const deviceId = String(body.device_id || "").trim();
        const bodyResellerId = String(body.reseller_id || "").trim();
        const months = body.months ?? (body.years ? 12 * body.years : body.duration?.months ?? (body.duration?.years ? 12 * body.duration.years : 0));
        if (!deviceId || bodyResellerId !== resellerId || !Number.isInteger(months) || months < 1 || months > 1200) return error(400, "Invalid activation request");
        const interval = `+${months} months`;
        const results = await env.DB.batch([
          env.DB.prepare("INSERT INTO vip_devices(device_id,plan_name,expires_at,activated_by) VALUES(?,'VIP',datetime('now',?),?) ON CONFLICT(device_id) DO UPDATE SET plan_name='VIP',expires_at=datetime(CASE WHEN vip_devices.expires_at>datetime('now') THEN vip_devices.expires_at ELSE datetime('now') END,?),activated_by=excluded.activated_by").bind(deviceId, interval, resellerId, interval),
          env.DB.prepare("INSERT INTO activation_logs(device_id,reseller_id,months,expires_at) SELECT device_id,?,?,expires_at FROM vip_devices WHERE device_id=?").bind(resellerId, months, deviceId),
          env.DB.prepare("SELECT expires_at FROM vip_devices WHERE device_id=?").bind(deviceId),
        ]);
        const expiresAt = results[2]?.results?.[0]?.expires_at;
        return expiresAt ? json({ ok: true, device_id: deviceId, reseller_id: resellerId, months, expires_at: expiresAt }) : error(500, "Activation failed");
      }

      if (path === "/api/admin/devices" || path === "/api/admin/users") {
        if (method !== "GET" && method !== "POST") return error(405, "Method not allowed");
        const auth = adminAuth(request, env);
        if (auth) return error(auth, auth === 503 ? "Admin auth not configured" : "Unauthorized");
        return listDevices(url, env);
      }

      if (path === "/api/admin/resellers" && (method === "GET" || method === "POST")) {
        const auth = adminAuth(request, env);
        if (auth) return error(auth, auth === 503 ? "Admin auth not configured" : "Unauthorized");
        return listResellers(env);
      }

      if (path === "/api/admin/resellers/create" && method === "POST") {
        const auth = adminAuth(request, env);
        if (auth) return error(auth, auth === 503 ? "Admin auth not configured" : "Unauthorized");
        return createReseller(request, env);
      }

      if (path === "/api/admin/resellers/set-active" && method === "POST") {
        const auth = adminAuth(request, env);
        if (auth) return error(auth, auth === 503 ? "Admin auth not configured" : "Unauthorized");
        return setResellerActive(request, env);
      }

      if (path === "/api/admin/resellers/rotate" && method === "POST") {
        const auth = adminAuth(request, env);
        if (auth) return error(auth, auth === 503 ? "Admin auth not configured" : "Unauthorized");
        return rotateReseller(request, env);
      }

      if ((path === "/api/admin/activation-logs" && method === "GET") || (path === "/api/admin/vip-audit-logs" && method === "POST")) {
        const auth = adminAuth(request, env);
        if (auth) return error(auth, auth === 503 ? "Admin auth not configured" : "Unauthorized");
        const body = method === "POST" ? await request.json() : {};
        const logs = await activationLogs(url, env, { limit: body.limit, resellerId: body.resellerId, deviceId: body.deviceId, cursor: body.cursor });
        if (method === "POST") return json({ logs: logs.map((row) => ({ id: row.id, resellerId: Number(row.reseller_id) || 0, resellerName: `Reseller ${row.reseller_id}`, deviceId: row.device_id, action: "grant", durationHours: Number(row.months) * 720, newExpiresAt: row.expires_at, createdAt: row.created_at })) });
        return json(logs);
      }

      if (method === "GET" && path === "/api/reseller/activity") {
        const resellerId = await findResellerId(request, env);
        if (resellerId === null) return error(401, "Unauthorized");
        const rows = await activationLogs(url, env, { resellerId, cursor: url.searchParams.get("cursor") });
        return json({ activities: rows, next_cursor: rows.length ? String(rows[rows.length - 1].id) : null });
      }

      return error(404, "Not found");
    } catch {
      return error(500, "Internal server error");
    }
  },
};
