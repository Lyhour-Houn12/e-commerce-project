-- V3: the business has two roles now: customers (ROLE_USER) and the owner (ROLE_ADMIN).
-- Sellers are removed; their products belong to the business. Accounts that were only
-- sellers keep working as customer accounts.

ALTER TABLE products RENAME COLUMN seller_id TO created_by_id;

INSERT INTO user_roles (user_id, role_id)
SELECT DISTINCT ur.user_id, customer.role_id
FROM user_roles ur
         JOIN roles r ON r.role_id = ur.role_id AND r.role_name = 'ROLE_SELLER'
         CROSS JOIN (SELECT role_id FROM roles WHERE role_name = 'ROLE_USER') customer
WHERE NOT EXISTS (SELECT 1 FROM user_roles other WHERE other.user_id = ur.user_id AND other.role_id = customer.role_id);

DELETE FROM user_roles WHERE role_id IN (SELECT role_id FROM roles WHERE role_name = 'ROLE_SELLER');
DELETE FROM roles WHERE role_name = 'ROLE_SELLER';

-- Role names become data (not a fixed list in a CHECK constraint), so new roles such as
-- MANAGER or ACCOUNTANT can be added without a schema change.
ALTER TABLE roles DROP CONSTRAINT IF EXISTS roles_role_name_check;
ALTER TABLE roles ALTER COLUMN role_name TYPE varchar(30);
ALTER TABLE roles ALTER COLUMN role_name SET NOT NULL;
ALTER TABLE roles ADD CONSTRAINT uk_roles_role_name UNIQUE (role_name);
ALTER TABLE roles ADD COLUMN description varchar(255);
