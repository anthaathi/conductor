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
package org.conductoross.conductor.core.schema;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.conductoross.conductor.common.JsonSchemaValidator;
import org.junit.Test;

import com.netflix.conductor.common.metadata.SchemaDef;
import com.netflix.conductor.common.metadata.tasks.TaskDef;
import com.netflix.conductor.common.metadata.workflow.WorkflowDef;
import com.netflix.conductor.dao.MetadataDAO;

import com.fasterxml.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class SchemaValidationServiceTest {

    private SchemaDef orderSchema(String name, int version) {
        return SchemaDef.builder()
                .name(name)
                .version(version)
                .type(SchemaDef.Type.JSON)
                .data(
                        Map.of(
                                "$schema",
                                "http://json-schema.org/draft-07/schema#",
                                "type",
                                "object",
                                "required",
                                List.of("orderId"),
                                "properties",
                                Map.of("orderId", Map.of("type", "string"))))
                .build();
    }

    private SchemaValidationService serviceWithRegistry(MetadataDAO metadataDAO) {
        ObjectMapper mapper = new ObjectMapper();
        SchemaReferenceResolver resolver = new SchemaReferenceResolver(metadataDAO);
        return new SchemaValidationService(mapper, new JsonSchemaValidator(mapper), resolver);
    }

    // -------- workflow input --------

    @Test
    public void validWorkflowInputPasses() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        when(metadataDAO.getSchema("OrderInput", null))
                .thenReturn(Optional.of(orderSchema("OrderInput", 2)));
        SchemaValidationService service = serviceWithRegistry(metadataDAO);

        WorkflowDef workflowDef = enforcedWorkflowWithInput("OrderInput");
        assertThatCode(() -> service.validateWorkflowInput(workflowDef, Map.of("orderId", "A-1")))
                .doesNotThrowAnyException();
    }

    @Test
    public void emptyWorkflowInputPassesWhenSchemaHasNoRequiredProperties() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        SchemaValidationService service = serviceWithRegistry(metadataDAO);
        WorkflowDef workflowDef = new WorkflowDef();
        workflowDef.setEnforceSchema(true);
        workflowDef.setInputSchema(
                SchemaDef.builder()
                        .name("OptionalInput")
                        .version(1)
                        .type(SchemaDef.Type.JSON)
                        .data(
                                Map.of(
                                        "$schema",
                                        "http://json-schema.org/draft-07/schema#",
                                        "type",
                                        "object",
                                        "properties",
                                        Map.of()))
                        .build());

        assertThatCode(() -> service.validateWorkflowInput(workflowDef, Map.of()))
                .doesNotThrowAnyException();
    }

    @Test
    public void invalidWorkflowInputFailsWithDirectionAndNameVersion() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        when(metadataDAO.getSchema("OrderInput", null))
                .thenReturn(Optional.of(orderSchema("OrderInput", 2)));
        SchemaValidationService service = serviceWithRegistry(metadataDAO);

        WorkflowDef workflowDef = enforcedWorkflowWithInput("OrderInput");
        assertThatThrownBy(() -> service.validateWorkflowInput(workflowDef, Map.of("wrong", "A-1")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("workflow input")
                .hasMessageContaining("OrderInput:2");
    }

    // -------- workflow output --------

    @Test
    public void validWorkflowOutputPasses() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        when(metadataDAO.getSchema("OrderOutput", 1))
                .thenReturn(Optional.of(orderSchema("OrderOutput", 1)));
        SchemaValidationService service = serviceWithRegistry(metadataDAO);

        WorkflowDef workflowDef = new WorkflowDef();
        workflowDef.setEnforceSchema(true);
        workflowDef.setOutputSchema(
                SchemaDef.builder()
                        .name("OrderOutput")
                        .version(1)
                        .type(SchemaDef.Type.JSON)
                        .build());
        assertThatCode(() -> service.validateWorkflowOutput(workflowDef, Map.of("orderId", "A-1")))
                .doesNotThrowAnyException();
    }

    @Test
    public void invalidWorkflowOutputFailsWithDirectionAndNameVersion() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        when(metadataDAO.getSchema("OrderOutput", 1))
                .thenReturn(Optional.of(orderSchema("OrderOutput", 1)));
        SchemaValidationService service = serviceWithRegistry(metadataDAO);

        WorkflowDef workflowDef = new WorkflowDef();
        workflowDef.setEnforceSchema(true);
        workflowDef.setOutputSchema(
                SchemaDef.builder()
                        .name("OrderOutput")
                        .version(1)
                        .type(SchemaDef.Type.JSON)
                        .build());
        assertThatThrownBy(
                        () -> service.validateWorkflowOutput(workflowDef, Map.of("wrong", "A-1")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("workflow output")
                .hasMessageContaining("OrderOutput:1");
    }

    // -------- task input --------

    @Test
    public void validTaskInputPasses() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        when(metadataDAO.getSchema("OrderInput", 1))
                .thenReturn(Optional.of(orderSchema("OrderInput", 1)));
        SchemaValidationService service = serviceWithRegistry(metadataDAO);

        TaskDef taskDef = enforcedTaskWithInput("OrderInput", 1);
        assertThatCode(() -> service.validateTaskInput(taskDef, Map.of("orderId", "A-1")))
                .doesNotThrowAnyException();
    }

    @Test
    public void invalidTaskInputFailsWithDirectionAndNameVersion() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        when(metadataDAO.getSchema("OrderInput", 1))
                .thenReturn(Optional.of(orderSchema("OrderInput", 1)));
        SchemaValidationService service = serviceWithRegistry(metadataDAO);

        TaskDef taskDef = enforcedTaskWithInput("OrderInput", 1);
        assertThatThrownBy(() -> service.validateTaskInput(taskDef, Map.of("wrong", "A-1")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("task input")
                .hasMessageContaining("OrderInput:1");
    }

    // -------- task output --------

    @Test
    public void validTaskOutputPasses() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        when(metadataDAO.getSchema("OrderOutput", 1))
                .thenReturn(Optional.of(orderSchema("OrderOutput", 1)));
        SchemaValidationService service = serviceWithRegistry(metadataDAO);

        TaskDef taskDef = new TaskDef();
        taskDef.setEnforceSchema(true);
        taskDef.setOutputSchema(
                SchemaDef.builder()
                        .name("OrderOutput")
                        .version(1)
                        .type(SchemaDef.Type.JSON)
                        .build());
        assertThatCode(() -> service.validateTaskOutput(taskDef, Map.of("orderId", "A-1")))
                .doesNotThrowAnyException();
    }

    @Test
    public void invalidTaskOutputFailsWithDirectionAndNameVersion() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        when(metadataDAO.getSchema("OrderOutput", 1))
                .thenReturn(Optional.of(orderSchema("OrderOutput", 1)));
        SchemaValidationService service = serviceWithRegistry(metadataDAO);

        TaskDef taskDef = new TaskDef();
        taskDef.setEnforceSchema(true);
        taskDef.setOutputSchema(
                SchemaDef.builder()
                        .name("OrderOutput")
                        .version(1)
                        .type(SchemaDef.Type.JSON)
                        .build());
        assertThatThrownBy(() -> service.validateTaskOutput(taskDef, Map.of("wrong", "A-1")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("task output")
                .hasMessageContaining("OrderOutput:1");
    }

    // -------- fast paths --------

    @Test
    public void enforceSchemaFalseFastPathsDoNotTouchRegistry() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        SchemaValidationService service = serviceWithRegistry(metadataDAO);

        WorkflowDef workflowDef = new WorkflowDef();
        workflowDef.setEnforceSchema(false);
        workflowDef.setInputSchema(
                SchemaDef.builder().name("Ignored").version(1).type(SchemaDef.Type.JSON).build());
        workflowDef.setOutputSchema(
                SchemaDef.builder().name("Ignored").version(1).type(SchemaDef.Type.JSON).build());

        TaskDef taskDef = new TaskDef();
        taskDef.setEnforceSchema(false);

        assertThatCode(() -> service.validateWorkflowInput(workflowDef, Map.of()))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validateWorkflowOutput(workflowDef, Map.of()))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validateTaskInput(taskDef, Map.of()))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validateTaskOutput(taskDef, Map.of()))
                .doesNotThrowAnyException();
        verify(metadataDAO, never()).getSchema(anyString(), any());
    }

    @Test
    public void nullSchemaFastPathsDoNotTouchRegistry() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        SchemaValidationService service = serviceWithRegistry(metadataDAO);

        WorkflowDef workflowDef = new WorkflowDef();
        workflowDef.setEnforceSchema(true);
        // no input/output schema set (null)
        TaskDef taskDef = new TaskDef();
        taskDef.setEnforceSchema(true);

        assertThatCode(() -> service.validateWorkflowInput(workflowDef, Map.of()))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validateWorkflowOutput(workflowDef, Map.of()))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validateTaskInput(taskDef, Map.of()))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validateTaskOutput(taskDef, Map.of()))
                .doesNotThrowAnyException();
        verify(metadataDAO, never()).getSchema(anyString(), any());
    }

    @Test
    public void nullDefinitionFastPathsAreSafe() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        SchemaValidationService service = serviceWithRegistry(metadataDAO);
        assertThatCode(() -> service.validateWorkflowInput(null, Map.of()))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validateWorkflowOutput(null, Map.of()))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validateTaskInput(null, Map.of())).doesNotThrowAnyException();
        assertThatCode(() -> service.validateTaskOutput(null, Map.of())).doesNotThrowAnyException();
    }

    @Test
    public void nullPayloadValidatesAgainstEmptyMap() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        when(metadataDAO.getSchema("OrderInput", null))
                .thenReturn(Optional.of(orderSchema("OrderInput", 2)));
        SchemaValidationService service = serviceWithRegistry(metadataDAO);

        WorkflowDef workflowDef = enforcedWorkflowWithInput("OrderInput");
        // null payload is treated as empty map, which fails the "required: orderId" constraint
        assertThatThrownBy(() -> service.validateWorkflowInput(workflowDef, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("workflow input");
    }

    @Test
    public void rejectsEnforcedExternalSchema() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        SchemaDef schema =
                SchemaDef.builder()
                        .name("event")
                        .version(1)
                        .type(SchemaDef.Type.AVRO)
                        .externalRef("registry/event")
                        .build();
        when(metadataDAO.getSchema("event", 1)).thenReturn(Optional.of(schema));
        SchemaReferenceResolver resolver = new SchemaReferenceResolver(metadataDAO);

        assertThatThrownBy(() -> resolver.resolveReference(schema, true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("OSS runtime validation supports JSON schemas");
    }

    // -------- helpers --------

    private WorkflowDef enforcedWorkflowWithInput(String schemaName) {
        WorkflowDef workflowDef = new WorkflowDef();
        workflowDef.setName("orders");
        workflowDef.setEnforceSchema(true);
        workflowDef.setInputSchema(
                SchemaDef.builder().name(schemaName).version(0).type(SchemaDef.Type.JSON).build());
        return workflowDef;
    }

    private TaskDef enforcedTaskWithInput(String schemaName, int version) {
        TaskDef taskDef = new TaskDef();
        taskDef.setName("orderTask");
        taskDef.setEnforceSchema(true);
        taskDef.setInputSchema(
                SchemaDef.builder()
                        .name(schemaName)
                        .version(version)
                        .type(SchemaDef.Type.JSON)
                        .build());
        return taskDef;
    }
}
