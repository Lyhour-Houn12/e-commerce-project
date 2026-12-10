-- V2: store money as exact NUMERIC instead of floating point (double precision).

ALTER TABLE products
    ALTER COLUMN price         TYPE numeric(19, 2) USING round(price::numeric, 2),
    ALTER COLUMN special_price TYPE numeric(19, 2) USING round(special_price::numeric, 2),
    ALTER COLUMN discount      TYPE numeric(5, 2)  USING round(discount::numeric, 2);

ALTER TABLE cart_items
    ALTER COLUMN product_price TYPE numeric(19, 2) USING round(product_price::numeric, 2),
    ALTER COLUMN discount      TYPE numeric(5, 2)  USING round(discount::numeric, 2);

ALTER TABLE carts
    ALTER COLUMN total_price TYPE numeric(19, 2) USING round(total_price::numeric, 2);

-- Cart totals were accumulated in floating point; rebuild them from the rounded items.
UPDATE carts c
SET total_price = COALESCE((SELECT sum(ci.product_price * ci.quantity)
                            FROM cart_items ci
                            WHERE ci.card_id = c.cart_id), 0);

ALTER TABLE order_items
    ALTER COLUMN order_product_price TYPE numeric(19, 2) USING round(order_product_price::numeric, 2),
    ALTER COLUMN discount            TYPE numeric(5, 2)  USING round(discount::numeric, 2);

ALTER TABLE orders
    ALTER COLUMN total_amount TYPE numeric(19, 2) USING round(total_amount::numeric, 2);

-- What was actually paid, so finance never has to trust the order total alone.
ALTER TABLE payments
    ADD COLUMN amount   numeric(19, 2),
    ADD COLUMN currency varchar(3),
    ADD COLUMN paid_at  timestamp(6);

-- One payment reference can only ever pay for one order.
ALTER TABLE payments
    ADD CONSTRAINT uk_payments_pg_payment_id UNIQUE (pg_payment_id);
