package edu.course.cinema.dao;

import edu.course.cinema.model.Order;
import edu.course.cinema.model.OrderStatus;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class OrderDAO {
    public long insert(Connection connection, String orderNumber, long userId,
                       long screeningId, BigDecimal totalAmount) throws SQLException {
        String sql = """
                INSERT INTO orders
                  (order_number,user_id,screening_id,total_amount,order_status)
                VALUES (?,?,?,?,'PENDING')
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, orderNumber);
            statement.setLong(2, userId);
            statement.setLong(3, screeningId);
            statement.setBigDecimal(4, totalAmount);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) return keys.getLong(1);
            }
        }
        throw new SQLException("插入订单成功，但未返回主键");
    }

    public Optional<Order> findById(Connection connection, long id) throws SQLException {
        return findOne(connection, "SELECT * FROM orders WHERE order_id=?", id);
    }

    public Optional<Order> findByIdForUpdate(Connection connection, long id) throws SQLException {
        return findOne(connection, "SELECT * FROM orders WHERE order_id=? FOR UPDATE", id);
    }

    public List<Order> findByUser(Connection connection, long userId) throws SQLException {
        List<Order> orders = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT * FROM orders WHERE user_id=? ORDER BY ordered_at DESC,order_id DESC")) {
            statement.setLong(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) orders.add(map(result));
            }
        }
        return orders;
    }

    public boolean markPaid(Connection connection, long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE orders SET order_status='PAID',paid_at=CURRENT_TIMESTAMP "
                        + "WHERE order_id=? AND order_status='PENDING'")) {
            statement.setLong(1, id);
            return statement.executeUpdate() == 1;
        }
    }

    public boolean markRefunded(Connection connection, long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE orders SET order_status='REFUNDED' WHERE order_id=? AND order_status='PAID'")) {
            statement.setLong(1, id);
            return statement.executeUpdate() == 1;
        }
    }

    private Optional<Order> findOne(Connection connection, String sql, long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? Optional.of(map(result)) : Optional.empty();
            }
        }
    }

    private Order map(ResultSet result) throws SQLException {
        Timestamp paidAt = result.getTimestamp("paid_at");
        return new Order(result.getLong("order_id"), result.getString("order_number"),
                result.getLong("user_id"), result.getLong("screening_id"),
                result.getBigDecimal("total_amount"), result.getTimestamp("ordered_at").toLocalDateTime(),
                paidAt == null ? null : paidAt.toLocalDateTime(),
                OrderStatus.valueOf(result.getString("order_status")));
    }
}
