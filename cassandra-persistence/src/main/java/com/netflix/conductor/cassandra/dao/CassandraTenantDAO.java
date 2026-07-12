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
package com.netflix.conductor.cassandra.dao;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.conductoross.conductor.dao.TenantDAO;
import org.conductoross.conductor.model.tenant.Tenant;

import com.netflix.conductor.cassandra.config.CassandraProperties;
import com.netflix.conductor.common.run.SearchResult;
import com.netflix.conductor.core.exception.ConflictException;

import com.datastax.driver.core.PreparedStatement;
import com.datastax.driver.core.Row;
import com.datastax.driver.core.Session;
import com.fasterxml.jackson.databind.ObjectMapper;

public class CassandraTenantDAO extends CassandraBaseDAO implements TenantDAO {

    private static final String PARTITION = "tenants";

    private final PreparedStatement insert;
    private final PreparedStatement get;
    private final PreparedStatement list;

    public CassandraTenantDAO(
            Session session, ObjectMapper objectMapper, CassandraProperties properties) {
        super(session, objectMapper, properties);
        String table = properties.getKeyspace() + ".tenants";
        this.insert =
                session.prepare(
                        "INSERT INTO "
                                + table
                                + " (tenants, tenant_id, tenant_name, tenant_payload) VALUES (?, ?, ?, ?) IF NOT EXISTS");
        this.get =
                session.prepare(
                        "SELECT tenant_id, tenant_name FROM "
                                + table
                                + " WHERE tenants = ? AND tenant_id = ?");
        this.list =
                session.prepare(
                        "SELECT tenant_id, tenant_name FROM " + table + " WHERE tenants = ?");
    }

    @Override
    public Tenant createTenant(Tenant tenant) {
        boolean applied =
                session.execute(
                                insert.bind(
                                        PARTITION,
                                        tenant.getId(),
                                        tenant.getName(),
                                        toJson(tenant)))
                        .wasApplied();
        if (!applied) {
            throw new ConflictException("Tenant already exists: " + tenant.getId());
        }
        return tenant;
    }

    @Override
    public Tenant getTenant(String id) {
        Row row = session.execute(get.bind(PARTITION, id)).one();
        return row == null
                ? null
                : Tenant.of(row.getString("tenant_id"), row.getString("tenant_name"));
    }

    @Override
    public SearchResult<Tenant> listTenants(int start, int size, String search) {
        String needle = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<Tenant> tenants =
                session.execute(list.bind(PARTITION)).all().stream()
                        .map(
                                row ->
                                        Tenant.of(
                                                row.getString("tenant_id"),
                                                row.getString("tenant_name")))
                        .filter(
                                tenant ->
                                        needle.isEmpty()
                                                || tenant.getId()
                                                        .toLowerCase(Locale.ROOT)
                                                        .contains(needle)
                                                || tenant.getName()
                                                        .toLowerCase(Locale.ROOT)
                                                        .contains(needle))
                        .sorted(Comparator.comparing(Tenant::getId))
                        .toList();
        int from = Math.min(start, tenants.size());
        int to = Math.min(from + size, tenants.size());
        return new SearchResult<>(tenants.size(), tenants.subList(from, to));
    }

    @Override
    public boolean tenantExists(String id) {
        return getTenant(id) != null;
    }

    @Override
    public void ensureDefaultTenant() {
        Tenant tenant = Tenant.of("default", "Default");
        session.execute(insert.bind(PARTITION, tenant.getId(), tenant.getName(), toJson(tenant)));
    }
}
