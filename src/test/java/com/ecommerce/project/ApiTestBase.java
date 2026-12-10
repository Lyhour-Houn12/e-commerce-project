package com.ecommerce.project;

import com.ecommerce.project.entity.Order;
import com.ecommerce.project.entity.OrderItem;
import com.ecommerce.project.entity.Product;
import com.ecommerce.project.entity.enumerated.OrderStatus;
import com.ecommerce.project.repository.OrderItemRepository;
import com.ecommerce.project.repository.OrderRepository;
import com.ecommerce.project.repository.ProductRepository;
import com.ecommerce.project.repository.PromotionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Base for tests that go through the real HTTP API, against the e_commerce_test database
 * (rebuilt from the Flyway migrations at startup, so this also checks that the migrations
 * and the entity mappings agree). All test classes share one application and database.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(TestDatabaseConfig.class)
abstract class ApiTestBase {

    record Resp(int status, JsonNode json, String raw) {}

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @LocalServerPort
    int port;

    @Autowired ProductRepository productRepository;
    @Autowired OrderRepository orderRepository;
    @Autowired OrderItemRepository orderItemRepository;
    @Autowired PromotionRepository promotionRepository;
    @Autowired TransactionTemplate tx;

    RestClient http;
    String adminToken;

    @BeforeEach
    void setUpClient() {
        http = RestClient.create("http://localhost:" + port);
        adminToken = login("admin", "adminPass");
    }

    // ---------- helpers ----------

    long insertOrder(long productId, int quantity) {
        return tx.execute(status -> {
            Product product = productRepository.findById(productId).orElseThrow();
            product.setQuantity(product.getQuantity() - quantity);
            Order order = new Order();
            order.setEmail("buyer@example.com");
            order.setOrderDate(LocalDateTime.now());
            order.setOrderStatus(OrderStatus.ACCEPTED);
            order.setStatusUpdatedAt(LocalDateTime.now());
            order.setTotalAmount(product.getSpecialPrice().multiply(BigDecimal.valueOf(quantity)));
            order = orderRepository.save(order);
            OrderItem item = new OrderItem();
            item.setOrder(order);
            item.setProduct(product);
            item.setQuantity(quantity);
            item.setDiscount(product.getDiscount());
            item.setOrderProductPrice(product.getSpecialPrice());
            order.getOrderItems().add(orderItemRepository.save(item));
            return order.getOrderId();
        });
    }

    long createCategory() {
        Resp resp = call(HttpMethod.POST, "/api/admin/category", adminToken, Map.of("categoryName", "Cat " + shortId()));
        assertThat(resp.status()).isEqualTo(201);
        return resp.json().get("categoryId").asLong();
    }

    JsonNode createProduct(long categoryId, String price, String discount, int quantity) {
        Resp resp = call(HttpMethod.POST, "/api/admin/categories/" + categoryId + "/product", adminToken, Map.of(
                "productName", "Product " + shortId(), "description", "test product",
                "price", new BigDecimal(price), "discount", new BigDecimal(discount), "quantity", quantity));
        assertThat(resp.status()).as(resp.raw()).isEqualTo(201);
        return resp.json();
    }

    List<String> publicNames(String keyword) {
        // Search on the unique suffix (no space: RestClient would encode a %20 a second time).
        String suffix = keyword.substring(keyword.lastIndexOf(' ') + 1);
        Resp resp = call(HttpMethod.GET, "/api/public/products?keyword=" + suffix, null, null);
        return texts(resp.json().get("content"), "productName");
    }

    String signUpAndLogin(Set<String> roles) {
        String name = "u" + shortId();
        Map<String, Object> body = new java.util.HashMap<>(Map.of(
                "username", name, "email", name + "@example.com", "password", "secret123"));
        if (roles != null) {
            body.put("role", roles);
        }
        assertThat(call(HttpMethod.POST, "/api/auth/signup", null, body).status()).isEqualTo(201);
        return login(name, "secret123");
    }

    String login(String username, String password) {
        Resp resp = call(HttpMethod.POST, "/api/auth/signin", null, Map.of("username", username, "password", password));
        assertThat(resp.status()).as(resp.raw()).isEqualTo(200);
        return resp.json().get("jwtToken").asString();
    }

    Resp call(HttpMethod method, String path, String token, Object body) {
        RestClient.RequestBodySpec request = http.method(method).uri(path);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).body(body);
        }
        return request.exchange((req, res) -> {
            String raw = new String(res.getBody().readAllBytes());
            JsonNode json = null;
            try {
                json = raw.isBlank() ? null : JSON.readTree(raw);
            } catch (RuntimeException notJson) {
                // plain-text body
            }
            return new Resp(res.getStatusCode().value(), json, raw);
        });
    }

    static List<String> texts(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false).map(JsonNode::asString).toList();
    }

    static List<String> texts(JsonNode array, String field) {
        return StreamSupport.stream(array.spliterator(), false).map(node -> node.get(field).asString()).toList();
    }

    static String shortId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
