package com.ecommerce.project;

import com.ecommerce.project.entity.OrderItem;
import com.ecommerce.project.entity.Promotion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Promotions and how they combine with a product's own discount (the best single discount wins). */
class PromotionIntegrationTest extends ApiTestBase {

    /** Promotions apply shop-wide, so switch them all off after each test to keep other tests' prices stable. */
    @AfterEach
    void switchOffPromotions() {
        tx.executeWithoutResult(status -> promotionRepository.findAll().forEach(p -> p.setActive(false)));
    }

    @Test
    void bestDiscountWinsAndDiscountsNeverStack() {
        long categoryId = createCategory();
        JsonNode ownTen = createProduct(categoryId, "50.00", "10", 10);
        JsonNode ownThirty = createProduct(categoryId, "50.00", "30", 10);
        assertThat(shopView(ownTen).get("salePrice").decimalValue()).isEqualByComparingTo("45.00");

        JsonNode sale = createPromotion(Map.of("name", "Big sale", "discountPercent", 20, "scope", "ALL"));
        assertThat(sale.get("status").asString()).isEqualTo("RUNNING");

        JsonNode ten = shopView(ownTen);
        assertThat(ten.get("salePrice").decimalValue()).isEqualByComparingTo("40.00");   // 20% promotion beats own 10%
        assertThat(ten.get("saleDiscount").decimalValue()).isEqualByComparingTo("20");
        assertThat(ten.get("promotionName").asString()).isEqualTo("Big sale");
        assertThat(ten.get("specialPrice").decimalValue()).isEqualByComparingTo("45.00"); // own discount kept

        JsonNode thirty = shopView(ownThirty);
        assertThat(thirty.get("salePrice").decimalValue()).isEqualByComparingTo("35.00"); // own 30% beats 20%
        assertThat(thirty.get("promotionName").isNull()).isTrue();

        // Switching the promotion off restores the product's own discount.
        call(HttpMethod.PUT, "/api/admin/promotions/" + sale.get("promotionId").asLong() + "/active?value=false", adminToken, null);
        assertThat(shopView(ownTen).get("salePrice").decimalValue()).isEqualByComparingTo("45.00");
    }

    @Test
    void categoryAndProductPromotionsOnlyTouchTheirTargets() {
        long shoes = createCategory();
        long hats = createCategory();
        JsonNode shoe = createProduct(shoes, "100.00", "0", 5);
        JsonNode hat = createProduct(hats, "100.00", "0", 5);
        JsonNode otherHat = createProduct(hats, "100.00", "0", 5);

        createPromotion(Map.of("name", "Shoe week", "discountPercent", 15, "scope", "CATEGORY", "categoryIds", Set.of(shoes)));
        createPromotion(Map.of("name", "One hat", "discountPercent", 25, "scope", "PRODUCTS",
                "productIds", Set.of(hat.get("productId").asLong())));

        assertThat(shopView(shoe).get("salePrice").decimalValue()).isEqualByComparingTo("85.00");
        assertThat(shopView(hat).get("salePrice").decimalValue()).isEqualByComparingTo("75.00");
        assertThat(shopView(otherHat).get("salePrice").decimalValue()).isEqualByComparingTo("100.00");

        // A category in a promotion can't be deleted out from under it.
        long emptyCategory = createCategory();
        createPromotion(Map.of("name", "Empty cat", "discountPercent", 5, "scope", "CATEGORY", "categoryIds", Set.of(emptyCategory)));
        assertThat(call(HttpMethod.DELETE, "/api/admin/" + emptyCategory, adminToken, null).status()).isEqualTo(400);
    }

    @Test
    void scheduledEndedAndSwitchedOffPromotionsDoNotApply() {
        long categoryId = createCategory();
        JsonNode product = createProduct(categoryId, "10.00", "0", 5);
        long productId = product.get("productId").asLong();
        LocalDateTime now = LocalDateTime.now().withNano(0);

        JsonNode future = createPromotion(promo("Later", 50, productId, now.plusDays(1), null, true));
        JsonNode past = createPromotion(promo("Earlier", 50, productId, now.minusDays(2), now.minusDays(1), true));
        JsonNode off = createPromotion(promo("Off", 50, productId, now.minusDays(1), null, false));

        assertThat(future.get("status").asString()).isEqualTo("SCHEDULED");
        assertThat(past.get("status").asString()).isEqualTo("ENDED");
        assertThat(off.get("status").asString()).isEqualTo("OFF");
        assertThat(shopView(product).get("salePrice").decimalValue()).isEqualByComparingTo("10.00");

        List<String> running = texts(call(HttpMethod.GET, "/api/public/promotions", null, null).json(), "name");
        assertThat(running).doesNotContain("Later", "Earlier", "Off");
    }

    @Test
    void cartsArePricedAtTodaysPrices() {
        long categoryId = createCategory();
        JsonNode product = createProduct(categoryId, "20.00", "0", 10);
        long productId = product.get("productId").asLong();

        String customer = signUpAndLogin(null);
        Resp before = call(HttpMethod.POST, "/api/carts/product/" + productId + "/quantity/2", customer, null);
        assertThat(before.json().get("totalPrice").decimalValue()).isEqualByComparingTo("40.00");

        createPromotion(Map.of("name", "Flash", "discountPercent", 25, "scope", "PRODUCTS", "productIds", Set.of(productId)));

        JsonNode cart = call(HttpMethod.GET, "/api/carts/users/cart", customer, null).json();
        assertThat(cart.get("totalPrice").decimalValue()).isEqualByComparingTo("30.00");
        assertThat(cart.get("products").get(0).get("salePrice").decimalValue()).isEqualByComparingTo("15.00");
        assertThat(cart.get("products").get(0).get("promotionName").asString()).isEqualTo("Flash");
    }

    @Test
    void invalidPromotionsAreRejectedAndOnlyTheBackOfficeCanManageThem() {
        assertThat(post(Map.of("name", "Zero", "discountPercent", 0, "scope", "ALL")).status()).isEqualTo(400);
        assertThat(post(Map.of("name", "Too much", "discountPercent", 101, "scope", "ALL")).status()).isEqualTo(400);
        assertThat(post(Map.of("name", "No cats", "discountPercent", 10, "scope", "CATEGORY")).status()).isEqualTo(400);
        assertThat(post(Map.of("name", "Bad scope", "discountPercent", 10, "scope", "EVERYTHING")).status()).isEqualTo(400);
        assertThat(post(Map.of("name", "Ghost", "discountPercent", 10, "scope", "PRODUCTS", "productIds", Set.of(999999))).status())
                .isEqualTo(400);
        LocalDateTime now = LocalDateTime.now().withNano(0);
        assertThat(post(Map.of("name", "Backwards", "discountPercent", 10, "scope", "ALL",
                "startsAt", now.toString(), "endsAt", now.minusDays(1).toString())).status()).isEqualTo(400);

        String customer = signUpAndLogin(null);
        assertThat(call(HttpMethod.POST, "/api/admin/promotions", customer,
                Map.of("name", "Mine", "discountPercent", 90, "scope", "ALL")).status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, "/api/admin/promotions", customer, null).status()).isEqualTo(403);
    }

    @Test
    void usedPromotionsAreKeptAndUnusedOnesCanBeDeleted() {
        long categoryId = createCategory();
        long productId = createProduct(categoryId, "10.00", "0", 10).get("productId").asLong();

        long unused = createPromotion(Map.of("name", "Unused", "discountPercent", 10, "scope", "PRODUCTS",
                "productIds", Set.of(productId))).get("promotionId").asLong();
        assertThat(call(HttpMethod.DELETE, "/api/admin/promotions/" + unused, adminToken, null).status()).isEqualTo(204);

        long used = createPromotion(Map.of("name", "Used", "discountPercent", 10, "scope", "PRODUCTS",
                "productIds", Set.of(productId))).get("promotionId").asLong();
        long orderId = insertOrder(productId, 1);
        tx.executeWithoutResult(status -> {
            OrderItem item = orderRepository.findById(orderId).orElseThrow().getOrderItems().get(0);
            Promotion promotion = promotionRepository.findById(used).orElseThrow();
            item.setPromotion(promotion);
        });
        assertThat(call(HttpMethod.DELETE, "/api/admin/promotions/" + used, adminToken, null).status()).isEqualTo(400);

        Resp audit = call(HttpMethod.GET, "/api/admin/audit-logs?entityType=PROMOTION&entityId=" + unused, adminToken, null);
        assertThat(texts(audit.json().get("content"), "action")).containsExactly("DELETE", "CREATE");
    }

    // ---------- helpers ----------

    private Map<String, Object> promo(String name, int percent, long productId,
                                      LocalDateTime startsAt, LocalDateTime endsAt, boolean active) {
        Map<String, Object> body = new HashMap<>(Map.of("name", name, "discountPercent", percent, "scope", "PRODUCTS",
                "productIds", Set.of(productId), "startsAt", startsAt.toString(), "active", active));
        if (endsAt != null) {
            body.put("endsAt", endsAt.toString());
        }
        return body;
    }

    private Resp post(Map<String, Object> body) {
        return call(HttpMethod.POST, "/api/admin/promotions", adminToken, body);
    }

    private JsonNode createPromotion(Map<String, Object> body) {
        Resp resp = post(body);
        assertThat(resp.status()).as(resp.raw()).isEqualTo(201);
        return resp.json();
    }

    /** The product as the shop shows it. */
    private JsonNode shopView(JsonNode product) {
        String name = product.get("productName").asString();
        String suffix = name.substring(name.lastIndexOf(' ') + 1);
        JsonNode content = call(HttpMethod.GET, "/api/public/products?keyword=" + suffix, null, null).json().get("content");
        assertThat(content.size()).isEqualTo(1);
        return content.get(0);
    }
}
