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

import java.util.Map;
import java.util.stream.Collectors;

import org.conductoross.conductor.common.JsonSchemaValidator;
import org.springframework.stereotype.Service;

import com.netflix.conductor.common.metadata.SchemaDef;
import com.netflix.conductor.common.metadata.tasks.TaskDef;
import com.netflix.conductor.common.metadata.workflow.WorkflowDef;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class SchemaValidationService {

    private final ObjectMapper objectMapper;
    private final JsonSchemaValidator jsonSchemaValidator;
    private final SchemaReferenceResolver schemaReferenceResolver;

    public SchemaValidationService(
            ObjectMapper objectMapper,
            JsonSchemaValidator jsonSchemaValidator,
            SchemaReferenceResolver schemaReferenceResolver) {
        this.objectMapper = objectMapper;
        this.jsonSchemaValidator = jsonSchemaValidator;
        this.schemaReferenceResolver = schemaReferenceResolver;
    }

    public void validateWorkflowInput(WorkflowDef definition, Map<String, Object> input) {
        validate(
                definition,
                definition == null ? null : definition.getInputSchema(),
                input,
                "workflow input");
    }

    public void validateWorkflowOutput(WorkflowDef definition, Map<String, Object> output) {
        validate(
                definition,
                definition == null ? null : definition.getOutputSchema(),
                output,
                "workflow output");
    }

    public void validateTaskInput(TaskDef definition, Map<String, Object> input) {
        validate(
                definition,
                definition == null ? null : definition.getInputSchema(),
                input,
                "task input");
    }

    public void validateTaskOutput(TaskDef definition, Map<String, Object> output) {
        validate(
                definition,
                definition == null ? null : definition.getOutputSchema(),
                output,
                "task output");
    }

    private void validate(
            Object definition, SchemaDef reference, Map<String, Object> payload, String direction) {
        boolean enforced =
                definition instanceof WorkflowDef
                        ? ((WorkflowDef) definition).isEnforceSchema()
                        : definition instanceof TaskDef && ((TaskDef) definition).isEnforceSchema();
        if (!enforced || reference == null) {
            return;
        }
        SchemaDef schema = schemaReferenceResolver.resolveReference(reference, true);
        try {
            var messages =
                    jsonSchemaValidator.validate(
                            objectMapper.writeValueAsString(schema.getData()),
                            payload == null ? Map.of() : payload);
            if (!messages.isEmpty()) {
                throw new IllegalArgumentException(
                        "Schema validation failed for "
                                + direction
                                + " using "
                                + schema.getName()
                                + ":"
                                + schema.getVersion()
                                + " - "
                                + messages.stream()
                                        .map(Object::toString)
                                        .collect(Collectors.joining("; ")));
            }
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Invalid JSON schema", e);
        }
    }
}
