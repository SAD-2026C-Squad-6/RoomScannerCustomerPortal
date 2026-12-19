-- #75 is outside this branch. Model only the referenced key, never a production booking.
CREATE TABLE booking_mirror(booking_ref varchar(64) PRIMARY KEY);
