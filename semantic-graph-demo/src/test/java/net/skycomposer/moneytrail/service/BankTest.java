package net.skycomposer.moneytrail.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.SocketException;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;

/** Money Trail's service resends a write once after a broken connection to a gateway instance, and only then. */
class BankTest {
    @Test
    void takesAConnectionExceptionALostSocketAndAnEmptyPoolForABrokenConnection() {
        assertThat(Bank.brokenConnection(new IllegalStateException(new SQLException("gone", "08006")))).isTrue();
        assertThat(Bank.brokenConnection(new RuntimeException(new SocketException("reset")))).isTrue();
        assertThat(Bank.brokenConnection(new CannotGetJdbcConnectionException("none"))).isTrue();
    }

    @Test
    void takesARefusalOfTheDatabaseForNoBrokenConnection() {
        assertThat(Bank.brokenConnection(new DataIntegrityViolationException("duplicate",
                new SQLException("duplicate", "23505")))).isFalse();
        assertThat(Bank.brokenConnection(new IllegalStateException("plain"))).isFalse();
    }

    @Test
    void resendsAWriteOnceAfterABrokenConnection() {
        final AtomicInteger attempts = new AtomicInteger();
        assertThat(Bank.onceMoreAfterABrokenConnection(() -> {
            if (attempts.incrementAndGet() == 1) {
                throw new CannotGetJdbcConnectionException("gw-2 stopped");
            }
            return "applied";
        })).isEqualTo("applied");
        assertThat(attempts).hasValue(2);
    }

    @Test
    void resendsNoWriteTheDatabaseRefused() {
        final AtomicInteger attempts = new AtomicInteger();
        assertThatThrownBy(() -> Bank.onceMoreAfterABrokenConnection(() -> {
            attempts.incrementAndGet();
            throw new DataIntegrityViolationException("duplicate", new SQLException("duplicate", "23505"));
        })).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(attempts).hasValue(1);
    }
}
