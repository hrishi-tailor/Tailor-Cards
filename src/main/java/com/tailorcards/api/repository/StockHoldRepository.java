package com.tailorcards.api.repository;

import com.tailorcards.api.entity.StockHold;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface StockHoldRepository extends JpaRepository<StockHold, Long> {
    List<StockHold> findByStripeSessionId(String stripeSessionId);

    List<StockHold> findByCartSessionIdAndExpiresAtAfter(String cartSessionId, Instant now);

    @Query("select coalesce(sum(h.quantity), 0) from StockHold h where h.productId = :productId and h.expiresAt > :now")
    long heldQuantity(Long productId, Instant now);
}
