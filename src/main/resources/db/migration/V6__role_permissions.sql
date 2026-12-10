-- V6: permission-based authorization. A role is a named set of permissions; the backend
-- checks permissions (e.g. PRODUCT_WRITE), so new roles only need new rows here.
-- ROLE_ADMIN is granted every permission at startup (see RoleInitializer).

CREATE TABLE role_permissions
(
    role_id    bigint      NOT NULL REFERENCES roles (role_id) ON DELETE CASCADE,
    permission varchar(60) NOT NULL,
    PRIMARY KEY (role_id, permission)
);
