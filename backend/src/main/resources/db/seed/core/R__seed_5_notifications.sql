-- Seed data 5 of 5 (#30): the notices. Plan: docs/data/32-seed-data-plan.md section 8.
-- content_snapshot is JSON with the title, the text and the details, with the field names of the API contract (9a).
-- dedupe_key = customer : channel : what happened, so the same notice is never saved twice (#35 section 4).
-- All notices are SENT: a PENDING one would be sent for real when the app starts. Only in-app notices are published.

-- N1: A2's favourite F1 (event E2) is coming up.
INSERT INTO notification (notification_id, customer_id, kind, event_id, favorite_instance_id, event_version, channel,
                          content_snapshot, dedupe_key, delivery_status, published_at, created_at, delivered_at)
SELECT '60000000-0000-4000-8000-000000000001', f.customer_id, 'EVENT', e.event_id, f.favorite_id, f.scheduled_event_version,
       'IN_APP',
       jsonb_build_object(
           'title', e.name || ' is coming up',
           'body', 'Two top-rated places to stay in Ho Chi Minh City.',
           'event', jsonb_build_object('eventId', e.event_id, 'name', e.name, 'cityId', e.city_id, 'location', e.location,
                                       'startsAt', to_char(e.starts_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"')),
           'searchLink', '/search?cityId=' || e.city_id),
       f.customer_id || ':IN_APP:EVENT:' || f.favorite_id || ':' || f.scheduled_event_version,
       'SENT', f.notified_at, f.notified_at, f.notified_at
FROM event_favorite f
JOIN regional_event e USING (event_id)
WHERE f.favorite_id = '31000000-0000-4000-8000-000000000001'
ON CONFLICT DO NOTHING;

-- The two hotels of N1, best rating first. No logo yet.
INSERT INTO notification_suggestion (notification_id, rank, provider_id, provider_name, provider_type, room_name, room_type,
                                     overall_rating, nightly_amount_minor, currency) VALUES
    ('60000000-0000-4000-8000-000000000001', 1, 'a0000000-0000-4000-8000-000000000002', 'Ben Thanh Guesthouse',
     'HOMESTAY', 'Bunk Bed', 'BUNK', 4.25, 950000, 'VND'),
    ('60000000-0000-4000-8000-000000000001', 2, 'a0000000-0000-4000-8000-000000000001', 'Saigon River Boutique',
     'HOTEL', 'Single/Twin Bed', 'SINGLE_TWIN', 3.96, 1800000, 'VND')
ON CONFLICT DO NOTHING;

-- N2 to N4: Premium started (A2) and ended (A3). The end is also emailed (N4).
INSERT INTO notification (notification_id, customer_id, kind, subscription_id, channel, content_snapshot, dedupe_key,
                          delivery_status, published_at, created_at, delivered_at, read_at)
SELECT n.notification_id, s.customer_id, 'SUBSCRIPTION', s.subscription_id, n.channel,
       jsonb_build_object('title', n.title, 'body', n.body, 'subscription',
                          jsonb_build_object('activeTo', (s.ends_at AT TIME ZONE 'UTC')::date)),
       s.customer_id || ':' || n.channel || ':' || n.what || ':' || s.subscription_id,
       'SENT', CASE WHEN n.channel = 'IN_APP' THEN n.created_at END, n.created_at, n.created_at, n.read_at
FROM (VALUES
    ('60000000-0000-4000-8000-000000000002'::uuid, '20000000-0000-4000-8000-000000000001'::uuid, 'IN_APP', 'PREMIUM_ACTIVATED',
     'Your Premium membership is active', 'You can now see regional events and get Premium discounts.',
     now() - interval '30 days', now() - interval '29 days'),
    ('60000000-0000-4000-8000-000000000003', '20000000-0000-4000-8000-000000000002', 'IN_APP', 'PREMIUM_EXPIRED',
     'Your Premium membership has ended', 'Renew for USD 100 a year to see regional events again.',
     now() - interval '35 days', NULL),
    ('60000000-0000-4000-8000-000000000004', '20000000-0000-4000-8000-000000000002', 'EMAIL', 'PREMIUM_EXPIRED',
     'Your Premium membership has ended', 'Renew for USD 100 a year to see regional events again.',
     now() - interval '35 days', NULL)
) AS n (notification_id, subscription_id, channel, what, title, body, created_at, read_at)
JOIN premium_subscription s USING (subscription_id)
ON CONFLICT DO NOTHING;

-- N5 to N9: news about Liv's bookings. Only a confirmation is also emailed (N6).
-- version is Team 11's number for what happened. payout_status is the state at that moment, not today's.
INSERT INTO notification (notification_id, customer_id, kind, order_id, channel, content_snapshot, dedupe_key,
                          delivery_status, published_at, created_at, delivered_at, read_at)
SELECT n.notification_id, o.customer_id, 'BOOKING', o.order_id, n.channel,
       jsonb_build_object('title', n.title, 'body', n.body, 'booking',
                          jsonb_build_object('orderId', o.order_id, 'bookingRef', m.booking_ref,
                                             'bookingStatus', n.booking_status, 'returnPayoutStatus', n.payout_status)),
       o.customer_id || ':' || n.channel || ':BOOKING:' || o.order_id || ':' || n.version,
       'SENT', CASE WHEN n.channel = 'IN_APP' THEN n.created_at END, n.created_at, n.created_at, n.read_at
FROM (VALUES
    ('60000000-0000-4000-8000-000000000005'::uuid, 'qte_seed_b07', 2, 'IN_APP', 'CONFIRMED', NULL,
     'Your booking is confirmed', 'Yarra Laneway Inn confirmed your booking.',
     now() - interval '3 days', NULL::timestamptz),
    ('60000000-0000-4000-8000-000000000006', 'qte_seed_b07', 2, 'EMAIL', 'CONFIRMED', NULL,
     'Your booking is confirmed', 'Yarra Laneway Inn confirmed your booking.',
     now() - interval '3 days', NULL),
    ('60000000-0000-4000-8000-000000000007', 'qte_seed_b11', 3, 'IN_APP', 'CANCELLED', 'PENDING',
     'Your booking was cancelled', 'Your booking at Hung Temple Hotel was cancelled. Your money is on its way back.',
     now() - interval '50 days', now() - interval '49 days'),
    ('60000000-0000-4000-8000-000000000008', 'qte_seed_b11', 5, 'IN_APP', 'CANCELLED', 'SUCCEEDED',
     'Your money has been returned', 'We returned 1,500,000 VND for your booking at Hung Temple Hotel.',
     now() - interval '48 days', now() - interval '47 days'),
    ('60000000-0000-4000-8000-000000000009', 'qte_seed_b05', 1, 'IN_APP', 'REJECTED', 'PENDING',
     'Your booking was not accepted', 'Hung Temple Hotel has no room left for your dates. Your money is on its way back.',
     now() - interval '3 days' + interval '10 minutes', NULL)
) AS n (notification_id, quote_id, version, channel, booking_status, payout_status, title, body, created_at, read_at)
JOIN booking_order o USING (quote_id)
LEFT JOIN booking_mirror m USING (order_id)
ON CONFLICT DO NOTHING;
