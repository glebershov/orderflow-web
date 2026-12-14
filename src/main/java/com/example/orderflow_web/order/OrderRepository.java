package com.example.orderflow_web.order;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, Long> {
    Optional<Order> findByIdAndOwnerUsername(long id, String ownerUsername);
    Page<Order> findByOwnerUsername(String ownerUsername, Pageable pageable);
}
