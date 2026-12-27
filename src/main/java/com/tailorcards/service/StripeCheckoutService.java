package com.tailorcards.service;

import com.stripe.Stripe;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.EventDataObjectDeserializer;
import com.stripe.model.StripeObject;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;
import com.stripe.param.checkout.SessionCreateParams;
import com.tailorcards.api.dto.CheckoutSessionRequest;
import com.tailorcards.api.dto.CheckoutSessionResponse;
import com.tailorcards.api.entity.CartItem;
import com.tailorcards.api.entity.Order;
import com.tailorcards.api.entity.Product;
import com.tailorcards.api.entity.StockHold;
import com.tailorcards.api.repository.CartItemRepository;
import com.tailorcards.api.repository.OrderRepository;
import com.tailorcards.api.repository.ProductRepository;
import com.tailorcards.api.repository.StockHoldRepository;
import com.tailorcards.api.exception.StockConflictException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
@Transactional
public class StripeCheckoutService {

    private static final Logger log = LoggerFactory.getLogger(StripeCheckoutService.class);

    /** How long a buyer has to pay. Stripe's minimum is 30 minutes; the extra minute covers clock differences. */
    private static final Duration SESSION_LIFETIME = Duration.ofMinutes(31);
    /** Holds outlive the session, so a payment made in its last seconds still finds its stock when the webhook lands. */
    private static final Duration HOLD_GRACE = Duration.ofMinutes(10);

    static final String STATUS_PAID = "PAID";
    /** Paid, but the stock was gone (e.g. sold in person meanwhile): needs a refund or a replacement. */
    static final String STATUS_PAID_STOCK_CONFLICT = "PAID_STOCK_CONFLICT";

    @Value("${stripe.secret-key:}")
    private String secretKey;

    @Value("${stripe.webhook-secret:}")
    private String webhookSecret;

    @Value("${frontend.url:https://tailorcards.com}")
    private String frontendUrl;

    @Value("${stripe.success-url:}")
    private String successUrl;

    @Value("${stripe.cancel-url:}")
    private String cancelUrl;

    private final ProductRepository productRepository;
    private final CartItemRepository cartItemRepository;
    private final OrderRepository orderRepository;
    private final StockHoldRepository stockHoldRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    public StripeCheckoutService(
            ProductRepository productRepository,
            CartItemRepository cartItemRepository,
            OrderRepository orderRepository,
            StockHoldRepository stockHoldRepository
    ) {
        this.productRepository = productRepository;
        this.cartItemRepository = cartItemRepository;
        this.orderRepository = orderRepository;
        this.stockHoldRepository = stockHoldRepository;
    }

    public CheckoutSessionResponse createCheckoutSession(CheckoutSessionRequest request) {
        String cartId = request != null ? request.cartId() : null;
        List<CartItemSnapshot> items = new ArrayList<>();

        if (cartId != null && !cartId.isBlank()) {
            List<CartItem> cartItems = cartItemRepository.findByCartSessionId(cartId);
            for (CartItem ci : cartItems) {
                items.add(new CartItemSnapshot(ci.getProduct().getId(), ci.getQuantity()));
            }
        }

        if (items.isEmpty() && request != null && request.productIds() != null && !request.productIds().isEmpty()) {
            for (Long pId : request.productIds()) {
                items.add(new CartItemSnapshot(pId, 1));
            }
        }

        if (items.isEmpty()) {
            throw new IllegalArgumentException("Cart is empty or no valid products found for checkout.");
        }

        // Validate price and availability against the database (never trust client amounts)
        List<SessionCreateParams.LineItem> lineItems = new ArrayList<>();
        List<Long> verifiedProductIds = new ArrayList<>();

        for (CartItemSnapshot item : items) {
            Product product = productRepository.findById(item.productId())
                    .orElseThrow(() -> new IllegalArgumentException("Product not found with ID: " + item.productId()));

            if ("SOLD".equalsIgnoreCase(product.getStatus())) {
                throw new IllegalStateException(String.format("Product '%s' is already sold.", product.getName()));
            }

            int requestedQty = item.quantity() > 0 ? item.quantity() : 1;
            if (product.getStock() == null || product.getStock() < requestedQty) {
                throw new IllegalStateException(String.format(
                        "Product '%s' is out of stock (available: %d, requested: %d).",
                        product.getName(), product.getStock() != null ? product.getStock() : 0, requestedQty
                ));
            }

            if (product.getPrice() == null || product.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalStateException(String.format("Invalid price for product '%s'.", product.getName()));
            }

            verifiedProductIds.add(product.getId());

            // Unit amount in CAD cents (price * 100)
            long unitAmountCents = product.getPrice().multiply(BigDecimal.valueOf(100)).longValue();

            SessionCreateParams.LineItem.PriceData.ProductData.Builder productData =
                    SessionCreateParams.LineItem.PriceData.ProductData.builder()
                            .setName(product.getName());

            if (product.getDescription() != null && !product.getDescription().isBlank()) {
                String desc = product.getDescription();
                if (desc.length() > 500) {
                    desc = desc.substring(0, 497) + "...";
                }
                productData.setDescription(desc);
            }

            if (product.getImageUrl() != null && (product.getImageUrl().startsWith("http://") || product.getImageUrl().startsWith("https://"))) {
                productData.addImage(product.getImageUrl());
            }

            SessionCreateParams.LineItem lineItem = SessionCreateParams.LineItem.builder()
                    .setQuantity((long) requestedQty)
                    .setPriceData(
                            SessionCreateParams.LineItem.PriceData.builder()
                                    .setCurrency("cad")
                                    .setUnitAmount(unitAmountCents)
                                    .setProductData(productData.build())
                                    .build()
                    )
                    .build();

            lineItems.add(lineItem);
        }

        String productIdsJoined = verifiedProductIds.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(","));

        String finalSuccessUrl = resolveSuccessUrl();
        String finalCancelUrl = resolveCancelUrl();

        // Build SessionCreateParams
        SessionCreateParams.Builder paramsBuilder = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setSuccessUrl(finalSuccessUrl)
                .setCancelUrl(finalCancelUrl)
                .putMetadata("cartId", cartId != null ? cartId : "")
                .putMetadata("productIds", productIdsJoined)
                .addAllLineItem(lineItems)
                .setShippingAddressCollection(
                        SessionCreateParams.ShippingAddressCollection.builder()
                                .addAllowedCountry(SessionCreateParams.ShippingAddressCollection.AllowedCountry.CA)
                                .build()
                )
                .setBillingAddressCollection(SessionCreateParams.BillingAddressCollection.REQUIRED);

        Instant sessionExpiresAt = Instant.now().plus(SESSION_LIFETIME);
        SessionCreateParams params = paramsBuilder.setExpiresAt(sessionExpiresAt.getEpochSecond()).build();

        // Lowest id first, so two checkouts sharing products can't deadlock on the row locks
        Map<Long, Integer> requiredQuantities = new TreeMap<>();
        for (CartItemSnapshot item : items) {
            requiredQuantities.merge(item.productId(), Math.max(1, item.quantity()), Integer::sum);
        }

        Stripe.apiKey = resolveStripeApiKey();
        try {
            requiredQuantities.keySet().forEach(productRepository::lockById);
            releaseEarlierCheckout(cartId);
            // Final check against current stock, less what other buyers are paying for right now
            requiredQuantities.forEach(this::validateStock);

            Session session = Session.create(params);
            if (session == null || session.getUrl() == null || session.getUrl().isBlank()) {
                throw new IllegalStateException("Stripe session was created without a checkout URL.");
            }
            requiredQuantities.forEach((productId, quantity) -> stockHoldRepository.save(StockHold.builder()
                    .productId(productId)
                    .quantity(quantity)
                    .cartSessionId(cartId)
                    .stripeSessionId(session.getId())
                    .expiresAt(sessionExpiresAt.plus(HOLD_GRACE))
                    .build()));
            return new CheckoutSessionResponse(session.getUrl(), session.getId());
        } catch (StripeException e) {
            log.error("Stripe API error creating checkout session: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to initiate Stripe Checkout: " + e.getMessage(), e);
        }
    }

    /**
     * A buyer who goes back and checks out again gets a new Stripe page. Close the old one first, so it can't be
     * paid as well, and give its stock back.
     */
    private void releaseEarlierCheckout(String cartId) throws StripeException {
        if (cartId == null || cartId.isBlank()) {
            return;
        }
        List<StockHold> earlier = stockHoldRepository.findByCartSessionIdAndExpiresAtAfter(cartId, Instant.now());
        for (String sessionId : earlier.stream().map(StockHold::getStripeSessionId).distinct().toList()) {
            Session session = Session.retrieve(sessionId);
            if ("complete".equals(session.getStatus())) {
                throw new StockConflictException("This cart has already been paid for.");
            }
            if ("open".equals(session.getStatus())) {
                session.expire();
            }
        }
        stockHoldRepository.deleteAll(earlier);
        stockHoldRepository.flush();
    }

    public void handleWebhook(String payload, String sigHeader) {
        if (webhookSecret == null || webhookSecret.isBlank() || "whsec_placeholder".equals(webhookSecret)) {
            // An error makes Stripe retry and show the failure; accepting the event would lose a paid order
            log.error("Stripe webhook received but STRIPE_WEBHOOK_SECRET is not set");
            throw new IllegalStateException("Stripe webhook secret is not configured.");
        }
        Event event;
        try {
            event = Webhook.constructEvent(payload, sigHeader, webhookSecret);
        } catch (SignatureVerificationException e) {
            log.error("Stripe webhook signature verification failed: {}", e.getMessage());
            throw new IllegalArgumentException("Invalid Stripe signature: " + e.getMessage());
        } catch (Exception e) {
            log.error("Stripe webhook error: {}", e.getMessage());
            throw new IllegalArgumentException("Webhook error: " + e.getMessage());
        }

        if (event != null) {
            if ("checkout.session.completed".equals(event.getType())) {
                EventDataObjectDeserializer dataObjectDeserializer = event.getDataObjectDeserializer();
                Session session = null;
                if (dataObjectDeserializer.getObject().isPresent()) {
                    StripeObject stripeObject = dataObjectDeserializer.getObject().get();
                    if (stripeObject instanceof Session s) {
                        session = s;
                    }
                }
                if (session == null) {
                    try {
                        session = (Session) dataObjectDeserializer.deserializeUnsafe();
                    } catch (Exception e) {
                        // Fail so Stripe retries: accepting it would lose a paid order
                        log.error("Could not read the session in Stripe event {}: {}", event.getId(), e.getMessage());
                        throw new IllegalStateException("Unreadable checkout.session.completed event.", e);
                    }
                }
                processCompletedCheckout(session);
            } else {
                log.info("Received Stripe event: {}", event.getType());
            }
        }
    }

    public void processCompletedCheckout(Session session) {
        String sessionId = session != null ? session.getId() : null;
        if (sessionId != null && sessionId.startsWith("demo_")) {
            log.info("Demo session {} ignored in processCompletedCheckout: stock and orders are never altered for demo checkouts.", sessionId);
            return;
        }
        if (sessionId != null && orderRepository.existsByStripeSessionId(sessionId)) {
            log.info("Stripe session {} has already been recorded. Skipping duplicate.", sessionId);
            return;
        }

        Map<String, String> metadata = session != null ? session.getMetadata() : null;
        String cartId = metadata != null ? metadata.get("cartId") : null;
        String productIdsStr = metadata != null ? metadata.get("productIds") : null;

        List<Long> productIds = new ArrayList<>();
        if (productIdsStr != null && !productIdsStr.isBlank()) {
            for (String idStr : productIdsStr.split(",")) {
                try {
                    productIds.add(Long.parseLong(idStr.trim()));
                } catch (NumberFormatException ignored) {}
            }
        }

        if (productIds.isEmpty() && cartId != null && !cartId.isBlank()) {
            List<CartItem> cartItems = cartItemRepository.findByCartSessionId(cartId);
            for (CartItem ci : cartItems) {
                productIds.add(ci.getProduct().getId());
            }
        }

        // The holds record what was paid for, with quantities. Sessions from before holds existed only list product ids
        Map<Long, Integer> purchased = new TreeMap<>();
        List<StockHold> holds = stockHoldRepository.findByStripeSessionId(sessionId);
        holds.forEach(h -> purchased.merge(h.getProductId(), h.getQuantity(), Integer::sum));
        if (purchased.isEmpty()) {
            productIds.forEach(id -> purchased.merge(id, 1, Integer::sum));
        }

        boolean stockConflict = false;
        for (Map.Entry<Long, Integer> entry : purchased.entrySet()) {
            Product product = productRepository.lockById(entry.getKey()).orElse(null);
            int available = product == null || product.getStock() == null ? 0 : product.getStock();
            if (available < entry.getValue()) {
                stockConflict = true;
                log.error("Stripe session {} paid for {} of product #{} but only {} left: refund or replace it",
                        sessionId, entry.getValue(), entry.getKey(), available);
            }
            if (product != null) {
                decrementStock(product, entry.getValue());
                log.info("Sold {} of product #{} ({})", entry.getValue(), product.getId(), product.getName());
            }
        }
        stockHoldRepository.deleteAll(holds);

        // Clear buyer's cart
        if (cartId != null && !cartId.isBlank()) {
            cartItemRepository.deleteByCartSessionId(cartId);
            log.info("Cleared cart session: {}", cartId);
        }

        // Record the sale
        String customerEmail = null;
        String customerName = null;
        if (session.getCustomerDetails() != null) {
            customerEmail = session.getCustomerDetails().getEmail();
            customerName = session.getCustomerDetails().getName();
        }

        BigDecimal amountTotal = BigDecimal.ZERO;
        if (session.getAmountTotal() != null) {
            amountTotal = BigDecimal.valueOf(session.getAmountTotal()).divide(BigDecimal.valueOf(100));
        }

        String currency = session.getCurrency() != null ? session.getCurrency().toUpperCase() : "CAD";

        Order order = Order.builder()
                .stripeSessionId(sessionId)
                .customerEmail(customerEmail)
                .customerName(customerName)
                .amountTotal(amountTotal)
                .currency(currency)
                .status(stockConflict ? STATUS_PAID_STOCK_CONFLICT : STATUS_PAID)
                .cartSessionId(cartId)
                .productIds(productIdsStr)
                .createdAt(LocalDateTime.now())
                .build();

        orderRepository.save(order);
        log.info("Recorded sale in Order #{} for Stripe session {}", order.getId(), sessionId);
    }

    public String resolveSuccessUrl() {
        if (successUrl != null && !successUrl.isBlank() && !successUrl.contains("localhost:5173")) {
            return successUrl;
        }
        String base = (frontendUrl != null && !frontendUrl.isBlank()) ? frontendUrl : "https://tailorcards.com";
        return base.replaceAll("/+$", "") + "/checkout/success?session_id={CHECKOUT_SESSION_ID}";
    }

    public String resolveCancelUrl() {
        if (cancelUrl != null && !cancelUrl.isBlank() && !cancelUrl.contains("localhost:5173")) {
            return cancelUrl;
        }
        String base = (frontendUrl != null && !frontendUrl.isBlank()) ? frontendUrl : "https://tailorcards.com";
        return base.replaceAll("/+$", "") + "/cart";
    }

    public String resolveStripeApiKey() {
        if (secretKey != null && !secretKey.isBlank() && !"sk_test_placeholder".equalsIgnoreCase(secretKey)) {
            return secretKey;
        }
        String envKey = System.getenv("STRIPE_SECRET_KEY");
        if (envKey != null && !envKey.isBlank()) {
            return envKey;
        }
        return secretKey != null ? secretKey : "";
    }

    public void decrementStock(Long productId, int quantity) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("Product not found with ID: " + productId));
        decrementStock(product, quantity);
    }

    public void decrementStock(Product product, int quantity) {
        try {
            if (product.getStock() != null && product.getStock() >= quantity) {
                product.decrementStock(quantity);
            } else {
                product.setStock(0);
                product.setStatus("SOLD");
            }
            productRepository.save(product);
        } catch (OptimisticLockException | OptimisticLockingFailureException e) {
            log.warn("Optimistic lock conflict when decrementing stock for product #{}: {}", product.getId(), e.getMessage());
            throw new StockConflictException("item no longer available at requested quantity", e);
        }
    }

    public void validateStock(Long productId, int quantity) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new StockConflictException("item no longer available at requested quantity"));
        validateStock(product, quantity);
    }

    public void validateStock(Product product, int quantity) {
        if (entityManager != null && product != null && entityManager.contains(product)) {
            entityManager.refresh(product);
        }

        long held = product == null ? 0 : stockHoldRepository.heldQuantity(product.getId(), Instant.now());
        if (held > 0 && product.getStock() != null && product.getStock() >= quantity
                && product.getStock() - held < quantity) {
            throw new StockConflictException("Another customer is paying for " + product.getName()
                    + " right now. If they don't finish, it will be available again within 45 minutes.");
        }

        if (product == null
                || "SOLD".equalsIgnoreCase(product.getStatus())
                || product.getStock() == null
                || product.getStock() < quantity) {
            log.warn("Stock insufficient for product #{} ({}) during pre-payment re-validation. Required: {}, Available: {}",
                    product != null ? product.getId() : null,
                    product != null ? product.getName() : null,
                    quantity,
                    product != null ? product.getStock() : null);
            throw new StockConflictException("item no longer available at requested quantity");
        }
    }

    public Map<String, Object> simulateDemoCheckout(CheckoutSessionRequest request) {
        String cartId = request != null ? request.cartId() : null;
        List<CartItemSnapshot> items = new ArrayList<>();

        if (cartId != null && !cartId.isBlank()) {
            List<CartItem> cartItems = cartItemRepository.findByCartSessionId(cartId);
            for (CartItem ci : cartItems) {
                items.add(new CartItemSnapshot(ci.getProduct().getId(), ci.getQuantity()));
            }
        }

        if (items.isEmpty() && request != null && request.productIds() != null && !request.productIds().isEmpty()) {
            for (Long pId : request.productIds()) {
                items.add(new CartItemSnapshot(pId, 1));
            }
        }

        if (items.isEmpty()) {
            throw new IllegalArgumentException("Cart is empty or no valid products found for demo checkout.");
        }

        // Validate products exist in catalog
        for (CartItemSnapshot item : items) {
            Product product = productRepository.findById(item.productId())
                    .orElseThrow(() -> new IllegalArgumentException("Product not found with ID: " + item.productId()));
            if ("SOLD".equalsIgnoreCase(product.getStatus())) {
                throw new IllegalStateException(String.format("Product '%s' is already sold.", product.getName()));
            }
        }

        // Clear only the guest's cart session so the local cart is emptied,
        // BUT never decrement Product.stock, never change Product.status, and never create an Order!
        if (cartId != null && !cartId.isBlank()) {
            cartItemRepository.deleteByCartSessionId(cartId);
            log.info("Demo checkout: Cleared cart session {} without modifying stock or creating orders", cartId);
        }

        log.info("Simulated demo checkout completed for cartId={}. Real stock and orders were NOT touched.", cartId);
        return Map.of(
                "success", true,
                "sessionId", "demo_recruiter_instant_checkout",
                "message", "Demo checkout simulated successfully. Stock and orders remain untouched."
        );
    }

    private record CartItemSnapshot(Long productId, int quantity) {}
}

