-- Reference data (#75, data dictionary section 5). Rows come from the seed loader (#30), like country.
-- Every money column in the core database points at currency; city is CP's copy of Team 11's city list.
CREATE TABLE currency (
    code                char(3)  PRIMARY KEY,
    minor_unit_exponent smallint NOT NULL,
    name                text     NOT NULL,

    CONSTRAINT ck_currency_code     CHECK (code ~ '^[A-Z]{3}$'),
    CONSTRAINT ck_currency_exponent CHECK (minor_unit_exponent BETWEEN 0 AND 3)
);

CREATE TABLE city (
    city_id      text    PRIMARY KEY,
    country_code char(2) NOT NULL REFERENCES country (country_code),
    name         text    NOT NULL,
    time_zone    text    NOT NULL,

    CONSTRAINT ck_city_id_not_blank        CHECK (btrim(city_id) <> ''),
    CONSTRAINT ck_city_time_zone_not_blank CHECK (btrim(time_zone) <> '')
);

CREATE INDEX ix_city_country ON city (country_code);
