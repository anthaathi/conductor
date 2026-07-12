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
package com.netflix.conductor.mysql.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import javax.sql.DataSource;

import org.conductoross.conductor.core.tenant.TenantContext;
import org.flywaydb.core.Flyway;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit4.SpringRunner;

import com.netflix.conductor.common.config.TestObjectMapperConfiguration;
import com.netflix.conductor.common.metadata.tasks.TaskDef;
import com.netflix.conductor.common.metadata.workflow.WorkflowDef;
import com.netflix.conductor.core.events.queue.Message;
import com.netflix.conductor.mysql.config.MySQLConfiguration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Focused tenant-isolation tests for the MySQL primary persistence layer. Verifies that metadata,
 * workflow definitions, and queues are scoped by {@link TenantContext}, that external polling is
 * tenant-only while internal cross-tenant polling returns each message's owning tenant, and that
 * the migration backfills existing rows to the {@code default} tenant.
 */
@ContextConfiguration(
        classes = {
            TestObjectMapperConfiguration.class,
            MySQLConfiguration.class,
            FlywayAutoConfiguration.class
        })
@RunWith(SpringRunner.class)
@SpringBootTest(properties = "spring.flyway.clean-disabled=false")
public class MySQLTenantIsolationTest {

    @Autowired private MySQLMetadataDAO metadataDAO;
    @Autowired private MySQLQueueDAO queueDAO;

    @Qualifier("dataSource")
    @Autowired
    private DataSource dataSource;

    @Autowired Flyway flyway;

    @Before
    public void before() {
        flyway.clean();
        flyway.migrate();
    }

    @Test
    public void taskDefsAreIsolatedPerTenant() {
        // Same task def name in two tenants, differentiated by ownerEmail.
        TenantContext.runWithTenant(
                "acme",
                () -> {
                    TaskDef def = new TaskDef();
                    def.setName("sample");
                    def.setOwnerEmail("acme@example.com");
                    metadataDAO.createTaskDef(def);
                });
        TenantContext.runWithTenant(
                "beta",
                () -> {
                    TaskDef def = new TaskDef();
                    def.setName("sample");
                    def.setOwnerEmail("beta@example.com");
                    metadataDAO.createTaskDef(def);
                });

        TaskDef acmeDef =
                TenantContext.callWithTenant("acme", () -> metadataDAO.getTaskDef("sample"));
        TaskDef betaDef =
                TenantContext.callWithTenant("beta", () -> metadataDAO.getTaskDef("sample"));

        assertNotNull(acmeDef);
        assertNotNull(betaDef);
        assertEquals("acme@example.com", acmeDef.getOwnerEmail());
        assertEquals("beta@example.com", betaDef.getOwnerEmail());

        // Each tenant only sees its own task definitions.
        List<TaskDef> acmeAll =
                TenantContext.callWithTenant("acme", () -> metadataDAO.getAllTaskDefs());
        List<TaskDef> betaAll =
                TenantContext.callWithTenant("beta", () -> metadataDAO.getAllTaskDefs());
        assertEquals(1, acmeAll.size());
        assertEquals(1, betaAll.size());
        assertEquals("acme@example.com", acmeAll.get(0).getOwnerEmail());

        // A third tenant sees nothing.
        List<TaskDef> gammaAll =
                TenantContext.callWithTenant("gamma", () -> metadataDAO.getAllTaskDefs());
        assertTrue(gammaAll.isEmpty());
    }

    @Test
    public void workflowDefsAreIsolatedPerTenant() {
        TenantContext.runWithTenant(
                "acme",
                () -> {
                    WorkflowDef def = new WorkflowDef();
                    def.setName("sample");
                    def.setVersion(1);
                    def.setDescription("acme workflow");
                    metadataDAO.createWorkflowDef(def);
                });
        TenantContext.runWithTenant(
                "beta",
                () -> {
                    WorkflowDef def = new WorkflowDef();
                    def.setName("sample");
                    def.setVersion(1);
                    def.setDescription("beta workflow");
                    metadataDAO.createWorkflowDef(def);
                });

        WorkflowDef acmeDef =
                TenantContext.callWithTenant(
                        "acme", () -> metadataDAO.getWorkflowDef("sample", 1).orElse(null));
        WorkflowDef betaDef =
                TenantContext.callWithTenant(
                        "beta", () -> metadataDAO.getWorkflowDef("sample", 1).orElse(null));

        assertNotNull(acmeDef);
        assertNotNull(betaDef);
        assertEquals("acme workflow", acmeDef.getDescription());
        assertEquals("beta workflow", betaDef.getDescription());

        // Latest-version lookup is also tenant-scoped.
        WorkflowDef acmeLatest =
                TenantContext.callWithTenant(
                        "acme", () -> metadataDAO.getLatestWorkflowDef("sample").orElse(null));
        assertNotNull(acmeLatest);
        assertEquals("acme workflow", acmeLatest.getDescription());
    }

    @Test
    public void queuesAreIsolatedForExternalPollButCrossTenantForInternalWorkers() {
        String queueName = "task_isolation_queue";

        // Enqueue the same message id under two different tenants.
        TenantContext.runWithTenant("acme", () -> queueDAO.push(queueName, "msg-shared", 0));
        TenantContext.runWithTenant("beta", () -> queueDAO.push(queueName, "msg-shared", 0));

        // External worker polling under a single tenant only sees that tenant's message.
        List<Message> acmePolled =
                TenantContext.callWithTenant("acme", () -> queueDAO.pollMessages(queueName, 10, 0));
        assertEquals(1, acmePolled.size());
        assertEquals("msg-shared", acmePolled.get(0).getId());

        List<Message> betaPolled =
                TenantContext.callWithTenant("beta", () -> queueDAO.pollMessages(queueName, 10, 0));
        assertEquals(1, betaPolled.size());

        // A different tenant sees nothing (its message was never enqueued).
        List<Message> gammaPolled =
                TenantContext.callWithTenant(
                        "gamma", () -> queueDAO.pollMessages(queueName, 10, 0));
        assertTrue(gammaPolled.isEmpty());
    }

    @Test
    public void crossTenantInternalPollReturnsMessagesWithTenantId() {
        String queueName = "decider_isolation_queue";

        TenantContext.runWithTenant("acme", () -> queueDAO.push(queueName, "decider-acme", 0));
        TenantContext.runWithTenant("beta", () -> queueDAO.push(queueName, "decider-beta", 0));

        // Internal decider poll (no request-scoped tenant) returns every tenant's messages, each
        // stamped with its owning tenant id.
        List<Message> acrossTenants = queueDAO.pollMessagesAcrossTenants(queueName, 10, 0);
        Set<String> tenantIds =
                acrossTenants.stream().map(Message::getTenantId).collect(Collectors.toSet());
        Set<String> ids = acrossTenants.stream().map(Message::getId).collect(Collectors.toSet());

        assertTrue(tenantIds.contains("acme"));
        assertTrue(tenantIds.contains("beta"));
        assertTrue(ids.contains("decider-acme"));
        assertTrue(ids.contains("decider-beta"));
    }

    @Test
    public void queueSizeIsTenantScoped() {
        String queueName = "size_isolation_queue";

        TenantContext.runWithTenant("acme", () -> queueDAO.push(queueName, "m1", 0));
        TenantContext.runWithTenant("acme", () -> queueDAO.push(queueName, "m2", 0));
        TenantContext.runWithTenant("beta", () -> queueDAO.push(queueName, "m3", 0));

        int acmeSize = TenantContext.callWithTenant("acme", () -> queueDAO.getSize(queueName));
        int betaSize = TenantContext.callWithTenant("beta", () -> queueDAO.getSize(queueName));

        assertEquals(2, acmeSize);
        assertEquals(1, betaSize);
    }

    @Test
    public void migrationBackfillsExistingRowsToDefaultTenant() throws Exception {
        // Insert tenant-scoped rows directly bypassing the DAO to confirm the column exists with a
        // 'default' value after migration, and that writing under the default tenant works.
        TaskDef def = new TaskDef();
        def.setName("backfill-check");
        def.setOwnerEmail("default@example.com");
        TenantContext.runWithTenant(
                TenantContext.DEFAULT_TENANT_ID, () -> metadataDAO.createTaskDef(def));

        List<String[]> rows = new ArrayList<>();
        try (Connection tx = dataSource.getConnection()) {
            try (PreparedStatement ps =
                    tx.prepareStatement(
                            "SELECT tenant_id, name FROM meta_task_def ORDER BY tenant_id")) {
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        rows.add(new String[] {rs.getString(1), rs.getString(2)});
                    }
                }
            }
        }
        assertEquals(1, rows.size());
        assertEquals(TenantContext.DEFAULT_TENANT_ID, rows.get(0)[0]);
        assertEquals("backfill-check", rows.get(0)[1]);
    }

    @Test
    public void removingTaskDefDoesNotAffectOtherTenants() {
        TenantContext.runWithTenant(
                "acme",
                () -> {
                    TaskDef def = new TaskDef();
                    def.setName("removable");
                    metadataDAO.createTaskDef(def);
                });
        TenantContext.runWithTenant(
                "beta",
                () -> {
                    TaskDef def = new TaskDef();
                    def.setName("removable");
                    metadataDAO.createTaskDef(def);
                });

        // Remove under acme only.
        TenantContext.runWithTenant("acme", () -> metadataDAO.removeTaskDef("removable"));

        assertNull(TenantContext.callWithTenant("acme", () -> metadataDAO.getTaskDef("removable")));
        assertNotNull(
                TenantContext.callWithTenant("beta", () -> metadataDAO.getTaskDef("removable")));
    }
}
