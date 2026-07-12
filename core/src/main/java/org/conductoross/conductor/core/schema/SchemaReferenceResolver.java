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

import org.springframework.stereotype.Component;

import com.netflix.conductor.common.metadata.SchemaDef;
import com.netflix.conductor.common.metadata.tasks.TaskDef;
import com.netflix.conductor.common.metadata.workflow.WorkflowDef;
import com.netflix.conductor.core.exception.NotFoundException;
import com.netflix.conductor.dao.MetadataDAO;

@Component
public class SchemaReferenceResolver {

    private final MetadataDAO metadataDAO;

    public SchemaReferenceResolver(MetadataDAO metadataDAO) {
        this.metadataDAO = metadataDAO;
    }

    public SchemaDef resolveReference(SchemaDef reference, boolean requireData) {
        if (reference == null) {
            return null;
        }
        SchemaDef resolved = reference;
        if (reference.getData() != null) {
            if (reference.getVersion() <= 0) {
                reference.setVersion(1);
            }
        } else {
            if (reference.getName() == null || reference.getName().isBlank()) {
                throw new IllegalArgumentException("Schema name cannot be null or empty");
            }
            Integer requestedVersion = reference.getVersion() <= 0 ? null : reference.getVersion();
            resolved =
                    metadataDAO
                            .getSchema(reference.getName(), requestedVersion)
                            .orElseThrow(
                                    () ->
                                            new NotFoundException(
                                                    "No such schema found by name: %s, version: %s",
                                                    reference.getName(),
                                                    requestedVersion == null
                                                            ? "latest"
                                                            : requestedVersion));
        }
        if (requireData
                && (resolved.getType() != SchemaDef.Type.JSON || resolved.getData() == null)) {
            throw new IllegalArgumentException(
                    String.format(
                            "Schema %s version %d cannot be enforced because OSS runtime validation supports JSON schemas with inline data only",
                            resolved.getName(), resolved.getVersion()));
        }
        return resolved;
    }

    public void resolveWorkflowSchemas(WorkflowDef workflowDef) {
        workflowDef.setInputSchema(
                resolveReference(workflowDef.getInputSchema(), workflowDef.isEnforceSchema()));
        workflowDef.setOutputSchema(
                resolveReference(workflowDef.getOutputSchema(), workflowDef.isEnforceSchema()));
    }

    public void resolveTaskSchemas(TaskDef taskDef) {
        taskDef.setInputSchema(
                resolveReference(taskDef.getInputSchema(), taskDef.isEnforceSchema()));
        taskDef.setOutputSchema(
                resolveReference(taskDef.getOutputSchema(), taskDef.isEnforceSchema()));
    }
}
