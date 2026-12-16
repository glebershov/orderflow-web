package com.example.orderflow_web.order;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.example.orderflow_web.product.Product;
import com.example.orderflow_web.product.ProductRepository;

@SpringBootTest(properties = {
        "app.security.user1-password=test-gleb",
        "app.security.user2-password=test-student",
        "app.security.admin-password=test-admin"
})
@Testcontainers
@AutoConfigureMockMvc
public class OrderApiTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired
    MockMvc mvc;

    @Autowired
    ProductRepository productRepository;

    @Autowired
    OrderRepository orderRepository;

    @Autowired
    OrderItemRepository orderItemRepository;

    @BeforeEach
    void setUp() {
        orderItemRepository.deleteAll();
        orderRepository.deleteAll();
        productRepository.deleteAll();
        productRepository.save(
                new Product("Чай", 10, 101L, new BigDecimal("180.00")));
    }

    @Test
    void anonymousCannotReadProducts() throws Exception {
        mvc.perform(get("/products"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void userCanReadProductsWithCorrectPassword() throws Exception {
        mvc.perform(get("/products")
                .with(httpBasic("gleb", "test-gleb")))
                .andExpect(status().isOk());
    }

    @Test
    void userCannotReadProductsWithWrongPassword() throws Exception {
        mvc.perform(get("/products")
                .with(httpBasic("gleb", "wrong-password")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void userCanCreateOrder() throws Exception {
        mvc.perform(post("/orders")
                .with(httpBasic("gleb", "test-gleb"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"items":[{"productId":101,"quantity":2}]}
                        """))
                .andExpect(status().isCreated());

        assertEquals(1L, orderRepository.count());
        assertEquals(1L, orderItemRepository.count());

        Order order = orderRepository.findAll().get(0);
        assertEquals("gleb", order.getOwnerUsername());

        OrderItem item = orderItemRepository.findAll().get(0);
        assertEquals(2, item.getQuantity());
        assertEquals(new BigDecimal("180.00"), item.getUnitPrice());
    }

    @Test
    void orderWithZeroQuantityIsRejected() throws Exception {
        mvc.perform(post("/orders")
                .with(httpBasic("gleb", "test-gleb"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"items":[{"productId":101,"quantity":0}]}
                        """))
                .andExpect(status().isBadRequest());

        assertEquals(0L, orderRepository.count());
        assertEquals(0L, orderItemRepository.count());
    }

    @Test
    void userCannotReadAnotherUsersOrder() throws Exception {
        Order order = orderRepository.save(new Order("gleb"));

        mvc.perform(get("/orders/" + order.getId())
                .with(httpBasic("gleb", "test-gleb")))
                .andExpect(status().isOk());

        mvc.perform(get("/orders/" + order.getId())
                .with(httpBasic("student", "test-student")))
                .andExpect(status().isNotFound());
    }

    @Test
    void missingOrderReturnsNotFound() throws Exception {
        mvc.perform(get("/orders/999999")
                .with(httpBasic("gleb", "test-gleb")))
                .andExpect(status().isNotFound());
    }

    @Test
    void missingSecondProductRollsBackEntireOrder() throws Exception {
        long ordersBefore = orderRepository.count();
        long itemsBefore = orderItemRepository.count();

        mvc.perform(post("/orders")
                .with(httpBasic("gleb", "test-gleb"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "items": [
                            {"productId":101,"quantity":1},
                            {"productId":999999,"quantity":1}
                          ]
                        }
                        """))
                .andExpect(status().isNotFound());

        assertEquals(ordersBefore, orderRepository.count());
        assertEquals(itemsBefore, orderItemRepository.count());
    }
}
