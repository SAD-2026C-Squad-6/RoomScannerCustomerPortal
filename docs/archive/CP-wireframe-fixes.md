# Customer Portal wireframe: review record

**Wireframes by:** Edward (card #20) · **Checked by:** Nhật Anh (all sections), Kiếm Minh and Ngọc Tài · **Status:** all fixes done, 2 Dec 2026

The final wireframes are in [`CP-Frontend-Wireframe.pdf`](../ui-ux/CP-Frontend-Wireframe.pdf): 11 sections with one bookmark each. The same sections are also in [`sections/`](../ui-ux/sections/).

All 11 sections were checked against the API contract (`docs/api-contract/`), the FE diagrams and the CP SRS v1.2, over three review rounds on 2 Dec. The fixes made:
- **Payment:** Stripe's hosted checkout, and a payment result page with five states. Premium uses the same flow.
- **Sign-in:** Google sign-in, plus the "Finish signing up with Google" page.
- **Ratings:** provider ratings with no feedback under Overall and no reviewer names; "All reviews" shows newest first.
- **Search:** a city dropdown and the four services agreed with the Provider Portal team; rooms list only those four amenities.
- **Wording and data:** "return payout" instead of "refund"; Australian and Vietnamese sample data (A$ / ₫).
- **Events:** admin cancels events instead of deleting them, cancelled events are hidden from customers, and the 2-month reminder wording.
- **Profile and reviews:** read-only email, birthday and passport number; two feedback options per star group.
- **New screens:** booking details, the 15-minute price hold, the notifications list, and the "cancellation refused" error.
