package com.vasantham.finance.common.security;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.vasantham.finance.common.config.FinanceProperties;
import com.vasantham.finance.common.error.Exception.BusinessException;

/**
 * The user behind the current action.
 * TODO (login): read the logged-in user from Spring Security instead of the configured default.
 */
@Component
public class CurrentUser {

    private final FinanceProperties properties;
    private final JdbcClient jdbc;

    public CurrentUser(FinanceProperties properties, JdbcClient jdbc) {
        this.properties = properties;
        this.jdbc = jdbc;
    }

    public Optional<Long> id() {
        return Optional.ofNullable(properties.security()).map(FinanceProperties.Security::defaultUserId);
    }

    public Long requireId() {
        return id().orElseThrow(() -> BusinessException.unavailable(
                "No user is available. Login is not built yet; set finance.security.default-user-id"));
    }

    public boolean isActiveAdmin(Long userId) {
        return userId != null && jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM app_user u
                                         JOIN user_role ur ON ur.user_id = u.id
                                         JOIN role r ON r.id = ur.role_id
                                        WHERE u.id = :id AND u.is_active AND r.name = 'ADMIN')""")
                .param("id", userId)
                .query(Boolean.class)
                .single();
    }
}
