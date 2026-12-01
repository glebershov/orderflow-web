package com.example.orderflow_web.product;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class ProductTest {
    @Test
    void calculatesCostForTwoProducts() {
        Product product = new Product("Test Product", 1, 1L, new BigDecimal("120.00"));
        BigDecimal actualCost = product.calculateCost(2);

        assertEquals(new BigDecimal("240.00"), actualCost);
    }

    @Test
    void rejectsNegativePrice() {
        assertThrows(IllegalArgumentException.class,
                () -> new Product("Test Product", 1, 1L, new BigDecimal("-120.00")));
    }

    @Test
    void rejectsNegativePriceChange() {
        Product product = new Product("Test Product", 1, 1L, new BigDecimal("120.00"));

        boolean changed = product.setPrice(new BigDecimal("-100.00"));

        assertFalse(changed);
        assertEquals(new BigDecimal("120.00"), product.getPrice());
    }

    @Test
    void calculatesCostWithKopecks() {
        Product product = new Product(
                "Чай", 3, 10L, new BigDecimal("19.90"));

        BigDecimal actualCost = product.calculateCost(3);

        assertEquals(new BigDecimal("59.70"), actualCost);
    }

    @Test
    void storesPriceWithTwoDecimalPlaces() {
        Product product = new Product(
                "Чай", 3, 10L, new BigDecimal("19.9"));

        assertEquals(new BigDecimal("19.90"), product.getPrice());
    }

    @Test
    void rejectsPriceRequiringRounding() {
        assertThrows(ArithmeticException.class,
                () -> new Product("Чай", 3, 10L, new BigDecimal("1.001")));
    }
}
