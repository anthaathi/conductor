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

import org.junit.Test;

import com.netflix.conductor.common.metadata.SchemaDef;
import com.netflix.conductor.common.metadata.tasks.TaskDef;
import com.netflix.conductor.common.metadata.workflow.WorkflowDef;
import com.netflix.conductor.core.exception.NotFoundException;
import com.netflix.conductor.dao.MetadataDAO;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class SchemaReferenceResolverTest {

    private SchemaDef registryJsonSchema() {
        return SchemaDef.builder()
                .name("OrderInput")
                .version(2)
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

    private SchemaDef inlineJsonSchema() {
        return SchemaDef.builder()
                .name("OrderInput")
                .version(0)
                .type(SchemaDef.Type.JSON)
                .data(Map.of("type", "object"))
                .build();
    }

    @Test
    public void resolvesExactVersionFromRegistry() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        SchemaDef registry = registryJsonSchema();
        when(metadataDAO.getSchema("OrderInput", 2)).thenReturn(Optional.of(registry));

        SchemaReferenceResolver resolver = new SchemaReferenceResolver(metadataDAO);
        SchemaDef reference =
                SchemaDef.builder().name("OrderInput").version(2).type(SchemaDef.Type.JSON).build();

        SchemaDef resolved = resolver.resolveReference(reference, false);
        assertSame(registry, resolved);
        verify(metadataDAO).getSchema("OrderInput", 2);
    }

    @Test
    public void resolvesLatestWhenVersionAbsentOrZero() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        SchemaDef registry = registryJsonSchema();
        when(metadataDAO.getSchema("OrderInput", null)).thenReturn(Optional.of(registry));

        SchemaReferenceResolver resolver = new SchemaReferenceResolver(metadataDAO);
        SchemaDef reference =
                SchemaDef.builder().name("OrderInput").version(0).type(SchemaDef.Type.JSON).build();

        SchemaDef resolved = resolver.resolveReference(reference, false);
        assertSame(registry, resolved);
        assertEquals(2, resolved.getVersion());
        verify(metadataDAO).getSchema("OrderInput", null);
    }

    @Test
    public void inlineDataReturnedUnchangedWithNormalizedVersion() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        SchemaReferenceResolver resolver = new SchemaReferenceResolver(metadataDAO);

        SchemaDef inline = inlineJsonSchema();
        SchemaDef resolved = resolver.resolveReference(inline, true);
        assertSame(inline, resolved);
        assertEquals(1, inline.getVersion());
    }

    @Test
    public void nullReferenceReturnsNull() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        SchemaReferenceResolver resolver = new SchemaReferenceResolver(metadataDAO);
        assertThat(resolver.resolveReference(null, true)).isNull();
    }

    @Test
    public void blankNameThrows() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        SchemaReferenceResolver resolver = new SchemaReferenceResolver(metadataDAO);
        SchemaDef reference =
                SchemaDef.builder().name("").version(1).type(SchemaDef.Type.JSON).build();
        assertThatThrownBy(() -> resolver.resolveReference(reference, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Schema name cannot be null or empty");
    }

    @Test
    public void missingRegistryEntryThrowsNotFound() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        when(metadataDAO.getSchema("Missing", null)).thenReturn(Optional.empty());

        SchemaReferenceResolver resolver = new SchemaReferenceResolver(metadataDAO);
        SchemaDef reference =
                SchemaDef.builder().name("Missing").version(0).type(SchemaDef.Type.JSON).build();
        assertThatThrownBy(() -> resolver.resolveReference(reference, false))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Missing")
                .hasMessageContaining("latest");
    }

    @Test
    public void enforcedAvroThrowsUnsupported() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        SchemaDef avro =
                SchemaDef.builder()
                        .name("event")
                        .version(1)
                        .type(SchemaDef.Type.AVRO)
                        .externalRef("registry/event")
                        .build();
        when(metadataDAO.getSchema("event", 1)).thenReturn(Optional.of(avro));

        SchemaReferenceResolver resolver = new SchemaReferenceResolver(metadataDAO);
        SchemaDef reference =
                SchemaDef.builder().name("event").version(1).type(SchemaDef.Type.AVRO).build();
        assertThatThrownBy(() -> resolver.resolveReference(reference, true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("OSS runtime validation supports JSON schemas");
    }

    @Test
    public void enforcedJsonWithoutDataThrowsUnsupported() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        // A JSON registry record that somehow has no inline data (external-only) cannot be
        // enforced.
        SchemaDef jsonNoData =
                SchemaDef.builder().name("empty").version(1).type(SchemaDef.Type.JSON).build();
        when(metadataDAO.getSchema("empty", 1)).thenReturn(Optional.of(jsonNoData));

        SchemaReferenceResolver resolver = new SchemaReferenceResolver(metadataDAO);
        SchemaDef reference =
                SchemaDef.builder().name("empty").version(1).type(SchemaDef.Type.JSON).build();
        assertThatThrownBy(() -> resolver.resolveReference(reference, true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("OSS runtime validation supports JSON schemas");
    }

    @Test
    public void resolveWorkflowSchemasResolvesBothDirections() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        SchemaDef input = registryJsonSchema();
        SchemaDef output =
                SchemaDef.builder()
                        .name("OrderOutput")
                        .version(1)
                        .type(SchemaDef.Type.JSON)
                        .data(Map.of("type", "object"))
                        .build();
        when(metadataDAO.getSchema("OrderInput", null)).thenReturn(Optional.of(input));
        when(metadataDAO.getSchema("OrderOutput", null)).thenReturn(Optional.of(output));

        SchemaReferenceResolver resolver = new SchemaReferenceResolver(metadataDAO);
        WorkflowDef workflowDef = new WorkflowDef();
        workflowDef.setEnforceSchema(true);
        workflowDef.setInputSchema(
                SchemaDef.builder()
                        .name("OrderInput")
                        .version(0)
                        .type(SchemaDef.Type.JSON)
                        .build());
        workflowDef.setOutputSchema(
                SchemaDef.builder()
                        .name("OrderOutput")
                        .version(0)
                        .type(SchemaDef.Type.JSON)
                        .build());

        resolver.resolveWorkflowSchemas(workflowDef);

        assertThat(workflowDef.getInputSchema()).isSameAs(input);
        assertThat(workflowDef.getOutputSchema()).isSameAs(output);
    }

    @Test
    public void resolveTaskSchemasResolvesBothDirections() {
        MetadataDAO metadataDAO = mock(MetadataDAO.class);
        SchemaDef input = registryJsonSchema();
        SchemaDef output =
                SchemaDef.builder()
                        .name("OrderOutput")
                        .version(1)
                        .type(SchemaDef.Type.JSON)
                        .data(Map.of("type", "object"))
                        .build();
        when(metadataDAO.getSchema("OrderInput", null)).thenReturn(Optional.of(input));
        when(metadataDAO.getSchema("OrderOutput", null)).thenReturn(Optional.of(output));

        SchemaReferenceResolver resolver = new SchemaReferenceResolver(metadataDAO);
        TaskDef taskDef = new TaskDef();
        taskDef.setName("orderTask");
        taskDef.setEnforceSchema(true);
        taskDef.setInputSchema(
                SchemaDef.builder()
                        .name("OrderInput")
                        .version(0)
                        .type(SchemaDef.Type.JSON)
                        .build());
        taskDef.setOutputSchema(
                SchemaDef.builder()
                        .name("OrderOutput")
                        .version(0)
                        .type(SchemaDef.Type.JSON)
                        .build());

        resolver.resolveTaskSchemas(taskDef);

        assertThat(taskDef.getInputSchema()).isSameAs(input);
        assertThat(taskDef.getOutputSchema()).isSameAs(output);
    }
}
