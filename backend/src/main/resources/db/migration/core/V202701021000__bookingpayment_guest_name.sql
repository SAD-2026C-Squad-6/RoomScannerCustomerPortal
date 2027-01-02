-- The name of the guest who checks in, asked when the customer books (CP-BOOK-S01). Team 11's receptionist sees it and
-- searches by it. It is on the order and not on the customer: the form fields of a registration are fixed (CP-REG-S01),
-- and somebody can book for another person. Orders from before today, and the test data, get 'Guest'.
ALTER TABLE booking_order
    ADD COLUMN guest_name varchar(100) NOT NULL DEFAULT 'Guest',
    ADD CONSTRAINT ck_booking_order_guest_name CHECK (btrim(guest_name) <> '');
