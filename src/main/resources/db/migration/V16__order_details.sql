-- What was bought and where it ships, so an order can be handled without opening Stripe
ALTER TABLE orders ADD COLUMN IF NOT EXISTS items VARCHAR(2000);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS shipping_address VARCHAR(1000);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS refunded_amount NUMERIC(10, 2);
-- The price each held unit was charged at, so a refund matches it even if the listing's price changes meanwhile
ALTER TABLE stock_holds ADD COLUMN IF NOT EXISTS unit_price NUMERIC(10, 2);
