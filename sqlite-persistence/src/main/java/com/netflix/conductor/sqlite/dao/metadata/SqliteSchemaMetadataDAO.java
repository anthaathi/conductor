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

import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import org.conductoross.conductor.core.tenant.TenantContext;
import org.springframework.retry.support.RetryTemplate;

import com.netflix.conductor.common.metadata.SchemaDef;
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.core.exception.NotFoundException;
import com.netflix.conductor.sqlite.dao.SqliteBaseDAO;

import com.fasterxml.jackson.databind.ObjectMapper;

public class SqliteSchemaMetadataDAO extends SqliteBaseDAO {

    public SqliteSchemaMetadataDAO(
            RetryTemplate retryTemplate, ObjectMapper objectMapper, DataSource dataSource) {
        super(retryTemplate, objectMapper, dataSource);
    }

    public SchemaDef createSchema(SchemaDef schemaDef) {
        if (getSchema(schemaDef.getName(), schemaDef.getVersion()).isPresent()) {
            throw new ConflictException(
                    "Schema with name %s and version %d already exists",
                    schemaDef.getName(), schemaDef.getVersion());
        }
        executeWithTransaction(
                "INSERT INTO schema_definitions (tenant_id, name, version, type, json_data) VALUES (?, ?, ?, ?, ?)",
                q ->
                        q.addParameter(TenantContext.getTenantId())
                                .addParameter(schemaDef.getName())
                                .addParameter(schemaDef.getVersion())
                                .addParameter(schemaDef.getType().name())
                                .addJsonParameter(schemaDef)
                                .executeUpdate());
        return schemaDef;
    }

    public SchemaDef updateSchema(SchemaDef schemaDef) {
        if (getSchema(schemaDef.getName(), schemaDef.getVersion()).isEmpty()) {
            throw new NotFoundException(
                    "No such schema found by name: %s, version: %d",
                    schemaDef.getName(), schemaDef.getVersion());
        }
        executeWithTransaction(
                "UPDATE schema_definitions SET type = ?, json_data = ?, modified_on = CURRENT_TIMESTAMP "
                        + "WHERE tenant_id = ? AND name = ? AND version = ?",
                q ->
                        q.addParameter(schemaDef.getType().name())
                                .addJsonParameter(schemaDef)
                                .addParameter(TenantContext.getTenantId())
                                .addParameter(schemaDef.getName())
                                .addParameter(schemaDef.getVersion())
                                .executeUpdate());
        return schemaDef;
    }

    public Optional<SchemaDef> getSchema(String name, Integer version) {
        String query = "SELECT json_data FROM schema_definitions WHERE tenant_id = ? AND name = ?";
        if (version != null) {
            query += " AND version = ?";
        } else {
            query += " ORDER BY version DESC LIMIT 1";
        }
        final String sql = query;
        return Optional.ofNullable(
                queryWithTransaction(
                        sql,
                        q -> {
                            q.addParameter(TenantContext.getTenantId()).addParameter(name);
                            if (version != null) {
                                q.addParameter(version);
                            }
                            return q.executeAndFetchFirst(SchemaDef.class);
                        }));
    }

    public List<SchemaDef> getAllSchemas(boolean allVersions) {
        String query =
                allVersions
                        ? "SELECT json_data FROM schema_definitions WHERE tenant_id = ? ORDER BY name ASC, version ASC"
                        : "SELECT s.json_data FROM schema_definitions s WHERE s.tenant_id = ? AND s.version = "
                                + "(SELECT MAX(s2.version) FROM schema_definitions s2 WHERE s2.tenant_id = s.tenant_id AND s2.name = s.name) "
                                + "ORDER BY s.name ASC";
        return queryWithTransaction(
                query,
                q -> q.addParameter(TenantContext.getTenantId()).executeAndFetch(SchemaDef.class));
    }

    public void removeSchema(String name, int version) {
        if (getSchema(name, version).isEmpty()) {
            throw new NotFoundException(
                    "No such schema found by name: %s, version: %d", name, version);
        }
        executeWithTransaction(
                "DELETE FROM schema_definitions WHERE tenant_id = ? AND name = ? AND version = ?",
                q ->
                        q.addParameter(TenantContext.getTenantId())
                                .addParameter(name)
                                .addParameter(version)
                                .executeUpdate());
    }
}
