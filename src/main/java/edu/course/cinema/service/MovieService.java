package edu.course.cinema.service;

import edu.course.cinema.dao.MovieDAO;
import edu.course.cinema.model.Movie;
import edu.course.cinema.model.MovieStatus;
import edu.course.cinema.util.DBUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.Set;

/** Applies the movie status transitions approved by member A. */
public class MovieService {
    private static final Map<MovieStatus, Set<MovieStatus>> ALLOWED_TRANSITIONS = Map.of(
            MovieStatus.UPCOMING, Set.of(MovieStatus.SHOWING, MovieStatus.OFFLINE),
            MovieStatus.SHOWING, Set.of(MovieStatus.OFFLINE),
            MovieStatus.OFFLINE, Set.of(MovieStatus.SHOWING)
    );

    private final MovieDAO movieDAO = new MovieDAO();

    public boolean changeStatus(long movieId, MovieStatus target) throws SQLException {
        try (Connection connection = DBUtil.getConnection()) {
            Movie movie = movieDAO.findById(connection, movieId).orElse(null);
            if (movie == null) return false;

            MovieStatus current = movie.showingStatus();
            if (!ALLOWED_TRANSITIONS.getOrDefault(current, Set.of()).contains(target)) {
                throw new IllegalArgumentException(
                        "不允许电影状态从 " + current + " 变更为 " + target);
            }
            if (!movieDAO.updateStatusIfCurrent(connection, movieId, current, target)) {
                throw new SQLException("电影状态已被其他操作修改，请刷新后重试", "40001");
            }
            return true;
        }
    }
}
