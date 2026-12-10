package com.manaroute.common.persistence;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PostgresLockTimeout {

    private final JdbcTemplate jdbc;

    PostgresLockTimeout(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void applyToCurrentTransaction() {
        jdbc.execute("SET LOCAL lock_timeout = '5s'");
    }
}
