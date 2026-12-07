package com.example.orderflow_web.product;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

public class UpdateProductRequest {
    @NotNull(message = "Цена обязательна")
    @DecimalMin(value = "0.00", message = "Цена не должна быть отрицательной")
    @Digits(
            integer = 10,
            fraction = 2,
            message = "Цена должна содержать не более 10 цифр до точки и 2 после")
    private BigDecimal price;

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }
}
