-- Seed data 3 of 5 (#30): Premium, events and favourites. Plan: docs/data/32-seed-data-plan.md sections 5.2 and 6.
-- now() is T in the plan, the moment of loading. D is its date in UTC, so it doesn't depend on the computer.

-- A customer is Premium while now() is inside a PAID period. There is no flag.
INSERT INTO premium_subscription (subscription_id, customer_id, purchase_key, amount_minor, currency, purchase_status,
                                  starts_at, ends_at, payment_ref, expiry_notified_at, created_at) VALUES
    -- S1: A2 is Premium now
    ('20000000-0000-4000-8000-000000000001', '10000000-0000-4000-8000-000000000002',
     '20000000-0000-4000-8000-000000000001', 10000, 'USD', 'PAID',
     now() - interval '30 days', now() - interval '30 days' + interval '1 year', 'pi_seed_s01', NULL,
     now() - interval '30 days 10 minutes'),
    -- S2: A3's Premium has ended. Already notified, so the daily job doesn't send the email again.
    ('20000000-0000-4000-8000-000000000002', '10000000-0000-4000-8000-000000000003',
     '20000000-0000-4000-8000-000000000002', 10000, 'USD', 'PAID',
     now() - interval '35 days' - interval '1 year', now() - interval '35 days', 'pi_seed_s02', now() - interval '35 days',
     now() - interval '35 days' - interval '1 year' - interval '10 minutes')
ON CONFLICT DO NOTHING;

-- PS1 and PS2: the payment of each membership. Amount, reference and dates come from the membership.
-- idempotency_key is worked out from the purchase key, the same way as the payment code does it (plan section 2).
INSERT INTO payment_attempt (payment_id, subscription_id, gateway, gateway_payment_ref, idempotency_key,
                             amount_minor, currency, status, created_at, succeeded_at)
SELECT p.payment_id, s.subscription_id, 'STRIPE_SANDBOX', s.payment_ref, p.idempotency_key,
       s.amount_minor, s.currency, 'SUCCEEDED', s.starts_at - interval '5 minutes', s.starts_at
FROM (VALUES
    ('42000000-0000-4000-8000-000000000001'::uuid, '20000000-0000-4000-8000-000000000001'::uuid,
     '6672143b-6aa7-3b92-b44b-bd82c54f4b4b'::uuid),
    ('42000000-0000-4000-8000-000000000002', '20000000-0000-4000-8000-000000000002',
     '0cdb66d6-790d-3d71-9071-745a74cb841b')
) AS p (payment_id, subscription_id, idempotency_key)
JOIN premium_subscription s USING (subscription_id)
ON CONFLICT DO NOTHING;

-- Events, created by the admin A8. first_day and last_day count from D; the times are the city's local time.
INSERT INTO regional_event (event_id, city_id, created_by_account_id, name, description, location,
                            starts_at, ends_at, status, version, created_at)
SELECT e.event_id, city_id, '10000000-0000-4000-8000-000000000008', e.name, e.description, e.location,
       ((now() AT TIME ZONE 'UTC')::date + e.first_day + e.start_time) AT TIME ZONE c.time_zone,
       ((now() AT TIME ZONE 'UTC')::date + e.last_day + e.end_time) AT TIME ZONE c.time_zone,
       e.status, e.version, now() - interval '20 days'
FROM (VALUES
    -- E1: on right now
    ('30000000-0000-4000-8000-000000000001'::uuid, 'AU-MEL', 'Yarra Riverside Food Week',
     'Food stalls and cooking shows along the Yarra. Local chefs cook with produce from Victoria.',
     'Southbank Promenade', -1, time '10:00', 5, time '22:00', 'PUBLISHED', 1),
    -- E2: less than 2 months away, so the notice of a new favourite is due at once
    ('30000000-0000-4000-8000-000000000002', 'VN-HCM', 'Saigon Street Music Nights',
     'Three evenings of live music on the walking street. Entry is free.',
     'Nguyen Hue Walking Street', 20, '18:00', 22, '22:00', 'PUBLISHED', 1),
    -- E3: more than 2 months away, so the notice comes later
    ('30000000-0000-4000-8000-000000000003', 'AU-SYD', 'Harbour Lights Festival',
     'Light shows on the harbour every evening. The best view is from Circular Quay.',
     'Circular Quay', 100, '18:00', 107, '23:00', 'PUBLISHED', 1),
    -- E4: far away and nobody's favourite
    ('30000000-0000-4000-8000-000000000004', 'VN-VTR', 'Hung Temple Culture Days',
     'Folk songs, traditional games and food stalls near the Hung Temple.',
     'Hung Temple', 150, '08:00', 153, '20:00', 'PUBLISHED', 1),
    -- E5: cancelled, so customers must not see it. Cancelling is an edit, which makes it version 2.
    ('30000000-0000-4000-8000-000000000005', 'VN-HCM', 'Mekong Boat Parade',
     'Decorated boats on the Saigon River, with music on the wharf.',
     'Bach Dang Wharf', 60, '09:00', 60, '17:00', 'CANCELLED', 2)
) AS e (event_id, city_id, name, description, location, first_day, start_time, last_day, end_time, status, version)
JOIN city c USING (city_id)
ON CONFLICT DO NOTHING;

-- F1: A2's favourite E2. It was due at once and its notice is already sent.
INSERT INTO event_favorite (favorite_id, customer_id, event_id, created_at, notify_at, notified_at,
                            scheduled_event_version) VALUES
    ('31000000-0000-4000-8000-000000000001', '10000000-0000-4000-8000-000000000002',
     '30000000-0000-4000-8000-000000000002',
     now() - interval '5 days', now() - interval '5 days', now() - interval '5 days', 1)
ON CONFLICT DO NOTHING;

-- F2: A2's favourite E3. Its notice is due at 00:00 city time, 2 months and 1 day before the start date.
INSERT INTO event_favorite (favorite_id, customer_id, event_id, created_at, notify_at, scheduled_event_version)
SELECT '31000000-0000-4000-8000-000000000002', '10000000-0000-4000-8000-000000000002', e.event_id,
       now() - interval '5 days',
       ((e.starts_at AT TIME ZONE c.time_zone)::date - interval '2 months' - interval '1 day') AT TIME ZONE c.time_zone,
       e.version
FROM regional_event e
JOIN city c USING (city_id)
WHERE e.event_id = '30000000-0000-4000-8000-000000000003'
ON CONFLICT DO NOTHING;
