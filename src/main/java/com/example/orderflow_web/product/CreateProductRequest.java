package com.example.orderflow_web.product;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public class CreateProductRequest {
    @Positive(message = "Номер товара должен быть больше нуля")
    private long id;
    @NotBlank(message = "Название не должно быть пустым")
    private String name;
    @PositiveOrZero(message = "Остаток не должен быть отрицательным")
    private int amount;
    @NotNull(message = "Цена обязательна")
    @DecimalMin(value = "0.00", message = "Цена не должна быть отрицательной")
    @Digits(
            integer = 10,
            fraction = 2,
            message = "Цена должна содержать не более 10 цифр до точки и 2 после")
    private BigDecimal price;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public int getAmount() {
        return amount;
    }

    public void setAmount(int amount) {
        this.amount = amount;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }
}
