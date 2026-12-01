package edu.course.cinema.service;

import edu.course.cinema.dao.OrderDAO;
import edu.course.cinema.dao.SeatDAO;
import edu.course.cinema.dao.TicketDAO;
import edu.course.cinema.model.OrderStatus;
import edu.course.cinema.model.Screening;
import edu.course.cinema.model.ScreeningStatus;
import edu.course.cinema.model.TicketStatus;
import edu.course.cinema.util.DBUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class BookingRefundIntegrationTest {
    private static final LocalDateTime TEST_START = LocalDateTime.of(2099, 3, 1, 10, 0);

    private long screeningId;

    @BeforeAll
    static void requireExplicitTestDatabase() {
        assumeTrue("true".equalsIgnoreCase(System.getenv("CINEMA_RUN_DB_TESTS")),
                "设置 CINEMA_RUN_DB_TESTS=true 后才运行数据库集成测试");
    }

    @BeforeEach
    void createIsolatedScreening() throws Exception {
        cleanup();
        Screening screening = new Screening(0, 1, 1, TEST_START, TEST_START.plusHours(3),
                "ORIGINAL", "CHINESE", new BigDecimal("45.00"), ScreeningStatus.SELLING);
        screeningId = new ScreeningService().schedule(screening);
    }

    @AfterEach
    void removeIsolatedScreening() throws Exception {
        cleanup();
    }

    @Test
    void bookingAndRefundKeepOrderTicketAndSeatStatesConsistent() throws Exception {
        BookingResult booking = new BookingService().book(1, screeningId, List.of(1L, 2L));
        assertEquals(new BigDecimal("90.00"), booking.totalAmount());
        assertEquals(2, booking.ticketNumbers().size());

        try (Connection connection = DBUtil.getConnection()) {
            assertEquals(OrderStatus.PAID,
                    new OrderDAO().findById(connection, booking.orderId()).orElseThrow().status());
            assertTrue(new TicketDAO().findByOrder(connection, booking.orderId()).stream()
                    .allMatch(ticket -> ticket.status() == TicketStatus.VALID));
            assertEquals(8, new SeatDAO().listAvailableByScreening(connection, screeningId).size());
        }

        assertThrows(IllegalArgumentException.class,
                () -> new RefundService().refund(booking.orderId(), 2));
        RefundResult refund = new RefundService().refund(booking.orderId(), 1);
        assertEquals(2, refund.refundedTickets());
        assertEquals(new BigDecimal("90.00"), refund.refundedAmount());

        try (Connection connection = DBUtil.getConnection()) {
            assertEquals(OrderStatus.REFUNDED,
                    new OrderDAO().findById(connection, booking.orderId()).orElseThrow().status());
            assertTrue(new TicketDAO().findByOrder(connection, booking.orderId()).stream()
                    .allMatch(ticket -> ticket.status() == TicketStatus.REFUNDED));
            assertEquals(10, new SeatDAO().listAvailableByScreening(connection, screeningId).size());
        }
        assertThrows(IllegalArgumentException.class,
                () -> new RefundService().refund(booking.orderId(), 1));
    }

    @Test
    void bookingRejectsFrozenUserDuplicateAndWrongHallSeat() {
        BookingService service = new BookingService();
        assertThrows(IllegalArgumentException.class,
                () -> service.book(10, screeningId, List.of(1L)));
        assertThrows(IllegalArgumentException.class,
                () -> service.book(1, screeningId, List.of(1L, 1L)));
        assertThrows(IllegalArgumentException.class,
                () -> service.book(1, screeningId, List.of(11L)));
    }

    @Test
    void multiSeatFailureRollsBackEveryOtherSeatAndOrder() throws Exception {
        new BookingService().book(1, screeningId, List.of(1L));
        assertThrows(IllegalArgumentException.class,
                () -> new BookingService().book(2, screeningId, List.of(1L, 2L)));

        try (Connection connection = DBUtil.getConnection()) {
            assertTrue(new SeatDAO().listAvailableByScreening(connection, screeningId).stream()
                    .anyMatch(seat -> seat.id() == 2));
            assertTrue(new OrderDAO().findByUser(connection, 2).stream()
                    .noneMatch(order -> order.screeningId() == screeningId));
        }
    }

    @Test
    void concurrentPurchaseOfSameSeatHasExactlyOneWinner() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> first = executor.submit(() -> attemptBooking(start, 1));
            Future<Boolean> second = executor.submit(() -> attemptBooking(start, 2));
            start.countDown();
            int successes = (first.get() ? 1 : 0) + (second.get() ? 1 : 0);
            assertEquals(1, successes);
        } finally {
            executor.shutdownNow();
        }
    }

    private boolean attemptBooking(CountDownLatch start, long userId) throws Exception {
        start.await();
        try {
            new BookingService().book(userId, screeningId, List.of(1L));
            return true;
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    private void cleanup() throws Exception {
        String[] sql = {
                "DELETE t FROM tickets t JOIN orders o ON o.order_id=t.order_id "
                        + "JOIN screenings sc ON sc.screening_id=o.screening_id WHERE sc.start_time=?",
                "DELETE so FROM seat_occupancies so JOIN screenings sc "
                        + "ON sc.screening_id=so.screening_id WHERE sc.start_time=?",
                "DELETE o FROM orders o JOIN screenings sc "
                        + "ON sc.screening_id=o.screening_id WHERE sc.start_time=?",
                "DELETE FROM screenings WHERE start_time=?"
        };
        try (Connection connection = DBUtil.getConnection()) {
            for (String statementSql : sql) {
                try (PreparedStatement statement = connection.prepareStatement(statementSql)) {
                    statement.setObject(1, TEST_START);
                    statement.executeUpdate();
                }
            }
        }
    }
}
