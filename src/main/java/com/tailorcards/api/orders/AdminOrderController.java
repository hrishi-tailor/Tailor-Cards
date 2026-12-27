package com.tailorcards.api.orders;

import com.tailorcards.api.audit.AuditLog;
import com.tailorcards.api.entity.Order;
import com.tailorcards.api.exception.ResourceNotFoundException;
import com.tailorcards.api.ledger.LedgerSaleRepository;
import com.tailorcards.api.repository.OrderRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Website orders for the owner (ADMIN only, under /api/admin). */
@RestController
@RequestMapping("/api/admin/orders")
@Tag(name = "Admin - Orders", description = "Orders paid on the website")
@SecurityRequirement(name = "basicAuth")
public class AdminOrderController {

    public record OrderView(Long id, LocalDateTime createdAt, String status, List<String> items, BigDecimal amountTotal,
                            BigDecimal refundedAmount, String currency, String customerName, String customerEmail,
                            String shippingAddress, Instant shippedAt, long ledgerSales, String stripeSessionId) {
    }

    public record ShippedRequest(boolean shipped) {
    }

    private final OrderRepository orders;
    private final LedgerSaleRepository ledgerSales;
    private final AuditLog audit;

    public AdminOrderController(OrderRepository orders, LedgerSaleRepository ledgerSales, AuditLog audit) {
        this.orders = orders;
        this.ledgerSales = ledgerSales;
        this.audit = audit;
    }

    @GetMapping
    @Operation(summary = "The latest 200 orders, newest first")
    public List<OrderView> list() {
        return orders.findTop200ByOrderByIdDesc().stream().map(this::view).toList();
    }

    @PutMapping("/{id}/shipped")
    @Transactional
    @Operation(summary = "Mark an order as shipped, or undo it")
    public OrderView setShipped(@PathVariable Long id, @RequestBody ShippedRequest request) {
        Order order = orders.findById(id).orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + id));
        boolean before = order.getShippedAt() != null;
        if (before != request.shipped()) {
            order.setShippedAt(request.shipped() ? Instant.now() : null);
            orders.save(order);
            // Only the flag: the audit log can't be edited, so customer details stay out of it
            audit.record("ORDER_SHIPPED_UPDATE", "ORDER", id, audit.snapshot(Map.of("shipped", before)),
                    Map.of("shipped", request.shipped()));
        }
        return view(order);
    }

    private OrderView view(Order o) {
        List<String> items = o.getItems() != null ? o.getItems().lines().toList()
                : o.getProductIds() == null ? List.of()
                : Arrays.stream(o.getProductIds().split(",")).map(id -> "Product #" + id.trim()).toList();
        return new OrderView(o.getId(), o.getCreatedAt(), o.getStatus(), items, o.getAmountTotal(), o.getRefundedAmount(),
                o.getCurrency(), o.getCustomerName(), o.getCustomerEmail(), o.getShippingAddress(), o.getShippedAt(),
                ledgerSales.countByClientRefStartingWith(OrderLedgerRecorder.clientRefPrefix(o.getId())), o.getStripeSessionId());
    }
}
