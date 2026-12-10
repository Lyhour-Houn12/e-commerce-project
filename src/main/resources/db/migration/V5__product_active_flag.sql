-- V5: products are deactivated instead of deleted, so orders and financial history
-- always keep their product.

ALTER TABLE products ADD COLUMN active boolean NOT NULL DEFAULT true;
CREATE INDEX ix_products_active ON products (active);
