package com.example.orderflow_web.order;

import java.math.BigDecimal;

public class OrderItemResponse {
    private final long productId;
    private final int quantity;
    private final BigDecimal unitPrice;

    public OrderItemResponse(long productId, int quantity, BigDecimal unitPrice) {
        this.productId = productId;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
    }

    public long getProductId() {
        return productId;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }
}
