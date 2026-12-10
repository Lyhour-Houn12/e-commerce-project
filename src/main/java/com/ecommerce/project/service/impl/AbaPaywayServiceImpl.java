package com.ecommerce.project.service.impl;

import com.ecommerce.project.config.AbaPaywayProperties;
import com.ecommerce.project.entity.AbaTransaction;
import com.ecommerce.project.entity.Cart;
import com.ecommerce.project.entity.CartItem;
import com.ecommerce.project.entity.Payment;
import com.ecommerce.project.entity.User;
import com.ecommerce.project.exception.APIException;
import com.ecommerce.project.exception.ResourceNotFoundException;
import com.ecommerce.project.payload.AbaCheckoutResponse;
import com.ecommerce.project.payload.AbaStatusResponse;
import com.ecommerce.project.repository.AbaTransactionRepository;
import com.ecommerce.project.repository.CartRepository;
import com.ecommerce.project.service.AbaPaywayService;
import com.ecommerce.project.service.CartService;
import com.ecommerce.project.util.AuthUtil;
import com.ecommerce.project.util.Money;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * ABA PayWay e-commerce checkout (cards) and ABA KHQR.
 * Docs: https://developer.payway.com.kh (Purchase, Generate QR, Check Transaction).
 * Every request is signed with base64(HMAC-SHA512(fields concatenated in PayWay's order, apiKey)).
 */
@Service
@Transactional
public class AbaPaywayServiceImpl implements AbaPaywayService {
    private static final Logger logger = LoggerFactory.getLogger(AbaPaywayServiceImpl.class);

    private static final String PURCHASE_PATH = "/api/payment-gateway/v1/payments/purchase";
    private static final String GENERATE_QR_PATH = "/api/payment-gateway/v1/payments/generate-qr";
    private static final String CHECK_TRANSACTION_PATH = "/api/payment-gateway/v1/payments/check-transaction-2";
    private static final DateTimeFormatter REQ_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final Set<String> PAID_STATUSES = Set.of("APPROVED", "PAID", "COMPLETED", "SUCCESS");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AbaPaywayProperties props;
    private final AbaTransactionRepository transactions;
    private final CartRepository cartRepository;
    private final CartService cartService;
    private final AuthUtil authUtil;
    private final RestClient restClient;
    private final JsonMapper json = JsonMapper.builder().build();
    private final String frontendUrl;

    public AbaPaywayServiceImpl(AbaPaywayProperties props,
                                AbaTransactionRepository transactions,
                                CartRepository cartRepository,
                                CartService cartService,
                                AuthUtil authUtil,
                                @Value("${frontend.url}") String frontendUrl) {
        this.props = props;
        this.transactions = transactions;
        this.cartRepository = cartRepository;
        this.cartService = cartService;
        this.authUtil = authUtil;
        this.frontendUrl = frontendUrl;
        this.restClient = RestClient.builder()
                .baseUrl(props.baseUrl())
                // PayWay sits behind Cloudflare, which rejects some default client user-agents.
                .defaultHeader("User-Agent", "sb-ecom/1.0")
                .build();
    }

    @Override
    @Transactional
    public AbaCheckoutResponse createCheckout(String paymentOption) {
        if (!OPTION_CARDS.equals(paymentOption) && !OPTION_KHQR.equals(paymentOption)) {
            throw new APIException("Unsupported ABA payment option: " + paymentOption);
        }
        User user = authUtil.loggedUser();
        Cart cart = cartRepository.findCartByEmail(user.getEmail());
        if (cart == null || cart.getCartItems().isEmpty()) {
            throw new APIException("Your cart is empty.");
        }
        cartService.repriceCart(cart); // charge today's prices (promotions may have started or ended)
        BigDecimal amount = CartServiceImpl.totalOf(cart.getCartItems());
        if (amount.signum() <= 0) {
            throw new APIException("Your cart is empty.");
        }

        AbaTransaction tx = new AbaTransaction();
        tx.setTranId(newTranId());
        tx.setEmail(user.getEmail());
        tx.setAmount(amount);
        tx.setCurrency(props.currency());
        tx.setPaymentOption(paymentOption);
        tx.setCreatedAt(LocalDateTime.now());
        transactions.save(tx);

        return OPTION_CARDS.equals(paymentOption)
                ? cardCheckout(tx, user, cart)
                : khqrCheckout(tx, user, cart);
    }

    /** Signed form fields; the browser POSTs them to PayWay (see AbaCheckoutResponse). */
    private AbaCheckoutResponse cardCheckout(AbaTransaction tx, User user, Cart cart) {
        String reqTime = reqTime();
        String amount = tx.getAmount().toPlainString();
        String items = encodedItems(cart, Integer.MAX_VALUE);
        String firstName = truncate(user.getUserName(), 100);
        String email = truncate(user.getEmail(), 50);
        String type = "purchase";
        String returnUrl = isBlank(props.callbackUrl()) ? "" : base64(props.callbackUrl());
        String cancelUrl = trimSlash(frontendUrl) + "/checkout";
        String continueSuccessUrl = trimSlash(frontendUrl) + "/order-confirm?aba_tran_id=" + tx.getTranId();
        String currency = tx.getCurrency();

        // Order taken from PayWay's Purchase docs. Fields we don't send are empty strings.
        String hash = sign(reqTime, props.merchantId(), tx.getTranId(), amount, items, /*shipping*/ "",
                firstName, /*lastname*/ "", email, /*phone*/ "", type, OPTION_CARDS, returnUrl, cancelUrl,
                continueSuccessUrl, /*return_deeplink*/ "", currency, /*custom_fields*/ "", /*return_params*/ "",
                /*payout*/ "", /*lifetime*/ "", /*additional_params*/ "", /*google_pay_token*/ "",
                /*skip_success_page*/ "", /*credit_narration*/ "", /*debit_narration*/ "");

        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("req_time", reqTime);
        fields.put("merchant_id", props.merchantId());
        fields.put("tran_id", tx.getTranId());
        fields.put("amount", amount);
        fields.put("items", items);
        fields.put("firstname", firstName);
        fields.put("email", email);
        fields.put("type", type);
        fields.put("payment_option", OPTION_CARDS);
        if (!returnUrl.isEmpty()) {
            fields.put("return_url", returnUrl);
        }
        fields.put("cancel_url", cancelUrl);
        fields.put("continue_success_url", continueSuccessUrl);
        fields.put("currency", currency);
        fields.put("hash", hash);

        return AbaCheckoutResponse.builder()
                .tranId(tx.getTranId())
                .paymentOption(OPTION_CARDS)
                .amount(amount)
                .currency(currency)
                .actionUrl(trimSlash(props.baseUrl()) + PURCHASE_PATH)
                .formFields(fields)
                .build();
    }

    /** Asks PayWay for a KHQR code and returns it. */
    private AbaCheckoutResponse khqrCheckout(AbaTransaction tx, User user, Cart cart) {
        String reqTime = reqTime();
        String amount = tx.getAmount().toPlainString();
        String items = encodedItems(cart, 500); // generate-qr limits items to 500 characters
        String firstName = truncate(user.getUserName(), 20);
        String email = truncate(user.getEmail(), 50);
        String purchaseType = "purchase";
        String callbackUrl = isBlank(props.callbackUrl()) ? "" : base64(props.callbackUrl());
        String currency = tx.getCurrency();
        String lifetime = String.valueOf(Math.max(props.qrLifetimeMinutes(), 3));
        String template = props.qrImageTemplate();

        // Order taken from PayWay's Generate QR docs.
        String hash = sign(reqTime, props.merchantId(), tx.getTranId(), amount, items, firstName,
                /*last_name*/ "", email, /*phone*/ "", purchaseType, OPTION_KHQR, callbackUrl,
                /*return_deeplink*/ "", currency, /*custom_fields*/ "", /*return_params*/ "", /*payout*/ "",
                lifetime, template, /*credit_narration*/ "", /*debit_narration*/ "", /*extra_response_fields*/ "");

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("req_time", reqTime);
        body.put("merchant_id", props.merchantId());
        body.put("tran_id", tx.getTranId());
        body.put("amount", tx.getAmount());
        if (!items.isEmpty()) {
            body.put("items", items);
        }
        body.put("first_name", firstName);
        body.put("email", email);
        body.put("purchase_type", purchaseType);
        body.put("payment_option", OPTION_KHQR);
        if (!callbackUrl.isEmpty()) {
            body.put("callback_url", callbackUrl);
        }
        body.put("currency", currency);
        body.put("lifetime", Integer.parseInt(lifetime));
        body.put("qr_image_template", template);
        body.put("hash", hash);

        Map<String, Object> response = post(GENERATE_QR_PATH, body, "generate KHQR");
        Map<String, Object> status = asMap(response.get("status"));
        String code = status == null ? null : String.valueOf(status.get("code"));
        if (!"0".equals(code) && !"00".equals(code)) {
            logger.warn("PayWay generate-qr failed for {}: {}", tx.getTranId(), status);
            throw new APIException("ABA PayWay could not create the QR code"
                    + (status != null && status.get("message") != null ? ": " + status.get("message") : "."));
        }

        return AbaCheckoutResponse.builder()
                .tranId(tx.getTranId())
                .paymentOption(OPTION_KHQR)
                .amount(amount)
                .currency(currency)
                .qrString((String) response.get("qrString"))
                .qrImage((String) response.get("qrImage"))
                .deeplink((String) response.get("abapay_deeplink"))
                .build();
    }

    @Override
    @Transactional
    public AbaStatusResponse getStatus(String tranId) {
        AbaTransaction tx = transactions.findByTranId(tranId)
                .filter(found -> found.getEmail().equalsIgnoreCase(authUtil.loggedInEmail()))
                .orElseThrow(() -> new ResourceNotFoundException("ABA transaction", "tran_id", tranId));
        refreshIfPending(tx);
        return toStatus(tx);
    }

    @Override
    @Transactional
    public void handleCallback(Map<String, Object> body) {
        Object tranId = body == null ? null : body.get("tran_id");
        if (tranId == null) {
            return;
        }
        // Don't trust the callback body: only use it as a hint to re-check with PayWay.
        transactions.findByTranId(String.valueOf(tranId)).ifPresent(this::refreshIfPending);
    }

    @Override
    @Transactional
    public Payment consumeForOrder(String tranId, String email, BigDecimal cartTotal) {
        if (isBlank(tranId)) {
            throw new APIException("Missing payment reference.");
        }
        AbaTransaction tx = transactions.findByTranId(tranId)
                .filter(found -> found.getEmail().equalsIgnoreCase(email))
                .orElseThrow(() -> new APIException("Unknown ABA payment."));
        if (tx.getStatus() == AbaTransaction.Status.USED) {
            throw new APIException("This payment has already been used for an order.");
        }
        if (tx.getAmount().compareTo(Money.of(cartTotal)) != 0) {
            throw new APIException("Your cart changed after paying. Please contact support with reference " + tranId + ".");
        }
        refreshIfPending(tx);
        if (tx.getStatus() != AbaTransaction.Status.PAID) {
            throw new APIException("Payment was not completed for this cart.");
        }
        tx.setStatus(AbaTransaction.Status.USED);
        transactions.save(tx);

        String method = OPTION_KHQR.equals(tx.getPaymentOption()) ? "ABA KHQR" : "ABA Card";
        Payment payment = new Payment(method, tranId, "APPROVED", "Payment verified with ABA PayWay", "ABA PayWay");
        payment.setAmount(tx.getAmount());
        payment.setCurrency(tx.getCurrency());
        payment.setPaidAt(tx.getPaidAt() != null ? tx.getPaidAt() : LocalDateTime.now());
        return payment;
    }

    /** Asks PayWay whether a pending transaction has been paid, and records it. */
    private void refreshIfPending(AbaTransaction tx) {
        if (tx.getStatus() != AbaTransaction.Status.PENDING) {
            return;
        }
        if (isPaidAtPayway(tx)) {
            tx.setStatus(AbaTransaction.Status.PAID);
            tx.setPaidAt(LocalDateTime.now());
            transactions.save(tx);
        }
    }

    private boolean isPaidAtPayway(AbaTransaction tx) {
        String reqTime = reqTime();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("req_time", reqTime);
        body.put("merchant_id", props.merchantId());
        body.put("tran_id", tx.getTranId());
        body.put("hash", sign(reqTime, props.merchantId(), tx.getTranId()));

        Map<String, Object> response = post(CHECK_TRANSACTION_PATH, body, "check the payment");
        logger.debug("PayWay check-transaction {}: {}", tx.getTranId(), response);

        Map<String, Object> status = asMap(response.get("status"));
        String code = status == null ? null : String.valueOf(status.get("code"));
        if (!"00".equals(code) && !"0".equals(code)) {
            return false;
        }
        Map<String, Object> data = asMap(response.get("data"));
        if (data == null) {
            return false;
        }
        Object paymentStatus = data.get("payment_status");
        boolean paid = paymentStatus != null
                ? PAID_STATUSES.contains(String.valueOf(paymentStatus).toUpperCase(Locale.ROOT))
                : "0".equals(String.valueOf(data.get("payment_status_code")));
        if (!paid) {
            return false;
        }
        // The amount is part of the signed request, but compare it too when PayWay returns it.
        Object paidAmount = data.getOrDefault("original_amount", data.get("total_amount"));
        if (paidAmount != null) {
            try {
                if (Money.of(String.valueOf(paidAmount)).compareTo(tx.getAmount()) != 0) {
                    logger.warn("PayWay amount mismatch for {}: paid {} expected {}", tx.getTranId(), paidAmount, tx.getAmount());
                    return false;
                }
            } catch (NumberFormatException ignored) {
                // Unknown format: rely on the signed amount.
            }
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> post(String path, Map<String, Object> body, String action) {
        try {
            Map<String, Object> response = restClient.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (response == null) {
                throw new APIException("ABA PayWay returned an empty response.");
            }
            return response;
        } catch (RestClientException e) {
            logger.warn("PayWay call {} failed: {}", path, e.getMessage());
            throw new APIException("We couldn't " + action + " with ABA PayWay. Please try again.");
        }
    }

    // ---- helpers ----

    /** base64(HMAC-SHA512(values joined, apiKey)). */
    private String sign(String... values) {
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(props.apiKey().getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            byte[] digest = mac.doFinal(String.join("", values).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (Exception e) {
            throw new IllegalStateException("Could not sign the PayWay request", e);
        }
    }

    /** Base64 JSON list of {name, quantity, price}; empty if it would exceed maxLength. */
    private String encodedItems(Cart cart, int maxLength) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (CartItem item : cart.getCartItems()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("name", truncate(item.getProduct().getProductName(), 40));
            entry.put("quantity", item.getQuantity());
            entry.put("price", Money.of(item.getProductPrice()));
            items.add(entry);
            if (items.size() == 50) {
                break; // PayWay accepts at most 50 items
            }
        }
        String encoded = base64(json.writeValueAsString(items));
        return encoded.length() <= maxLength ? encoded : "";
    }

    /** At most 20 characters, as PayWay requires: 13-digit timestamp + 6 random digits. */
    private static String newTranId() {
        return System.currentTimeMillis() + String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    private static String reqTime() {
        return LocalDateTime.now(ZoneOffset.UTC).format(REQ_TIME);
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static String trimSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
    }

    private static AbaStatusResponse toStatus(AbaTransaction tx) {
        return new AbaStatusResponse(tx.getTranId(), tx.getStatus().name(), tx.getStatus() != AbaTransaction.Status.PENDING);
    }
}
