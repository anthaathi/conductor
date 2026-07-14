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
package com.netflix.conductor.sqlite.dao;

import java.util.List;
import java.util.Map;
import java.util.UUID;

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
import com.netflix.conductor.sqlite.config.SqliteConfiguration;
import com.netflix.conductor.sqlite.dao.metadata.SqliteFormDefinitionDAO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@ContextConfiguration(
        classes = {
            TestObjectMapperConfiguration.class,
            SqliteConfiguration.class,
            FlywayAutoConfiguration.class
        })
@RunWith(SpringRunner.class)
@SpringBootTest(properties = "spring.flyway.clean-disabled=false")
public class SqliteFormDefinitionDAOTest {
    @Autowired private SqliteFormDefinitionDAO dao;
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
        String id = "approval-" + UUID.randomUUID();
        FormDefinition first = form(id, 0);
        dao.save(first, false);
        FormDefinition second = form(id, 0);
        dao.save(second, true);
        assertEquals(2, second.getVersion());
        assertEquals(2, dao.get(id, null).orElseThrow().getVersion());

        TenantContext.setTenantId("other-" + UUID.randomUUID());
        assertTrue(dao.get(id, null).isEmpty());
        dao.save(form(id, 1), false);
        assertEquals(1, dao.get(id, null).orElseThrow().getVersion());
    }

    private FormDefinition form(String id, int version) {
        FormDefinition form = new FormDefinition();
        form.setId(id);
        form.setVersion(version);
        form.setSchema(Map.of("components", List.of()));
        return form;
    }
}
