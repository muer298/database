package edu.course.cinema.service;

import edu.course.cinema.dao.OrderDAO;
import edu.course.cinema.dao.ScreeningDAO;
import edu.course.cinema.dao.SeatOccupancyDAO;
import edu.course.cinema.dao.TicketDAO;
import edu.course.cinema.dao.UserDAO;
import edu.course.cinema.model.AccountStatus;
import edu.course.cinema.model.Screening;
import edu.course.cinema.model.ScreeningStatus;
import edu.course.cinema.model.Seat;
import edu.course.cinema.model.Ticket;
import edu.course.cinema.util.DBUtil;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Atomically creates an order, locks seats, issues tickets, and marks the order paid. */
public class BookingService {
    private static final int MAX_TRANSIENT_RETRIES = 2;

    private final UserDAO userDAO = new UserDAO();
    private final ScreeningDAO screeningDAO = new ScreeningDAO();
    private final OrderDAO orderDAO = new OrderDAO();
    private final SeatOccupancyDAO occupancyDAO = new SeatOccupancyDAO();
    private final TicketDAO ticketDAO = new TicketDAO();

    public BookingResult book(long userId, long screeningId, List<Long> requestedSeatIds)
            throws SQLException {
        List<Long> seatIds = normalizeSeatIds(requestedSeatIds);
        for (int attempt = 0; attempt <= MAX_TRANSIENT_RETRIES; attempt++) {
            try (Connection connection = DBUtil.getConnection()) {
                connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
                connection.setAutoCommit(false);
                try {
                    var user = userDAO.findByIdForUpdate(connection, userId)
                            .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
                    if (user.accountStatus() != AccountStatus.NORMAL) {
                        throw new IllegalArgumentException("用户账户不是 NORMAL，不能购票");
                    }

                    Screening screening = screeningDAO.findByIdForUpdate(connection, screeningId)
                            .orElseThrow(() -> new IllegalArgumentException("场次不存在"));
                    LocalDateTime databaseNow = currentDatabaseTime(connection);
                    if (screening.status() != ScreeningStatus.SELLING) {
                        throw new IllegalArgumentException("场次不在 SELLING 状态");
                    }
                    if (!screening.startTime().isAfter(databaseNow)) {
                        throw new IllegalArgumentException("场次已经开场，不能购票");
                    }

                    List<Seat> seats = occupancyDAO.findAvailableSeatsForUpdate(
                            connection, screeningId, seatIds);
                    if (seats.size() != seatIds.size()) {
                        throw new IllegalArgumentException("座位不存在、不属于该影厅、已停用或已被占用");
                    }

                    BigDecimal totalAmount = screening.ticketPrice()
                            .multiply(BigDecimal.valueOf(seats.size()));
                    String orderNumber = uniqueNumber("OD");
                    long orderId = orderDAO.insert(connection, orderNumber, userId,
                            screeningId, totalAmount);

                    if (occupancyDAO.lockSeats(connection, screeningId, orderId, seatIds)
                            != seatIds.size()) {
                        throw new SQLException("锁座数量不一致，事务已回滚", "40001");
                    }

                    List<String> ticketNumbers = new ArrayList<>();
                    for (int index = 0; index < seats.size(); index++) {
                        ticketNumbers.add(uniqueNumber("TK"));
                    }
                    List<Ticket> tickets = ticketDAO.insertBatch(connection, orderId,
                            screeningId, seats, screening.ticketPrice(), ticketNumbers);
                    BigDecimal ticketTotal = tickets.stream().map(Ticket::price)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    if (tickets.size() != seats.size() || ticketTotal.compareTo(totalAmount) != 0) {
                        throw new SQLException("电影票数量或金额与订单不一致");
                    }
                    if (occupancyDAO.markSoldByOrder(connection, screeningId, orderId)
                            != seats.size()) {
                        throw new SQLException("售出座位数量不一致，事务已回滚");
                    }
                    if (!orderDAO.markPaid(connection, orderId)) {
                        throw new SQLException("订单状态更新失败，事务已回滚");
                    }

                    connection.commit();
                    return new BookingResult(orderId, orderNumber, totalAmount, ticketNumbers);
                } catch (SQLException error) {
                    rollback(connection, error);
                    if (isTransientLockError(error) && attempt < MAX_TRANSIENT_RETRIES) continue;
                    throw error;
                } catch (RuntimeException error) {
                    rollback(connection, error);
                    throw error;
                }
            }
        }
        throw new SQLException("购票重试次数已耗尽", "40001");
    }

    private List<Long> normalizeSeatIds(List<Long> requestedSeatIds) {
        if (requestedSeatIds == null || requestedSeatIds.isEmpty()) {
            throw new IllegalArgumentException("至少选择一个座位");
        }
        if (requestedSeatIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("座位 ID 必须为正整数");
        }
        List<Long> normalized = requestedSeatIds.stream().distinct().sorted().toList();
        if (normalized.size() != requestedSeatIds.size()) {
            throw new IllegalArgumentException("不能重复选择同一座位");
        }
        return normalized;
    }

    private LocalDateTime currentDatabaseTime(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT CURRENT_TIMESTAMP");
             ResultSet result = statement.executeQuery()) {
            result.next();
            return result.getTimestamp(1).toLocalDateTime();
        }
    }

    private String uniqueNumber(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 24).toUpperCase();
    }

    private boolean isTransientLockError(SQLException error) {
        return error.getErrorCode() == 1213 || error.getErrorCode() == 1205
                || "40001".equals(error.getSQLState());
    }

    private void rollback(Connection connection, Throwable original) {
        try {
            connection.rollback();
        } catch (SQLException rollbackError) {
            original.addSuppressed(rollbackError);
        }
    }
}
