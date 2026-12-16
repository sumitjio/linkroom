package dev.linkloom;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import static dev.linkloom.LinkModels.*;

@Repository
class LinkRepository {
    private static final RowMapper<Link> LINK = (rs, row) -> {
        OffsetDateTime expiration = rs.getObject("expires_at", OffsetDateTime.class);
        return new Link(rs.getString("code"), rs.getString("title"), rs.getString("destination"),
            rs.getObject("created_at", OffsetDateTime.class).toInstant(),
            expiration == null ? null : expiration.toInstant(), rs.getBoolean("enabled"),
            rs.getBoolean("blocked"), rs.getLong("clicks"));
    };
    private final JdbcTemplate jdbc;

    LinkRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    static OffsetDateTime utc(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    void insert(String owner, Link link) {
        jdbc.update("""
            INSERT INTO links(code, owner_email, title, destination, created_at, expires_at, enabled, clicks)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """, link.code(), owner, link.title(), link.destination(), utc(link.createdAt()),
            utc(link.expiresAt()), link.enabled(), link.clicks());
    }

    Optional<Link> owned(String code, String owner, boolean lock) {
        return jdbc.query("SELECT * FROM links WHERE code = ? AND owner_email = ?" + (lock ? " FOR UPDATE" : ""),
            LINK, code, owner).stream().findFirst();
    }

    Optional<Link> find(String code, boolean lock) {
        return jdbc.query("SELECT * FROM links WHERE code = ?" + (lock ? " FOR UPDATE" : ""), LINK, code)
            .stream().findFirst();
    }

    void update(String owner, Link link) {
        jdbc.update("UPDATE links SET title = ?, expires_at = ?, enabled = ? WHERE code = ? AND owner_email = ?",
            link.title(), utc(link.expiresAt()), link.enabled(), link.code(), owner);
    }

    void countRedirect(String code, LocalDate day) {
        jdbc.update("UPDATE links SET clicks = clicks + 1 WHERE code = ?", code);
        int changed = jdbc.update("UPDATE link_daily SET clicks = clicks + 1 WHERE code = ? AND redirect_day = ?", code, day);
        if (changed == 0) {
            jdbc.update("INSERT INTO link_daily(code, redirect_day, clicks) VALUES (?, ?, 1)", code, day);
        }
    }

    Stats stats(String owner, Instant now, long periodClicks) {
        return jdbc.queryForObject("""
            SELECT COUNT(*) AS total, COALESCE(SUM(clicks), 0) AS clicks,
              COALESCE(SUM(CASE WHEN enabled AND NOT blocked AND (expires_at IS NULL OR expires_at > ?) THEN 1 ELSE 0 END), 0) AS active
            FROM links WHERE owner_email = ?
            """, (rs, row) -> new Stats(rs.getLong("total"), rs.getLong("active"), rs.getLong("clicks"), periodClicks),
            utc(now), owner);
    }

    List<Day> daily(String owner, String code, LocalDate from, LocalDate to) {
        String sql = """
            SELECT d.redirect_day, SUM(d.clicks) AS clicks
            FROM link_daily d JOIN links l ON l.code = d.code
            WHERE l.owner_email = ? AND d.redirect_day BETWEEN ? AND ?
            """;
        List<Object> params = new ArrayList<>(List.of(owner, from, to));
        if (code != null) {
            sql += " AND l.code = ?";
            params.add(code);
        }
        return jdbc.query(sql + " GROUP BY d.redirect_day ORDER BY d.redirect_day",
            (rs, row) -> new Day(rs.getObject("redirect_day", LocalDate.class), rs.getLong("clicks")), params.toArray());
    }

    record Page(List<Link> links, long total) {}

    Page page(String owner, String q, String status, Instant now, int limit, long offset) {
        String where = " WHERE owner_email = ?";
        List<Object> params = new ArrayList<>();
        params.add(owner);
        if (!q.isBlank()) {
            where += " AND (LOWER(title) LIKE ? ESCAPE '!' OR LOWER(destination) LIKE ? ESCAPE '!' OR code LIKE ? ESCAPE '!')";
            String pattern = "%" + q.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            params.addAll(List.of(pattern, pattern, pattern));
        }
        if ("expired".equals(status)) {
            where += " AND NOT blocked AND expires_at <= ?";
            params.add(utc(now));
        }
        if ("active".equals(status) || "paused".equals(status)) {
            where += " AND NOT blocked AND enabled = ? AND (expires_at IS NULL OR expires_at > ?)";
            params.addAll(List.of("active".equals(status), utc(now)));
        }
        if ("blocked".equals(status)) where += " AND blocked";
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM links" + where, Long.class, params.toArray());
        params.addAll(List.of(limit, offset));
        List<Link> result = jdbc.query("SELECT * FROM links" + where
            + " ORDER BY created_at DESC, code ASC LIMIT ? OFFSET ?", LINK, params.toArray());
        return new Page(result, total);
    }
}
