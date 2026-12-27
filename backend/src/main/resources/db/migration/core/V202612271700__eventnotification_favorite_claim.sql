-- The reminder scheduler claims a due favourite before it sends (#136), so two copies of the backend never send the
-- same reminder. The claim ends by itself at claimed_until, so a crash after claiming doesn't lose the reminder.
ALTER TABLE event_favorite ADD COLUMN claimed_until timestamptz;
