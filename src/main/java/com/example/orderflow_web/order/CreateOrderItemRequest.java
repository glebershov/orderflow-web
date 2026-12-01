package com.example.orderflow_web.order;

public class CreateOrderItemRequest {
    private long productId;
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
