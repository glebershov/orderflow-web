package com.example.orderflow_web.order;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.orderflow_web.error.ResourceNotFoundException;
import com.example.orderflow_web.product.Product;
import com.example.orderflow_web.product.ProductRepository;

@Service
public class OrderService {
    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final OrderItemRepository orderItemRepository;

    public OrderService(OrderRepository orderRepository, ProductRepository productRepository,
            OrderItemRepository orderItemRepository) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.orderItemRepository = orderItemRepository;
    }

    @Transactional
    public Order createOrder(CreateOrderRequest request) {
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new IllegalArgumentException("Заказ должен содержать позиции");
        }

        Order order = orderRepository.save(new Order());

        for (CreateOrderItemRequest itemRequest : request.getItems()) {
            Product product = productRepository
                    .findById(itemRequest.getProductId())
                    .orElseThrow(() -> new ResourceNotFoundException("Товар не найден"));
            OrderItem orderItem = new OrderItem(
                    order,
                    product,
                    itemRequest.getQuantity());

            orderItemRepository.save(orderItem);
        }

        return order;
    }

    public Order findById(long id) {
        return orderRepository.findById(id).orElse(null);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(long id) {
        Order order = findById(id);
        if (order == null) {
            return null;
        }

        List<OrderItem> items = orderItemRepository.findByOrderId(id);
        List<OrderItemResponse> responses = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;

        for (OrderItem item : items) {
            responses.add(toItemResponse(item));
            total = total.add(item.calculateTotal());
        }

        return new OrderResponse(order.getId(), responses, total);
    }

    @Transactional(readOnly = true)
    public List<String> getProductNames(long orderId) {
        List<OrderItem> items = orderItemRepository.findWithProductsByOrderId(orderId);
        List<String> names = new ArrayList<>();

        for (OrderItem item : items) {
            names.add(item.getProduct().getName());
        }

        return names;
    }

    private OrderItemResponse toItemResponse(OrderItem item) {
        return new OrderItemResponse(
                item.getProduct().getId(),
                item.getQuantity(),
                item.getUnitPrice());
    }
}
