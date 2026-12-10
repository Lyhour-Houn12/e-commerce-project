package com.ecommerce.project;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Phase 0: permissions, exact money, product deactivation, order status, audit log. */
class FoundationsIntegrationTest extends ApiTestBase {

    // ---------- permissions ----------

    @Test
    void ownerHasEveryPermissionAndCustomersAreKeptOutOfTheBackOffice() {
        Resp me = call(HttpMethod.GET, "/api/auth/user", adminToken, null);
        List<String> roles = texts(me.json().get("roles"));
        assertThat(roles).contains("ROLE_ADMIN", "BACKOFFICE_ACCESS", "PRODUCT_WRITE", "AUDIT_READ", "ORDER_WRITE");

        String customer = signUpAndLogin(null);
        assertThat(call(HttpMethod.GET, "/api/admin/products", customer, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, "/api/admin/audit-logs", customer, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, "/api/admin/products", null, null).status()).isEqualTo(401);
        assertThat(call(HttpMethod.GET, "/api/auth/sellers", adminToken, null).status()).isIn(403, 404, 405);
    }

    @Test
    void anonymousSignUpCannotCreateAnAdmin() {
        String name = "u" + shortId();
        Resp resp = call(HttpMethod.POST, "/api/auth/signup", null, Map.of(
                "username", name, "email", name + "@example.com", "password", "secret123", "role", Set.of("admin")));
        assertThat(resp.status()).isEqualTo(403);

        String customer = signUpAndLogin(Set.of("seller"));  // unknown roles fall back to customer
        List<String> roles = texts(call(HttpMethod.GET, "/api/auth/user", customer, null).json().get("roles"));
        assertThat(roles).containsExactly("ROLE_USER");
    }

    // ---------- money ----------

    @Test
    void pricesAndCartTotalsAreExactDecimals() {
        long categoryId = createCategory();
        JsonNode product = createProduct(categoryId, "19.99", "10", 50);
        assertThat(product.get("specialPrice").decimalValue()).isEqualByComparingTo("17.99");

        String customer = signUpAndLogin(null);
        Resp cart = call(HttpMethod.POST, "/api/carts/product/" + product.get("productId").asLong() + "/quantity/3", customer, null);
        assertThat(cart.status()).isEqualTo(201);
        assertThat(cart.json().get("totalPrice").decimalValue()).isEqualByComparingTo("53.97");
    }

    // ---------- soft delete ----------

    @Test
    void deactivatedProductsLeaveTheShopAndCartsButAreKept() {
        long categoryId = createCategory();
        JsonNode product = createProduct(categoryId, "5.00", "0", 10);
        long productId = product.get("productId").asLong();
        String name = product.get("productName").asString();
        assertThat(publicNames(name)).as("visible while active").containsExactly(name);

        String customer = signUpAndLogin(null);
        assertThat(call(HttpMethod.POST, "/api/carts/product/" + productId + "/quantity/1", customer, null).status()).isEqualTo(201);

        Resp off = call(HttpMethod.DELETE, "/api/admin/product/" + productId, adminToken, null);
        assertThat(off.status()).isEqualTo(200);
        assertThat(off.json().get("active").asBoolean()).isFalse();
        assertThat(productRepository.findById(productId)).isPresent();

        assertThat(publicNames(name)).as("hidden from the shop").isEmpty();
        assertThat(call(HttpMethod.GET, "/api/carts/users/cart", customer, null).json().get("products")).isEmpty();
        assertThat(call(HttpMethod.POST, "/api/carts/product/" + productId + "/quantity/1", customer, null).status()).isEqualTo(400);

        Resp on = call(HttpMethod.PUT, "/api/admin/product/" + productId + "/active?value=true", adminToken, null);
        assertThat(on.json().get("active").asBoolean()).isTrue();
        assertThat(publicNames(name)).containsExactly(name);

        Resp audit = call(HttpMethod.GET, "/api/admin/audit-logs?entityType=product&entityId=" + productId, adminToken, null);
        assertThat(texts(audit.json().get("content"), "action")).containsExactly("ACTIVATE", "DEACTIVATE", "CREATE");
        assertThat(audit.json().get("content").get(0).get("actorUsername").asString()).isEqualTo("admin");
    }

    @Test
    void categoryWithProductsCannotBeDeleted() {
        long categoryId = createCategory();
        createProduct(categoryId, "1.00", "0", 1);
        assertThat(call(HttpMethod.DELETE, "/api/admin/" + categoryId, adminToken, null).status()).isEqualTo(400);

        long empty = createCategory();
        assertThat(call(HttpMethod.DELETE, "/api/admin/" + empty, adminToken, null).status()).isEqualTo(200);
    }

    // ---------- order status ----------

    @Test
    void orderStatusFollowsTheAllowedTransitionsAndCancellingRestocks() {
        long categoryId = createCategory();
        long productId = createProduct(categoryId, "10.00", "0", 8).get("productId").asLong();
        long orderId = insertOrder(productId, 3);  // stock taken: 8 -> 5

        assertThat(call(HttpMethod.PUT, "/api/admin/orders/" + orderId + "/status", adminToken, Map.of("status", "SHIPPED")).status())
                .isEqualTo(400);
        assertThat(call(HttpMethod.PUT, "/api/admin/orders/" + orderId + "/status", adminToken, Map.of("status", "NONSENSE")).status())
                .isEqualTo(400);

        Resp processing = call(HttpMethod.PUT, "/api/admin/orders/" + orderId + "/status", adminToken, Map.of("status", "processing"));
        assertThat(processing.status()).isEqualTo(200);
        assertThat(processing.json().get("orderStatus").asString()).isEqualTo("PROCESSING");
        assertThat(texts(processing.json().get("nextStatuses"))).containsExactly("CANCELLED", "SHIPPED");

        Resp cancelled = call(HttpMethod.PUT, "/api/admin/orders/" + orderId + "/status", adminToken, Map.of("status", "CANCELLED"));
        assertThat(cancelled.status()).isEqualTo(200);
        assertThat(productRepository.findById(productId).orElseThrow().getQuantity()).isEqualTo(8);

        assertThat(call(HttpMethod.PUT, "/api/admin/orders/" + orderId + "/status", adminToken, Map.of("status", "PROCESSING")).status())
                .isEqualTo(400);

        Resp audit = call(HttpMethod.GET, "/api/admin/audit-logs?entityType=ORDER&entityId=" + orderId, adminToken, null);
        assertThat(texts(audit.json().get("content"), "action")).containsExactly("STATUS_CHANGE", "STATUS_CHANGE");
    }
}
