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

async function ensureAdminSchema(db) {
  await db.batch([
    db.prepare(`CREATE TABLE IF NOT EXISTS admin_resellers (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      name TEXT NOT NULL,
      token_hash TEXT NOT NULL UNIQUE,
      is_active INTEGER NOT NULL DEFAULT 1,
      created_at TEXT NOT NULL DEFAULT (datetime('now'))
    )`),
    db.prepare(`CREATE TABLE IF NOT EXISTS admin_audit_logs (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      device_id TEXT NOT NULL,
      action TEXT NOT NULL,
      duration_value REAL,
      duration_unit TEXT,
      duration_days INTEGER,
      expires_at TEXT,
      actor TEXT NOT NULL DEFAULT 'admin',
      reseller_id TEXT,
      created_at TEXT NOT NULL DEFAULT (datetime('now'))
    )`),
    db.prepare("CREATE INDEX IF NOT EXISTS idx_admin_audit_device ON admin_audit_logs(device_id, id)"),
    db.prepare("CREATE INDEX IF NOT EXISTS idx_admin_audit_reseller ON admin_audit_logs(reseller_id, id)"),
  ]);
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
  await ensureAdminSchema(env.DB);
  const tokenHash = await sha256Hex(suppliedKey);
  const row = await env.DB.prepare("SELECT id FROM admin_resellers WHERE token_hash=? AND is_active=1").bind(tokenHash).first();
  return row ? String(row.id) : null;
}

async function readJson(request) {
  try {
    const value = await request.json();
    return value && typeof value === "object" && !Array.isArray(value) ? value : null;
  } catch { return null; }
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
  await ensureAdminSchema(env.DB);
  const result = await env.DB.prepare("SELECT id,name,is_active,created_at FROM admin_resellers ORDER BY id").all();
  return json({ resellers: (result.results || []).map(resellerJson) });
}

async function createReseller(request, env) {
  const body = await readJson(request);
  if (!body) return error(400, "A JSON object is required");
  const name = String(body.name ?? body.resellerName ?? body.reseller_name ?? "").trim();
  if (!name || name.length > 100) return error(400, "name is required and must be at most 100 characters");
  await ensureAdminSchema(env.DB);
  const token = newResellerToken();
  const tokenHash = await sha256Hex(token);
  const row = await env.DB.prepare("INSERT INTO admin_resellers(name,token_hash) VALUES(?,?) RETURNING id,name,is_active,created_at").bind(name, tokenHash).first();
  return json({ reseller: resellerJson(row), token }, 201);
}

async function setResellerActive(request, env) {
  const body = await readJson(request);
  if (!body) return error(400, "A JSON object is required");
  const id = Number(body.resellerId ?? body.reseller_id ?? body.id);
  const isActive = body.isActive ?? body.is_active;
  if (!Number.isInteger(id) || id < 1 || typeof isActive !== "boolean") return error(400, "resellerId and boolean isActive are required");
  await ensureAdminSchema(env.DB);
  const row = await env.DB.prepare("UPDATE admin_resellers SET is_active=? WHERE id=? RETURNING id,name,is_active,created_at").bind(isActive ? 1 : 0, id).first();
  return row ? json({ reseller: resellerJson(row) }) : error(404, "Reseller not found");
}

async function rotateReseller(request, env) {
  const body = await readJson(request);
  if (!body) return error(400, "A JSON object is required");
  const id = Number(body.resellerId ?? body.reseller_id ?? body.id);
  if (!Number.isInteger(id) || id < 1) return error(400, "resellerId is required");
  await ensureAdminSchema(env.DB);
  const token = newResellerToken();
  const tokenHash = await sha256Hex(token);
  const row = await env.DB.prepare("UPDATE admin_resellers SET token_hash=? WHERE id=? RETURNING id,name,is_active,created_at").bind(tokenHash, id).first();
  return row ? json({ reseller: resellerJson(row), token }) : error(404, "Reseller not found");
}

function appendFilter(clauses, values, expression, value) {
  if (value !== undefined && value !== null && String(value) !== "") {
    clauses.push(expression);
    values.push(String(value));
  }
}

async function activationLogs(url, env, filters = {}) {
  const clauses = [];
  const values = [];
  appendFilter(clauses, values, "device_id=?", filters.deviceId ?? url.searchParams.get("device_id"));
  appendFilter(clauses, values, "reseller_id=?", filters.resellerId ?? url.searchParams.get("reseller_id"));
  const cursor = filters.cursor ?? url.searchParams.get("cursor");
  if (/^\d+$/.test(String(cursor || ""))) { clauses.push("id>?"); values.push(Number(cursor)); }
  values.push(limitFrom(filters.limit ?? url.searchParams.get("limit")));
  const where = clauses.length ? ` WHERE ${clauses.join(" AND ")}` : "";
  const result = await env.DB.prepare(`SELECT id,device_id,reseller_id,months,expires_at,created_at FROM activation_logs${where} ORDER BY id DESC LIMIT ?`).bind(...values).all();
  return result.results || [];
}

async function adminAuditLogs(url, env, filters = {}) {
  const clauses = [];
  const values = [];
  appendFilter(clauses, values, "device_id=?", filters.deviceId ?? url.searchParams.get("device_id"));
  appendFilter(clauses, values, "reseller_id=?", filters.resellerId ?? url.searchParams.get("reseller_id"));
  const cursor = filters.cursor ?? url.searchParams.get("cursor");
  if (/^\d+$/.test(String(cursor || ""))) { clauses.push("id>?"); values.push(Number(cursor)); }
  values.push(limitFrom(filters.limit ?? url.searchParams.get("limit")));
  const where = clauses.length ? ` WHERE ${clauses.join(" AND ")}` : "";
  const result = await env.DB.prepare(`SELECT id,device_id,action,duration_value,duration_unit,duration_days,expires_at,actor,reseller_id,created_at FROM admin_audit_logs${where} ORDER BY id DESC LIMIT ?`).bind(...values).all();
  return result.results || [];
}

function auditJson(adminRows, resellerRows) {
  const admin = adminRows.map((row) => ({
    id: `admin:${row.id}`, deviceId: row.device_id, resellerId: row.reseller_id ?? null,
    resellerName: row.actor || "Admin", action: row.action,
    durationValue: row.duration_value == null ? null : Number(row.duration_value),
    durationUnit: row.duration_unit, durationDays: row.duration_days == null ? null : Number(row.duration_days),
    durationHours: row.duration_days == null ? null : Number(row.duration_days) * 24,
    newExpiresAt: row.expires_at, createdAt: row.created_at,
  }));
  const reseller = resellerRows.map((row) => ({
    id: `reseller:${row.id}`, deviceId: row.device_id, resellerId: row.reseller_id,
    resellerName: `Reseller ${row.reseller_id}`, action: "grant",
    durationValue: Number(row.months) || null, durationUnit: "months",
    durationMonths: Number(row.months) || null, durationDays: Number(row.months) * 30 || null,
    durationHours: Number(row.months) * 720 || null, newExpiresAt: row.expires_at, createdAt: row.created_at,
  }));
  return [...admin, ...reseller].sort((a, b) => String(b.createdAt || "").localeCompare(String(a.createdAt || "")));
}

function parseDuration(body) {
  if (body.expires_at != null || body.expiresAt != null) {
    const raw = body.expires_at ?? body.expiresAt;
    if (typeof raw !== "string" || !Number.isFinite(Date.parse(raw))) return { error: "expires_at must be a valid ISO date/time" };
    const date = new Date(raw);
    if (date.getTime() <= Date.now()) return { error: "expires_at must be in the future" };
    return { expiresAt: date, value: null, unit: "absolute" };
  }
  const duration = body.duration && typeof body.duration === "object" ? body.duration : {};
  let unit = String(body.duration_unit ?? body.durationUnit ?? duration.unit ?? "").toLowerCase();
  let rawValue = body.duration_value ?? body.durationValue ?? duration.value;
  if (rawValue == null) {
    if (body.duration_days != null || body.durationDays != null || body.days != null) { unit = "days"; rawValue = body.duration_days ?? body.durationDays ?? body.days; }
    else if (body.duration_months != null || body.durationMonths != null || body.months != null) { unit = "months"; rawValue = body.duration_months ?? body.durationMonths ?? body.months; }
    else if (body.duration_years != null || body.durationYears != null || body.years != null) { unit = "years"; rawValue = body.duration_years ?? body.durationYears ?? body.years; }
    else if (duration.days != null) { unit = "days"; rawValue = duration.days; }
    else if (duration.months != null) { unit = "months"; rawValue = duration.months; }
    else if (duration.years != null) { unit = "years"; rawValue = duration.years; }
  }
  if (["day", "days"].includes(unit)) unit = "days";
  if (["month", "months"].includes(unit)) unit = "months";
  if (["year", "years"].includes(unit)) unit = "years";
  const value = Number(rawValue);
  if (!["days", "months", "years"].includes(unit) || !Number.isSafeInteger(value) || value < 1 || value > 36500) {
    return { error: "Provide a positive integer duration_days, duration_months, duration_years, or a future expires_at" };
  }
  return { value, unit };
}

function addDuration(date, value, unit) {
  const result = new Date(date.getTime());
  if (unit === "days") result.setUTCDate(result.getUTCDate() + value);
  else {
    const monthsToAdd = unit === "years" ? value * 12 : value;
    const originalDay = result.getUTCDate();
    result.setUTCDate(1);
    result.setUTCMonth(result.getUTCMonth() + monthsToAdd);
    const lastDay = new Date(Date.UTC(result.getUTCFullYear(), result.getUTCMonth() + 1, 0)).getUTCDate();
    result.setUTCDate(Math.min(originalDay, lastDay));
  }
  return result;
}

function sqliteUtc(date) {
  return date.toISOString().replace("T", " ").replace(/\.\d{3}Z$/, "");
}

async function canonicalVipDeviceId(db, value) {
  const normalized = String(value ?? "").trim().toLowerCase();
  if (!normalized) return "";
  const existing = await db.prepare("SELECT device_id FROM vip_devices WHERE lower(trim(device_id))=? ORDER BY expires_at DESC, created_at DESC LIMIT 1").bind(normalized).first();
  return existing?.device_id || normalized;
}

function parseDbDate(value) {
  if (!value) return NaN;
  const string = String(value);
  return Date.parse(/[zZ]|[+-]\d\d:\d\d$/.test(string) ? string : `${string.replace(" ", "T")}Z`);
}

async function vipStatus(url, env) {
  const requestedId = (url.searchParams.get("device_id") ?? url.searchParams.get("deviceId") ?? "").trim();
  if (!requestedId) return error(400, "device_id required");
  const normalizedId = requestedId.toLowerCase();
  const row = await env.DB.prepare("SELECT device_id,plan_name,expires_at FROM vip_devices WHERE lower(trim(device_id))=? ORDER BY expires_at DESC, created_at DESC LIMIT 1").bind(normalizedId).first();
  const now = Date.now();
  const expiryMs = row ? parseDbDate(row.expires_at) : NaN;
  const active = Boolean(row && Number.isFinite(expiryMs) && expiryMs > now);
  const remainingSeconds = active ? Math.ceil((expiryMs - now) / 1000) : 0;
  const remainingDays = active ? Math.ceil(remainingSeconds / 86400) : 0;
  const remainingTime = {
    days: Math.floor(remainingSeconds / 86400),
    hours: Math.floor((remainingSeconds % 86400) / 3600),
    minutes: Math.floor((remainingSeconds % 3600) / 60),
    seconds: remainingSeconds % 60,
  };
  return json(row ? {
    device_id: row.device_id, plan_name: row.plan_name, expires_at: row.expires_at,
    active, expired: !active, status: active ? "active" : "expired",
    remaining_seconds: remainingSeconds, remaining_days: remainingDays, remaining_time: remainingTime,
  } : {
    device_id: normalizedId, plan_name: null, expires_at: null, active: false, expired: false,
    status: "not_found", remaining_seconds: 0, remaining_days: 0, remaining_time: remainingTime,
  });
}

async function adminVipChange(request, env, action) {
  const body = await readJson(request);
  if (!body) return error(400, "A JSON object is required");
  const submittedDeviceId = String(body.device_id ?? body.deviceId ?? "").trim();
  if (!submittedDeviceId || submittedDeviceId.length > 200) return error(400, "device_id is required");
  await ensureAdminSchema(env.DB);
  const deviceId = await canonicalVipDeviceId(env.DB, submittedDeviceId);
  const existing = await env.DB.prepare("SELECT expires_at FROM vip_devices WHERE lower(trim(device_id))=? ORDER BY expires_at DESC, created_at DESC LIMIT 1").bind(deviceId.toLowerCase()).first();
  const now = new Date();
  let expiresAt;
  let duration = { value: null, unit: null };
  if (action === "revoke") {
    expiresAt = now;
  } else {
    duration = parseDuration(body);
    if (duration.error) return error(400, duration.error);
    if (duration.expiresAt) expiresAt = duration.expiresAt;
    else {
      let base = now;
      if ((action === "extend" || body.extend === true) && existing && parseDbDate(existing.expires_at) > now.getTime()) {
        base = new Date(parseDbDate(existing.expires_at));
      }
      expiresAt = addDuration(base, duration.value, duration.unit);
      if (action === "grant" && body.extend !== true && existing && parseDbDate(existing.expires_at) > expiresAt.getTime()) {
        expiresAt = new Date(parseDbDate(existing.expires_at));
      }
    }
  }
  const expiresText = sqliteUtc(expiresAt);
  const durationDays = action === "revoke" ? 0 : Math.max(1, Math.ceil((expiresAt.getTime() - now.getTime()) / 86400000));
  const statements = [
    env.DB.prepare(`INSERT INTO vip_devices(device_id,plan_name,expires_at,activated_by)
      VALUES(?,'VIP',?,'admin')
      ON CONFLICT(device_id) DO UPDATE SET plan_name='VIP',expires_at=excluded.expires_at,activated_by='admin'`)
      .bind(deviceId, expiresText),
    env.DB.prepare(`INSERT INTO admin_audit_logs(device_id,action,duration_value,duration_unit,duration_days,expires_at,actor)
      VALUES(?,?,?,?,?,?,'admin')`)
      .bind(deviceId, action, duration.value ?? null, duration.unit ?? null, durationDays, expiresText),
  ];
  await env.DB.batch(statements);
  const remainingSeconds = Math.max(0, Math.ceil((expiresAt.getTime() - Date.now()) / 1000));
  return json({
    ok: true, action, device_id: deviceId, active: remainingSeconds > 0,
    expired: remainingSeconds <= 0, expires_at: expiresText,
    duration_value: duration.value ?? null, duration_unit: duration.unit ?? null,
    duration_days: durationDays, remaining_seconds: remainingSeconds,
    remaining_days: Math.ceil(remainingSeconds / 86400),
  });
}

function isAdminVipRoute(path, method) {
  if (method !== "POST") return null;
  const routes = {
    "/api/admin/vip/grant": "grant", "/api/admin/vip/extend": "extend", "/api/admin/vip/revoke": "revoke",
    "/api/admin/grant-vip": "grant", "/api/admin/extend-vip": "extend", "/api/admin/revoke-vip": "revoke",
    "/api/admin/devices/vip/grant": "grant", "/api/admin/devices/vip/extend": "extend", "/api/admin/devices/vip/revoke": "revoke",
  };
  return routes[path] || null;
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

      if (method === "GET" && path === "/api/vip/status") return vipStatus(url, env);

      if (method === "POST" && path === "/api/vip/activate") {
        const resellerId = await findResellerId(request, env);
        if (resellerId === null) return error(env.RESELLER_KEY || env.RESELLER_KEYS ? 401 : 503, "Unauthorized");
        const body = await readJson(request);
        if (!body) return error(400, "A JSON object is required");
        const submittedDeviceId = String(body.device_id ?? body.deviceId ?? "").trim();
        const bodyResellerId = String(body.reseller_id ?? body.resellerId ?? "").trim();
        const months = body.months ?? (body.years ? 12 * Number(body.years) : body.duration?.months ?? (body.duration?.years ? 12 * Number(body.duration.years) : 0));
        if (!submittedDeviceId || submittedDeviceId.length > 200 || bodyResellerId !== resellerId || !Number.isInteger(months) || months < 1 || months > 1200) return error(400, "Invalid activation request");
        const deviceId = await canonicalVipDeviceId(env.DB, submittedDeviceId);
        const interval = `+${months} months`;
        const results = await env.DB.batch([
          env.DB.prepare("INSERT INTO vip_devices(device_id,plan_name,expires_at,activated_by) VALUES(?,'VIP',datetime('now',?),?) ON CONFLICT(device_id) DO UPDATE SET plan_name='VIP',expires_at=datetime(CASE WHEN vip_devices.expires_at>datetime('now') THEN vip_devices.expires_at ELSE datetime('now') END,?),activated_by=excluded.activated_by").bind(deviceId, interval, resellerId, interval),
          env.DB.prepare("INSERT INTO activation_logs(device_id,reseller_id,months,expires_at) SELECT device_id,?,?,expires_at FROM vip_devices WHERE device_id=?").bind(resellerId, months, deviceId),
          env.DB.prepare("SELECT expires_at FROM vip_devices WHERE device_id=?").bind(deviceId),
        ]);
        const expiresAt = results[2]?.results?.[0]?.expires_at;
        return expiresAt ? json({ ok: true, device_id: deviceId, reseller_id: resellerId, months, expires_at: expiresAt }) : error(500, "Activation failed");
      }

      const adminVipAction = isAdminVipRoute(path, method);
      if (adminVipAction) {
        const auth = adminAuth(request, env);
        if (auth) return error(auth, auth === 503 ? "Admin auth not configured" : "Unauthorized");
        return adminVipChange(request, env, adminVipAction);
      }

      if (["/api/admin/devices", "/api/admin/users"].includes(path)) {
        if (method !== "GET" && method !== "POST") return error(405, "Method not allowed");
        const auth = adminAuth(request, env);
        if (auth) return error(auth, auth === 503 ? "Admin auth not configured" : "Unauthorized");
        return listDevices(url, env);
      }

      if (["/api/admin/resellers", "/api/admin/resellers/list", "/api/admin/reseller", "/api/admin/reseller/list"].includes(path) && (method === "GET" || method === "POST")) {
        const auth = adminAuth(request, env);
        if (auth) return error(auth, auth === 503 ? "Admin auth not configured" : "Unauthorized");
        return method === "GET" ? listResellers(env) : createReseller(request, env);
      }

      if (["/api/admin/resellers/create", "/api/admin/reseller/create"].includes(path) && method === "POST") {
        const auth = adminAuth(request, env);
        if (auth) return error(auth, auth === 503 ? "Admin auth not configured" : "Unauthorized");
        return createReseller(request, env);
      }

      if (["/api/admin/resellers/set-active", "/api/admin/resellers/active", "/api/admin/reseller/set-active"].includes(path) && method === "POST") {
        const auth = adminAuth(request, env);
        if (auth) return error(auth, auth === 503 ? "Admin auth not configured" : "Unauthorized");
        return setResellerActive(request, env);
      }

      if (["/api/admin/resellers/rotate", "/api/admin/reseller/rotate"].includes(path) && method === "POST") {
        const auth = adminAuth(request, env);
        if (auth) return error(auth, auth === 503 ? "Admin auth not configured" : "Unauthorized");
        return rotateReseller(request, env);
      }

      const adminLogPaths = [
        "/api/admin/activation-logs", "/api/admin/vip-audit-logs", "/api/admin/audit-logs",
        "/api/admin/reseller-logs", "/api/admin/resellers/logs", "/api/admin/reseller/logs", "/api/admin/reseller/audit-logs",
      ];
      if (adminLogPaths.includes(path) && (method === "GET" || (method === "POST" && path === "/api/admin/vip-audit-logs"))) {
        const auth = adminAuth(request, env);
        if (auth) return error(auth, auth === 503 ? "Admin auth not configured" : "Unauthorized");
        await ensureAdminSchema(env.DB);
        const body = method === "POST" ? (await readJson(request) || {}) : {};
        const logsUrl = new URL(url);
        if (body.limit != null) logsUrl.searchParams.set("limit", body.limit);
        if (body.resellerId != null) logsUrl.searchParams.set("reseller_id", body.resellerId);
        if (body.deviceId != null) logsUrl.searchParams.set("device_id", body.deviceId);
        if (body.cursor != null) logsUrl.searchParams.set("cursor", body.cursor);
        const filters = { limit: body.limit, resellerId: body.resellerId, deviceId: body.deviceId, cursor: body.cursor };
        const [admins, resellers] = await Promise.all([
          adminAuditLogs(logsUrl, env, filters),
          activationLogs(logsUrl, env, filters),
        ]);
        const logs = auditJson(admins, resellers);
        if (path === "/api/admin/activation-logs" && method === "GET") return json(logs);
        return json({ logs });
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
