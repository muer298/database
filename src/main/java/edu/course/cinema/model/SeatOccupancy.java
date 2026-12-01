package edu.course.cinema.model;

import java.time.LocalDateTime;

public record SeatOccupancy(long screeningId, long seatId, Long orderId,
                            OccupancyStatus status, LocalDateTime lockedAt,
                            LocalDateTime lockExpiresAt, LocalDateTime updatedAt) { }
