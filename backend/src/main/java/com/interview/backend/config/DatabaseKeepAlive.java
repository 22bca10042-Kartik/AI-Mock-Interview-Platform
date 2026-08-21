package com.interview.backend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs a trivial query on a timer so the database is never seen as idle.
 *
 * Aiven powers off free-plan services that receive no activity, which takes the
 * whole site down: the backend keeps serving pages that need no data, while every
 * login and profile save fails with a 500. Recovering means powering the service
 * back on by hand and waiting several minutes.
 *
 * An uptime ping alone does not prevent this — it keeps the web service awake but
 * never touches the database. This does, for as long as the application is running.
 */
@Component
@EnableScheduling
public class DatabaseKeepAlive {

    private static final Logger log = LoggerFactory.getLogger(DatabaseKeepAlive.class);

    private final JdbcTemplate jdbcTemplate;

    public DatabaseKeepAlive(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Default every 5 minutes: frequent enough to count as activity, cheap enough to ignore. */
    @Scheduled(
            initialDelayString = "${app.db.keepalive-initial-ms:60000}",
            fixedDelayString = "${app.db.keepalive-ms:300000}"
    )
    public void touchDatabase() {
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            log.debug("Database keep-alive OK");
        } catch (Exception e) {
            // Worth a warning: if this starts failing, logins are about to fail too.
            log.warn("Database keep-alive failed: {}", e.getMessage());
        }
    }
}
