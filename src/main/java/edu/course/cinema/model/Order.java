package edu.course.cinema.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record Order(long id, String orderNumber, long userId, long screeningId,
                    BigDecimal totalAmount, LocalDateTime orderedAt,
                    LocalDateTime paidAt, OrderStatus status) { }
