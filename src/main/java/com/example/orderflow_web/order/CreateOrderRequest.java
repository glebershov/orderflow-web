package com.example.orderflow_web.order;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public class CreateOrderRequest {
    @NotEmpty(message = "Заказ должен содержать позиции")
    @Valid
    private List<@NotNull(message = "Позиция заказа не должна быть null") CreateOrderItemRequest> items;

    public List<CreateOrderItemRequest> getItems() {
        return items;
    }

    public void setItems(List<CreateOrderItemRequest> items) {
        this.items = items;
    }
}
