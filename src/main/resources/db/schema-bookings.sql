-- Apply manually against MySQL before starting the app (ddl-auto=validate).
-- Depends on schema-venues.sql (venues, halls, pricing) and schema-users.sql.
-- Ordering: addresses/pricing first, then bookings → booking_halls → payments.

CREATE TABLE IF NOT EXISTS bookings (
    id BIGINT NOT NULL AUTO_INCREMENT,
    venue_id BIGINT NOT NULL,
    booker_id BIGINT NOT NULL,
    start_date_time TIMESTAMP(6) NOT NULL,
    end_date_time TIMESTAMP(6) NOT NULL,
    guest_count INT NOT NULL,
    notes VARCHAR(2000) NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_bookings_venue FOREIGN KEY (venue_id) REFERENCES venues (id),
    CONSTRAINT fk_bookings_booker FOREIGN KEY (booker_id) REFERENCES users (id),
    INDEX idx_bookings_venue_id (venue_id),
    INDEX idx_bookings_booker_id (booker_id),
    INDEX idx_bookings_status (status)
);

CREATE TABLE IF NOT EXISTS booking_halls (
    booking_id BIGINT NOT NULL,
    hall_id BIGINT NOT NULL,
    PRIMARY KEY (booking_id, hall_id),
    CONSTRAINT fk_booking_halls_booking FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT fk_booking_halls_hall FOREIGN KEY (hall_id) REFERENCES halls (id),
    INDEX idx_booking_halls_hall_id (hall_id)
);

CREATE TABLE IF NOT EXISTS payments (
    id BIGINT NOT NULL AUTO_INCREMENT,
    booking_id BIGINT NOT NULL,
    amount DECIMAL(12, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    provider VARCHAR(32) NOT NULL,
    provider_order_id VARCHAR(255) NULL,
    provider_payment_id VARCHAR(255) NULL,
    provider_signature VARCHAR(255) NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_payments_booking_id UNIQUE (booking_id),
    CONSTRAINT uk_payments_provider_order_id UNIQUE (provider_order_id),
    CONSTRAINT fk_payments_booking FOREIGN KEY (booking_id) REFERENCES bookings (id)
);
