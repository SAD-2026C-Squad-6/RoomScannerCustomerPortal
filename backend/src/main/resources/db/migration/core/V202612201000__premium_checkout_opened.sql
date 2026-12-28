-- When the Stripe page of a purchase was opened (#84). Empty: no page was ever given to the customer, so nobody can
-- pay for it, and a new purchase may replace it after 35 minutes. Set: only the payment result ends it, because the
-- customer may have paid while the webhook is late.
ALTER TABLE premium_subscription ADD COLUMN checkout_opened_at timestamptz;
