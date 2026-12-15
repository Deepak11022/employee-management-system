-- Managed designations + seed IT departments/designations (idempotent)
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS designations (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    name       VARCHAR(100) NOT NULL,
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_designations_name UNIQUE (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Seed IT designations (no duplicates)
INSERT IGNORE INTO designations (name, active, created_at, updated_at)
VALUES
    ('Intern', TRUE, NOW(6), NOW(6)),
    ('Trainee Software Engineer', TRUE, NOW(6), NOW(6)),
    ('Junior Software Developer', TRUE, NOW(6), NOW(6)),
    ('Software Developer', TRUE, NOW(6), NOW(6)),
    ('Senior Software Developer', TRUE, NOW(6), NOW(6)),
    ('Lead Software Engineer', TRUE, NOW(6), NOW(6)),
    ('Technical Lead', TRUE, NOW(6), NOW(6)),
    ('Software Architect', TRUE, NOW(6), NOW(6)),
    ('Java Developer', TRUE, NOW(6), NOW(6)),
    ('Senior Java Developer', TRUE, NOW(6), NOW(6)),
    ('.NET Developer', TRUE, NOW(6), NOW(6)),
    ('React Developer', TRUE, NOW(6), NOW(6)),
    ('Angular Developer', TRUE, NOW(6), NOW(6)),
    ('Full Stack Developer', TRUE, NOW(6), NOW(6)),
    ('Backend Developer', TRUE, NOW(6), NOW(6)),
    ('Frontend Developer', TRUE, NOW(6), NOW(6)),
    ('Android Developer', TRUE, NOW(6), NOW(6)),
    ('QA Engineer', TRUE, NOW(6), NOW(6)),
    ('Automation Test Engineer', TRUE, NOW(6), NOW(6)),
    ('DevOps Engineer', TRUE, NOW(6), NOW(6)),
    ('Cloud Engineer', TRUE, NOW(6), NOW(6)),
    ('Data Analyst', TRUE, NOW(6), NOW(6)),
    ('Data Scientist', TRUE, NOW(6), NOW(6)),
    ('AI/ML Engineer', TRUE, NOW(6), NOW(6)),
    ('Database Administrator', TRUE, NOW(6), NOW(6)),
    ('UI/UX Designer', TRUE, NOW(6), NOW(6)),
    ('Cybersecurity Engineer', TRUE, NOW(6), NOW(6)),
    ('System Administrator', TRUE, NOW(6), NOW(6)),
    ('Business Analyst', TRUE, NOW(6), NOW(6)),
    ('Project Manager', TRUE, NOW(6), NOW(6)),
    ('Product Manager', TRUE, NOW(6), NOW(6)),
    ('Engineering Manager', TRUE, NOW(6), NOW(6)),
    ('IT Manager', TRUE, NOW(6), NOW(6)),
    ('CTO', TRUE, NOW(6), NOW(6))
;

-- Seed IT departments (no duplicates; preserves existing records)
INSERT IGNORE INTO departments (name, code, description, head_employee_id, created_at, updated_at)
VALUES
    ('Software Development', 'SWDEV', 'Core software development and engineering', NULL, NOW(6), NOW(6)),
    ('Frontend Development', 'FEDEV', 'Web and UI frontend engineering', NULL, NOW(6), NOW(6)),
    ('Backend Development', 'BEDEV', 'Server-side and API engineering', NULL, NOW(6), NOW(6)),
    ('Full Stack Development', 'FSDEV', 'End-to-end application development', NULL, NOW(6), NOW(6)),
    ('Java Development', 'JAVADEV', 'Java and JVM-based application development', NULL, NOW(6), NOW(6)),
    ('.NET Development', 'DOTNETDEV', '.NET and Microsoft stack development', NULL, NOW(6), NOW(6)),
    ('Mobile App Development', 'MOBILEDEV', 'Mobile application development', NULL, NOW(6), NOW(6)),
    ('Quality Assurance (QA)', 'QA', 'Quality assurance and software testing', NULL, NOW(6), NOW(6)),
    ('DevOps & Cloud Engineering', 'DEVOPS', 'DevOps, CI/CD, and cloud infrastructure', NULL, NOW(6), NOW(6)),
    ('Data Science & Analytics', 'DSA', 'Data science, analytics, and reporting', NULL, NOW(6), NOW(6)),
    ('Artificial Intelligence & Machine Learning', 'AIML', 'AI/ML research and engineering', NULL, NOW(6), NOW(6)),
    ('Cybersecurity', 'CYBERSEC', 'Security engineering and operations', NULL, NOW(6), NOW(6)),
    ('Database Administration', 'DBA', 'Database administration and management', NULL, NOW(6), NOW(6)),
    ('UI/UX Design', 'UIUX', 'User interface and experience design', NULL, NOW(6), NOW(6)),
    ('IT Support & Infrastructure', 'ITSUPPORT', 'IT support and infrastructure services', NULL, NOW(6), NOW(6)),
    ('Network Administration', 'NETADMIN', 'Network operations and administration', NULL, NOW(6), NOW(6)),
    ('Business Analysis', 'BA', 'Business analysis and requirements', NULL, NOW(6), NOW(6)),
    ('Project Management', 'PM', 'Project planning and delivery', NULL, NOW(6), NOW(6)),
    ('Product Management', 'PRDMGMT', 'Product strategy and management', NULL, NOW(6), NOW(6)),
    ('Technical Support', 'TECHSUPPORT', 'Technical customer and product support', NULL, NOW(6), NOW(6)),
    ('IT Administration', 'ITADMIN', 'IT administration and governance', NULL, NOW(6), NOW(6))
;

