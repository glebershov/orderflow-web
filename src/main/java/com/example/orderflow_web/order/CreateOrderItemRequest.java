package com.example.orderflow_web.order;

import jakarta.validation.constraints.Positive;

public class CreateOrderItemRequest {
    @Positive(message = "Номер товара должен быть больше нуля")
    private long productId;

    @Positive(message = "Количество должно быть больше нуля")
    private int quantity;

    public void setProductId(long productId) {
        this.productId = productId;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public long getProductId() {
        return productId;
    }

    public int getQuantity() {
        return quantity;
    }
}
