package com.tailorcards.api.repository;

import com.tailorcards.api.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {
    Optional<Order> findByStripeSessionId(String stripeSessionId);
    List<Order> findTop200ByOrderByIdDesc();
    boolean existsByStripeSessionId(String stripeSessionId);
}
