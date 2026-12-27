package com.tailorcards.api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/** Units of a product set aside while a buyer pays on Stripe's page. Counts until {@link #expiresAt}. */
@Entity
@Table(name = "stock_holds")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StockHold {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false)
    private Integer quantity;

    /** Price charged per unit; null for holds made before it was recorded. */
    @Column(name = "unit_price", precision = 10, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "cart_session_id")
    private String cartSessionId;

    @Column(name = "stripe_session_id", nullable = false)
    private String stripeSessionId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
}
