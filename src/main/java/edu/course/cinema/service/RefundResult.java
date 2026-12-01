package edu.course.cinema.service;

import java.math.BigDecimal;

public record RefundResult(long orderId, int refundedTickets, BigDecimal refundedAmount) { }
