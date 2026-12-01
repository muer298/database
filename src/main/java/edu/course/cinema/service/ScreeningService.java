package edu.course.cinema.service;

import edu.course.cinema.dao.ScreeningDAO;
import edu.course.cinema.dao.SeatOccupancyDAO;
import edu.course.cinema.model.Screening;
import edu.course.cinema.model.ScreeningStatus;
import edu.course.cinema.util.DBUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.Set;

/** Creates a screening and all AVAILABLE seat rows in one transaction. */
public class ScreeningService {
    private static final Map<ScreeningStatus, Set<ScreeningStatus>> ALLOWED_TRANSITIONS = Map.of(
            ScreeningStatus.SCHEDULED, Set.of(ScreeningStatus.SELLING, ScreeningStatus.CANCELLED),
            ScreeningStatus.SELLING, Set.of(ScreeningStatus.CANCELLED, ScreeningStatus.ENDED),
            ScreeningStatus.ENDED, Set.of(),
            ScreeningStatus.CANCELLED, Set.of()
    );

    private final ScreeningDAO screeningDAO = new ScreeningDAO();
    private final SeatOccupancyDAO occupancyDAO = new SeatOccupancyDAO();

    public long schedule(Screening screening) throws SQLException {
        if (!screening.endTime().isAfter(screening.startTime())) {
            throw new IllegalArgumentException("结束时间必须晚于开始时间");
        }
        try (Connection connection = DBUtil.getConnection()) {
            connection.setAutoCommit(false);
            try {
                if (screeningDAO.hasTimeConflict(connection, screening.hallId(),
                        screening.startTime(), screening.endTime(), null)) {
                    throw new SQLException("影厅在该时间段已有场次", "23000");
                }
                long id = screeningDAO.create(connection, screening);
                occupancyDAO.initializeForScreening(connection, id);
                connection.commit();
                return id;
            } catch (SQLException | RuntimeException error) {
                connection.rollback();
                throw error;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    public boolean changeStatus(long screeningId, ScreeningStatus target) throws SQLException {
        try (Connection connection = DBUtil.getConnection()) {
            Screening screening = screeningDAO.findById(connection, screeningId).orElse(null);
            if (screening == null) return false;

            ScreeningStatus current = screening.status();
            if (!ALLOWED_TRANSITIONS.getOrDefault(current, Set.of()).contains(target)) {
                throw new IllegalArgumentException(
                        "不允许场次状态从 " + current + " 变更为 " + target);
            }
            if (!screeningDAO.updateStatusIfCurrent(connection, screeningId, current, target)) {
                throw new SQLException("场次状态已被其他操作修改，请刷新后重试", "40001");
            }
            return true;
        }
    }
}
