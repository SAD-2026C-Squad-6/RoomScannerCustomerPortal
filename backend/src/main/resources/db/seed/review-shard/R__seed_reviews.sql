-- Test reviews (#138), for both review shards. Plan: docs/data/32-seed-data-plan.md section 7.
-- The same file runs on each shard. ShardDirectory fills in the shard number, and only that shard's hotels are loaded.
-- now() is T in the plan, the moment of loading. D is its date in UTC, the same as in core/R__seed_4_bookings.sql.
-- Review R1 has id 5000...01. The categories and the 18 options come from the migration V202612220902.

-- The hotels with reviews. The helper tables disappear when the file is loaded.
CREATE TEMP TABLE seed_hotel ON COMMIT DROP AS
SELECT hotel, provider_id, time_zone
FROM (VALUES
    ('P1', 'a0000000-0000-4000-8000-000000000001', 'Asia/Ho_Chi_Minh', 1),
    ('P2', 'a0000000-0000-4000-8000-000000000002', 'Asia/Ho_Chi_Minh', 0),
    ('P3', 'a0000000-0000-4000-8000-000000000003', 'Australia/Sydney', 1),
    ('P4', 'a0000000-0000-4000-8000-000000000004', 'Australia/Sydney', 0)
) AS h (hotel, provider_id, time_zone, shard_no)
WHERE shard_no = ${shard};

-- One line per review, as in the plan. The ticks are the chosen options: '12' = both, '' = none.
CREATE TEMP TABLE seed_review ON COMMIT DROP AS
WITH written (no, booking_no, hotel, overall, service, service_ticks, friendliness, friendliness_ticks, room, room_ticks,
              comment) AS (VALUES
    (1,  9,  'P2', 5, 5, '12', 5, '1',  4, '1',  'Very kind hosts and a great breakfast.'),
    (2,  10, 'P1', 4, 4, '1',  5, '2',  4, '1',  'Great stay, I would come back.'),
    (3,  14, 'P1', 5, 5, '12', 5, '1',  4, '1',  'Great location next to the river and very helpful staff.'),
    (4,  15, 'P1', 4, 4, '1',  5, '12', 4, '1',  'Quiet room, easy check-in.'),
    (5,  16, 'P1', 5, 5, '2',  4, '1',  5, '12', 'The room was spotless every day.'),
    (6,  17, 'P1', 3, 3, '1',  4, '1',  3, '2',  'Fine for one night, nothing special.'),
    (7,  18, 'P1', 4, 4, '12', 4, '',   4, '1',  'Good breakfast and fast Wi-Fi.'),
    (8,  19, 'P1', 2, 2, '1',  3, '1',  2, '1',  'Waited a long time at reception and the bathroom was not clean.'),
    (9,  20, 'P1', 5, 4, '1',  5, '1',  5, '1',  'We would stay here again.'),
    (10, 21, 'P1', 4, 5, '1',  4, '2',  3, '1',  'Lovely staff, the room is a bit small.'),
    (11, 22, 'P1', 5, 5, '12', 5, '12', 5, '12', 'Everything was perfect.'),
    (12, 23, 'P1', 1, 1, '12', 2, '2',  1, '12', 'The air conditioning did not work and nobody came to fix it.'),
    (13, 24, 'P1', 4, 4, '2',  4, '1',  4, '2',  'Close to the city centre.'),
    (14, 25, 'P1', 3, 3, '2',  3, '12', 4, '1',  'Service changed from day to day.'),
    (15, 26, 'P1', 5, 5, '1',  5, '2',  4, '',   'They helped us book a taxi at midnight.'),
    (16, 27, 'P1', 4, 4, '',   5, '1',  5, '1',  'Comfortable bed.'),
    (17, 28, 'P1', 5, 4, '1',  4, '1',  5, '2',  'Nice view from the window.'),
    (18, 29, 'P1', 4, 3, '1',  4, '1',  4, '1',  'Good value for the price.'),
    (19, 30, 'P1', 2, 3, '2',  2, '1',  3, '1',  'The staff did not seem interested.'),
    (20, 31, 'P1', 5, 5, '2',  5, '1',  5, '12', 'Clean, quiet and friendly.'),
    (21, 32, 'P1', 4, 4, '1',  4, '',   4, '1',  'Check-out was quick.'),
    (22, 33, 'P1', 3, 2, '2',  3, '2',  3, '2',  'The lift was broken for two days.'),
    (23, 34, 'P1', 5, 5, '1',  5, '12', 4, '2',  'Best stay of our trip.'),
    (24, 35, 'P1', 4, 4, '1',  4, '1',  4, '',   NULL),
    (25, 36, 'P1', 5, 5, '',   5, '',   5, '',   NULL),
    (26, 37, 'P2', 5, 5, '1',  5, '12', 4, '1',  'Felt like staying with family.'),
    (27, 38, 'P2', 3, 3, '',   4, '1',  3, '1',  'Simple but clean.'),
    (28, 39, 'P2', 4, 4, '2',  5, '2',  4, '',   NULL),
    (29, 40, 'P3', 4, 4, '1',  4, '1',  3, '2',  'Good hostel near the harbour.'),
    (30, 41, 'P3', 2, 2, '2',  3, '1',  2, '2',  'Too noisy at night.'),
    (31, 42, 'P3', 5, 5, '12', 5, '1',  4, '1',  'Met great people here.'),
    (32, 43, 'P4', 5, 5, '2',  4, '1',  5, '12', 'The beach is two minutes away.'),
    (33, 44, 'P4', 4, 3, '1',  4, '2',  5, '1',  'Beautiful room, slow breakfast service.'),
    (34, 45, 'P4', 4, 4, '',   4, '',   4, '',   NULL),
    -- R35 was deleted again, so it only goes into review_archive
    (35, 46, 'P1', 1, 1, '',   1, '',   1, '',   'Posted by mistake.')
),
stay AS (
    -- The dates of the bookings in core/R__seed_4_bookings.sql, counted from D
    SELECT w.*, h.provider_id, h.time_zone,
           (now() AT TIME ZONE 'UTC')::date
               + CASE booking_no WHEN 9 THEN -60 WHEN 10 THEN -90 ELSE -(3 * booking_no - 19) END AS check_in,
           CASE booking_no WHEN 9 THEN 2 WHEN 10 THEN 3 ELSE 1 END AS nights
    FROM written w
    JOIN seed_hotel h USING (hotel)
)
SELECT stay.*,
       ('50000000-0000-4000-8000-' || lpad(no::text, 12, '0'))::uuid AS review_id,
       ('10000000-0000-4000-8000-' || CASE WHEN no <= 2 THEN '000000000001' ELSE '000000000007' END)::uuid AS customer_id,
       'bkg_seed_b' || lpad(booking_no::text, 2, '0') AS booking_ref,
       -- written one day after check-out
       (check_in + nights + 1)::timestamp AT TIME ZONE 'UTC' AS created_at
FROM stay;

-- Loading again: leave out a review that is already here, was deleted, or whose booking has another review by now.
-- Everything below only uses the reviews that are left.
DELETE FROM seed_review s
WHERE EXISTS (SELECT FROM review r
              WHERE r.provider_id = s.provider_id AND (r.review_id = s.review_id OR r.booking_ref = s.booking_ref))
   OR EXISTS (SELECT FROM review_archive a
              WHERE a.provider_id = s.provider_id AND a.review_id = s.review_id);

-- What Team 11 answered to "may this customer review this booking?", in the fields the review code saves.
ALTER TABLE seed_review ADD COLUMN eligibility jsonb;
UPDATE seed_review
SET eligibility = jsonb_build_object('bookingRef', booking_ref, 'customerId', customer_id, 'providerId', provider_id,
                                     'eligible', true, 'eligibleFrom', check_in, 'timeZone', time_zone, 'reason', NULL,
                                     'checkedAt', created_at);

-- statistics_version goes up with every change: 1 per review, 2 for R35 (added, then deleted).
INSERT INTO provider_review_state (provider_id, statistics_version)
SELECT provider_id, sum(CASE WHEN no = 35 THEN 2 ELSE 1 END)
FROM seed_review
GROUP BY provider_id
ON CONFLICT (provider_id) DO UPDATE
    SET statistics_version = provider_review_state.statistics_version + EXCLUDED.statistics_version;

INSERT INTO review (provider_id, review_id, customer_id, booking_ref, overall_stars, comment, eligibility_snapshot,
                    created_at, updated_at)
SELECT provider_id, review_id, customer_id, booking_ref, overall, comment, eligibility, created_at, created_at
FROM seed_review
WHERE no <> 35
ON CONFLICT DO NOTHING;

-- Three scores per review. The database works out star_group (LOW, MID or HIGH) from the stars.
INSERT INTO review_score (provider_id, review_id, category_code, stars)
SELECT s.provider_id, s.review_id, c.category_code, c.stars
FROM seed_review s
JOIN review USING (provider_id, review_id)
CROSS JOIN LATERAL (VALUES ('SERVICE', service), ('FRIENDLINESS', friendliness), ('ROOM', room)) AS c (category_code, stars)
ON CONFLICT DO NOTHING;

-- The ticked options, in the star group of their score.
INSERT INTO review_feedback (provider_id, review_id, category_code, star_group, slot)
SELECT s.provider_id, s.review_id, score.category_code, score.star_group, tick::smallint
FROM seed_review s
JOIN review_score score USING (provider_id, review_id)
CROSS JOIN LATERAL regexp_split_to_table(
    CASE score.category_code WHEN 'SERVICE' THEN service_ticks WHEN 'FRIENDLINESS' THEN friendliness_ticks
                             ELSE room_ticks END, '') AS tick
WHERE tick <> ''
ON CONFLICT DO NOTHING;

-- R35, the deleted review: the copy the review code makes when a customer deletes a review.
INSERT INTO review_archive (provider_id, review_id, customer_id, booking_ref, review_snapshot, archived_at)
SELECT provider_id, review_id, customer_id, booking_ref,
       jsonb_build_object(
           'review', jsonb_build_object(
               'reviewId', review_id, 'version', 1, 'providerId', provider_id, 'bookingRef', booking_ref,
               'overall', overall, 'comment', comment,
               'subcategories', jsonb_build_object(
                   'service', jsonb_build_object('stars', service, 'feedbackOptions', '[]'::jsonb),
                   'friendliness', jsonb_build_object('stars', friendliness, 'feedbackOptions', '[]'::jsonb),
                   'room', jsonb_build_object('stars', room, 'feedbackOptions', '[]'::jsonb)),
               'createdAt', created_at, 'updatedAt', created_at),
           'eligibility', eligibility),
       now() - interval '30 days'
FROM seed_review
WHERE no = 35
ON CONFLICT DO NOTHING;

-- Tells our core database where each review is. LocatorOutbox copies these to review_locator, a few seconds after the
-- start. They never leave our system. R35 has version 2, because deleting it was its second change.
INSERT INTO review_outbox (aggregate_type, aggregate_key, aggregate_version, event_type, payload)
SELECT 'REVIEW', review_id::text, version, 'REVIEW_' || state,
       jsonb_build_object('id', review_id, 'customer', customer_id, 'provider', provider_id, 'booking', booking_ref,
                          'version', version, 'state', state, 'createdAt', created_at)
FROM seed_review
CROSS JOIN LATERAL (SELECT CASE WHEN no = 35 THEN 2 ELSE 1 END AS version,
                           CASE WHEN no = 35 THEN 'ARCHIVED' ELSE 'ACTIVE' END AS state) AS last_change
ON CONFLICT DO NOTHING;
