package com.tailorcards.service;

import com.tailorcards.api.buylistchat.BuylistChatProperties;
import com.tailorcards.api.buylistchat.email.EmailSender;
import com.tailorcards.api.entity.Order;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Emails the owner about each website order, once it is saved. Goes to the same address as buylist notifications
 * (BUYLIST_NOTIFY_EMAIL). The customer's name and address are left out, because the "log" email provider writes
 * the message to the server log.
 */
@Component
public class OrderNotifier {

    private static final Logger log = LoggerFactory.getLogger(OrderNotifier.class);

    private final EmailSender emailSender;
    private final BuylistChatProperties properties;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("order-notify").daemon().factory());

    public OrderNotifier(EmailSender emailSender, BuylistChatProperties properties) {
        this.emailSender = emailSender;
        this.properties = properties;
    }

    public void orderSaved(Order order) {
        String to = properties.getEmail().getNotifyTo();
        if (to == null || to.isBlank()) {
            log.warn("BUYLIST_NOTIFY_EMAIL is not set: no email sent for order #{}", order.getId());
            return;
        }
        String subject = subject(order);
        String body = body(order);
        Runnable send = () -> executor.submit(() -> {
            try {
                emailSender.send(to, subject, body);
            } catch (RuntimeException e) {
                log.error("Order email failed: {}", e.getMessage());
            }
        });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    static String subject(Order order) {
        return switch (order.getStatus()) {
            case StripeCheckoutService.STATUS_PAID_STOCK_CONFLICT -> "ACTION NEEDED: refund order #" + order.getId();
            case StripeCheckoutService.STATUS_REFUNDED -> "Order #" + order.getId() + " refunded: card already sold";
            case StripeCheckoutService.STATUS_PARTLY_REFUNDED -> "New order #" + order.getId() + " (partly refunded)";
            default -> "New order #" + order.getId();
        };
    }

    static String body(Order order) {
        String next = switch (order.getStatus()) {
            case StripeCheckoutService.STATUS_PAID_STOCK_CONFLICT ->
                    "Something in this order was no longer in stock and the automatic refund failed. Refund it in Stripe.";
            case StripeCheckoutService.STATUS_REFUNDED ->
                    "Everything in this order was already sold, so the buyer was refunded in full. Nothing to ship.";
            case StripeCheckoutService.STATUS_PARTLY_REFUNDED ->
                    "Part of this order was already sold and was refunded. Ship only the items below that aren't marked refunded.";
            default -> "The shipping address is on the Orders page in the admin.";
        };
        return "Items:\n" + (order.getItems() == null ? "(see Stripe)" : order.getItems()) + "\n\n"
                + "Paid: $" + order.getAmountTotal() + " " + order.getCurrency() + "\n"
                + (order.getRefundedAmount() == null ? "" : "Refunded: $" + order.getRefundedAmount() + "\n")
                + "\n" + next + "\n";
    }

    @PreDestroy
    void stop() {
        executor.shutdown();
    }
}
