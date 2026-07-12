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

import java.util.List;
import java.util.UUID;

import org.conductoross.conductor.core.tenant.TenantContext;
import org.flywaydb.core.Flyway;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit4.SpringRunner;

import com.netflix.conductor.common.config.TestObjectMapperConfiguration;
import com.netflix.conductor.common.metadata.tasks.TaskDef;
import com.netflix.conductor.common.metadata.workflow.WorkflowDef;
import com.netflix.conductor.core.events.queue.Message;
import com.netflix.conductor.postgres.config.PostgresConfiguration;
import com.netflix.conductor.postgres.dao.PostgresMetadataDAO;
import com.netflix.conductor.postgres.dao.PostgresQueueDAO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Focused tenant-isolation tests for PostgreSQL primary persistence. Verifies that workflow defs,
 * task defs, event handlers, and queues are isolated per tenant, and that internal cross-tenant
 * queue polling returns messages from all tenants with correct tenantId.
 */
@ContextConfiguration(
        classes = {
            TestObjectMapperConfiguration.class,
            PostgresConfiguration.class,
            FlywayAutoConfiguration.class
        })
@RunWith(SpringRunner.class)
@SpringBootTest(properties = "spring.flyway.clean-disabled=true")
public class PostgresTenantIsolationTest {

    @Autowired private PostgresMetadataDAO metadataDAO;
    @Autowired private PostgresQueueDAO queueDAO;

    @Autowired Flyway flyway;

    @Before
    public void before() {
        flyway.migrate();
    }

    @Test
    public void testWorkflowDefIsolation() {
        String name = "isolation-wf-" + UUID.randomUUID();
        String tenantA = "tenantA";
        String tenantB = "tenantB";

        // Create same-named workflow def in both tenants
        TenantContext.runWithTenant(
                tenantA,
                () -> {
                    WorkflowDef def = new WorkflowDef();
                    def.setName(name);
                    def.setVersion(1);
                    metadataDAO.createWorkflowDef(def);
                });

        TenantContext.runWithTenant(
                tenantB,
                () -> {
                    WorkflowDef def = new WorkflowDef();
                    def.setName(name);
                    def.setVersion(1);
                    metadataDAO.createWorkflowDef(def);
                });

        // Each tenant should see only its own
        TenantContext.runWithTenant(
                tenantA,
                () -> {
                    assertTrue(
                            "tenantA should find the workflow def",
                            metadataDAO.getWorkflowDef(name, 1).isPresent());
                });

        TenantContext.runWithTenant(
                tenantB,
                () -> {
                    assertTrue(
                            "tenantB should find the workflow def",
                            metadataDAO.getWorkflowDef(name, 1).isPresent());
                });

        // Default tenant should NOT see it
        TenantContext.runWithTenant(
                TenantContext.DEFAULT_TENANT_ID,
                () -> {
                    assertTrue(
                            "default tenant should not see tenantA's workflow def",
                            metadataDAO.getWorkflowDef(name, 1).isEmpty());
                });
    }

    @Test
    public void testTaskDefIsolation() {
        String name = "isolation-task-" + UUID.randomUUID();
        String tenantA = "tenantA";
        String tenantB = "tenantB";

        // Create same-named task def in both tenants
        TenantContext.runWithTenant(
                tenantA,
                () -> {
                    TaskDef def = new TaskDef(name);
                    metadataDAO.createTaskDef(def);
                });

        TenantContext.runWithTenant(
                tenantB,
                () -> {
                    TaskDef def = new TaskDef(name);
                    metadataDAO.createTaskDef(def);
                });

        // Each tenant should see only its own
        TenantContext.runWithTenant(
                tenantA,
                () -> {
                    TaskDef def = metadataDAO.getTaskDef(name);
                    assertNotNull("tenantA should find the task def", def);
                });

        TenantContext.runWithTenant(
                tenantB,
                () -> {
                    TaskDef def = metadataDAO.getTaskDef(name);
                    assertNotNull("tenantB should find the task def", def);
                });

        // Default tenant should NOT see it
        TenantContext.runWithTenant(
                TenantContext.DEFAULT_TENANT_ID,
                () -> {
                    TaskDef def = metadataDAO.getTaskDef(name);
                    assertNull("default tenant should not see the task def", def);
                });
    }

    @Test
    public void testEventHandlerIsolation() {
        String name = "isolation-handler-" + UUID.randomUUID();
        String tenantA = "tenantA";
        String tenantB = "tenantB";

        TenantContext.runWithTenant(
                tenantA,
                () -> {
                    com.netflix.conductor.common.metadata.events.EventHandler handler =
                            new com.netflix.conductor.common.metadata.events.EventHandler();
                    handler.setName(name);
                    handler.setEvent("test:event");
                    handler.setActive(true);
                    metadataDAO.addEventHandler(handler);
                });

        TenantContext.runWithTenant(
                tenantB,
                () -> {
                    com.netflix.conductor.common.metadata.events.EventHandler handler =
                            new com.netflix.conductor.common.metadata.events.EventHandler();
                    handler.setName(name);
                    handler.setEvent("test:event");
                    handler.setActive(true);
                    metadataDAO.addEventHandler(handler);
                });

        TenantContext.runWithTenant(
                tenantA,
                () -> {
                    List<com.netflix.conductor.common.metadata.events.EventHandler> handlers =
                            metadataDAO.getAllEventHandlers();
                    assertEquals(1, handlers.size());
                    assertEquals(name, handlers.get(0).getName());
                });

        TenantContext.runWithTenant(
                tenantB,
                () -> {
                    List<com.netflix.conductor.common.metadata.events.EventHandler> handlers =
                            metadataDAO.getAllEventHandlers();
                    assertEquals(1, handlers.size());
                    assertEquals(name, handlers.get(0).getName());
                });

        TenantContext.runWithTenant(
                TenantContext.DEFAULT_TENANT_ID,
                () -> {
                    List<com.netflix.conductor.common.metadata.events.EventHandler> handlers =
                            metadataDAO.getAllEventHandlers();
                    assertTrue(
                            "default tenant should not see tenant-specific handlers",
                            handlers.stream().noneMatch(handler -> name.equals(handler.getName())));
                });
    }

    @Test
    public void testQueueIsolationExternalPoll() {
        String queueName = "isolation-queue-" + UUID.randomUUID();
        String tenantA = "tenantA";
        String tenantB = "tenantB";

        // Push a message under tenantA
        TenantContext.runWithTenant(
                tenantA,
                () -> {
                    queueDAO.push(queueName, "msg-tenantA", 0);
                });

        // Push a message under tenantB
        TenantContext.runWithTenant(
                tenantB,
                () -> {
                    queueDAO.push(queueName, "msg-tenantB", 0);
                });

        // External poll under tenantA should only get tenantA's message
        TenantContext.runWithTenant(
                tenantA,
                () -> {
                    List<Message> messages = queueDAO.pollMessages(queueName, 10, 0);
                    assertEquals(1, messages.size());
                    assertEquals("msg-tenantA", messages.get(0).getId());
                    // Poll again — should be empty
                    List<Message> second = queueDAO.pollMessages(queueName, 10, 0);
                    assertTrue(second.isEmpty());
                });

        // External poll under tenantB should only get tenantB's message
        TenantContext.runWithTenant(
                tenantB,
                () -> {
                    List<Message> messages = queueDAO.pollMessages(queueName, 10, 0);
                    assertEquals(1, messages.size());
                    assertEquals("msg-tenantB", messages.get(0).getId());
                });
    }

    @Test
    public void testQueueCrossTenantInternalPoll() {
        String queueName = "cross-tenant-queue-" + UUID.randomUUID();
        String tenantA = "tenantA";
        String tenantB = "tenantB";

        // Push messages under both tenants
        TenantContext.runWithTenant(
                tenantA,
                () -> {
                    queueDAO.push(queueName, "internal-msg-A", 0);
                });

        TenantContext.runWithTenant(
                tenantB,
                () -> {
                    queueDAO.push(queueName, "internal-msg-B", 0);
                });

        // Internal cross-tenant poll should get BOTH messages regardless of current tenant context
        // Set context to default to prove the poll ignores it
        List<Message> messages =
                TenantContext.callWithTenant(
                        TenantContext.DEFAULT_TENANT_ID,
                        () -> queueDAO.pollMessagesAcrossTenants(queueName, 10, 0));

        assertEquals(2, messages.size());

        // Each message should have its tenantId populated from the DB
        boolean foundA = false;
        boolean foundB = false;
        for (Message m : messages) {
            assertNotNull("message tenantId should be set", m.getTenantId());
            if ("internal-msg-A".equals(m.getId())) {
                assertEquals(tenantA, m.getTenantId());
                foundA = true;
            }
            if ("internal-msg-B".equals(m.getId())) {
                assertEquals(tenantB, m.getTenantId());
                foundB = true;
            }
        }
        assertTrue("Should have polled message from tenantA", foundA);
        assertTrue("Should have polled message from tenantB", foundB);
    }

    @Test
    public void testDefaultTenantFallback() {
        // With no tenant set, operations should use default tenant
        TenantContext.unset();

        TaskDef def = new TaskDef("default-tenant-task-" + UUID.randomUUID());
        metadataDAO.createTaskDef(def);

        // Should be visible under default
        TaskDef retrieved = metadataDAO.getTaskDef(def.getName());
        assertNotNull("default tenant should see the task def", retrieved);

        // Should NOT be visible under another tenant
        TenantContext.runWithTenant(
                "otherTenant",
                () -> {
                    TaskDef other = metadataDAO.getTaskDef(def.getName());
                    assertNull("other tenant should not see default tenant's task def", other);
                });
    }
}
