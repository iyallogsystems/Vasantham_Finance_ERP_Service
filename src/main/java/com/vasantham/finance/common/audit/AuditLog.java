package com.vasantham.finance.common.audit;

import com.vasantham.finance.common.security.CurrentUser;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

/**
 * Writes the critical events to audit_log, in the same transaction as the change.
 * Never pass Aadhaar or PAN numbers in the values.
 */
@Component
public class AuditLog {

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final CurrentUser currentUser;

    public AuditLog(JdbcClient jdbc, JsonMapper json, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.json = json;
        this.currentUser = currentUser;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String entity, Long entityId, String action, Map<String, ?> oldValue, Map<String, ?> newValue) {
        jdbc.sql("""
                        INSERT INTO audit_log (user_id, entity_name, entity_id, action, old_value, new_value)
                        VALUES (CAST(:user AS bigint), :entity, :id, :action,
                                CAST(:old AS jsonb), CAST(:new AS jsonb))""")
                .param("user", currentUser.id().orElse(null))
                .param("entity", entity)
                .param("id", entityId)
                .param("action", action)
                .param("old", oldValue == null ? null : json.writeValueAsString(oldValue))
                .param("new", newValue == null ? null : json.writeValueAsString(newValue))
                .update();
    }
}
