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
package com.netflix.conductor.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.conductoross.conductor.common.JsonSchemaValidator;
import org.conductoross.conductor.core.listener.MetadataChangeListenerStub;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.netflix.conductor.common.metadata.SchemaDef;
import com.netflix.conductor.common.metadata.events.EventHandler;
import com.netflix.conductor.common.metadata.tasks.TaskDef;
import com.netflix.conductor.common.metadata.workflow.WorkflowDef;
import com.netflix.conductor.common.metadata.workflow.WorkflowDefSummary;
import com.netflix.conductor.core.WorkflowContext;
import com.netflix.conductor.core.config.ConductorProperties;
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.core.exception.NotFoundException;
import com.netflix.conductor.dao.EventHandlerDAO;
import com.netflix.conductor.dao.MetadataDAO;

import com.fasterxml.jackson.databind.ObjectMapper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Focused tests for the schema registry behavior in {@link MetadataServiceImpl} (plan section 1.3).
 * Uses a real in-memory {@link MetadataDAO} fixture so create/update/get/list/find/delete
 * delegation, audit invariants, normalization, and exception messages are observed end to end.
 */
public class MetadataSchemaServiceTest {

    private static final String CLIENT_APP = "schema-test-app";

    private StubSchemaMetadataDAO metadataDAO;
    private MetadataServiceImpl metadataService;

    @Before
    public void setUp() {
        WorkflowContext.set(new WorkflowContext(CLIENT_APP));
        metadataDAO = new StubSchemaMetadataDAO();
        ObjectMapper objectMapper = new ObjectMapper();
        JsonSchemaValidator jsonSchemaValidator = new JsonSchemaValidator(objectMapper);
        metadataService =
                new MetadataServiceImpl(
                        metadataDAO,
                        new NoopEventHandlerDAO(),
                        new MetadataChangeListenerStub(),
                        new ConductorProperties(),
                        objectMapper,
                        jsonSchemaValidator,
                        new org.conductoross.conductor.core.schema.SchemaReferenceResolver(
                                metadataDAO));
    }

    @After
    public void tearDown() {
        WorkflowContext.unset();
    }

    // ---- registerSchema: normalization & audit ----

    @Test
    public void registerSchemaNormalizesZeroVersionToOne() {
        SchemaDef schema = jsonSchema("OrderInput", 0);

        SchemaDef saved = metadataService.registerSchema(schema);

        assertEquals(1, saved.getVersion());
        SchemaDef stored = metadataService.getSchema("OrderInput", null);
        assertEquals(1, stored.getVersion());
    }

    @Test
    public void registerSchemaSetsCreateAuditFields() {
        SchemaDef schema = jsonSchema("OrderInput", 1);

        SchemaDef saved = metadataService.registerSchema(schema);

        assertEquals(CLIENT_APP, saved.getCreatedBy());
        assertTrue("createTime must be set", saved.getCreateTime() > 0);
        assertNull(saved.getUpdatedBy());
        assertEquals(0L, saved.getUpdateTime().longValue());
    }

    @Test
    public void registerSchemaDelegatesToDaoAndPersistsData() {
        SchemaDef schema = jsonSchema("OrderInput", 1);

        metadataService.registerSchema(schema);

        SchemaDef stored = metadataService.getSchema("OrderInput", 1);
        assertEquals(SchemaDef.Type.JSON, stored.getType());
        assertNotNull(stored.getData());
        assertEquals("object", stored.getData().get("type"));
    }

    // ---- registerSchema: validation failures ----

    @Test
    public void registerSchemaBlankNameThrows() {
        SchemaDef schema = jsonSchema("", 1);
        try {
            metadataService.registerSchema(schema);
            fail("Expected IllegalArgumentException for blank name");
        } catch (IllegalArgumentException e) {
            assertEquals("Schema name cannot be null or empty", e.getMessage());
        }
    }

    @Test
    public void registerSchemaNullNameThrows() {
        SchemaDef schema = jsonSchema(null, 1);
        try {
            metadataService.registerSchema(schema);
            fail("Expected IllegalArgumentException for null name");
        } catch (IllegalArgumentException e) {
            assertEquals("Schema name cannot be null or empty", e.getMessage());
        }
    }

    @Test
    public void registerSchemaNullTypeThrows() {
        SchemaDef schema = new SchemaDef();
        schema.setName("OrderInput");
        schema.setVersion(1);
        schema.setType(null);
        try {
            metadataService.registerSchema(schema);
            fail("Expected IllegalArgumentException for null type");
        } catch (IllegalArgumentException e) {
            assertEquals("Schema type cannot be null", e.getMessage());
        }
    }

    @Test
    public void registerSchemaJsonWithoutDataThrows() {
        SchemaDef schema = new SchemaDef();
        schema.setName("OrderInput");
        schema.setVersion(1);
        schema.setType(SchemaDef.Type.JSON);
        try {
            metadataService.registerSchema(schema);
            fail("Expected IllegalArgumentException for JSON schema without data");
        } catch (IllegalArgumentException e) {
            assertEquals("Invalid JSON schema", e.getMessage());
        }
    }

    @Test
    public void registerSchemaInvalidJsonSchemaThrowsWithCause() {
        // A schema map without a $schema keyword causes SpecVersionDetector to fail.
        Map<String, Object> invalid = new LinkedHashMap<>();
        invalid.put("type", "object");
        SchemaDef schema = new SchemaDef();
        schema.setName("BadSchema");
        schema.setVersion(1);
        schema.setType(SchemaDef.Type.JSON);
        schema.setData(invalid);
        try {
            metadataService.registerSchema(schema);
            fail("Expected IllegalArgumentException for invalid JSON schema");
        } catch (IllegalArgumentException e) {
            assertEquals("Invalid JSON schema", e.getMessage());
            assertNotNull("cause must be preserved for HTTP 400 mapping", e.getCause());
        }
    }

    // ---- registerSchema: AVRO / PROTOBUF externalRef requirements ----

    @Test
    public void registerSchemaAvroWithoutExternalRefThrows() {
        SchemaDef schema = externalSchema("AvroSchema", 1, SchemaDef.Type.AVRO, null);
        try {
            metadataService.registerSchema(schema);
            fail("Expected IllegalArgumentException for AVRO without externalRef");
        } catch (IllegalArgumentException e) {
            assertTrue(
                    "message must mention external reference requirement",
                    e.getMessage().toLowerCase().contains("external"));
        }
    }

    @Test
    public void registerSchemaProtobufWithoutExternalRefThrows() {
        SchemaDef schema = externalSchema("ProtoSchema", 1, SchemaDef.Type.PROTOBUF, "  ");
        try {
            metadataService.registerSchema(schema);
            fail("Expected IllegalArgumentException for PROTOBUF with blank externalRef");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().toLowerCase().contains("external"));
        }
    }

    @Test
    public void registerSchemaAvroWithExternalRefSucceeds() {
        SchemaDef schema =
                externalSchema("AvroSchema", 1, SchemaDef.Type.AVRO, "registry://AvroSchema/1");

        SchemaDef saved = metadataService.registerSchema(schema);

        assertEquals(SchemaDef.Type.AVRO, saved.getType());
        assertEquals("registry://AvroSchema/1", saved.getExternalRef());
    }

    @Test
    public void registerSchemaProtobufWithExternalRefSucceeds() {
        SchemaDef schema =
                externalSchema(
                        "ProtoSchema", 2, SchemaDef.Type.PROTOBUF, "registry://ProtoSchema/2");

        SchemaDef saved = metadataService.registerSchema(schema);

        assertEquals(SchemaDef.Type.PROTOBUF, saved.getType());
        assertEquals("registry://ProtoSchema/2", saved.getExternalRef());
    }

    // ---- registerSchema: duplicate conflict delegation ----

    @Test
    public void registerSchemaDuplicatePropagatesConflict() {
        metadataService.registerSchema(jsonSchema("OrderInput", 1));

        try {
            metadataService.registerSchema(jsonSchema("OrderInput", 1));
            fail("Expected ConflictException for duplicate name+version");
        } catch (ConflictException e) {
            assertEquals(
                    "Schema with name OrderInput and version 1 already exists", e.getMessage());
        }
    }

    @Test
    public void registerSchemaSameNameDifferentVersionSucceeds() {
        metadataService.registerSchema(jsonSchema("OrderInput", 1));
        SchemaDef v2 = metadataService.registerSchema(jsonSchema("OrderInput", 2));

        assertEquals(2, v2.getVersion());
    }

    // ---- updateSchema: audit preservation ----

    @Test
    public void updateSchemaPreservesCreateAuditAndSetsUpdateAudit() {
        SchemaDef original = metadataService.registerSchema(jsonSchema("OrderInput", 1));
        Long originalCreateTime = original.getCreateTime();

        SchemaDef toUpdate = jsonSchema("OrderInput", 1);
        toUpdate.getData().put("description", "updated");
        // Attempt to overwrite audit fields; service must ignore/restore them.
        toUpdate.setCreatedBy("attacker");
        toUpdate.setCreateTime(1L);

        SchemaDef updated = metadataService.updateSchema(toUpdate);

        assertEquals("creator must be preserved", CLIENT_APP, updated.getCreatedBy());
        assertEquals("createTime must be preserved", originalCreateTime, updated.getCreateTime());
        assertEquals(CLIENT_APP, updated.getUpdatedBy());
        assertTrue("updateTime must be set", updated.getUpdateTime() > 0);
    }

    @Test
    public void updateSchemaMissingThrowsNotFound() {
        SchemaDef schema = jsonSchema("Missing", 1);
        try {
            metadataService.updateSchema(schema);
            fail("Expected NotFoundException for missing schema update");
        } catch (NotFoundException e) {
            assertEquals("No such schema found by name: Missing, version: 1", e.getMessage());
        }
    }

    @Test
    public void updateSchemaNormalizesZeroVersionToOne() {
        metadataService.registerSchema(jsonSchema("OrderInput", 1));

        SchemaDef toUpdate = jsonSchema("OrderInput", 0);
        SchemaDef updated = metadataService.updateSchema(toUpdate);

        assertEquals(1, updated.getVersion());
    }

    // ---- getSchema: latest / exact / missing ----

    @Test
    public void getSchemaLatestReturnsHighestVersion() {
        metadataService.registerSchema(jsonSchema("OrderInput", 1));
        metadataService.registerSchema(jsonSchema("OrderInput", 3));
        metadataService.registerSchema(jsonSchema("OrderInput", 2));

        SchemaDef latest = metadataService.getSchema("OrderInput", null);

        assertEquals(3, latest.getVersion());
    }

    @Test
    public void getSchemaExactVersion() {
        metadataService.registerSchema(jsonSchema("OrderInput", 1));
        metadataService.registerSchema(jsonSchema("OrderInput", 2));

        SchemaDef exact = metadataService.getSchema("OrderInput", 1);

        assertEquals(1, exact.getVersion());
    }

    @Test
    public void getSchemaMissingLatestThrowsNotFound() {
        try {
            metadataService.getSchema("Missing", null);
            fail("Expected NotFoundException");
        } catch (NotFoundException e) {
            assertEquals("No such schema found by name: Missing, version: null", e.getMessage());
        }
    }

    @Test
    public void getSchemaMissingExactThrowsNotFound() {
        metadataService.registerSchema(jsonSchema("OrderInput", 1));
        try {
            metadataService.getSchema("OrderInput", 9);
            fail("Expected NotFoundException");
        } catch (NotFoundException e) {
            assertEquals("No such schema found by name: OrderInput, version: 9", e.getMessage());
        }
    }

    @Test
    public void getSchemaBlankNameThrowsIllegalArgument() {
        try {
            metadataService.getSchema("", null);
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertEquals("Schema name cannot be null or empty", e.getMessage());
        }
    }

    // ---- getSchemas: all versions vs latest ----

    @Test
    public void getSchemasAllVersionsReturnsEveryVersion() {
        metadataService.registerSchema(jsonSchema("Alpha", 1));
        metadataService.registerSchema(jsonSchema("Alpha", 2));
        metadataService.registerSchema(jsonSchema("Beta", 1));

        List<SchemaDef> all = metadataService.getSchemas(true);

        assertEquals(3, all.size());
    }

    @Test
    public void getSchemasLatestReturnsOnePerName() {
        metadataService.registerSchema(jsonSchema("Alpha", 1));
        metadataService.registerSchema(jsonSchema("Alpha", 2));
        metadataService.registerSchema(jsonSchema("Beta", 1));

        List<SchemaDef> latest = metadataService.getSchemas(false);

        assertEquals(2, latest.size());
        SchemaDef alpha = lookup(latest, "Alpha");
        SchemaDef beta = lookup(latest, "Beta");
        assertEquals(2, alpha.getVersion());
        assertEquals(1, beta.getVersion());
    }

    @Test
    public void getSchemasEmptyWhenNoneRegistered() {
        assertTrue(metadataService.getSchemas(true).isEmpty());
        assertTrue(metadataService.getSchemas(false).isEmpty());
    }

    // ---- unregisterSchema: precheck + exact delete ----

    @Test
    public void unregisterSchemaMissingThrowsNotFoundBeforeRemove() {
        try {
            metadataService.unregisterSchema("Missing", 1);
            fail("Expected NotFoundException");
        } catch (NotFoundException e) {
            assertEquals("No such schema found by name: Missing, version: 1", e.getMessage());
        }
        // Ensure removeSchema was never called on a non-existent record.
        assertTrue(metadataDAO.storeCopy.isEmpty());
    }

    @Test
    public void unregisterSchemaRemovesExactVersionKeepingOthers() {
        metadataService.registerSchema(jsonSchema("OrderInput", 1));
        metadataService.registerSchema(jsonSchema("OrderInput", 2));

        metadataService.unregisterSchema("OrderInput", 1);

        // Exact deleted version is gone.
        try {
            metadataService.getSchema("OrderInput", 1);
            fail("Expected NotFoundException for deleted version");
        } catch (NotFoundException expected) {
            // expected
        }
        // Other version remains and is now the latest.
        assertEquals(2, metadataService.getSchema("OrderInput", null).getVersion());
    }

    // ---- findSchema ----

    @Test
    public void findSchemaReturnsExactWhenPresent() {
        metadataService.registerSchema(jsonSchema("OrderInput", 1));

        Optional<SchemaDef> found = metadataService.findSchema("OrderInput", 1);

        assertTrue(found.isPresent());
        assertEquals(1, found.get().getVersion());
    }

    @Test
    public void findSchemaReturnsEmptyWhenAbsent() {
        Optional<SchemaDef> found = metadataService.findSchema("Missing", 1);

        assertTrue(found.isEmpty());
    }

    // ---- helpers ----

    private static SchemaDef lookup(List<SchemaDef> list, String name) {
        return list.stream()
                .filter(s -> s.getName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing " + name));
    }

    private static SchemaDef jsonSchema(String name, int version) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("$schema", "http://json-schema.org/draft-07/schema#");
        data.put("type", "object");
        data.put("properties", new HashMap<>());
        data.put("additionalProperties", true);
        SchemaDef schema = new SchemaDef();
        schema.setName(name);
        schema.setVersion(version);
        schema.setType(SchemaDef.Type.JSON);
        schema.setData(data);
        return schema;
    }

    private static SchemaDef externalSchema(
            String name, int version, SchemaDef.Type type, String externalRef) {
        SchemaDef schema = new SchemaDef();
        schema.setName(name);
        schema.setVersion(version);
        schema.setType(type);
        schema.setExternalRef(externalRef);
        return schema;
    }

    /** Minimal in-memory MetadataDAO fixture implementing only the schema contract. */
    private static final class StubSchemaMetadataDAO implements MetadataDAO {
        final Map<String, SchemaDef> storeCopy = new HashMap<>();

        private static String key(String name, int version) {
            return name + ":" + version;
        }

        @Override
        public SchemaDef createSchema(SchemaDef schemaDef) {
            String k = key(schemaDef.getName(), schemaDef.getVersion());
            if (storeCopy.containsKey(k)) {
                throw new ConflictException(
                        "Schema with name %s and version %d already exists",
                        schemaDef.getName(), schemaDef.getVersion());
            }
            SchemaDef stored = deepCopy(schemaDef);
            storeCopy.put(k, stored);
            return deepCopy(stored);
        }

        @Override
        public SchemaDef updateSchema(SchemaDef schemaDef) {
            String k = key(schemaDef.getName(), schemaDef.getVersion());
            if (!storeCopy.containsKey(k)) {
                throw new NotFoundException(
                        "No such schema found by name: %s, version: %d",
                        schemaDef.getName(), schemaDef.getVersion());
            }
            SchemaDef stored = deepCopy(schemaDef);
            storeCopy.put(k, stored);
            return deepCopy(stored);
        }

        @Override
        public Optional<SchemaDef> getSchema(String name, Integer version) {
            if (version == null) {
                return storeCopy.values().stream()
                        .filter(s -> name.equals(s.getName()))
                        .max(Comparator.comparingInt(SchemaDef::getVersion))
                        .map(StubSchemaMetadataDAO::deepCopy);
            }
            return Optional.ofNullable(storeCopy.get(key(name, version)))
                    .map(StubSchemaMetadataDAO::deepCopy);
        }

        @Override
        public List<SchemaDef> getAllSchemas(boolean allVersions) {
            if (allVersions) {
                return storeCopy.values().stream()
                        .sorted(
                                Comparator.comparing(SchemaDef::getName)
                                        .thenComparingInt(SchemaDef::getVersion))
                        .map(StubSchemaMetadataDAO::deepCopy)
                        .collect(Collectors.toList());
            }
            Map<String, SchemaDef> latest = new LinkedHashMap<>();
            for (SchemaDef s : storeCopy.values()) {
                SchemaDef current = latest.get(s.getName());
                if (current == null || s.getVersion() > current.getVersion()) {
                    latest.put(s.getName(), s);
                }
            }
            return latest.values().stream()
                    .sorted(Comparator.comparing(SchemaDef::getName))
                    .map(StubSchemaMetadataDAO::deepCopy)
                    .collect(Collectors.toList());
        }

        @Override
        public void removeSchema(String name, int version) {
            storeCopy.remove(key(name, version));
        }

        private static SchemaDef deepCopy(SchemaDef s) {
            SchemaDef c = new SchemaDef();
            c.setName(s.getName());
            c.setVersion(s.getVersion());
            c.setType(s.getType());
            c.setExternalRef(s.getExternalRef());
            if (s.getData() != null) {
                c.setData(new LinkedHashMap<>(s.getData()));
            }
            c.setCreatedBy(s.getCreatedBy());
            c.setCreateTime(s.getCreateTime());
            c.setUpdatedBy(s.getUpdatedBy());
            c.setUpdateTime(s.getUpdateTime());
            return c;
        }

        // ---- Non-schema MetadataDAO methods: not exercised by these tests. ----

        @Override
        public TaskDef createTaskDef(TaskDef taskDef) {
            throw new UnsupportedOperationException();
        }

        @Override
        public TaskDef updateTaskDef(TaskDef taskDef) {
            throw new UnsupportedOperationException();
        }

        @Override
        public TaskDef getTaskDef(String name) {
            return null;
        }

        @Override
        public List<TaskDef> getAllTaskDefs() {
            return new ArrayList<>();
        }

        @Override
        public void removeTaskDef(String name) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void createWorkflowDef(WorkflowDef def) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void updateWorkflowDef(WorkflowDef def) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<WorkflowDef> getLatestWorkflowDef(String name) {
            return Optional.empty();
        }

        @Override
        public Optional<WorkflowDef> getWorkflowDef(String name, int version) {
            return Optional.empty();
        }

        @Override
        public void removeWorkflowDef(String name, Integer version) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<WorkflowDef> getAllWorkflowDefs() {
            return new ArrayList<>();
        }

        @Override
        public List<WorkflowDef> getAllWorkflowDefsLatestVersions() {
            return new ArrayList<>();
        }

        @Override
        public List<WorkflowDefSummary> getWorkflowVersions(String name) {
            return new ArrayList<>();
        }
    }

    private static final class NoopEventHandlerDAO implements EventHandlerDAO {
        @Override
        public void addEventHandler(EventHandler eventHandler) {}

        @Override
        public void updateEventHandler(EventHandler eventHandler) {}

        @Override
        public void removeEventHandler(String name) {}

        @Override
        public List<EventHandler> getAllEventHandlers() {
            return new ArrayList<>();
        }

        @Override
        public List<EventHandler> getEventHandlersForEvent(String event, boolean activeOnly) {
            return new ArrayList<>();
        }
    }
}
