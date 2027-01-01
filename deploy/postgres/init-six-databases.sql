-- Initializes all 6 logically isolated EduTrack databases on a single PostgreSQL 16
-- server for the cost-controlled public demo deployment (ADR 0007 / Issues #72, #75).
-- Logical database-per-service ownership is strictly preserved.

CREATE DATABASE identity_db;
CREATE DATABASE student_db;
CREATE DATABASE classroom_db;
CREATE DATABASE activity_db;
CREATE DATABASE grade_db;
CREATE DATABASE notification_db;
