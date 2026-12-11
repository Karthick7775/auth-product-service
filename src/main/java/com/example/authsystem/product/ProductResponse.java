package com.example.authsystem.product;

import java.math.BigDecimal;
import java.time.Instant;

public record ProductResponse(
        Long id,
        String name,
        String description,
        BigDecimal price,
        int quantity,
        String category,
        String createdBy,
        Instant createdAt,
        Instant updatedAt) {

    static ProductResponse from(Product p) {
        return new ProductResponse(p.getId(), p.getName(), p.getDescription(), p.getPrice(),
                p.getQuantity(), p.getCategory(), p.getCreatedBy(), p.getCreatedAt(), p.getUpdatedAt());
    }
}
