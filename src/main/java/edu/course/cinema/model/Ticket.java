package edu.course.cinema.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record Ticket(long id, String ticketNumber, long orderId, long screeningId,
                     long seatId, int rowSnapshot, int columnSnapshot,
                     BigDecimal price, TicketStatus status, LocalDateTime issuedAt) { }
