package com.example.orderflow_web.product;

import java.math.BigDecimal;
import java.math.RoundingMode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "products")
public class Product {
    private String name;
    @Column(precision = 12, scale = 2, nullable = false)
    private BigDecimal price;
    @Id
    private long id;
    public int amount;

    protected Product() {
    }

    public Product(String startName, int startAmount, long startId, BigDecimal startPrice) {
        if (startPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Цена не может быть отрицательной");
        }
        name = startName;
        amount = startAmount;
        id = startId;
        price = startPrice.setScale(2, RoundingMode.UNNECESSARY);
    }

    public boolean setPrice(BigDecimal newPrice) {
        if (newPrice.compareTo(BigDecimal.ZERO) < 0) {
            return false;
        }
        this.price = newPrice.setScale(2, RoundingMode.UNNECESSARY);
        return true;
    }

    public void setAmount(int newAmount) {
        this.amount = newAmount;
    }

    public void printInfo() {
        System.out.println("Название: " + this.name + ", Цена: " + this.price);
    }

    public BigDecimal calculateCost(int quantity) {
        return price.multiply(BigDecimal.valueOf(quantity));
    }

    public String getName() {
        return this.name;
    }

    public BigDecimal getPrice() {
        return this.price;
    }

    public long getId() {
        return this.id;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }

        if (!(other instanceof Product)) {
            return false;
        }

        Product otherProduct = (Product) other;
        return this.id == otherProduct.id;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(id);
    }
}
