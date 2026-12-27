package com.tailorcards.api.controller;

import com.stripe.model.Refund;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.checkout.SessionCreateParams;
import com.tailorcards.api.dto.CheckoutSessionRequest;
import com.tailorcards.api.entity.CartItem;
import com.tailorcards.api.entity.Category;
import com.tailorcards.api.entity.Order;
import com.tailorcards.api.entity.Product;
import com.tailorcards.api.entity.StockHold;
import com.tailorcards.api.exception.StockConflictException;
import com.tailorcards.api.repository.CartItemRepository;
import com.tailorcards.api.repository.CategoryRepository;
import com.tailorcards.api.repository.OrderRepository;
import com.tailorcards.api.repository.ProductRepository;
import com.tailorcards.api.repository.StockHoldRepository;
import com.tailorcards.service.StripeCheckoutService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
@DisplayName("Stock holds: a card is set aside while a buyer pays")
class StockHoldIntegrationTest {

    @Autowired private StripeCheckoutService checkout;
    @Autowired private ProductRepository products;
    @Autowired private CategoryRepository categories;
    @Autowired private CartItemRepository carts;
    @Autowired private OrderRepository orders;
    @Autowired private StockHoldRepository holds;

    @Test
    @DisplayName("A second buyer is refused before paying, and can buy once the hold runs out")
    void secondBuyerIsRefused() {
        Product card = product(1);
        cart("buyer-a", card, 1);
        cart("buyer-b", card, 1);
        try (MockedStatic<Session> stripe = mockStatic(Session.class)) {
            start(stripe, "buyer-a", "cs_a");
            assertThatThrownBy(() -> start(stripe, "buyer-b", "cs_b"))
                    .isInstanceOf(StockConflictException.class).hasMessageContaining("Another customer is paying");

            StockHold hold = holds.findByStripeSessionId("cs_a").getFirst();
            hold.setExpiresAt(Instant.now().minusSeconds(1));
            holds.saveAndFlush(hold);
            start(stripe, "buyer-b", "cs_b");
            assertThat(holds.findByStripeSessionId("cs_b")).hasSize(1);
        }
    }

    @Test
    @DisplayName("Buying two copies takes two from stock and removes the hold")
    void quantityIsTakenFromStock() {
        Product card = product(3);
        cart("buyer-qty", card, 2);
        try (MockedStatic<Session> stripe = mockStatic(Session.class)) {
            start(stripe, "buyer-qty", "cs_qty");
        }
        checkout.processCompletedCheckout(paid("cs_qty", "buyer-qty", card, 12000L));

        assertThat(products.findById(card.getId()).orElseThrow().getStock()).isEqualTo(1);
        assertThat(holds.findByStripeSessionId("cs_qty")).isEmpty();
        assertThat(orders.findByStripeSessionId("cs_qty").orElseThrow().getStatus()).isEqualTo("PAID");
    }

    @Test
    @DisplayName("Checking out again closes the buyer's earlier Stripe page and replaces its hold")
    void checkingOutAgainReplacesTheHold() throws Exception {
        Product card = product(1);
        cart("buyer-again", card, 1);
        try (MockedStatic<Session> stripe = mockStatic(Session.class)) {
            start(stripe, "buyer-again", "cs_first");
            Session first = mock(Session.class);
            when(first.getStatus()).thenReturn("open");
            stripe.when(() -> Session.retrieve("cs_first")).thenReturn(first);

            start(stripe, "buyer-again", "cs_second");

            verify(first).expire();
            assertThat(holds.findByStripeSessionId("cs_first")).isEmpty();
            assertThat(holds.findByStripeSessionId("cs_second")).hasSize(1);
        }
    }

    @Test
    @DisplayName("Paid, but the card was sold elsewhere meanwhile: the buyer is refunded in full, once")
    void fullRefund() {
        Product card = product(1);
        cart("buyer-late", card, 1);
        try (MockedStatic<Session> stripe = mockStatic(Session.class)) {
            start(stripe, "buyer-late", "cs_late");
        }
        setStock(card, 0);
        try (MockedStatic<Refund> refunds = mockStatic(Refund.class)) {
            Session session = paid("cs_late", "buyer-late", card, 6000L);
            checkout.processCompletedCheckout(session);
            checkout.processCompletedCheckout(session);
            refunds.verify(() -> Refund.create(argThat((RefundCreateParams p) -> p.getAmount() == 6000L
                    && "pi_test".equals(p.getPaymentIntent())), any(RequestOptions.class)));
        }
        Order order = orders.findByStripeSessionId("cs_late").orElseThrow();
        assertThat(order.getStatus()).isEqualTo("REFUNDED");
        assertThat(order.getRefundedAmount()).isEqualByComparingTo("60.00");
    }

    @Test
    @DisplayName("One of two copies gone: only the missing one is refunded, at the price paid")
    void partialRefund() {
        Product card = product(2);
        cart("buyer-part", card, 2);
        try (MockedStatic<Session> stripe = mockStatic(Session.class)) {
            start(stripe, "buyer-part", "cs_part");
        }
        card.setPrice(new BigDecimal("99.00"));
        setStock(card, 1);
        try (MockedStatic<Refund> refunds = mockStatic(Refund.class)) {
            checkout.processCompletedCheckout(paid("cs_part", "buyer-part", card, 12000L));
            refunds.verify(() -> Refund.create(argThat((RefundCreateParams p) -> p.getAmount() == 6000L), any(RequestOptions.class)));
        }
        Order order = orders.findByStripeSessionId("cs_part").orElseThrow();
        assertThat(order.getStatus()).isEqualTo("PARTLY_REFUNDED");
        assertThat(order.getItems()).contains("2 x Hold test card").contains("1 already sold");
    }

    @Test
    @DisplayName("If Stripe refuses the refund, the order is flagged so it can be refunded by hand")
    void failedRefundIsFlagged() {
        Product card = product(1);
        cart("buyer-fail", card, 1);
        try (MockedStatic<Session> stripe = mockStatic(Session.class)) {
            start(stripe, "buyer-fail", "cs_fail");
        }
        setStock(card, 0);
        try (MockedStatic<Refund> refunds = mockStatic(Refund.class)) {
            refunds.when(() -> Refund.create(any(RefundCreateParams.class), any(RequestOptions.class)))
                    .thenThrow(new com.stripe.exception.ApiConnectionException("down"));
            checkout.processCompletedCheckout(paid("cs_fail", "buyer-fail", card, 6000L));
        }
        Order order = orders.findByStripeSessionId("cs_fail").orElseThrow();
        assertThat(order.getStatus()).isEqualTo("PAID_STOCK_CONFLICT");
        assertThat(order.getRefundedAmount()).isNull();
    }

    @Test
    @DisplayName("A session whose money hasn't arrived yet isn't recorded as an order")
    void unpaidSessionWaits() {
        Session session = mock(Session.class);
        when(session.getId()).thenReturn("cs_unpaid");
        when(session.getPaymentStatus()).thenReturn("unpaid");
        checkout.processCompletedCheckout(session);
        assertThat(orders.findByStripeSessionId("cs_unpaid")).isEmpty();
    }

    private void setStock(Product card, int stock) {
        card.setStock(stock);
        card.setStatus(stock == 0 ? "SOLD" : "AVAILABLE");
        products.saveAndFlush(card);
    }

    private void start(MockedStatic<Session> stripe, String cartId, String sessionId) {
        Session session = mock(Session.class);
        when(session.getId()).thenReturn(sessionId);
        when(session.getUrl()).thenReturn("https://checkout.stripe.com/" + sessionId);
        stripe.when(() -> Session.create(any(SessionCreateParams.class))).thenReturn(session);
        checkout.createCheckoutSession(new CheckoutSessionRequest(cartId, null));
    }

    private static Session paid(String sessionId, String cartId, Product card, long cents) {
        Session session = mock(Session.class);
        when(session.getId()).thenReturn(sessionId);
        when(session.getMetadata()).thenReturn(Map.of("cartId", cartId, "productIds", String.valueOf(card.getId())));
        when(session.getAmountTotal()).thenReturn(cents);
        when(session.getPaymentIntent()).thenReturn("pi_test");
        return session;
    }

    private Product product(int stock) {
        Category singles = categories.findByName("Singles")
                .orElseGet(() -> categories.save(Category.builder().name("Singles").description("Singles").build()));
        return products.saveAndFlush(Product.builder().name("Hold test card").price(new BigDecimal("60.00"))
                .stock(stock).status("AVAILABLE").category(singles).build());
    }

    private void cart(String cartId, Product card, int quantity) {
        carts.saveAndFlush(CartItem.builder().cartSessionId(cartId).product(card).quantity(quantity).build());
    }
}
