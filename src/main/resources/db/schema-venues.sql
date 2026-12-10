-- Apply manually against MySQL before starting the app (ddl-auto=validate).
-- Depends on existing `users` table (see schema-users.sql).

CREATE TABLE IF NOT EXISTS addresses (
    id BIGINT NOT NULL AUTO_INCREMENT,
    street VARCHAR(255) NOT NULL,
    city VARCHAR(255) NOT NULL,
    state VARCHAR(255) NOT NULL,
    country VARCHAR(255) NOT NULL,
    pincode VARCHAR(255) NOT NULL,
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
