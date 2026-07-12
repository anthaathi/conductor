/*
 * Copyright 2024 Conductor authors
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
package com.netflix.conductor.grpc;

import com.netflix.conductor.common.metadata.SchemaDef;
import com.netflix.conductor.common.metadata.tasks.TaskDef;
import com.netflix.conductor.common.metadata.workflow.WorkflowDef;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Focused round-trip tests for schema-related fields across the generated {@link AbstractProtoMapper}.
 * Covers SchemaDef nested data/externalRef, and TaskDef/WorkflowDef inputSchema/outputSchema/enforceSchema.
 */
public class SchemaProtoMapperTest {

    private final ProtoMapper mapper = ProtoMapper.INSTANCE;

    /** Build a realistic JSON-schema-shaped data map with nested maps, lists, strings, and booleans. */
    private static Map<String, Object> nestedJsonSchemaData() {
        Map<String, Object> orderIdProperty = new HashMap<>();
        orderIdProperty.put("type", "string");

        Map<String, Object> amountProperty = new HashMap<>();
        amountProperty.put("type", "number");

        Map<String, Object> properties = new HashMap<>();
        properties.put("orderId", orderIdProperty);
        properties.put("amount", amountProperty);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("$schema", "http://json-schema.org/draft-07/schema#");
        data.put("type", "object");
        data.put("properties", properties);
        data.put("required", Arrays.asList("orderId"));
        data.put("additionalProperties", false);
        return data;
    }

    // ------------------------------------------------------------------
    // SchemaDef
    // ------------------------------------------------------------------

    @Test
    public void schemaDefNestedDataRoundTrips() {
        SchemaDef schema = new SchemaDef();
        schema.setName("OrderInput");
        schema.setVersion(3);
        schema.setType(SchemaDef.Type.JSON);
        schema.setData(nestedJsonSchemaData());
        schema.setExternalRef("ext-ref-1");

        SchemaDef result = mapper.fromProto(mapper.toProto(schema));

        assertEquals("OrderInput", result.getName());
        assertEquals(3, result.getVersion());
        assertEquals(SchemaDef.Type.JSON, result.getType());
        assertEquals("ext-ref-1", result.getExternalRef());

        assertNotNull(result.getData());
        assertEquals("http://json-schema.org/draft-07/schema#", result.getData().get("$schema"));
        assertEquals("object", result.getData().get("type"));
        assertEquals(false, result.getData().get("additionalProperties"));

        @SuppressWarnings("unchecked")
        Map<String, Object> props = (Map<String, Object>) result.getData().get("properties");
        assertNotNull(props);
        @SuppressWarnings("unchecked")
        Map<String, Object> orderIdProp = (Map<String, Object>) props.get("orderId");
        assertEquals("string", orderIdProp.get("type"));

        @SuppressWarnings("unchecked")
        List<Object> required = (List<Object>) result.getData().get("required");
        assertEquals(1, required.size());
        assertEquals("orderId", required.get(0));
    }

    @Test
    public void schemaDefNullDataWithExternalRefRoundTrips() {
        // AVRO/PROTOBUF schemas have null data and rely on externalRef only.
        // The generated toProto must not NPE on null data.
        SchemaDef schema = new SchemaDef();
        schema.setName("AvroSchema");
        schema.setVersion(1);
        schema.setType(SchemaDef.Type.AVRO);
        schema.setData(null);
        schema.setExternalRef("registry://avro/orders");

        SchemaDef result = mapper.fromProto(mapper.toProto(schema));

        assertEquals("AvroSchema", result.getName());
        assertEquals(1, result.getVersion());
        assertEquals(SchemaDef.Type.AVRO, result.getType());
        assertEquals("registry://avro/orders", result.getExternalRef());
        // fromProto always creates an empty HashMap for proto3 maps
        assertNotNull(result.getData());
        assertTrue(result.getData().isEmpty());
    }

    @Test
    public void schemaDefProtobufTypeRoundTrips() {
        SchemaDef schema = new SchemaDef();
        schema.setName("ProtoSchema");
        schema.setVersion(2);
        schema.setType(SchemaDef.Type.PROTOBUF);
        schema.setExternalRef("registry://proto/events");

        SchemaDef result = mapper.fromProto(mapper.toProto(schema));

        assertEquals(SchemaDef.Type.PROTOBUF, result.getType());
        assertEquals("registry://proto/events", result.getExternalRef());
    }

    @Test
    public void schemaDefJsonWithoutExternalRefRoundTrips() {
        SchemaDef schema = new SchemaDef();
        schema.setName("PlainJson");
        schema.setVersion(1);
        schema.setType(SchemaDef.Type.JSON);
        schema.setData(nestedJsonSchemaData());

        SchemaDef result = mapper.fromProto(mapper.toProto(schema));

        // externalRef is an empty string in proto3 — fromProto sets it to ""
        assertEquals("", result.getExternalRef());
        assertNotNull(result.getData());
        assertEquals("object", result.getData().get("type"));
    }

    // ------------------------------------------------------------------
    // TaskDef schema fields
    // ------------------------------------------------------------------

    @Test
    public void taskDefSchemaFieldsRoundTrip() {
        SchemaDef inputSchema = new SchemaDef();
        inputSchema.setName("TaskInput");
        inputSchema.setVersion(1);
        inputSchema.setType(SchemaDef.Type.JSON);
        inputSchema.setData(nestedJsonSchemaData());

        SchemaDef outputSchema = new SchemaDef();
        outputSchema.setName("TaskOutput");
        outputSchema.setVersion(2);
        outputSchema.setType(SchemaDef.Type.JSON);
        outputSchema.setData(nestedJsonSchemaData());

        TaskDef taskDef = new TaskDef();
        taskDef.setName("schema_task");
        taskDef.setInputSchema(inputSchema);
        taskDef.setOutputSchema(outputSchema);
        taskDef.setEnforceSchema(true);

        TaskDef result = mapper.fromProto(mapper.toProto(taskDef));

        assertEquals("schema_task", result.getName());
        assertTrue(result.isEnforceSchema());

        assertNotNull(result.getInputSchema());
        assertEquals("TaskInput", result.getInputSchema().getName());
        assertEquals(1, result.getInputSchema().getVersion());
        assertEquals(SchemaDef.Type.JSON, result.getInputSchema().getType());
        assertNotNull(result.getInputSchema().getData());
        assertEquals("object", result.getInputSchema().getData().get("type"));

        assertNotNull(result.getOutputSchema());
        assertEquals("TaskOutput", result.getOutputSchema().getName());
        assertEquals(2, result.getOutputSchema().getVersion());
    }

    @Test
    public void taskDefWithoutSchemasRoundTrips() {
        TaskDef taskDef = new TaskDef();
        taskDef.setName("plain_task");
        taskDef.setEnforceSchema(false);

        TaskDef result = mapper.fromProto(mapper.toProto(taskDef));

        assertEquals("plain_task", result.getName());
        assertFalse(result.isEnforceSchema());
        assertNull(result.getInputSchema());
        assertNull(result.getOutputSchema());
    }

    // ------------------------------------------------------------------
    // WorkflowDef schema fields
    // ------------------------------------------------------------------

    @Test
    public void workflowDefSchemaFieldsRoundTrip() {
        SchemaDef inputSchema = new SchemaDef();
        inputSchema.setName("WorkflowInput");
        inputSchema.setVersion(1);
        inputSchema.setType(SchemaDef.Type.JSON);
        inputSchema.setData(nestedJsonSchemaData());

        SchemaDef outputSchema = new SchemaDef();
        outputSchema.setName("WorkflowOutput");
        outputSchema.setVersion(1);
        outputSchema.setType(SchemaDef.Type.JSON);
        outputSchema.setData(nestedJsonSchemaData());

        WorkflowDef workflowDef = new WorkflowDef();
        workflowDef.setName("schema_workflow");
        workflowDef.setVersion(1);
        workflowDef.setInputSchema(inputSchema);
        workflowDef.setOutputSchema(outputSchema);
        workflowDef.setEnforceSchema(true);

        WorkflowDef result = mapper.fromProto(mapper.toProto(workflowDef));

        assertEquals("schema_workflow", result.getName());
        assertTrue(result.isEnforceSchema());

        assertNotNull(result.getInputSchema());
        assertEquals("WorkflowInput", result.getInputSchema().getName());
        assertEquals(1, result.getInputSchema().getVersion());
        assertEquals(SchemaDef.Type.JSON, result.getInputSchema().getType());
        assertNotNull(result.getInputSchema().getData());
        assertEquals("object", result.getInputSchema().getData().get("type"));

        assertNotNull(result.getOutputSchema());
        assertEquals("WorkflowOutput", result.getOutputSchema().getName());
    }

    @Test
    public void workflowDefWithoutSchemasRoundTrips() {
        WorkflowDef workflowDef = new WorkflowDef();
        workflowDef.setName("plain_workflow");
        workflowDef.setVersion(1);
        workflowDef.setEnforceSchema(false);

        WorkflowDef result = mapper.fromProto(mapper.toProto(workflowDef));

        assertEquals("plain_workflow", result.getName());
        assertFalse(result.isEnforceSchema());
        assertNull(result.getInputSchema());
        assertNull(result.getOutputSchema());
    }
}
