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
package org.conductoross.conductor.postgres.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import org.conductoross.conductor.dao.TenantDAO;
import org.conductoross.conductor.model.tenant.Tenant;

import com.netflix.conductor.common.run.SearchResult;
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.core.exception.NonTransientException;

public class PostgresTenantDAO implements TenantDAO {

    private final DataSource dataSource;

    public PostgresTenantDAO(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Tenant createTenant(Tenant tenant) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement =
                        connection.prepareStatement(
                                "INSERT INTO tenants (tenant_id, name) VALUES (?, ?)")) {
            statement.setString(1, tenant.getId());
            statement.setString(2, tenant.getName());
            statement.executeUpdate();
            return tenant;
        } catch (SQLException exception) {
            if ("23000".equals(exception.getSQLState())
                    || exception.getMessage().contains("UNIQUE constraint failed")) {
                throw new ConflictException("Tenant already exists: " + tenant.getId(), exception);
            }
            throw new NonTransientException(exception.getMessage(), exception);
        }
    }

    @Override
    public Tenant getTenant(String id) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement =
                        connection.prepareStatement(
                                "SELECT tenant_id, name FROM tenants WHERE tenant_id = ?")) {
            statement.setString(1, id);
            try (ResultSet result = statement.executeQuery()) {
                return result.next()
                        ? Tenant.of(result.getString("tenant_id"), result.getString("name"))
                        : null;
            }
        } catch (SQLException exception) {
            throw new NonTransientException(exception.getMessage(), exception);
        }
    }

    @Override
    public SearchResult<Tenant> listTenants(int start, int size, String search) {
        String filter =
                search == null || search.isBlank() ? null : "%" + search.toLowerCase() + "%";
        String where = filter == null ? "" : " WHERE lower(tenant_id) LIKE ? OR lower(name) LIKE ?";
        try (Connection connection = dataSource.getConnection()) {
            long total;
            try (PreparedStatement count =
                    connection.prepareStatement("SELECT count(*) FROM tenants" + where)) {
                bindFilter(count, filter);
                try (ResultSet result = count.executeQuery()) {
                    result.next();
                    total = result.getLong(1);
                }
            }
            List<Tenant> tenants = new ArrayList<>();
            try (PreparedStatement statement =
                    connection.prepareStatement(
                            "SELECT tenant_id, name FROM tenants"
                                    + where
                                    + " ORDER BY tenant_id ASC LIMIT ? OFFSET ?")) {
                int parameter = bindFilter(statement, filter);
                statement.setInt(parameter++, size);
                statement.setInt(parameter, start);
                try (ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        tenants.add(
                                Tenant.of(result.getString("tenant_id"), result.getString("name")));
                    }
                }
            }
            return new SearchResult<>(total, tenants);
        } catch (SQLException exception) {
            throw new NonTransientException(exception.getMessage(), exception);
        }
    }

    @Override
    public boolean tenantExists(String id) {
        return getTenant(id) != null;
    }

    @Override
    public void ensureDefaultTenant() {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement =
                        connection.prepareStatement(
                                "INSERT INTO tenants (tenant_id, name) VALUES ('default', 'Default') ON CONFLICT DO NOTHING")) {
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new NonTransientException(exception.getMessage(), exception);
        }
    }

    private int bindFilter(PreparedStatement statement, String filter) throws SQLException {
        if (filter == null) {
            return 1;
        }
        statement.setString(1, filter);
        statement.setString(2, filter);
        return 3;
    }
}
