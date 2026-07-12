/*
 * Copyright 2023 Conductor Authors.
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.apache.commons.lang3.builder.EqualsBuilder;
import org.conductoross.conductor.core.tenant.TenantContext;
import org.flywaydb.core.Flyway;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TestName;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit4.SpringRunner;

import com.netflix.conductor.common.config.TestObjectMapperConfiguration;
import com.netflix.conductor.common.metadata.SchemaDef;
import com.netflix.conductor.common.metadata.events.EventHandler;
import com.netflix.conductor.common.metadata.tasks.TaskDef;
import com.netflix.conductor.common.metadata.workflow.WorkflowDef;
import com.netflix.conductor.common.metadata.workflow.WorkflowDefSummary;
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.core.exception.NonTransientException;
import com.netflix.conductor.core.exception.NotFoundException;
import com.netflix.conductor.postgres.config.PostgresConfiguration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

@ContextConfiguration(
        classes = {
            TestObjectMapperConfiguration.class,
            PostgresConfiguration.class,
            FlywayAutoConfiguration.class
        })
@RunWith(SpringRunner.class)
@SpringBootTest(properties = "spring.flyway.clean-disabled=true")
public class PostgresMetadataDAOTest {

    @Autowired private PostgresMetadataDAO metadataDAO;

    @Rule public TestName name = new TestName();

    @Autowired Flyway flyway;

    // clean the database between tests.
    @Before
    public void before() {
        flyway.migrate();
    }

    @Test
    public void testDuplicateWorkflowDef() {
        WorkflowDef def = new WorkflowDef();
        def.setName("testDuplicate");
        def.setVersion(1);

        metadataDAO.createWorkflowDef(def);

        NonTransientException applicationException =
                assertThrows(NonTransientException.class, () -> metadataDAO.createWorkflowDef(def));
        assertEquals(
                "Workflow with testDuplicate.1 already exists!", applicationException.getMessage());
    }

    @Test
    public void testRemoveNotExistingWorkflowDef() {
        NonTransientException applicationException =
                assertThrows(
                        NonTransientException.class,
                        () -> metadataDAO.removeWorkflowDef("test", 1));
        assertEquals(
                "No such workflow definition: test version: 1", applicationException.getMessage());
    }

    @Test
    public void testWorkflowDefOperations() {
        WorkflowDef def = new WorkflowDef();
        def.setName("test");
        def.setVersion(1);
        def.setDescription("description");
        def.setCreatedBy("unit_test");
        def.setCreateTime(1L);
        def.setOwnerApp("ownerApp");
        def.setUpdatedBy("unit_test2");
        def.setUpdateTime(2L);

        metadataDAO.createWorkflowDef(def);

        List<WorkflowDef> all = metadataDAO.getAllWorkflowDefs();
        assertNotNull(all);
        assertEquals(1, all.size());
        assertEquals("test", all.get(0).getName());
        assertEquals(1, all.get(0).getVersion());

        WorkflowDef found = metadataDAO.getWorkflowDef("test", 1).get();
        assertTrue(EqualsBuilder.reflectionEquals(def, found));

        def.setVersion(3);
        metadataDAO.createWorkflowDef(def);

        all = metadataDAO.getAllWorkflowDefs();
        assertNotNull(all);
        assertEquals(2, all.size());
        assertEquals("test", all.get(0).getName());
        assertEquals(1, all.get(0).getVersion());

        found = metadataDAO.getLatestWorkflowDef(def.getName()).get();
        assertEquals(def.getName(), found.getName());
        assertEquals(def.getVersion(), found.getVersion());
        assertEquals(3, found.getVersion());

        all = metadataDAO.getAllLatest();
        assertNotNull(all);
        assertEquals(1, all.size());
        assertEquals("test", all.get(0).getName());
        assertEquals(3, all.get(0).getVersion());

        all = metadataDAO.getAllVersions(def.getName());
        assertNotNull(all);
        assertEquals(2, all.size());
        assertEquals("test", all.get(0).getName());
        assertEquals("test", all.get(1).getName());
        assertEquals(1, all.get(0).getVersion());
        assertEquals(3, all.get(1).getVersion());

        def.setDescription("updated");
        metadataDAO.updateWorkflowDef(def);
        found = metadataDAO.getWorkflowDef(def.getName(), def.getVersion()).get();
        assertEquals(def.getDescription(), found.getDescription());

        List<String> allnames = metadataDAO.findAll();
        assertNotNull(allnames);
        assertEquals(1, allnames.size());
        assertEquals(def.getName(), allnames.get(0));

        def.setVersion(2);
        metadataDAO.createWorkflowDef(def);

        found = metadataDAO.getLatestWorkflowDef(def.getName()).get();
        assertEquals(def.getName(), found.getName());
        assertEquals(3, found.getVersion());

        metadataDAO.removeWorkflowDef("test", 3);
        Optional<WorkflowDef> deleted = metadataDAO.getWorkflowDef("test", 3);
        assertFalse(deleted.isPresent());

        found = metadataDAO.getLatestWorkflowDef(def.getName()).get();
        assertEquals(def.getName(), found.getName());
        assertEquals(2, found.getVersion());

        metadataDAO.removeWorkflowDef("test", 1);
        deleted = metadataDAO.getWorkflowDef("test", 1);
        assertFalse(deleted.isPresent());

        found = metadataDAO.getLatestWorkflowDef(def.getName()).get();
        assertEquals(def.getName(), found.getName());
        assertEquals(2, found.getVersion());
    }

    @Test
    public void testTaskDefOperations() {
        TaskDef def = new TaskDef("taskA");
        def.setDescription("description");
        def.setCreatedBy("unit_test");
        def.setCreateTime(1L);
        def.setInputKeys(Arrays.asList("a", "b", "c"));
        def.setOutputKeys(Arrays.asList("01", "o2"));
        def.setOwnerApp("ownerApp");
        def.setRetryCount(3);
        def.setRetryDelaySeconds(100);
        def.setRetryLogic(TaskDef.RetryLogic.FIXED);
        def.setTimeoutPolicy(TaskDef.TimeoutPolicy.ALERT_ONLY);
        def.setUpdatedBy("unit_test2");
        def.setUpdateTime(2L);

        metadataDAO.createTaskDef(def);

        TaskDef found = metadataDAO.getTaskDef(def.getName());
        assertTrue(EqualsBuilder.reflectionEquals(def, found));

        def.setDescription("updated description");
        metadataDAO.updateTaskDef(def);
        found = metadataDAO.getTaskDef(def.getName());
        assertTrue(EqualsBuilder.reflectionEquals(def, found));
        assertEquals("updated description", found.getDescription());

        for (int i = 0; i < 9; i++) {
            TaskDef tdf = new TaskDef("taskA" + i);
            metadataDAO.createTaskDef(tdf);
        }

        List<TaskDef> all = metadataDAO.getAllTaskDefs();
        assertNotNull(all);
        assertEquals(10, all.size());
        Set<String> allnames = all.stream().map(TaskDef::getName).collect(Collectors.toSet());
        assertEquals(10, allnames.size());
        List<String> sorted = allnames.stream().sorted().collect(Collectors.toList());
        assertEquals(def.getName(), sorted.get(0));

        for (int i = 0; i < 9; i++) {
            assertEquals(def.getName() + i, sorted.get(i + 1));
        }

        for (int i = 0; i < 9; i++) {
            metadataDAO.removeTaskDef(def.getName() + i);
        }
        all = metadataDAO.getAllTaskDefs();
        assertNotNull(all);
        assertEquals(1, all.size());
        assertEquals(def.getName(), all.get(0).getName());
    }

    @Test
    public void testRemoveNotExistingTaskDef() {
        NonTransientException applicationException =
                assertThrows(
                        NonTransientException.class,
                        () -> metadataDAO.removeTaskDef("test" + UUID.randomUUID().toString()));
        assertEquals("No such task definition", applicationException.getMessage());
    }

    @Test
    public void testEventHandlers() {
        String event1 = "SQS::arn:account090:sqstest1";
        String event2 = "SQS::arn:account090:sqstest2";

        EventHandler eventHandler = new EventHandler();
        eventHandler.setName(UUID.randomUUID().toString());
        eventHandler.setActive(false);
        EventHandler.Action action = new EventHandler.Action();
        action.setAction(EventHandler.Action.Type.start_workflow);
        action.setStart_workflow(new EventHandler.StartWorkflow());
        action.getStart_workflow().setName("workflow_x");
        eventHandler.getActions().add(action);
        eventHandler.setEvent(event1);

        metadataDAO.addEventHandler(eventHandler);
        List<EventHandler> all = metadataDAO.getAllEventHandlers();
        assertNotNull(all);
        assertEquals(1, all.size());
        assertEquals(eventHandler.getName(), all.get(0).getName());
        assertEquals(eventHandler.getEvent(), all.get(0).getEvent());

        List<EventHandler> byEvents = metadataDAO.getEventHandlersForEvent(event1, true);
        assertNotNull(byEvents);
        assertEquals(0, byEvents.size()); // event is marked as in-active

        eventHandler.setActive(true);
        eventHandler.setEvent(event2);
        metadataDAO.updateEventHandler(eventHandler);

        all = metadataDAO.getAllEventHandlers();
        assertNotNull(all);
        assertEquals(1, all.size());

        byEvents = metadataDAO.getEventHandlersForEvent(event1, true);
        assertNotNull(byEvents);
        assertEquals(0, byEvents.size());

        byEvents = metadataDAO.getEventHandlersForEvent(event2, true);
        assertNotNull(byEvents);
        assertEquals(1, byEvents.size());
    }

    @Test
    public void testGetAllWorkflowDefsLatestVersions() {
        WorkflowDef def = new WorkflowDef();
        def.setName("test1");
        def.setVersion(1);
        def.setDescription("description");
        def.setCreatedBy("unit_test");
        def.setCreateTime(1L);
        def.setOwnerApp("ownerApp");
        def.setUpdatedBy("unit_test2");
        def.setUpdateTime(2L);
        metadataDAO.createWorkflowDef(def);

        def.setName("test2");
        metadataDAO.createWorkflowDef(def);
        def.setVersion(2);
        metadataDAO.createWorkflowDef(def);

        def.setName("test3");
        def.setVersion(1);
        metadataDAO.createWorkflowDef(def);
        def.setVersion(2);
        metadataDAO.createWorkflowDef(def);
        def.setVersion(3);
        metadataDAO.createWorkflowDef(def);

        // Placed the values in a map because they might not be stored in order of defName.
        // To test, needed to confirm that the versions are correct for the definitions.
        Map<String, WorkflowDef> allMap =
                metadataDAO.getAllWorkflowDefsLatestVersions().stream()
                        .collect(Collectors.toMap(WorkflowDef::getName, Function.identity()));

        assertNotNull(allMap);
        assertTrue(allMap.size() >= 4);
        assertEquals(1, allMap.get("test1").getVersion());
        assertEquals(2, allMap.get("test2").getVersion());
        assertEquals(3, allMap.get("test3").getVersion());
    }

    @Test
    public void testGetWorkflowNames() {
        WorkflowDef def = new WorkflowDef();
        def.setName("names_wf_alpha");
        def.setVersion(1);
        metadataDAO.createWorkflowDef(def);

        def.setVersion(2);
        metadataDAO.createWorkflowDef(def);

        def.setName("names_wf_beta");
        def.setVersion(1);
        metadataDAO.createWorkflowDef(def);

        List<String> names = metadataDAO.getWorkflowNames();
        assertNotNull(names);

        // Verify distinct names and ordering
        assertTrue(names.contains("names_wf_alpha"));
        assertTrue(names.contains("names_wf_beta"));
        assertTrue(names.indexOf("names_wf_alpha") < names.indexOf("names_wf_beta"));
    }

    @Test
    public void testGetWorkflowVersions() {
        WorkflowDef def = new WorkflowDef();
        def.setName("versions_wf_test");
        def.setVersion(1);
        metadataDAO.createWorkflowDef(def);

        def.setVersion(2);
        metadataDAO.createWorkflowDef(def);

        def.setVersion(5);
        metadataDAO.createWorkflowDef(def);

        List<WorkflowDefSummary> versions = metadataDAO.getWorkflowVersions("versions_wf_test");
        assertNotNull(versions);
        assertEquals(3, versions.size());

        assertEquals(1, versions.get(0).getVersion());
        assertEquals(2, versions.get(1).getVersion());
        assertEquals(5, versions.get(2).getVersion());

        for (WorkflowDefSummary summary : versions) {
            assertEquals("versions_wf_test", summary.getName());
            assertNotNull(summary.getCreateTime());
        }

        // Non-existent workflow should return empty list
        List<WorkflowDefSummary> empty = metadataDAO.getWorkflowVersions("nonexistent_workflow");
        assertNotNull(empty);
        assertTrue(empty.isEmpty());
    }

    // ---- SchemaDef operations ----

    private Map<String, Object> buildJsonSchemaData() {
        Map<String, Object> data = new HashMap<>();
        data.put("$schema", "http://json-schema.org/draft-07/schema#");
        data.put("type", "object");
        Map<String, Object> properties = new HashMap<>();
        Map<String, Object> orderId = new HashMap<>();
        orderId.put("type", "string");
        properties.put("orderId", orderId);
        data.put("properties", properties);
        data.put("required", Arrays.asList("orderId"));
        return data;
    }

    @Test
    public void testSchemaDefOperations() {
        String name = "schema_ops_" + UUID.randomUUID();

        SchemaDef v1 = new SchemaDef();
        v1.setName(name);
        v1.setVersion(1);
        v1.setType(SchemaDef.Type.JSON);
        v1.setData(buildJsonSchemaData());

        SchemaDef v3 = new SchemaDef();
        v3.setName(name);
        v3.setVersion(3);
        v3.setType(SchemaDef.Type.JSON);
        v3.setData(buildJsonSchemaData());

        metadataDAO.createSchema(v1);
        metadataDAO.createSchema(v3);

        // Exact version lookup
        Optional<SchemaDef> found1 = metadataDAO.getSchema(name, 1);
        assertTrue(found1.isPresent());
        assertEquals(1, found1.get().getVersion());
        assertEquals(name, found1.get().getName());
        assertEquals(SchemaDef.Type.JSON, found1.get().getType());

        // Latest lookup returns highest numeric version
        Optional<SchemaDef> latest = metadataDAO.getSchema(name, null);
        assertTrue(latest.isPresent());
        assertEquals(3, latest.get().getVersion());

        // Nested data preserved through round-trip
        assertEquals(v1.getData(), found1.get().getData());

        // All versions list (ordered by name ASC, version ASC)
        List<SchemaDef> all = metadataDAO.getAllSchemas(true);
        List<SchemaDef> mine =
                all.stream().filter(s -> s.getName().equals(name)).collect(Collectors.toList());
        assertEquals(2, mine.size());
        assertEquals(1, mine.get(0).getVersion());
        assertEquals(3, mine.get(1).getVersion());

        // Latest-only list (grouped MAX(version))
        List<SchemaDef> latestAll = metadataDAO.getAllSchemas(false);
        List<SchemaDef> mineLatest =
                latestAll.stream()
                        .filter(s -> s.getName().equals(name))
                        .collect(Collectors.toList());
        assertEquals(1, mineLatest.size());
        assertEquals(3, mineLatest.get(0).getVersion());

        // Exact deletion: remove v3, v1 remains and becomes latest
        metadataDAO.removeSchema(name, 3);
        assertFalse(metadataDAO.getSchema(name, 3).isPresent());
        assertTrue(metadataDAO.getSchema(name, 1).isPresent());
        assertEquals(1, metadataDAO.getSchema(name, null).get().getVersion());
    }

    @Test
    public void testSchemaDuplicateConflict() {
        String name = "schema_dup_" + UUID.randomUUID();
        SchemaDef schema = new SchemaDef();
        schema.setName(name);
        schema.setVersion(1);
        schema.setType(SchemaDef.Type.JSON);
        schema.setData(buildJsonSchemaData());

        metadataDAO.createSchema(schema);

        ConflictException ex =
                assertThrows(ConflictException.class, () -> metadataDAO.createSchema(schema));
        assertTrue(ex.getMessage().contains(name));
        assertTrue(ex.getMessage().contains("already exists"));
    }

    @Test
    public void testSchemaUpdateMissing() {
        String name = "schema_upd_missing_" + UUID.randomUUID();
        SchemaDef schema = new SchemaDef();
        schema.setName(name);
        schema.setVersion(1);
        schema.setType(SchemaDef.Type.JSON);
        schema.setData(buildJsonSchemaData());

        NotFoundException ex =
                assertThrows(NotFoundException.class, () -> metadataDAO.updateSchema(schema));
        assertTrue(ex.getMessage().contains(name));
        assertTrue(ex.getMessage().contains("No such schema"));
    }

    @Test
    public void testSchemaRemoveMissing() {
        String name = "schema_rm_missing_" + UUID.randomUUID();
        NotFoundException ex =
                assertThrows(NotFoundException.class, () -> metadataDAO.removeSchema(name, 1));
        assertTrue(ex.getMessage().contains(name));
    }

    @Test
    public void testSchemaUpdate() {
        String name = "schema_update_" + UUID.randomUUID();
        SchemaDef schema = new SchemaDef();
        schema.setName(name);
        schema.setVersion(1);
        schema.setType(SchemaDef.Type.JSON);
        schema.setData(buildJsonSchemaData());

        metadataDAO.createSchema(schema);

        // Update with new nested data
        Map<String, Object> newData = new HashMap<>();
        newData.put("$schema", "http://json-schema.org/draft-07/schema#");
        newData.put("type", "object");
        Map<String, Object> properties = new HashMap<>();
        Map<String, Object> customerId = new HashMap<>();
        customerId.put("type", "string");
        properties.put("customerId", customerId);
        newData.put("properties", properties);
        newData.put("required", Arrays.asList("customerId"));
        schema.setData(newData);

        metadataDAO.updateSchema(schema);

        SchemaDef found = metadataDAO.getSchema(name, 1).get();
        assertEquals(newData, found.getData());
    }

    @Test
    public void testSchemaTenantIsolation() {
        String name = "schema_isolation_" + UUID.randomUUID();
        String tenantA = "tenantA";
        String tenantB = "tenantB";

        SchemaDef schema = new SchemaDef();
        schema.setName(name);
        schema.setVersion(1);
        schema.setType(SchemaDef.Type.JSON);
        schema.setData(buildJsonSchemaData());

        // Create same {name, version} in both tenants
        TenantContext.runWithTenant(tenantA, () -> metadataDAO.createSchema(schema));
        TenantContext.runWithTenant(tenantB, () -> metadataDAO.createSchema(schema));

        // Each tenant sees only its own
        TenantContext.runWithTenant(
                tenantA, () -> assertTrue(metadataDAO.getSchema(name, 1).isPresent()));
        TenantContext.runWithTenant(
                tenantB, () -> assertTrue(metadataDAO.getSchema(name, 1).isPresent()));

        // Default tenant does NOT see it
        TenantContext.runWithTenant(
                TenantContext.DEFAULT_TENANT_ID,
                () -> assertTrue(metadataDAO.getSchema(name, 1).isEmpty()));

        // Tenant A's latest-only list includes it, default does not
        TenantContext.runWithTenant(
                tenantA,
                () ->
                        assertTrue(
                                metadataDAO.getAllSchemas(false).stream()
                                        .anyMatch(s -> s.getName().equals(name))));
        TenantContext.runWithTenant(
                TenantContext.DEFAULT_TENANT_ID,
                () ->
                        assertTrue(
                                metadataDAO.getAllSchemas(false).stream()
                                        .noneMatch(s -> s.getName().equals(name))));
    }

    @Test
    public void testConcurrentSchemaCreateIsAtomic() throws Exception {
        int writerCount = 16;
        String schemaName = "schema_concurrent_" + UUID.randomUUID();
        String tenantId = "schema-concurrency-" + UUID.randomUUID();
        CountDownLatch ready = new CountDownLatch(writerCount);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(writerCount);
        List<Future<Throwable>> results = new ArrayList<>();

        try {
            for (int writer = 0; writer < writerCount; writer++) {
                results.add(
                        executor.submit(
                                () -> {
                                    TenantContext.setTenantId(tenantId);
                                    ready.countDown();
                                    start.await();
                                    try {
                                        SchemaDef schema = new SchemaDef();
                                        schema.setName(schemaName);
                                        schema.setVersion(1);
                                        schema.setType(SchemaDef.Type.JSON);
                                        schema.setData(buildJsonSchemaData());
                                        metadataDAO.createSchema(schema);
                                        return null;
                                    } catch (Throwable failure) {
                                        return failure;
                                    } finally {
                                        TenantContext.unset();
                                    }
                                }));
            }

            ready.await();
            start.countDown();
            int successes = 0;
            for (Future<Throwable> result : results) {
                Throwable failure = result.get();
                if (failure == null) {
                    successes++;
                } else {
                    assertTrue(
                            "Expected ConflictException but got " + failure,
                            failure instanceof ConflictException);
                }
            }
            assertEquals(1, successes);
        } finally {
            executor.shutdownNow();
        }
    }
}
