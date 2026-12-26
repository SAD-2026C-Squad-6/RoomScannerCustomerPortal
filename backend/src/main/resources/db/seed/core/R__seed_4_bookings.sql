-- Seed data 4 of 5 (#30): bookings and payments. Plan: docs/data/32-seed-data-plan.md sections 4.2 and 5.
-- now() is T in the plan, the moment of loading. D is its date in UTC.
-- Booking B7 has order id 4000...07, payment 4100...07, command 4300...07, quote qte_seed_b07 and booking bkg_seed_b07.

-- The hotels belong to Team 11, so we have no table for them. This helper table disappears when the file is loaded.
CREATE TEMP TABLE seed_hotel ON COMMIT DROP AS
SELECT h.*, c.time_zone
FROM (VALUES
    ('P1', 'a0000000-0000-4000-8000-000000000001', 'Saigon River Boutique', 'VN-HCM',
     'b0000000-0000-4000-8000-000000000001', 'Single/Twin Bed', 'SINGLE_TWIN', 7000, 'USD'),
    ('P2', 'a0000000-0000-4000-8000-000000000002', 'Ben Thanh Guesthouse', 'VN-HCM',
     'b0000000-0000-4000-8000-000000000002', 'Bunk Bed', 'BUNK', 3700, 'USD'),
    ('P3', 'a0000000-0000-4000-8000-000000000003', 'Harborview Hostel', 'AU-SYD',
     'b0000000-0000-4000-8000-000000000003', 'Single/Twin Bed', 'SINGLE_TWIN', 7800, 'USD'),
    ('P4', 'a0000000-0000-4000-8000-000000000004', 'Bondi Coast Suites', 'AU-SYD',
     'b0000000-0000-4000-8000-000000000004', 'Double Bed', 'DOUBLE', 16000, 'USD'),
    ('P5', 'a0000000-0000-4000-8000-000000000005', 'Yarra Laneway Inn', 'AU-MEL',
     'b0000000-0000-4000-8000-000000000005', 'Double Bed', 'DOUBLE', 12300, 'USD'),
    ('P6', 'a0000000-0000-4000-8000-000000000012', 'Hung Temple Hotel', 'VN-VTR',
     'b0000000-0000-4000-8000-000000000012', 'Single/Twin Bed', 'SINGLE_TWIN', 2900, 'USD')
) AS h (hotel, provider_id, provider_name, city_id, room_id, room_name, room_type, price_per_night, currency)
JOIN city c USING (city_id);

-- The orders. first_day counts from D (-9 = 9 days ago), ordered_days_ago counts back from now().
WITH booking (no, account_no, hotel, first_day, nights, rooms, adults, children, status, ordered_days_ago) AS (
    VALUES
        -- A1, Liv Parker: one booking for every state
        (1, 1, 'P3', 30, 2, 1, 2, 0, 'DRAFT', 2),      -- the payment failed
        (2, 1, 'P5', 40, 2, 1, 2, 0, 'PAID', 1),       -- not sent to Team 11 yet
        (3, 1, 'P4', 21, 2, 1, 2, 1, 'SENT', 1),       -- waiting for Team 11's answer
        (4, 1, 'P1', 25, 2, 1, 2, 0, 'UNKNOWN', 1),    -- the answer got lost
        (5, 1, 'P6', 10, 1, 1, 1, 0, 'REJECTED', 3),   -- no room left, money on its way back
        (6, 1, 'P3', 14, 3, 1, 2, 0, 'ACCEPTED', 1),   -- the hotel still has to approve it
        (7, 1, 'P5', 45, 3, 2, 3, 1, 'ACCEPTED', 4),   -- confirmed, can be cancelled
        (8, 1, 'P1', -9, 2, 1, 2, 0, 'ACCEPTED', 20),  -- past stay without a review
        (9, 1, 'P2', -60, 2, 1, 1, 0, 'ACCEPTED', 75), -- past stay, gets review R1 in Sprint 4
        (10, 1, 'P1', -90, 3, 1, 2, 0, 'ACCEPTED', 100), -- past stay, gets review R2 in Sprint 4
        (11, 1, 'P6', -45, 2, 1, 2, 0, 'ACCEPTED', 60), -- cancelled by Liv, money returned
        (12, 1, 'P4', 5, 2, 1, 2, 0, 'ACCEPTED', 10),  -- cancelled by the hotel, return payment failed
        -- A2, the Premium customer: 10% discount
        (13, 2, 'P4', 35, 2, 1, 2, 0, 'ACCEPTED', 5)
    UNION ALL
    -- A7: B14 to B46, past stays of one night for the reviews in Sprint 4, 3 days apart so they never overlap
    SELECT no, 7,
           CASE WHEN no <= 36 THEN 'P1' WHEN no <= 39 THEN 'P2' WHEN no <= 42 THEN 'P3' WHEN no <= 45 THEN 'P4' ELSE 'P1' END,
           -(3 * no - 19), 1, 1, 1, 0, 'ACCEPTED', 3 * no - 9
    FROM generate_series(14, 46) AS no
),
priced AS (
    SELECT b.*, h.*,
           (now() AT TIME ZONE 'UTC')::date + b.first_day AS check_in,
           now() - b.ordered_days_ago * interval '1 day' AS created_at,
           b.nights * b.rooms * h.price_per_night AS subtotal,
           CASE WHEN b.no = 13 THEN 3200 ELSE 0 END AS discount
    FROM booking b
    JOIN seed_hotel h USING (hotel)
)
INSERT INTO booking_order (order_id, customer_id, provider_id, room_id, quote_id, quote_expires_at, check_in, check_out,
                           property_time_zone, quantity, adults, children, membership_at_quote, discount_package_id,
                           discount_package_version, subtotal_minor, discount_minor, total_minor, currency,
                           room_snapshot, status, created_at)
SELECT ('40000000-0000-4000-8000-' || lpad(no::text, 12, '0'))::uuid,
       ('10000000-0000-4000-8000-' || lpad(account_no::text, 12, '0'))::uuid,
       provider_id, room_id, 'qte_seed_b' || lpad(no::text, 2, '0'), created_at + interval '15 minutes',
       check_in, check_in + nights, time_zone, rooms, adults, children,
       CASE WHEN no = 13 THEN 'PREMIUM' ELSE 'STANDARD' END,
       CASE WHEN no = 13 THEN 'c0000000-0000-4000-8000-000000000004' END,
       CASE WHEN no = 13 THEN 1 END,
       subtotal, discount, subtotal - discount, currency,
       jsonb_build_object('providerName', provider_name, 'roomName', room_name, 'roomType', room_type,
                          'images', '[]'::jsonb),
       status, created_at
FROM priced
ON CONFLICT DO NOTHING;

-- The tables below are built from the seeded orders, so amounts and dates always match. right(id, 12) is the booking's
-- number in the id, and right(quote_id, 3) is its label, such as b07.

-- One payment per order. Only B1's failed.
INSERT INTO payment_attempt (payment_id, order_id, gateway, gateway_payment_ref, idempotency_key, amount_minor, currency,
                             status, failure_reason, created_at, succeeded_at)
SELECT ('41000000-0000-4000-8000-' || right(order_id::text, 12))::uuid, order_id, 'STRIPE_SANDBOX',
       CASE WHEN quote_id <> 'qte_seed_b01' THEN 'pi_seed_' || right(quote_id, 3) END,
       ('41000000-0000-4000-8000-' || right(order_id::text, 12))::uuid, total_minor, currency,
       CASE WHEN quote_id = 'qte_seed_b01' THEN 'FAILED' ELSE 'SUCCEEDED' END,
       CASE WHEN quote_id = 'qte_seed_b01' THEN 'card_declined: insufficient_funds' END,
       created_at + interval '2 minutes',
       CASE WHEN quote_id <> 'qte_seed_b01' THEN created_at + interval '5 minutes' END
FROM booking_order
WHERE quote_id LIKE 'qte\_seed\_b%'
ON CONFLICT DO NOTHING;

-- "Please book this", sent to Team 11 after the payment. B1 is not paid and B2 is not sent, so they have none.
-- request_id stays empty: a row in kafka_request would be sent for real when the app starts.
INSERT INTO booking_command (command_id, order_id, kind, status, failure_code, created_at, resolved_at)
SELECT ('43000000-0000-4000-8000-' || right(order_id::text, 12))::uuid, order_id, 'CREATE', status,
       CASE WHEN status = 'REJECTED' THEN 'INSUFFICIENT_AVAILABILITY' END,
       created_at + interval '6 minutes',
       CASE WHEN status IN ('ACCEPTED', 'REJECTED') THEN created_at + interval '10 minutes' END
FROM booking_order
WHERE quote_id LIKE 'qte\_seed\_b%' AND status NOT IN ('DRAFT', 'PAID')
ON CONFLICT DO NOTHING;

-- "Please cancel this": Liv cancelled B11. B12 has none, because the hotel cancelled it.
INSERT INTO booking_command (command_id, order_id, kind, status, created_at, resolved_at) VALUES
    ('43000000-0000-4000-8000-000000000111', '40000000-0000-4000-8000-000000000011', 'CANCEL', 'ACCEPTED',
     now() - interval '50 days 1 minute', now() - interval '50 days')
ON CONFLICT DO NOTHING;

-- Our copy of Team 11's booking, for the orders they accepted. Team 11 counts every change in partner_version:
-- 1 = accepted, 2 = confirmed, 3 = cancelled. B6 still waits for approval; B11 and B12 were confirmed, then cancelled.
INSERT INTO booking_mirror (booking_ref, order_id, booking_status, partner_version, original_payment_ref,
                            confirmed_at, cancelled_by, cancelled_at)
SELECT 'bkg_seed_' || right(o.quote_id, 3), o.order_id,
       CASE o.quote_id WHEN 'qte_seed_b06' THEN 'PENDING_APPROVAL'
                       WHEN 'qte_seed_b11' THEN 'CANCELLED'
                       WHEN 'qte_seed_b12' THEN 'CANCELLED' ELSE 'CONFIRMED' END,
       CASE o.quote_id WHEN 'qte_seed_b06' THEN 1
                       WHEN 'qte_seed_b11' THEN 3
                       WHEN 'qte_seed_b12' THEN 3 ELSE 2 END,
       p.gateway_payment_ref,
       CASE WHEN o.quote_id <> 'qte_seed_b06' THEN o.created_at + interval '1 day' END,
       CASE o.quote_id WHEN 'qte_seed_b11' THEN 'CUSTOMER'
                       WHEN 'qte_seed_b12' THEN 'RECEPTIONIST' END,
       CASE o.quote_id WHEN 'qte_seed_b11' THEN now() - interval '50 days'
                       WHEN 'qte_seed_b12' THEN now() - interval '2 days' END
FROM booking_order o
JOIN payment_attempt p ON p.order_id = o.order_id AND p.status = 'SUCCEEDED'
WHERE o.quote_id LIKE 'qte\_seed\_b%' AND o.status = 'ACCEPTED'
ON CONFLICT DO NOTHING;

-- Money going back to the customer: the full amount of the payment. B5 has no booking, because it was rejected.
INSERT INTO return_payout (return_payout_id, payment_id, booking_ref, payout_ref, amount_minor, currency, status,
                           failure_reason, partner_version, updated_at)
SELECT m.return_payout_id, p.payment_id, m.booking_ref, m.payout_ref, p.amount_minor, p.currency, m.status,
       m.failure_reason, m.partner_version, m.updated_at
FROM (VALUES
    ('44000000-0000-4000-8000-000000000001'::uuid, '41000000-0000-4000-8000-000000000005'::uuid,
     NULL, NULL, 'PENDING', NULL, 2, now() - interval '3 days' + interval '10 minutes'),
    ('44000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000011',
     'bkg_seed_b11', 'po_seed_b11', 'SUCCEEDED', NULL, 5, now() - interval '48 days'),
    ('44000000-0000-4000-8000-000000000003', '41000000-0000-4000-8000-000000000012',
     'bkg_seed_b12', NULL, 'FAILED', 'payout_failed: recipient_account_invalid', 5, now() - interval '2 days')
) AS m (return_payout_id, payment_id, booking_ref, payout_ref, status, failure_reason, partner_version, updated_at)
JOIN payment_attempt p USING (payment_id)
ON CONFLICT DO NOTHING;
