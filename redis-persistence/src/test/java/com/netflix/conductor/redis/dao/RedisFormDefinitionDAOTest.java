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

import java.util.List;
import java.util.Map;

import org.conductoross.conductor.core.tenant.TenantContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import com.netflix.conductor.common.config.ObjectMapperProvider;
import com.netflix.conductor.common.metadata.forms.FormDefinition;
import com.netflix.conductor.core.config.ConductorProperties;
import com.netflix.conductor.redis.config.RedisProperties;
import com.netflix.conductor.redis.jedis.JedisProxy;
import com.netflix.conductor.redis.jedis.JedisStandalone;

import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RedisFormDefinitionDAOTest {
    private static final GenericContainer<?> redis =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);
    private JedisPool jedisPool;
    private RedisFormDefinitionDAO dao;

    @BeforeAll
    void setUp() {
        redis.start();
        JedisPoolConfig config = new JedisPoolConfig();
        config.setMaxTotal(10);
        jedisPool = new JedisPool(config, redis.getHost(), redis.getFirstMappedPort());
    }

    @BeforeEach
    void reset() {
        try (Jedis jedis = jedisPool.getResource()) {
            jedis.flushAll();
        }
        TenantContext.unset();
        ConductorProperties properties = new ConductorProperties();
        dao =
                new RedisFormDefinitionDAO(
                        new JedisProxy(new JedisStandalone(jedisPool)),
                        new ObjectMapperProvider().getObjectMapper(),
                        properties,
                        new RedisProperties(properties));
    }

    @AfterAll
    void tearDown() {
        redis.stop();
        TenantContext.unset();
    }

    @Test
    void versionsAndTenantIsolation() {
        dao.save(form("approval", 0), false);
        FormDefinition second = form("approval", 0);
        dao.save(second, true);
        assertEquals(2, second.getVersion());
        assertEquals(2, dao.getAll(true).size());

        TenantContext.setTenantId("other");
        assertTrue(dao.get("approval", null).isEmpty());
        dao.save(form("approval", 1), false);
        assertEquals(1, dao.getAll(false).size());
    }

    private FormDefinition form(String id, int version) {
        FormDefinition form = new FormDefinition();
        form.setId(id);
        form.setVersion(version);
        form.setSchema(Map.of("components", List.of()));
        return form;
    }
}
