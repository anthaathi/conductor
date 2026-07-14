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
package com.netflix.conductor.postgres.dao;

import java.util.List;
import java.util.Map;

import org.conductoross.conductor.core.tenant.TenantContext;
import org.flywaydb.core.Flyway;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit4.SpringRunner;

import com.netflix.conductor.common.config.TestObjectMapperConfiguration;
import com.netflix.conductor.common.metadata.forms.FormDefinition;
import com.netflix.conductor.postgres.config.PostgresConfiguration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@ContextConfiguration(
        classes = {
            TestObjectMapperConfiguration.class,
            PostgresConfiguration.class,
            FlywayAutoConfiguration.class
        })
@RunWith(SpringRunner.class)
@SpringBootTest(properties = "spring.flyway.clean-disabled=true")
public class PostgresFormDefinitionDAOTest {
    @Autowired private PostgresFormDefinitionDAO dao;
    @Autowired private Flyway flyway;

    @Before
    public void before() {
        flyway.migrate();
        TenantContext.unset();
    }

    @After
    public void after() {
        TenantContext.unset();
    }

    @Test
    public void versionsAndTenantIsolation() {
        FormDefinition first = form("approval", 0);
        dao.save(first, false);
        FormDefinition second = form("approval", 0);
        dao.save(second, true);
        assertEquals(2, second.getVersion());
        assertEquals(2, dao.getAll(true).size());
        assertEquals(2, dao.get("approval", null).orElseThrow().getVersion());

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
