-- Apply manually against MySQL before starting the app (ddl-auto=validate).
-- Depends on existing `users` table (see schema-users.sql).
--
-- Migration notes for existing databases:
-- 1) Backfill address contacts before enforcing NOT NULL, e.g.:
--    ALTER TABLE addresses ADD COLUMN email VARCHAR(255) NULL, ADD COLUMN phone VARCHAR(255) NULL;
--    UPDATE addresses SET email = 'unknown@example.com', phone = '0000000000'
--     WHERE email IS NULL OR phone IS NULL;
--    ALTER TABLE addresses MODIFY email VARCHAR(255) NOT NULL, MODIFY phone VARCHAR(255) NOT NULL;
-- 2) Create pricing rows for every existing hall before validate, e.g.:
--    INSERT INTO pricing (hall_id, amount, currency, created_at, updated_at)
--    SELECT h.id, 1.00, 'INR', CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6)
--    FROM halls h
--    LEFT JOIN pricing p ON p.hall_id = h.id
--    WHERE p.id IS NULL;
-- Ordering for upgrades: addresses alter → pricing → then schema-bookings.sql.

CREATE TABLE IF NOT EXISTS addresses (
    id BIGINT NOT NULL AUTO_INCREMENT,
    street VARCHAR(255) NOT NULL,
    city VARCHAR(255) NOT NULL,
    state VARCHAR(255) NOT NULL,
    country VARCHAR(255) NOT NULL,
    pincode VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL,
    phone VARCHAR(255) NOT NULL,
    latitude DOUBLE NULL,
    longitude DOUBLE NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS venues (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(255) NOT NULL,
    address_id BIGINT NOT NULL,
    owner_id BIGINT NOT NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_venues_address_id UNIQUE (address_id),
    CONSTRAINT fk_venues_address FOREIGN KEY (address_id) REFERENCES addresses (id),
    CONSTRAINT fk_venues_owner FOREIGN KEY (owner_id) REFERENCES users (id),
    INDEX idx_venues_owner_id (owner_id),
    INDEX idx_venues_status (status)
);

CREATE TABLE IF NOT EXISTS halls (
    id BIGINT NOT NULL AUTO_INCREMENT,
    venue_id BIGINT NOT NULL,
    name VARCHAR(255) NOT NULL,
    capacity INT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_halls_venue FOREIGN KEY (venue_id) REFERENCES venues (id),
    INDEX idx_halls_venue_id (venue_id)
);

CREATE TABLE IF NOT EXISTS hall_activities (
    hall_id BIGINT NOT NULL,
    activity VARCHAR(255) NOT NULL,
    CONSTRAINT fk_hall_activities_hall FOREIGN KEY (hall_id) REFERENCES halls (id)
);

CREATE TABLE IF NOT EXISTS hall_offerings (
    hall_id BIGINT NOT NULL,
    offering VARCHAR(255) NOT NULL,
    CONSTRAINT fk_hall_offerings_hall FOREIGN KEY (hall_id) REFERENCES halls (id)
);

CREATE TABLE IF NOT EXISTS pricing (
    id BIGINT NOT NULL AUTO_INCREMENT,
    hall_id BIGINT NOT NULL,
    amount DECIMAL(12, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_pricing_hall_id UNIQUE (hall_id),
    CONSTRAINT fk_pricing_hall FOREIGN KEY (hall_id) REFERENCES halls (id)
);
