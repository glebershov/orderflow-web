package com.example.orderflow_web.order;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.example.orderflow_web.error.ResourceNotFoundException;

import jakarta.validation.Valid;

@RestController
public class OrderController {
    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/orders")
    public ResponseEntity<Order> createOrder(
            @Valid @RequestBody CreateOrderRequest request) {
        Order order = orderService.createOrder(request);
        return ResponseEntity.status(201).body(order);
    }

    @GetMapping("/orders/{id}")
    public ResponseEntity<OrderResponse> getOrder(
            @PathVariable long id) {
        OrderResponse response = orderService.getOrder(id);

        if (response == null) {
            throw new ResourceNotFoundException("Заказ не найден");
        }

        return ResponseEntity.ok(response);
    }

    @GetMapping("/orders/{id}/product-names")
    public List<String> getProductNames(@PathVariable long id) {
        return orderService.getProductNames(id);
    }

}
