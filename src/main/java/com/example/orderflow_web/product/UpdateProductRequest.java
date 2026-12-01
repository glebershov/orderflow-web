package com.example.orderflow_web.product;

import java.math.BigDecimal;

public class UpdateProductRequest {
    private BigDecimal price;

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }
}
