-- account: selectable country-of-residence list (data dictionary: country; CP-REG-S04).
-- Rows are loaded by the seed-data loader (#30).
CREATE TABLE country (
    country_code char(2) PRIMARY KEY CHECK (country_code ~ '^[A-Z]{2}$'),
    name         text    NOT NULL
);
