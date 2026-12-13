-- Seed standard leave types. No user credentials are seeded.
INSERT INTO leave_types (name, description, annual_quota, paid, active, created_at, updated_at)
VALUES
    ('Casual Leave',  'Short-notice personal leave',                 12.0, TRUE,  TRUE, NOW(6), NOW(6)),
    ('Sick Leave',    'Medical / health related leave',              12.0, TRUE,  TRUE, NOW(6), NOW(6)),
    ('Earned Leave',  'Accrued annual leave',                        15.0, TRUE,  TRUE, NOW(6), NOW(6)),
    ('Unpaid Leave',  'Leave without pay; no balance restriction',   NULL, FALSE, TRUE, NOW(6), NOW(6));
