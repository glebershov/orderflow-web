package com.example.orderflow_web.order;

import java.math.BigDecimal;
import java.util.List;

public class OrderResponse {
    private final Long id;
    private final List<OrderItemResponse> items;
    private final BigDecimal total;

    public OrderResponse(Long id, List<OrderItemResponse> items, BigDecimal total) {
        this.id = id;
        this.items = items;
        this.total = total;
    }

    public Long getId() {
        return id;
    }

    public List<OrderItemResponse> getItems() {
        return items;
    }

    public BigDecimal getTotal() {
        return total;
    }
}
