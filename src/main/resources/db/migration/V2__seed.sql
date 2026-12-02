-- ============================================================================
-- PaperTrail V2 — seed: permission catalog, role matrix, demo users, categories.
-- Demo documents, versions (with true SHA-256 checksums of generated PDFs),
-- and audit events are inserted by the Java DemoSeeder on first boot, because
-- checksums can only be computed after the sample files are written to disk.
-- Flyway runs each versioned migration exactly once, so this seed is safe.
-- ============================================================================

-- Permission catalog (13 permissions)
INSERT INTO permissions (code, description) VALUES
  ('users:manage',      'Create, update, activate/deactivate, delete users'),
  ('roles:manage',      'View roles and change their permission sets'),
  ('categories:manage', 'Create, rename, delete document categories'),
  ('system:manage',     'View system status and change settings'),
  ('document:create',   'Create document records and upload files'),
  ('document:edit',     'Edit document metadata'),
  ('document:version',  'Upload a new version of a document'),
  ('document:search',   'Search and list documents'),
  ('document:view',     'Open document detail and version history'),
  ('document:download', 'Download file bytes of any version'),
  ('document:delete',   'Soft-delete and restore documents'),
  ('audit:view',        'Read audit and access logs, export CSV'),
  ('report:generate',   'Compliance summary and per-document history');

-- Role matrix: admin gets everything; employee and auditor get their subsets.
INSERT INTO role_permissions (role, permission)
  SELECT 'admin', code FROM permissions;
INSERT INTO role_permissions (role, permission) VALUES
  ('employee', 'document:create'),
  ('employee', 'document:edit'),
  ('employee', 'document:version'),
  ('employee', 'document:search'),
  ('employee', 'document:view'),
  ('employee', 'document:download'),
  ('employee', 'document:delete'),
  ('auditor',  'document:search'),
  ('auditor',  'document:view'),
  ('auditor',  'audit:view'),
  ('auditor',  'report:generate');

-- Demo users (is_demo = 1 → strictly isolated demo workspace)
INSERT INTO users (name, email, role, active, is_demo, created_at) VALUES
  ('Ada Admin',    'demo-admin@papertrail.demo',    'admin',    1, 1, '2026-09-25T08:55:00Z'),
  ('Asha Employee','demo-employee@papertrail.demo', 'employee', 1, 1, '2026-09-25T08:56:00Z'),
  ('Ravi Auditor', 'demo-auditor@papertrail.demo',  'auditor',  1, 1, '2026-09-25T08:57:00Z');

-- Demo categories
INSERT INTO categories (name, description, is_demo) VALUES
  ('HR',         'People and hiring documents', 1),
  ('Finance',    'Budgets, invoices, reports',  1),
  ('Legal',      'Contracts and compliance',    1),
  ('Operations', 'Day-to-day runbooks',         1),
  ('IT',         'Systems and security',        1);
