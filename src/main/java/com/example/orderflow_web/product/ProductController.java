package com.example.orderflow_web.product;

import java.math.BigDecimal;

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
            return ResponseEntity.badRequest().build();
        }

        Pageable pageable = PageRequest.of(page, size, Sort.by("id"));
        return ResponseEntity.ok(
                new PagedModel<>(catalogService.getProductsPage(pageable)));
    }

    @PostMapping("/products")
    public ResponseEntity<Product> createProduct(
            @RequestBody CreateProductRequest request) {
        Product product = new Product(request.getName(), request.getAmount(), request.getId(), request.getPrice());
        boolean added = catalogService.addProduct(product);
        if (added == false) {
            return ResponseEntity.status(409).build();
        } else {
            return ResponseEntity.status(201).body(product);
        }
    }

    @GetMapping("/products/{id}")
    public ResponseEntity<Product> getProductById(@PathVariable long id) {
        Product product = catalogService.findById(id);

        if (product == null) {
            return ResponseEntity.notFound().build();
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
            return ResponseEntity.status(404).build();
        }
    }

    @PutMapping("/products/{id}")
    public ResponseEntity<Void> updateProduct(
            @PathVariable long id,
            @RequestBody UpdateProductRequest request) {
        if (request.getPrice() == null
                || request.getPrice().compareTo(BigDecimal.ZERO) < 0) {
            return ResponseEntity.badRequest().build();
        }
        boolean changed = catalogService.changePrice(id, request.getPrice());
        if (changed) {
            return ResponseEntity.status(204).build();
        } else {
            return ResponseEntity.status(404).build();
        }
    }
}
