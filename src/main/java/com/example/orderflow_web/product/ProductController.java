package com.example.orderflow_web.product;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.orderflow_web.error.ResourceConflictException;
import com.example.orderflow_web.error.ResourceNotFoundException;

import jakarta.validation.Valid;

@RestController
public class ProductController {
    private final CatalogService catalogService;

    public ProductController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/products")
    public ResponseEntity<PagedModel<Product>> getProducts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "5") int size) {

        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException(
                    "Номер страницы должен быть не меньше 0, размер — от 1 до 100");
        }

        Pageable pageable = PageRequest.of(page, size, Sort.by("id"));
        return ResponseEntity.ok(
                new PagedModel<>(catalogService.getProductsPage(pageable)));
    }

    @PostMapping("/products")
    public ResponseEntity<Product> createProduct(
            @Valid @RequestBody CreateProductRequest request) {
        Product product = new Product(request.getName(), request.getAmount(), request.getId(), request.getPrice());
        boolean added = catalogService.addProduct(product);
        if (added == false) {
            throw new ResourceConflictException("Товар с таким id уже существует");
        } else {
            return ResponseEntity.status(201).body(product);
        }
    }

    @GetMapping("/products/{id}")
    public ResponseEntity<Product> getProductById(@PathVariable long id) {
        Product product = catalogService.findById(id);

        if (product == null) {
            throw new ResourceNotFoundException("Товар не найден");
        } else {
            return ResponseEntity.ok(product);
        }
    }

    @DeleteMapping("/products/{id}")
    public ResponseEntity<Void> deleteProduct(@PathVariable long id) {
        boolean deleted = catalogService.deleteProduct(id);
        if (deleted) {
            return ResponseEntity.status(204).build();
        } else {
            throw new ResourceNotFoundException("Товар не найден");
        }
    }

    @PutMapping("/products/{id}")
    public ResponseEntity<Void> updateProduct(
            @PathVariable long id,
            @Valid @RequestBody UpdateProductRequest request) {
        boolean changed = catalogService.changePrice(id, request.getPrice());
        if (changed) {
            return ResponseEntity.status(204).build();
        } else {
            throw new ResourceNotFoundException("Товар не найден");
        }
    }
}
