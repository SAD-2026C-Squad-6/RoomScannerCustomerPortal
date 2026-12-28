-- #139. Read the 42 agreed order IDs before any joint changes, including
-- B04 (lost reply in CP) and excluding B05 (rejected). Keep real refs private.
BEGIN READ ONLY;
WITH expected AS (
    SELECT n, ('40000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid AS order_id
    FROM generate_series(4, 46) AS n
    WHERE n <> 5
)
SELECT 'bkg_seed_b' || lpad(e.n::text, 2, '0') AS list_label, e.order_id,
       o.customer_id, o.provider_id, o.room_id, o.check_in, o.check_out,
       o.quantity, o.adults, o.children, o.total_minor, o.currency,
       o.status AS cp_order, m.booking_status AS cp_booking,
       CASE WHEN o.order_id IS NULL THEN 'missing order'
            WHEN e.n = 4 AND o.status = 'UNKNOWN' AND m.order_id IS NULL THEN 'lost reply'
            WHEN m.order_id IS NULL THEN 'missing mirror'
            ELSE 'compare with PP' END AS next_check,
       o.quote_id AS cp_quote_id, m.booking_ref AS cp_booking_ref
FROM expected e
LEFT JOIN booking_order o USING (order_id)
LEFT JOIN booking_mirror m ON m.order_id = e.order_id
ORDER BY e.n;
ROLLBACK;
