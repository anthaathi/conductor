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
package com.netflix.conductor.redis.dao;

import java.util.LinkedHashMap;
import java.util.Map;

import org.conductoross.conductor.model.tenant.Tenant;
import org.junit.Before;
import org.junit.Test;

import com.netflix.conductor.common.run.SearchResult;
import com.netflix.conductor.core.config.ConductorProperties;
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.redis.config.RedisProperties;
import com.netflix.conductor.redis.jedis.JedisProxy;

import com.fasterxml.jackson.databind.ObjectMapper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class RedisTenantDAOTest {

    private JedisProxy jedisProxy;
    private RedisTenantDAO tenantDAO;
    private ObjectMapper objectMapper;

    @Before
    public void setUp() {
        jedisProxy = mock(JedisProxy.class);
        objectMapper = new ObjectMapper();
        tenantDAO =
                new RedisTenantDAO(
                        jedisProxy,
                        objectMapper,
                        mock(ConductorProperties.class),
                        mock(RedisProperties.class));
    }

    @Test
    public void createsReadsAndChecksTenant() throws Exception {
        Tenant tenant = Tenant.of("acme", "Acme");
        String payload = objectMapper.writeValueAsString(tenant);
        when(jedisProxy.hsetnx("TENANTS", "acme", payload)).thenReturn(1L);
        when(jedisProxy.hget("TENANTS", "acme")).thenReturn(payload);
        when(jedisProxy.hexists("TENANTS", "acme")).thenReturn(true);

        assertEquals(tenant, tenantDAO.createTenant(tenant));
        assertEquals("Acme", tenantDAO.getTenant("acme").getName());
        assertTrue(tenantDAO.tenantExists("acme"));
    }

    @Test(expected = ConflictException.class)
    public void rejectsDuplicateTenantId() throws Exception {
        Tenant tenant = Tenant.of("acme", "Acme");
        when(jedisProxy.hsetnx("TENANTS", "acme", objectMapper.writeValueAsString(tenant)))
                .thenReturn(0L);

        tenantDAO.createTenant(tenant);
    }

    @Test
    public void listsSortedFilteredPagesWithTotalBeforePagination() throws Exception {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("zeta", objectMapper.writeValueAsString(Tenant.of("zeta", "Acme West")));
        values.put("alpha", objectMapper.writeValueAsString(Tenant.of("alpha", "Alpha")));
        values.put("beta", objectMapper.writeValueAsString(Tenant.of("beta", "ACME East")));
        when(jedisProxy.hgetAll("TENANTS")).thenReturn(values);

        SearchResult<Tenant> result = tenantDAO.listTenants(1, 1, "acme");

        assertEquals(2, result.getTotalHits());
        assertEquals(1, result.getResults().size());
        assertEquals("zeta", result.getResults().get(0).getId());
    }

    @Test
    public void ensuresDefaultTenantIdempotently() throws Exception {
        tenantDAO.ensureDefaultTenant();

        verify(jedisProxy)
                .hsetnx(
                        "TENANTS",
                        "default",
                        objectMapper.writeValueAsString(Tenant.of("default", "Default")));
    }
}
