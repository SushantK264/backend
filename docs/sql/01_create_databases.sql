-- UNITECH Child Part Traceability Management System
-- Database Provisioning Script (MySQL 8.0.x)

CREATE DATABASE IF NOT EXISTS auth_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS master_data_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS store_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS production_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS qa_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS traceability_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- Example least-privileged production DB user (replace password before running in UAT/Prod):
-- CREATE USER IF NOT EXISTS 'unitech_app'@'localhost' IDENTIFIED BY 'STRONG_PASSWORD_HERE';
-- GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, INDEX, ALTER, REFERENCES ON auth_db.* TO 'unitech_app'@'localhost';
-- GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, INDEX, ALTER, REFERENCES ON master_data_db.* TO 'unitech_app'@'localhost';
-- GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, INDEX, ALTER, REFERENCES ON store_db.* TO 'unitech_app'@'localhost';
-- GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, INDEX, ALTER, REFERENCES ON production_db.* TO 'unitech_app'@'localhost';
-- GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, INDEX, ALTER, REFERENCES ON qa_db.* TO 'unitech_app'@'localhost';
-- GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, INDEX, ALTER, REFERENCES ON traceability_db.* TO 'unitech_app'@'localhost';
-- FLUSH PRIVILEGES;
