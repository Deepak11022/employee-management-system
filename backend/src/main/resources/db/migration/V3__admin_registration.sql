-- Administrator registration (additive only; no existing records changed)
-- Reuse `users`; no duplicate authentication table.
-- Source registration fields retained separately from organizational `employees` profile.

ALTER TABLE users
    ADD COLUMN first_name VARCHAR(100) NULL,
    ADD COLUMN last_name  VARCHAR(100) NULL,
    ADD COLUMN phone_number VARCHAR(30) NULL;

CREATE TABLE admin_registration_lock (
    id      BIGINT   NOT NULL PRIMARY KEY,
    claimed BOOLEAN  NOT NULL DEFAULT FALSE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO admin_registration_lock (id, claimed)
VALUES (1, FALSE)
ON DUPLICATE KEY UPDATE id = id;
