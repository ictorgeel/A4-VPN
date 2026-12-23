-- D1 schema additions for A4 Admin routes.
-- Existing production entitlement tables were inspected in tza-vip-db:
--   vip_devices(device_id, plan_name, expires_at, activated_by, created_at)
--   activation_logs(id, device_id, reseller_id, months, expires_at, created_at)
-- This migration leaves those existing tables/data unchanged.

CREATE TABLE IF NOT EXISTS admin_resellers (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL,
  token_hash TEXT NOT NULL UNIQUE,
  is_active INTEGER NOT NULL DEFAULT 1,
  created_at TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS admin_audit_logs (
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
);

CREATE INDEX IF NOT EXISTS idx_admin_audit_device ON admin_audit_logs(device_id, id);
CREATE INDEX IF NOT EXISTS idx_admin_audit_reseller ON admin_audit_logs(reseller_id, id);
