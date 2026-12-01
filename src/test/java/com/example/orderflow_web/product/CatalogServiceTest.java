package com.example.orderflow_web.product;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class CatalogServiceTest {

    @Test
    void addsAndFindsProductById() {
        ProductRepository repository = mock(ProductRepository.class);
        CatalogService catalogService = new CatalogService(repository);
        Product test = new Product("Чай", 1, 10L, new BigDecimal("120.00"));

        when(repository.existsById(10L)).thenReturn(false);
        when(repository.findById(10L)).thenReturn(Optional.of(test));

        boolean added = catalogService.addProduct(test);
        Product found = catalogService.findById(10L);

        assertTrue(added);
        assertEquals(test, found);
        verify(repository).save(test);
    }

    @Test
    void rejectsDuplicateId() {
        ProductRepository repository = mock(ProductRepository.class);
        CatalogService catalogService = new CatalogService(repository);
        Product test1 = new Product("Кофе", 1, 10L, new BigDecimal("250.00"));

        when(repository.existsById(10L)).thenReturn(true);

        boolean added = catalogService.addProduct(test1);

        assertFalse(added);
        verify(repository, never()).save(test1);
    }

    @Test
    void deletesProductById() {
        ProductRepository repository = mock(ProductRepository.class);
        CatalogService catalogService = new CatalogService(repository);

        when(repository.existsById(10L)).thenReturn(true, false);

        assertTrue(catalogService.deleteProduct(10L));
        assertFalse(catalogService.deleteProduct(10L));
        verify(repository).deleteById(10L);
    }

    @Test
    void findsProductsAtMostPrice() {
        ProductRepository repository = mock(ProductRepository.class);
        CatalogService catalogService = new CatalogService(repository);
        Product test1 = new Product("Тест", 1, 10L, new BigDecimal("50.00"));
        Product test2 = new Product("Тест", 1, 20L, new BigDecimal("100.00"));
        Product test3 = new Product("Тест", 1, 30L, new BigDecimal("150.00"));

        when(repository.findAll()).thenReturn(List.of(test1, test2, test3));

        List<Product> testProductList = catalogService.findProductsAtMost(new BigDecimal("100.00"));

        assertTrue(testProductList.contains(test1));
        assertTrue(testProductList.contains(test2));
        assertFalse(testProductList.contains(test3));
        assertEquals(2, testProductList.size());
        assertEquals(3, catalogService.getProducts().size());
    }

    @Test
    void findsProductsByNamePart() {
        ProductRepository repository = mock(ProductRepository.class);
        CatalogService catalogService = new CatalogService(repository);
        Product test1 = new Product("Чай чёрный", 1, 10L, new BigDecimal("50.00"));
        Product test2 = new Product("Чай зеленый", 1, 20L, new BigDecimal("100.00"));
        Product test3 = new Product("Кофе", 1, 30L, new BigDecimal("150.00"));

        when(repository.findAll()).thenReturn(List.of(test1, test2, test3));

        List<Product> testProductList = catalogService.findProductByName("Чай");

        assertTrue(testProductList.contains(test1));
        assertTrue(testProductList.contains(test2));
        assertFalse(testProductList.contains(test3));
        assertEquals(2, testProductList.size());
        assertEquals(3, catalogService.getProducts().size());
    }

    @Test
    void searchByNameIsCaseSensitive() {
        ProductRepository repository = mock(ProductRepository.class);
        CatalogService catalogService = new CatalogService(repository);
        Product test1 = new Product("Чай чёрный", 1, 10L, new BigDecimal("50.00"));

        when(repository.findAll()).thenReturn(List.of(test1));

        assertTrue(catalogService.findProductByName("чай").isEmpty());
    }

    @Test
    void rejectsEmptyNameQuery() {
        ProductRepository repository = mock(ProductRepository.class);
        CatalogService catalogService = new CatalogService(repository);

        assertThrows(
                IllegalArgumentException.class,
                () -> catalogService.findProductByName(""));
    }

    @Test
    void doesNotFindDeletedProductByName() {
        ProductRepository repository = mock(ProductRepository.class);
        CatalogService catalogService = new CatalogService(repository);
        Product test1 = new Product("Чай", 1, 10L, new BigDecimal("50.00"));

        when(repository.existsById(10L)).thenReturn(true);
        when(repository.findAll())
                .thenReturn(List.of(test1))
                .thenReturn(List.of(test1))
                .thenReturn(List.of());

        assertTrue(catalogService.findProductByName("Чай").contains(test1));
        assertEquals(1, catalogService.findProductByName("Чай").size());

        catalogService.deleteProduct(10L);

        assertTrue(catalogService.findProductByName("Чай").isEmpty());
        verify(repository).deleteById(10L);
    }

    @Test
    void changesProductPrice() {
        ProductRepository repository = mock(ProductRepository.class);
        CatalogService catalogService = new CatalogService(repository);
        Product test1 = new Product("Чай", 1, 10L, new BigDecimal("120.00"));

        when(repository.findById(10L)).thenReturn(Optional.of(test1));

        assertTrue(catalogService.changePrice(10L, new BigDecimal("135.00")));
        assertEquals(
                new BigDecimal("135.00"),
                catalogService.findById(10L).getPrice());
        verify(repository).save(test1);
    }

    @Test
    void rejectsNegativePriceChange() {
        ProductRepository repository = mock(ProductRepository.class);
        CatalogService catalogService = new CatalogService(repository);
        Product test1 = new Product("Чай", 1, 10L, new BigDecimal("120.00"));

        when(repository.findById(10L)).thenReturn(Optional.of(test1));

        assertFalse(catalogService.changePrice(10L, new BigDecimal("-1.00")));
        assertEquals(new BigDecimal("120.00"), catalogService.findById(10L).getPrice());
        verify(repository, never()).save(test1);
    }

    @Test
    void rejectsPriceChangeRequiringRounding() {
        ProductRepository repository = mock(ProductRepository.class);
        CatalogService catalogService = new CatalogService(repository);
        Product test1 = new Product("Чай", 1, 10L, new BigDecimal("120.00"));

        when(repository.findById(10L)).thenReturn(Optional.of(test1));

        assertThrows(
                ArithmeticException.class,
                () -> catalogService.changePrice(10L, new BigDecimal("1.001")));
        assertEquals(new BigDecimal("120.00"), catalogService.findById(10L).getPrice());
        verify(repository, never()).save(test1);
    }

    @Test
    void doesNotChangePriceForUnknownId() {
        ProductRepository repository = mock(ProductRepository.class);
        CatalogService catalogService = new CatalogService(repository);

        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertFalse(catalogService.changePrice(99L, new BigDecimal("250.00")));
        verify(repository, never()).save(any(Product.class));
    }

    @Test
    void allowsZeroPriceChange() {
        ProductRepository repository = mock(ProductRepository.class);
        CatalogService catalogService = new CatalogService(repository);
        Product test1 = new Product("Чай", 1, 10L, new BigDecimal("120.00"));

        when(repository.findById(10L)).thenReturn(Optional.of(test1));

        assertTrue(catalogService.changePrice(10L, new BigDecimal("0.00")));
        assertEquals(new BigDecimal("0.00"), catalogService.findById(10L).getPrice());
        verify(repository).save(test1);
    }

    @Test
    void sumsDecimalPricesExactly() {
        ProductRepository repository = mock(ProductRepository.class);
        CatalogService catalogService = new CatalogService(repository);
        Product test1 = new Product("Чай чёрный", 1, 10L, new BigDecimal("0.10"));
        Product test2 = new Product("Чай зеленый", 1, 20L, new BigDecimal("0.20"));

        when(repository.findAll()).thenReturn(List.of(test1, test2));

        assertEquals(new BigDecimal("0.30"), catalogService.sumPrices());
    }
}
