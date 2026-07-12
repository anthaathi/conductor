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

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.conductoross.conductor.dao.TenantDAO;
import org.conductoross.conductor.model.tenant.Tenant;
import org.conductoross.conductor.model.tenant.TenantCreateRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.netflix.conductor.common.run.SearchResult;
import com.netflix.conductor.core.exception.ConflictException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantServiceImplTest {

    private InMemoryTenantDAO dao;
    private TenantServiceImpl service;

    @BeforeEach
    void setUp() {
        dao = new InMemoryTenantDAO();
        service = new TenantServiceImpl(dao);
        service.initialize();
    }

    @Test
    void createsTrimsFiltersSortsAndPagesTenants() {
        service.createTenant(new TenantCreateRequest("beta", " Beta "));
        service.createTenant(new TenantCreateRequest("acme", "Acme"));

        SearchResult<Tenant> page = service.listTenants(0, 2, "A");

        assertThat(page.getTotalHits()).isEqualTo(3);
        assertThat(page.getResults()).extracting(Tenant::getId).containsExactly("acme", "beta");
        assertThat(service.listTenants(0, 10, "BET").getResults())
                .extracting(Tenant::getName)
                .containsExactly("Beta");
    }

    @Test
    void validatesIdsNamesDuplicatesAndExistence() {
        assertThatThrownBy(() -> service.createTenant(new TenantCreateRequest("bad id", "Bad")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid tenant id: bad id");
        assertThatThrownBy(() -> service.createTenant(new TenantCreateRequest("acme", "  ")))
                .isInstanceOf(IllegalArgumentException.class);

        service.createTenant(new TenantCreateRequest("acme", "Acme"));
        assertThatThrownBy(() -> service.createTenant(new TenantCreateRequest("acme", "Other")))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Tenant already exists: acme");
        assertThatThrownBy(() -> service.validateTenantExists("missing"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown tenant: missing");
    }

    private static final class InMemoryTenantDAO implements TenantDAO {
        private final Map<String, Tenant> tenants = new LinkedHashMap<>();

        @Override
        public Tenant createTenant(Tenant tenant) {
            if (tenants.putIfAbsent(tenant.getId(), tenant) != null) {
                throw new ConflictException("duplicate");
            }
            return tenant;
        }

        @Override
        public Tenant getTenant(String id) {
            return tenants.get(id);
        }

        @Override
        public SearchResult<Tenant> listTenants(int start, int size, String search) {
            String needle = search == null ? "" : search.toLowerCase(Locale.ROOT);
            List<Tenant> matches =
                    tenants.values().stream()
                            .filter(
                                    tenant ->
                                            tenant.getId().toLowerCase(Locale.ROOT).contains(needle)
                                                    || tenant.getName()
                                                            .toLowerCase(Locale.ROOT)
                                                            .contains(needle))
                            .sorted(Comparator.comparing(Tenant::getId))
                            .toList();
            int from = Math.min(start, matches.size());
            int to = Math.min(from + size, matches.size());
            return new SearchResult<>(matches.size(), matches.subList(from, to));
        }

        @Override
        public boolean tenantExists(String id) {
            return tenants.containsKey(id);
        }

        @Override
        public void ensureDefaultTenant() {
            tenants.putIfAbsent("default", Tenant.of("default", "Default"));
        }
    }
}
