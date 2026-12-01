package edu.course.cinema.service;

import edu.course.cinema.dao.OrderDAO;
import edu.course.cinema.dao.ScreeningDAO;
import edu.course.cinema.dao.SeatOccupancyDAO;
import edu.course.cinema.dao.TicketDAO;
import edu.course.cinema.model.Order;
import edu.course.cinema.model.OrderStatus;
import edu.course.cinema.model.Screening;
import edu.course.cinema.model.Ticket;
import edu.course.cinema.model.TicketStatus;
import edu.course.cinema.util.DBUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

/** Atomically refunds every valid ticket in a paid order and releases its seats. */
public class RefundService {
    private final OrderDAO orderDAO = new OrderDAO();
    private final ScreeningDAO screeningDAO = new ScreeningDAO();
    private final TicketDAO ticketDAO = new TicketDAO();
    private final SeatOccupancyDAO occupancyDAO = new SeatOccupancyDAO();

    public RefundResult refund(long orderId, long userId) throws SQLException {
        try (Connection connection = DBUtil.getConnection()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            try {
                Order order = orderDAO.findByIdForUpdate(connection, orderId)
                        .orElseThrow(() -> new IllegalArgumentException("订单不存在"));
                if (order.userId() != userId) {
                    throw new IllegalArgumentException("只能退当前用户自己的订单");
                }
                if (order.status() != OrderStatus.PAID) {
                    throw new IllegalArgumentException("只有 PAID 订单可以退票");
                }

                Screening screening = screeningDAO.findByIdForUpdate(connection, order.screeningId())
                        .orElseThrow(() -> new IllegalArgumentException("订单关联场次不存在"));
                if (!screening.startTime().isAfter(currentDatabaseTime(connection))) {
                    throw new IllegalArgumentException("场次已经开场，不能退票");
                }

                List<Ticket> tickets = ticketDAO.findByOrderForUpdate(connection, orderId);
                if (tickets.isEmpty() || tickets.stream().anyMatch(
                        ticket -> ticket.status() != TicketStatus.VALID)) {
                    throw new IllegalArgumentException("订单电影票不是全部 VALID，不能整单退票");
                }
                if (ticketDAO.updateStatusByOrder(connection, orderId,
                        TicketStatus.VALID, TicketStatus.REFUNDED) != tickets.size()) {
                    throw new SQLException("退票数量不一致，事务已回滚");
                }
                if (occupancyDAO.releaseByOrder(connection, order.screeningId(), orderId)
                        != tickets.size()) {
                    throw new SQLException("释放座位数量不一致，事务已回滚");
                }
                if (!orderDAO.markRefunded(connection, orderId)) {
                    throw new SQLException("订单退款状态更新失败，事务已回滚");
                }

                connection.commit();
                return new RefundResult(orderId, tickets.size(), order.totalAmount());
            } catch (SQLException | RuntimeException error) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackError) {
                    error.addSuppressed(rollbackError);
                }
                throw error;
            }
        }
    }

    private LocalDateTime currentDatabaseTime(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT CURRENT_TIMESTAMP");
             ResultSet result = statement.executeQuery()) {
            result.next();
            return result.getTimestamp(1).toLocalDateTime();
        }
    }
}
