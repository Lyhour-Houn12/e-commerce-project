-- V4: order status becomes a fixed set of values instead of free text.

UPDATE orders
SET order_status = CASE lower(trim(coalesce(order_status, '')))
                       WHEN 'processing' THEN 'PROCESSING'
                       WHEN 'shipped' THEN 'SHIPPED'
                       WHEN 'delivered' THEN 'DELIVERED'
                       WHEN 'cancelled' THEN 'CANCELLED'
                       WHEN 'canceled' THEN 'CANCELLED'
                       WHEN 'refunded' THEN 'REFUNDED'
                       ELSE 'ACCEPTED' -- 'Order Accepted', 'Accepted', 'Pending', empty
    END;

ALTER TABLE orders ALTER COLUMN order_status TYPE varchar(20);
ALTER TABLE orders ALTER COLUMN order_status SET NOT NULL;
ALTER TABLE orders ADD CONSTRAINT ck_orders_order_status
    CHECK (order_status IN ('ACCEPTED', 'PROCESSING', 'SHIPPED', 'DELIVERED', 'CANCELLED', 'REFUNDED'));
ALTER TABLE orders ADD COLUMN status_updated_at timestamp(6);

CREATE INDEX ix_orders_order_date ON orders (order_date);
CREATE INDEX ix_orders_email ON orders (email);
