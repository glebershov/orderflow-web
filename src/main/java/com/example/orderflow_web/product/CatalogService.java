package com.example.orderflow_web.product;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
public class CatalogService {
    private final ProductRepository productRepository;

    public CatalogService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    public boolean addProduct(Product product) {
        if (productRepository.existsById(product.getId())) {
            return false;
        } else {
            productRepository.save(product);
            return true;
        }
    }

    public boolean deleteProduct(long id) {
        if (productRepository.existsById(id)) {
            productRepository.deleteById(id);
            return true;
        } else {
            return false;
        }
    }

    public Product findById(long id) {
        return productRepository.findById(id).orElse(null);
    }

    public List<Product> getProducts() {
        return productRepository.findAll();
    }

    public BigDecimal sumPrices() {
        BigDecimal sumPrice = BigDecimal.ZERO;

        for (Product product : getProducts()) {
            sumPrice = sumPrice.add(product.getPrice());
        }

        return sumPrice;
    }

    public Product findMostExpensive() {
        Product mostExpensive = null;

        for (Product product : getProducts()) {
            if (mostExpensive == null
                    || product.getPrice().compareTo(mostExpensive.getPrice()) > 0) {
                mostExpensive = product;
            }
        }

        return mostExpensive;
    }

    public List<Product> findProductsAtMost(BigDecimal maxPrice) {
        List<Product> productList = new ArrayList<>();

        for (Product product : getProducts()) {
            if (product.getPrice().compareTo(maxPrice) <= 0) {
                productList.add(product);
            }
        }

        return productList;
    }

    public List<Product> findProductByName(String query) {
        List<Product> productList = new ArrayList<>();

        if (query.isEmpty()) {
            throw new IllegalArgumentException("Поисковый запрос не может быть пустым");
        }

        for (Product product : getProducts()) {
            if (product.getName().contains(query)) {
                productList.add(product);
            }
        }

        return productList;
    }

    public boolean changePrice(long id, BigDecimal newPrice) {
        Product product = findById(id);

        if (product != null) {
            boolean changed = product.setPrice(newPrice);
            if (changed) {
                productRepository.save(product);
            }
            return changed;
        } else {
            return false;
        }

    }

    public Page<Product> getProductsPage(Pageable pageable) {
        return productRepository.findAll(pageable);
    }
}
