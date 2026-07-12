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
package org.conductoross.conductor.core.tenant;

import java.util.regex.Pattern;

import org.conductoross.conductor.dao.TenantDAO;
import org.conductoross.conductor.model.tenant.Tenant;
import org.conductoross.conductor.model.tenant.TenantCreateRequest;
import org.springframework.stereotype.Service;

import com.netflix.conductor.common.run.SearchResult;
import com.netflix.conductor.core.exception.ConflictException;

import jakarta.annotation.PostConstruct;

@Service
public class TenantServiceImpl implements TenantService {

    private static final Pattern VALID_ID = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$");

    private final TenantDAO tenantDAO;

    public TenantServiceImpl(TenantDAO tenantDAO) {
        this.tenantDAO = tenantDAO;
    }

    @PostConstruct
    public void initialize() {
        tenantDAO.ensureDefaultTenant();
    }

    @Override
    public Tenant createTenant(TenantCreateRequest request) {
        String id = request == null ? null : request.getId();
        if (id == null || !VALID_ID.matcher(id).matches()) {
            throw new IllegalArgumentException("Invalid tenant id: " + id);
        }
        String name = request.getName();
        String trimmedName = name == null ? null : name.trim();
        if (trimmedName == null || trimmedName.isEmpty() || trimmedName.length() > 255) {
            throw new IllegalArgumentException("Invalid tenant name: " + name);
        }
        if (tenantDAO.tenantExists(id)) {
            throw new ConflictException("Tenant already exists: " + id);
        }
        try {
            return tenantDAO.createTenant(Tenant.of(id, trimmedName));
        } catch (ConflictException exception) {
            throw new ConflictException("Tenant already exists: " + id, exception);
        }
    }

    @Override
    public SearchResult<Tenant> listTenants(int start, int size, String search) {
        if (start < 0) {
            throw new IllegalArgumentException("start must be non-negative");
        }
        if (size < 0) {
            throw new IllegalArgumentException("size must be non-negative");
        }
        return tenantDAO.listTenants(start, Math.min(size, 500), search);
    }

    @Override
    public void validateTenantExists(String tenantId) {
        String normalized =
                tenantId == null || tenantId.isBlank()
                        ? TenantContext.DEFAULT_TENANT_ID
                        : tenantId.trim();
        if (!VALID_ID.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid tenant id: " + normalized);
        }
        if (!tenantDAO.tenantExists(normalized)) {
            throw new IllegalArgumentException("Unknown tenant: " + normalized);
        }
    }
}
