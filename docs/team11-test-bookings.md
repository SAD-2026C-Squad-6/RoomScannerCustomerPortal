# Team 12 (Customer Portal): test bookings to load on your side

**To:** Team 11 · This is the booking list you asked for in B2: order IDs, customer IDs, dates, rooms, quantity, amounts
and status.

There are **42 bookings**. Please create them in your system and send back one table: our reference → your `bookingRef` and
`quoteId`. We'll put your values in our test data. Our references (`bkg_seed_b04` and so on) are only names for this list.

**How to read it**
- **Dates** are fixed, as `YYYY-MM-DD`. Some stays are past and some are still to come, on purpose, so please load them
  exactly as written.
- **Amounts** are the total the customer paid, in USD cents (`14000` = 140.00 USD).
- **Payment reference** is `pi_seed_b` plus the number of the booking: `bkg_seed_b04` was paid with `pi_seed_b04`. All 42 are
  paid.
- **Past stays:** if your system refuses a check-in date in the past, please add those straight to your database.

## Customers

| Customer | Customer ID | Membership |
|---|---|---|
| A | `10000000-0000-4000-8000-000000000001` | Standard |
| B | `10000000-0000-4000-8000-000000000002` | Premium |
| C | `10000000-0000-4000-8000-000000000007` | Standard |

## Rooms

| Provider | Provider ID | Room ID |
|---|---|---|
| Saigon River Boutique | `a0000000-0000-4000-8000-000000000001` | `b0000000-0000-4000-8000-000000000001` |
| Ben Thanh Guesthouse | `a0000000-0000-4000-8000-000000000002` | `b0000000-0000-4000-8000-000000000002` |
| Harborview Hostel | `a0000000-0000-4000-8000-000000000003` | `b0000000-0000-4000-8000-000000000003` |
| Bondi Coast Suites | `a0000000-0000-4000-8000-000000000004` | `b0000000-0000-4000-8000-000000000004` |
| Yarra Laneway Inn | `a0000000-0000-4000-8000-000000000005` | `b0000000-0000-4000-8000-000000000005` |
| Hung Temple Hotel | `a0000000-0000-4000-8000-000000000012` | `b0000000-0000-4000-8000-000000000012` |

## Bookings of customers A and B (9)

| Our reference | Order ID | Customer | Provider | Check-in | Check-out | Rooms | Adults | Children | Total | Status |
|---|---|---|---|---|---|---|---|---|---|---|
| `bkg_seed_b04` | `40000000-0000-4000-8000-000000000004` | A | Saigon River Boutique | 2027-01-23 | 2027-01-25 | 1 | 2 | 0 | 14000 | `PENDING_APPROVAL` |
| `bkg_seed_b06` | `40000000-0000-4000-8000-000000000006` | A | Harborview Hostel | 2027-01-12 | 2027-01-15 | 1 | 2 | 0 | 23400 | `PENDING_APPROVAL` |
| `bkg_seed_b07` | `40000000-0000-4000-8000-000000000007` | A | Yarra Laneway Inn | 2027-02-12 | 2027-02-15 | 2 | 3 | 1 | 73800 | `CONFIRMED` |
| `bkg_seed_b08` | `40000000-0000-4000-8000-000000000008` | A | Saigon River Boutique | 2026-12-20 | 2026-12-22 | 1 | 2 | 0 | 14000 | `CONFIRMED` |
| `bkg_seed_b09` | `40000000-0000-4000-8000-000000000009` | A | Ben Thanh Guesthouse | 2026-10-30 | 2026-11-01 | 1 | 1 | 0 | 7400 | `CONFIRMED` |
| `bkg_seed_b10` | `40000000-0000-4000-8000-000000000010` | A | Saigon River Boutique | 2026-09-30 | 2026-10-03 | 1 | 2 | 0 | 21000 | `CONFIRMED` |
| `bkg_seed_b11` | `40000000-0000-4000-8000-000000000011` | A | Hung Temple Hotel | 2026-11-14 | 2026-11-16 | 1 | 2 | 0 | 5800 | `CANCELLED` |
| `bkg_seed_b12` | `40000000-0000-4000-8000-000000000012` | A | Bondi Coast Suites | 2027-01-03 | 2027-01-05 | 1 | 2 | 0 | 32000 | `CANCELLED` |
| `bkg_seed_b13` | `40000000-0000-4000-8000-000000000013` | B | Bondi Coast Suites | 2027-02-02 | 2027-02-04 | 1 | 2 | 0 | 28800 | `CONFIRMED` |

**Notes**
- **`b04` and `b06`** wait for your receptionist. Please leave them like that until the joint test.
- **`b11`** was confirmed, then cancelled by the customer on 2026-11-09. The full 5800 was paid back.
- **`b12`** was confirmed, then cancelled by the receptionist on 2026-12-27. Paying back the 32000 failed
  (`recipient_account_invalid`).
- **`b13`** is the Premium booking: 32000 minus 3200 (10%, package `c0000000-0000-4000-8000-000000000004`, version 1) =
  28800.
- There is no `b05`: you rejected that order in our test data, so it never became a booking.

## Past stays of customer C (33)

All 33 are for customer C: 1 room, 1 night, 1 adult, no children, status `CONFIRMED`. They are the stays behind our test
reviews.

| Our reference | Order ID | Provider | Check-in | Check-out | Total |
|---|---|---|---|---|---|
| `bkg_seed_b14` | `40000000-0000-4000-8000-000000000014` | Saigon River Boutique | 2026-12-06 | 2026-12-07 | 7000 |
| `bkg_seed_b15` | `40000000-0000-4000-8000-000000000015` | Saigon River Boutique | 2026-12-03 | 2026-12-04 | 7000 |
| `bkg_seed_b16` | `40000000-0000-4000-8000-000000000016` | Saigon River Boutique | 2026-11-30 | 2026-12-01 | 7000 |
| `bkg_seed_b17` | `40000000-0000-4000-8000-000000000017` | Saigon River Boutique | 2026-11-27 | 2026-11-28 | 7000 |
| `bkg_seed_b18` | `40000000-0000-4000-8000-000000000018` | Saigon River Boutique | 2026-11-24 | 2026-11-25 | 7000 |
| `bkg_seed_b19` | `40000000-0000-4000-8000-000000000019` | Saigon River Boutique | 2026-11-21 | 2026-11-22 | 7000 |
| `bkg_seed_b20` | `40000000-0000-4000-8000-000000000020` | Saigon River Boutique | 2026-11-18 | 2026-11-19 | 7000 |
| `bkg_seed_b21` | `40000000-0000-4000-8000-000000000021` | Saigon River Boutique | 2026-11-15 | 2026-11-16 | 7000 |
| `bkg_seed_b22` | `40000000-0000-4000-8000-000000000022` | Saigon River Boutique | 2026-11-12 | 2026-11-13 | 7000 |
| `bkg_seed_b23` | `40000000-0000-4000-8000-000000000023` | Saigon River Boutique | 2026-11-09 | 2026-11-10 | 7000 |
| `bkg_seed_b24` | `40000000-0000-4000-8000-000000000024` | Saigon River Boutique | 2026-11-06 | 2026-11-07 | 7000 |
| `bkg_seed_b25` | `40000000-0000-4000-8000-000000000025` | Saigon River Boutique | 2026-11-03 | 2026-11-04 | 7000 |
| `bkg_seed_b26` | `40000000-0000-4000-8000-000000000026` | Saigon River Boutique | 2026-10-31 | 2026-11-01 | 7000 |
| `bkg_seed_b27` | `40000000-0000-4000-8000-000000000027` | Saigon River Boutique | 2026-10-28 | 2026-10-29 | 7000 |
| `bkg_seed_b28` | `40000000-0000-4000-8000-000000000028` | Saigon River Boutique | 2026-10-25 | 2026-10-26 | 7000 |
| `bkg_seed_b29` | `40000000-0000-4000-8000-000000000029` | Saigon River Boutique | 2026-10-22 | 2026-10-23 | 7000 |
| `bkg_seed_b30` | `40000000-0000-4000-8000-000000000030` | Saigon River Boutique | 2026-10-19 | 2026-10-20 | 7000 |
| `bkg_seed_b31` | `40000000-0000-4000-8000-000000000031` | Saigon River Boutique | 2026-10-16 | 2026-10-17 | 7000 |
| `bkg_seed_b32` | `40000000-0000-4000-8000-000000000032` | Saigon River Boutique | 2026-10-13 | 2026-10-14 | 7000 |
| `bkg_seed_b33` | `40000000-0000-4000-8000-000000000033` | Saigon River Boutique | 2026-10-10 | 2026-10-11 | 7000 |
| `bkg_seed_b34` | `40000000-0000-4000-8000-000000000034` | Saigon River Boutique | 2026-10-07 | 2026-10-08 | 7000 |
| `bkg_seed_b35` | `40000000-0000-4000-8000-000000000035` | Saigon River Boutique | 2026-10-04 | 2026-10-05 | 7000 |
| `bkg_seed_b36` | `40000000-0000-4000-8000-000000000036` | Saigon River Boutique | 2026-10-01 | 2026-10-02 | 7000 |
| `bkg_seed_b37` | `40000000-0000-4000-8000-000000000037` | Ben Thanh Guesthouse | 2026-09-28 | 2026-09-29 | 3700 |
| `bkg_seed_b38` | `40000000-0000-4000-8000-000000000038` | Ben Thanh Guesthouse | 2026-09-25 | 2026-09-26 | 3700 |
| `bkg_seed_b39` | `40000000-0000-4000-8000-000000000039` | Ben Thanh Guesthouse | 2026-09-22 | 2026-09-23 | 3700 |
| `bkg_seed_b40` | `40000000-0000-4000-8000-000000000040` | Harborview Hostel | 2026-09-19 | 2026-09-20 | 7800 |
| `bkg_seed_b41` | `40000000-0000-4000-8000-000000000041` | Harborview Hostel | 2026-09-16 | 2026-09-17 | 7800 |
| `bkg_seed_b42` | `40000000-0000-4000-8000-000000000042` | Harborview Hostel | 2026-09-13 | 2026-09-14 | 7800 |
| `bkg_seed_b43` | `40000000-0000-4000-8000-000000000043` | Bondi Coast Suites | 2026-09-10 | 2026-09-11 | 16000 |
| `bkg_seed_b44` | `40000000-0000-4000-8000-000000000044` | Bondi Coast Suites | 2026-09-07 | 2026-09-08 | 16000 |
| `bkg_seed_b45` | `40000000-0000-4000-8000-000000000045` | Bondi Coast Suites | 2026-09-04 | 2026-09-05 | 16000 |
| `bkg_seed_b46` | `40000000-0000-4000-8000-000000000046` | Saigon River Boutique | 2026-09-01 | 2026-09-02 | 7000 |
