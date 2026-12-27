-- Initial databases for a local/classroom MySQL 8 instance.
-- Run with an account that may create databases, for example:
--   mysql -h 127.0.0.1 -P 3306 -u root -p < scripts/create-databases.sql
-- Production deployment should create a restricted application account separately.

CREATE DATABASE IF NOT EXISTS campus_event
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS campus_event_test
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

-- Tables are created idempotently by the application from:
--   backend/src/main/resources/db/schema.sql
