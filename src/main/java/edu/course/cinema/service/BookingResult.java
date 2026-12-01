package edu.course.cinema.service;

import java.math.BigDecimal;
import java.util.List;

public record BookingResult(long orderId, String orderNumber, BigDecimal totalAmount,
                            List<String> ticketNumbers) {
    public BookingResult {
        ticketNumbers = List.copyOf(ticketNumbers);
    }
}
