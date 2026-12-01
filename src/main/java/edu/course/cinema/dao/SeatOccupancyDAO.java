package edu.course.cinema.dao;

import edu.course.cinema.model.Seat;
import edu.course.cinema.model.SeatStatus;
import edu.course.cinema.model.SeatType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SeatOccupancyDAO {
    public int initializeForScreening(Connection connection, long screeningId) throws SQLException {
        String sql = """
                INSERT INTO seat_occupancies (screening_id,seat_id,occupancy_status)
                SELECT sc.screening_id,s.seat_id,'AVAILABLE'
                FROM screenings sc JOIN seats s ON s.hall_id=sc.hall_id
                WHERE sc.screening_id=? AND s.use_status='ENABLED'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, screeningId);
            return statement.executeUpdate();
        }
    }

    public List<Seat> findAvailableSeatsForUpdate(Connection connection, long screeningId,
                                                  List<Long> seatIds) throws SQLException {
        if (seatIds.isEmpty()) return List.of();
        String placeholders = String.join(",", Collections.nCopies(seatIds.size(), "?"));
        String sql = """
                SELECT s.*
                FROM seat_occupancies so
                JOIN screenings sc ON sc.screening_id=so.screening_id
                JOIN seats s ON s.seat_id=so.seat_id AND s.hall_id=sc.hall_id
                WHERE so.screening_id=?
                  AND so.occupancy_status='AVAILABLE'
                  AND s.use_status='ENABLED'
                  AND so.seat_id IN (%s)
                ORDER BY so.seat_id
                FOR UPDATE
                """.formatted(placeholders);
        List<Seat> seats = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, screeningId);
            for (int index = 0; index < seatIds.size(); index++) {
                statement.setLong(index + 2, seatIds.get(index));
            }
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    seats.add(new Seat(result.getLong("seat_id"), result.getLong("hall_id"),
                            result.getInt("seat_row"), result.getInt("seat_column"),
                            SeatType.valueOf(result.getString("seat_type")),
                            SeatStatus.valueOf(result.getString("use_status"))));
                }
            }
        }
        return seats;
    }

    public int lockSeats(Connection connection, long screeningId, long orderId,
                         List<Long> seatIds) throws SQLException {
        if (seatIds.isEmpty()) return 0;
        String placeholders = String.join(",", Collections.nCopies(seatIds.size(), "?"));
        String sql = """
                UPDATE seat_occupancies
                SET order_id=?,occupancy_status='LOCKED',locked_at=CURRENT_TIMESTAMP,
                    lock_expires_at=DATE_ADD(CURRENT_TIMESTAMP,INTERVAL 10 MINUTE)
                WHERE screening_id=? AND occupancy_status='AVAILABLE'
                  AND seat_id IN (%s)
                """.formatted(placeholders);
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, orderId);
            statement.setLong(2, screeningId);
            for (int index = 0; index < seatIds.size(); index++) {
                statement.setLong(index + 3, seatIds.get(index));
            }
            return statement.executeUpdate();
        }
    }

    public int markSoldByOrder(Connection connection, long screeningId, long orderId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE seat_occupancies
                SET occupancy_status='SOLD',lock_expires_at=NULL
                WHERE screening_id=? AND order_id=? AND occupancy_status='LOCKED'
                """)) {
            statement.setLong(1, screeningId);
            statement.setLong(2, orderId);
            return statement.executeUpdate();
        }
    }

    public int releaseByOrder(Connection connection, long screeningId, long orderId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE seat_occupancies
                SET order_id=NULL,occupancy_status='AVAILABLE',locked_at=NULL,lock_expires_at=NULL
                WHERE screening_id=? AND order_id=? AND occupancy_status='SOLD'
                """)) {
            statement.setLong(1, screeningId);
            statement.setLong(2, orderId);
            return statement.executeUpdate();
        }
    }
}
