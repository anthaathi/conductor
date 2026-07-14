/*
 * Copyright 2026 Conductor Authors.
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 * <p>
 * http://www.apache.org/licenses/LICENSE-2.0
 * <p>
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 */
package com.netflix.conductor.sqlite.dao.metadata;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import org.conductoross.conductor.core.tenant.TenantContext;
import org.springframework.retry.support.RetryTemplate;

import com.netflix.conductor.common.metadata.forms.FormDefinition;
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.dao.FormDefinitionDAO;
import com.netflix.conductor.sqlite.dao.SqliteBaseDAO;

import com.fasterxml.jackson.databind.ObjectMapper;

public class SqliteFormDefinitionDAO extends SqliteBaseDAO implements FormDefinitionDAO {

    private static final String SELECT_VERSION =
            "SELECT json_data FROM form_definitions WHERE tenant_id = ? AND id = ? AND version = ?";
    private static final String SELECT_LATEST =
            "SELECT json_data FROM form_definitions WHERE tenant_id = ? AND id = ? ORDER BY version DESC LIMIT 1";
    private static final String SELECT_ALL =
            "SELECT json_data FROM form_definitions WHERE tenant_id = ? ORDER BY id, version DESC";
    private static final String UPSERT =
            "INSERT INTO form_definitions (tenant_id, id, version, json_data) VALUES (?, ?, ?, ?) "
                    + "ON CONFLICT (tenant_id, id, version) DO UPDATE SET json_data = excluded.json_data, modified_on = CURRENT_TIMESTAMP";

    public SqliteFormDefinitionDAO(
            RetryTemplate retryTemplate, ObjectMapper objectMapper, DataSource dataSource) {
        super(retryTemplate, objectMapper, dataSource);
    }

    @Override
    public synchronized FormDefinition save(FormDefinition form, boolean newVersion) {
        Optional<FormDefinition> existing =
                get(form.getId(), form.getVersion() > 0 ? form.getVersion() : null);
        if (form.getVersion() > 0 && newVersion && existing.isPresent()) {
            throw new ConflictException(
                    "Form definition %s:%s already exists", form.getId(), form.getVersion());
        }
        if (form.getVersion() <= 0) {
            form.setVersion(
                    existing.map(FormDefinition::getVersion)
                            .map(v -> newVersion ? v + 1 : v)
                            .orElse(1));
        }
        executeWithTransaction(
                UPSERT,
                q ->
                        q.addParameter(TenantContext.getTenantId())
                                .addParameter(form.getId())
                                .addParameter(form.getVersion())
                                .addParameter(toJson(form))
                                .executeUpdate());
        return form;
    }

    @Override
    public Optional<FormDefinition> get(String id, Integer version) {
        String sql = version == null ? SELECT_LATEST : SELECT_VERSION;
        return queryWithTransaction(
                sql,
                q -> {
                    q.addParameter(TenantContext.getTenantId()).addParameter(id);
                    if (version != null) q.addParameter(version);
                    return q.executeAndFetch(
                            rs ->
                                    rs.next()
                                            ? Optional.of(
                                                    readValue(
                                                            rs.getString(1), FormDefinition.class))
                                            : Optional.empty());
                });
    }

    @Override
    public List<FormDefinition> getAll(boolean allVersions) {
        List<FormDefinition> forms =
                queryWithTransaction(
                        SELECT_ALL,
                        q ->
                                q.addParameter(TenantContext.getTenantId())
                                        .executeAndFetch(this::readForms));
        if (allVersions) return forms;
        List<FormDefinition> latest = new ArrayList<>();
        String previousId = null;
        for (FormDefinition form : forms) {
            if (!form.getId().equals(previousId)) latest.add(form);
            previousId = form.getId();
        }
        return latest;
    }

    @Override
    public void delete(String id) {
        executeWithTransaction(
                "DELETE FROM form_definitions WHERE tenant_id = ? AND id = ?",
                q -> q.addParameter(TenantContext.getTenantId()).addParameter(id).executeUpdate());
    }

    @Override
    public void deleteVersion(String id, int version) {
        executeWithTransaction(
                "DELETE FROM form_definitions WHERE tenant_id = ? AND id = ? AND version = ?",
                q ->
                        q.addParameter(TenantContext.getTenantId())
                                .addParameter(id)
                                .addParameter(version)
                                .executeUpdate());
    }

    private List<FormDefinition> readForms(ResultSet resultSet) throws SQLException {
        List<FormDefinition> forms = new ArrayList<>();
        while (resultSet.next()) forms.add(readValue(resultSet.getString(1), FormDefinition.class));
        return forms;
    }
}
