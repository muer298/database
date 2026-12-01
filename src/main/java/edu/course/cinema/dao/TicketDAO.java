package edu.course.cinema.dao;

import edu.course.cinema.model.Seat;
import edu.course.cinema.model.Ticket;
import edu.course.cinema.model.TicketStatus;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class TicketDAO {
    public List<Ticket> insertBatch(Connection connection, long orderId, long screeningId,
                                    List<Seat> seats, BigDecimal price,
                                    List<String> ticketNumbers) throws SQLException {
        if (seats.size() != ticketNumbers.size()) {
            throw new IllegalArgumentException("座位数与票号数不一致");
        }
        String sql = """
                INSERT INTO tickets
                  (ticket_number,order_id,screening_id,seat_id,row_number_snapshot,
                   column_number_snapshot,ticket_price,ticket_status)
                VALUES (?,?,?,?,?,?,?,'VALID')
                """;
        for (int index = 0; index < seats.size(); index++) {
            Seat seat = seats.get(index);
            String ticketNumber = ticketNumbers.get(index);
            try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                statement.setString(1, ticketNumber);
                statement.setLong(2, orderId);
                statement.setLong(3, screeningId);
                statement.setLong(4, seat.id());
                statement.setInt(5, seat.row());
                statement.setInt(6, seat.column());
                statement.setBigDecimal(7, price);
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) throw new SQLException("出票成功，但未返回主键");
                }
            }
        }
        return findByOrder(connection, orderId);
    }

    public List<Ticket> findByOrder(Connection connection, long orderId) throws SQLException {
        return findByOrder(connection, orderId, false);
    }

    public List<Ticket> findByOrderForUpdate(Connection connection, long orderId) throws SQLException {
        return findByOrder(connection, orderId, true);
    }

    public int updateStatusByOrder(Connection connection, long orderId,
                                   TicketStatus current, TicketStatus target) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE tickets SET ticket_status=? WHERE order_id=? AND ticket_status=?")) {
            statement.setString(1, target.name());
            statement.setLong(2, orderId);
            statement.setString(3, current.name());
            return statement.executeUpdate();
        }
    }

    private List<Ticket> findByOrder(Connection connection, long orderId, boolean forUpdate)
            throws SQLException {
        String sql = "SELECT * FROM tickets WHERE order_id=? ORDER BY ticket_id"
                + (forUpdate ? " FOR UPDATE" : "");
        List<Ticket> tickets = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, orderId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) tickets.add(map(result));
            }
        }
        return tickets;
    }

    private Ticket map(ResultSet result) throws SQLException {
        return new Ticket(result.getLong("ticket_id"), result.getString("ticket_number"),
                result.getLong("order_id"), result.getLong("screening_id"),
                result.getLong("seat_id"), result.getInt("row_number_snapshot"),
                result.getInt("column_number_snapshot"), result.getBigDecimal("ticket_price"),
                TicketStatus.valueOf(result.getString("ticket_status")),
                result.getTimestamp("issued_at").toLocalDateTime());
    }
}
