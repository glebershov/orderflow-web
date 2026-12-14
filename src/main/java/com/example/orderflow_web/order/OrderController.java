package com.example.orderflow_web.order;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
public class OrderController {
    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/orders")
    public ResponseEntity<Order> createOrder(
            @Valid @RequestBody CreateOrderRequest request,
            Authentication authentication) {
        Order order = orderService.createOrder(request, authentication.getName());
        return ResponseEntity.status(201).body(order);
    }

    @GetMapping("/orders")
    public ResponseEntity<PagedModel<Order>> getOrders(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "5") int size,
            Authentication authentication) {

        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException(
                    "Номер страницы должен быть не меньше 0, размер — от 1 до 100");
        }

        Pageable pageable = PageRequest.of(page, size, Sort.by("id"));
        return ResponseEntity.ok(
                new PagedModel<>(orderService.getOrders(authentication, pageable)));
    }

    @GetMapping("/orders/{id}")
    public ResponseEntity<OrderResponse> getOrder(
            @PathVariable long id,
            Authentication authentication) {
        OrderResponse response = orderService.getOrder(id, authentication);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/orders/{id}/product-names")
    public List<String> getProductNames(
            @PathVariable long id,
            Authentication authentication) {
        return orderService.getProductNames(id, authentication);
    }
}
