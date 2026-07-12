/*
 * Copyright 2025 Conductor Authors.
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

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import javax.sql.DataSource;

import org.apache.commons.lang3.builder.EqualsBuilder;
import org.conductoross.conductor.core.tenant.TenantContext;
import org.flywaydb.core.Flyway;
import org.junit.After;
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
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.core.exception.NonTransientException;
import com.netflix.conductor.core.exception.NotFoundException;
import com.netflix.conductor.sqlite.config.SqliteConfiguration;
import com.netflix.conductor.sqlite.dao.metadata.SqliteMetadataDAO;

import static org.junit.Assert.*;
import static org.junit.Assert.assertEquals;

@ContextConfiguration(
        classes = {
            TestObjectMapperConfiguration.class,
            SqliteConfiguration.class,
            FlywayAutoConfiguration.class
        })
@RunWith(SpringRunner.class)
@SpringBootTest(properties = "spring.flyway.clean-disabled=false")
public class SqliteMetadataDAOTest {

    @Autowired private SqliteMetadataDAO metadataDAO;

    @Rule public TestName name = new TestName();

    @Autowired private Flyway flyway;

    @Autowired private DataSource dataSource;

    @Before
    public void before() {
        flyway.migrate();
        clearTestData();
    }

    private void clearTestData() {
        try (Connection conn = dataSource.getConnection();
                Statement stmt = conn.createStatement()) {
            // Disable FK enforcement for the cleanup connection so that cross-table
            // DELETEs do not raise constraint violations regardless of table order.
            stmt.execute("PRAGMA foreign_keys=OFF");
            List<String> tables = new ArrayList<>();
            try (ResultSet rs =
                    stmt.executeQuery(
                            "SELECT name FROM sqlite_master WHERE type='table' "
                                    + "AND name NOT LIKE 'sqlite_%' "
                                    + "AND name NOT LIKE 'flyway_%'")) {
                while (rs.next()) {
                    tables.add(rs.getString(1));
                }
            }
            for (String table : tables) {
                stmt.execute("DELETE FROM " + table);
            }
            stmt.execute("PRAGMA foreign_keys=ON");
        } catch (SQLException e) {
            throw new RuntimeException("Failed to clear test data", e);
        }
    }

    @After
    public void after() {
        TenantContext.unset();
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
        def.setRateLimitFrequencyInSeconds(1);
        def.setRateLimitPerFrequency(1);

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
        def.setName("test0");
        def.setVersion(1);
        metadataDAO.createWorkflowDef(def);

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
        assertEquals(4, allMap.size());
        assertEquals(1, allMap.get("test1").getVersion());
        assertEquals(2, allMap.get("test2").getVersion());
        assertEquals(3, allMap.get("test3").getVersion());
        assertEquals(1, allMap.get("test0").getVersion());
    }

    // ------------------------------------------------------------------------
    // Schema registry DAO tests
    // ------------------------------------------------------------------------

    private SchemaDef buildSchema(String name, int version, Map<String, Object> data) {
        SchemaDef schema =
                SchemaDef.builder()
                        .name(name)
                        .version(version)
                        .type(SchemaDef.Type.JSON)
                        .data(data)
                        .build();
        schema.setCreatedBy("unit_test");
        schema.setCreateTime(System.currentTimeMillis());
        return schema;
    }

    private Map<String, Object> nestedData(String schemaType, boolean additionalProps) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("$schema", "http://json-schema.org/draft-07/schema#");
        data.put("type", schemaType);
        Map<String, Object> orderIdProp = new LinkedHashMap<>();
        orderIdProp.put("type", "string");
        Map<String, Object> itemsProp = new LinkedHashMap<>();
        itemsProp.put("type", "array");
        Map<String, Object> itemElement = new LinkedHashMap<>();
        itemElement.put("type", "object");
        Map<String, Object> itemProps = new LinkedHashMap<>();
        Map<String, Object> skuProp = new LinkedHashMap<>();
        skuProp.put("type", "string");
        Map<String, Object> qtyProp = new LinkedHashMap<>();
        qtyProp.put("type", "integer");
        itemProps.put("sku", skuProp);
        itemProps.put("quantity", qtyProp);
        itemElement.put("properties", itemProps);
        itemsProp.put("items", itemElement);
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("orderId", orderIdProp);
        properties.put("items", itemsProp);
        data.put("properties", properties);
        data.put("additionalProperties", additionalProps);
        data.put("required", Arrays.asList("orderId"));
        return data;
    }

    @Test
    public void testSchemaDefOperations() {
        String schemaName = "schema_" + name.getMethodName();
        Map<String, Object> dataV1 = nestedData("object", true);

        SchemaDef v1 = buildSchema(schemaName, 1, dataV1);
        SchemaDef created = metadataDAO.createSchema(v1);
        assertEquals(schemaName, created.getName());
        assertEquals(1, created.getVersion());
        assertEquals(SchemaDef.Type.JSON, created.getType());

        // Exact version lookup with nested data round-trip
        SchemaDef found = metadataDAO.getSchema(schemaName, 1).orElse(null);
        assertNotNull(found);
        assertEquals(schemaName, found.getName());
        assertEquals(1, found.getVersion());
        assertEquals(SchemaDef.Type.JSON, found.getType());
        assertNotNull(found.getData());
        assertEquals("object", found.getData().get("type"));
        assertEquals(Boolean.TRUE, found.getData().get("additionalProperties"));
        @SuppressWarnings("unchecked")
        Map<String, Object> props = (Map<String, Object>) found.getData().get("properties");
        @SuppressWarnings("unchecked")
        Map<String, Object> orderIdProp = (Map<String, Object>) props.get("orderId");
        assertEquals("string", orderIdProp.get("type"));
        @SuppressWarnings("unchecked")
        Map<String, Object> itemsProp = (Map<String, Object>) props.get("items");
        assertEquals("array", itemsProp.get("type"));
        @SuppressWarnings("unchecked")
        Map<String, Object> itemElement = (Map<String, Object>) itemsProp.get("items");
        assertEquals("object", itemElement.get("type"));
        assertEquals(Arrays.asList("orderId"), found.getData().get("required"));

        // Create version 2
        Map<String, Object> dataV2 = nestedData("object", false);
        SchemaDef v2 = buildSchema(schemaName, 2, dataV2);
        metadataDAO.createSchema(v2);

        // Latest lookup returns highest version
        SchemaDef latest = metadataDAO.getSchema(schemaName, null).orElse(null);
        assertNotNull(latest);
        assertEquals(2, latest.getVersion());

        // getAllSchemas(true) returns all versions ordered by name ASC, version ASC
        List<SchemaDef> all = metadataDAO.getAllSchemas(true);
        List<SchemaDef> schemaAll =
                all.stream()
                        .filter(s -> schemaName.equals(s.getName()))
                        .collect(Collectors.toList());
        assertEquals(2, schemaAll.size());
        assertEquals(1, schemaAll.get(0).getVersion());
        assertEquals(2, schemaAll.get(1).getVersion());

        // getAllSchemas(false) returns latest version per name
        List<SchemaDef> latestList = metadataDAO.getAllSchemas(false);
        List<SchemaDef> schemaLatest =
                latestList.stream()
                        .filter(s -> schemaName.equals(s.getName()))
                        .collect(Collectors.toList());
        assertEquals(1, schemaLatest.size());
        assertEquals(2, schemaLatest.get(0).getVersion());

        // Update version 1 data
        dataV1.put("additionalProperties", false);
        v1.setData(dataV1);
        SchemaDef updated = metadataDAO.updateSchema(v1);
        assertNotNull(updated);
        SchemaDef updatedFound = metadataDAO.getSchema(schemaName, 1).orElse(null);
        assertNotNull(updatedFound);
        assertEquals(Boolean.FALSE, updatedFound.getData().get("additionalProperties"));

        // Delete exact version 2
        metadataDAO.removeSchema(schemaName, 2);
        assertFalse(metadataDAO.getSchema(schemaName, 2).isPresent());

        // After deletion, latest falls back to version 1
        SchemaDef latestAfterDelete = metadataDAO.getSchema(schemaName, null).orElse(null);
        assertNotNull(latestAfterDelete);
        assertEquals(1, latestAfterDelete.getVersion());
    }

    @Test
    public void testSchemaDuplicateConflict() {
        String schemaName = "schema_dup_" + name.getMethodName();
        SchemaDef schema = buildSchema(schemaName, 1, nestedData("object", true));
        metadataDAO.createSchema(schema);

        ConflictException ex =
                assertThrows(ConflictException.class, () -> metadataDAO.createSchema(schema));
        assertTrue(ex.getMessage().contains(schemaName));
        assertTrue(ex.getMessage().contains("already exists"));
    }

    @Test
    public void testSchemaUpdateNotFound() {
        String schemaName = "schema_update_nf_" + name.getMethodName();
        SchemaDef schema = buildSchema(schemaName, 1, nestedData("object", true));

        NotFoundException ex =
                assertThrows(NotFoundException.class, () -> metadataDAO.updateSchema(schema));
        assertTrue(ex.getMessage().contains(schemaName));
    }

    @Test
    public void testSchemaRemoveNotFound() {
        String schemaName = "schema_remove_nf_" + name.getMethodName();

        NotFoundException ex =
                assertThrows(
                        NotFoundException.class, () -> metadataDAO.removeSchema(schemaName, 1));
        assertTrue(ex.getMessage().contains(schemaName));
    }

    @Test
    public void testSchemaGetLatestWhenMultipleNames() {
        // Verify that latest selection works per-name when multiple schema names exist
        String nameA = "schema_multiA_" + name.getMethodName();
        String nameB = "schema_multiB_" + name.getMethodName();

        metadataDAO.createSchema(buildSchema(nameA, 1, nestedData("object", true)));
        metadataDAO.createSchema(buildSchema(nameA, 3, nestedData("object", true)));
        metadataDAO.createSchema(buildSchema(nameB, 2, nestedData("object", true)));

        assertEquals(3, metadataDAO.getSchema(nameA, null).orElseThrow().getVersion());
        assertEquals(2, metadataDAO.getSchema(nameB, null).orElseThrow().getVersion());

        // Latest-only list returns one per name
        List<SchemaDef> latest =
                metadataDAO.getAllSchemas(false).stream()
                        .filter(s -> nameA.equals(s.getName()) || nameB.equals(s.getName()))
                        .collect(Collectors.toList());
        assertEquals(2, latest.size());
    }

    @Test
    public void testSchemaTenantIsolation() {
        String tenantA = "tA_" + name.getMethodName();
        String tenantB = "tB_" + name.getMethodName();
        String schemaName = "schema_tenant_" + name.getMethodName();

        // Tenant A: create schema v1 with distinct data
        Map<String, Object> dataA = new LinkedHashMap<>();
        dataA.put("type", "object");
        dataA.put("tenant", "A");
        TenantContext.runWithTenant(
                tenantA, () -> metadataDAO.createSchema(buildSchema(schemaName, 1, dataA)));

        // Tenant B: create the SAME name+version with different data
        Map<String, Object> dataB = new LinkedHashMap<>();
        dataB.put("type", "object");
        dataB.put("tenant", "B");
        TenantContext.runWithTenant(
                tenantB, () -> metadataDAO.createSchema(buildSchema(schemaName, 1, dataB)));

        // Each tenant reads its own data
        SchemaDef fromA =
                TenantContext.callWithTenant(
                        tenantA, () -> metadataDAO.getSchema(schemaName, 1).orElse(null));
        assertNotNull(fromA);
        assertEquals("A", fromA.getData().get("tenant"));

        SchemaDef fromB =
                TenantContext.callWithTenant(
                        tenantB, () -> metadataDAO.getSchema(schemaName, 1).orElse(null));
        assertNotNull(fromB);
        assertEquals("B", fromB.getData().get("tenant"));

        // Each tenant's getAllSchemas only shows its own copy
        long countA =
                TenantContext.callWithTenant(
                        tenantA,
                        () ->
                                metadataDAO.getAllSchemas(true).stream()
                                        .filter(s -> schemaName.equals(s.getName()))
                                        .count());
        assertEquals(1, countA);

        long countB =
                TenantContext.callWithTenant(
                        tenantB,
                        () ->
                                metadataDAO.getAllSchemas(true).stream()
                                        .filter(s -> schemaName.equals(s.getName()))
                                        .count());
        assertEquals(1, countB);

        // Delete in tenant A does not affect tenant B
        TenantContext.runWithTenant(tenantA, () -> metadataDAO.removeSchema(schemaName, 1));
        assertFalse(
                TenantContext.callWithTenant(
                        tenantA, () -> metadataDAO.getSchema(schemaName, 1).isPresent()));
        assertTrue(
                TenantContext.callWithTenant(
                        tenantB, () -> metadataDAO.getSchema(schemaName, 1).isPresent()));

        // Creating in tenant A again (same name+version) succeeds because A deleted it
        TenantContext.runWithTenant(
                tenantA, () -> metadataDAO.createSchema(buildSchema(schemaName, 1, dataA)));
    }
}
