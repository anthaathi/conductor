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
package com.netflix.conductor.core.execution;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.conductoross.conductor.common.JsonSchemaValidator;
import org.conductoross.conductor.core.schema.SchemaReferenceResolver;
import org.conductoross.conductor.core.schema.SchemaValidationService;
import org.junit.Before;
import org.junit.Test;

import com.netflix.conductor.common.metadata.SchemaDef;
import com.netflix.conductor.common.metadata.tasks.TaskDef;
import com.netflix.conductor.common.metadata.tasks.TaskResult;
import com.netflix.conductor.common.metadata.workflow.WorkflowDef;
import com.netflix.conductor.common.metadata.workflow.WorkflowTask;
import com.netflix.conductor.core.config.ConductorProperties;
import com.netflix.conductor.core.dal.ExecutionDAOFacade;
import com.netflix.conductor.core.exception.TerminateWorkflowException;
import com.netflix.conductor.core.execution.tasks.SystemTaskRegistry;
import com.netflix.conductor.core.listener.TaskStatusListener;
import com.netflix.conductor.core.listener.WorkflowStatusListener;
import com.netflix.conductor.core.metadata.MetadataMapperService;
import com.netflix.conductor.core.utils.IDGenerator;
import com.netflix.conductor.core.utils.ParametersUtils;
import com.netflix.conductor.dao.MetadataDAO;
import com.netflix.conductor.dao.QueueDAO;
import com.netflix.conductor.model.TaskModel;
import com.netflix.conductor.model.WorkflowModel;
import com.netflix.conductor.service.ExecutionLockService;

import com.fasterxml.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Focused boundary tests proving schema validation fires at the four enforcement points in {@link
 * WorkflowExecutorOps}: workflow start input (before persistence), task scheduling input (before
 * queueing), task update output (before completion persistence), and workflow completion output
 * (before COMPLETED). Uses a real {@link SchemaValidationService} so actual JSON-schema validation
 * runs.
 */
public class WorkflowExecutorOpsTest {

    private WorkflowExecutorOps executor;
    private ExecutionDAOFacade executionDAOFacade;
    private MetadataDAO metadataDAO;

    @Before
    public void init() {
        metadataDAO = mock(MetadataDAO.class);
        executionDAOFacade = mock(ExecutionDAOFacade.class);
        QueueDAO queueDAO = mock(QueueDAO.class);

        ObjectMapper objectMapper = new ObjectMapper();
        ParametersUtils parametersUtils = new ParametersUtils(objectMapper);
        IDGenerator idGenerator = new IDGenerator();

        SchemaReferenceResolver resolver = new SchemaReferenceResolver(metadataDAO);
        SchemaValidationService schemaValidationService =
                new SchemaValidationService(
                        objectMapper, new JsonSchemaValidator(objectMapper), resolver);
        MetadataMapperService metadataMapperService =
                new MetadataMapperService(metadataDAO, resolver);

        ConductorProperties properties = mock(ConductorProperties.class);
        when(properties.getActiveWorkerLastPollTimeout()).thenReturn(Duration.ofSeconds(100));

        executor =
                new WorkflowExecutorOps(
                        mock(DeciderService.class),
                        metadataDAO,
                        queueDAO,
                        metadataMapperService,
                        mock(WorkflowStatusListener.class),
                        mock(TaskStatusListener.class),
                        executionDAOFacade,
                        properties,
                        mock(ExecutionLockService.class),
                        mock(SystemTaskRegistry.class),
                        parametersUtils,
                        idGenerator,
                        Optional.empty(),
                        schemaValidationService);
    }

    /** Inline JSON schema requiring an "orderId" string; needs no registry lookup. */
    private SchemaDef inlineOrderSchema(String name) {
        return SchemaDef.builder()
                .name(name)
                .version(1)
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

    private TaskModel buildTaskWithDef(TaskDef taskDef) {
        WorkflowTask workflowTask = new WorkflowTask();
        workflowTask.setName(taskDef.getName());
        workflowTask.setTaskDefinition(taskDef);

        TaskModel task = new TaskModel();
        task.setTaskId("task-1");
        task.setTaskType("SIMPLE");
        task.setTaskDefName(taskDef.getName());
        task.setReferenceTaskName("order_ref");
        task.setWorkflowInstanceId("wf-1");
        task.setWorkflowTask(workflowTask);
        task.setStatus(TaskModel.Status.IN_PROGRESS);
        return task;
    }

    // ------------------------------------------------------------------
    // 1. Workflow start input: failure before workflow persistence
    // ------------------------------------------------------------------

    @Test
    public void workflowInputSchemaFailureFailsBeforePersistence() {
        WorkflowDef workflowDef = new WorkflowDef();
        workflowDef.setName("orders");
        workflowDef.setVersion(1);
        workflowDef.setEnforceSchema(true);
        workflowDef.setInputSchema(inlineOrderSchema("OrderInput"));

        StartWorkflowInput input = new StartWorkflowInput();
        input.setWorkflowDefinition(workflowDef);
        input.setName("orders");
        input.setVersion(1);
        input.setWorkflowId("wf-new");
        input.setWorkflowInput(new HashMap<>(Map.of("wrong", "x")));

        assertThatThrownBy(() -> executor.startWorkflow(input))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("workflow input")
                .hasMessageContaining("OrderInput:1");

        verify(executionDAOFacade, never()).createWorkflow(any());
    }

    @Test
    public void workflowInputSchemaRejectsExplicitEmptyMapBeforePersistence() {
        WorkflowDef workflowDef = new WorkflowDef();
        workflowDef.setName("orders");
        workflowDef.setVersion(1);
        workflowDef.setEnforceSchema(true);
        workflowDef.setInputSchema(inlineOrderSchema("OrderInput"));

        StartWorkflowInput input = new StartWorkflowInput();
        input.setWorkflowDefinition(workflowDef);
        input.setName("orders");
        input.setVersion(1);
        input.setWorkflowId("wf-empty");
        input.setWorkflowInput(new HashMap<>());

        assertThatThrownBy(() -> executor.startWorkflow(input))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("workflow input")
                .hasMessageContaining("OrderInput:1");

        verify(executionDAOFacade, never()).createWorkflow(any());
    }

    @Test
    public void externalWorkflowInputIsHydratedAndValidatedBeforePersistence() {
        WorkflowDef workflowDef = new WorkflowDef();
        workflowDef.setName("orders");
        workflowDef.setVersion(1);
        workflowDef.setEnforceSchema(true);
        workflowDef.setInputSchema(inlineOrderSchema("OrderInput"));

        StartWorkflowInput input = new StartWorkflowInput();
        input.setWorkflowDefinition(workflowDef);
        input.setName("orders");
        input.setVersion(1);
        input.setWorkflowId("wf-external");
        input.setExternalInputPayloadStoragePath("external/input.json");
        when(executionDAOFacade.downloadExternalPayload("external/input.json"))
                .thenReturn(new HashMap<>());

        assertThatThrownBy(() -> executor.startWorkflow(input))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("workflow input")
                .hasMessageContaining("OrderInput:1");

        verify(executionDAOFacade).downloadExternalPayload("external/input.json");
        verify(executionDAOFacade, never()).createWorkflow(any());
    }

    // ------------------------------------------------------------------
    // 2. Task scheduling input: failure before queueing/persistence
    // ------------------------------------------------------------------

    @Test
    public void taskInputSchemaFailureFailsWorkflowBeforeQueueing() {
        TaskDef taskDef = new TaskDef();
        taskDef.setName("orderTask");
        taskDef.setEnforceSchema(true);
        taskDef.setInputSchema(inlineOrderSchema("OrderInput"));

        TaskModel task = buildTaskWithDef(taskDef);
        task.setInputData(new HashMap<>(Map.of("wrong", "x")));

        WorkflowModel workflow = new WorkflowModel();
        workflow.setWorkflowId("wf-1");
        WorkflowDef workflowDef = new WorkflowDef();
        workflowDef.setName("wf");
        workflowDef.setVersion(1);
        workflow.setWorkflowDefinition(workflowDef);

        assertThatThrownBy(() -> executor.scheduleTask(workflow, List.of(task)))
                .isInstanceOf(TerminateWorkflowException.class)
                .hasMessageContaining("task input")
                .hasMessageContaining("OrderInput:1");

        // tasks must never be persisted/queued when input is invalid
        verify(executionDAOFacade, never()).createTasks(any());
    }

    // ------------------------------------------------------------------
    // 3. Task update output: failure before completion persistence
    // ------------------------------------------------------------------

    @Test
    public void taskOutputSchemaFailureDoesNotPersistInvalidOutput() {
        TaskDef taskDef = new TaskDef();
        taskDef.setName("orderTask");
        taskDef.setEnforceSchema(true);
        taskDef.setOutputSchema(inlineOrderSchema("OrderOutput"));

        TaskModel task = buildTaskWithDef(taskDef);

        WorkflowModel workflow = new WorkflowModel();
        workflow.setWorkflowId("wf-1");
        workflow.setStatus(WorkflowModel.Status.RUNNING);

        when(executionDAOFacade.getWorkflowModel("wf-1", false)).thenReturn(workflow);
        when(executionDAOFacade.getTaskModel("task-1")).thenReturn(task);

        TaskResult taskResult = new TaskResult();
        taskResult.setWorkflowInstanceId("wf-1");
        taskResult.setTaskId("task-1");
        taskResult.setStatus(TaskResult.Status.COMPLETED);
        taskResult.setOutputData(new HashMap<>(Map.of("wrong", "x")));

        assertThatThrownBy(() -> executor.updateTask(taskResult))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("task output")
                .hasMessageContaining("OrderOutput:1");

        // invalid output must not be persisted and task must not be marked complete
        verify(executionDAOFacade, never()).updateTask(any());
        assertThat(task.getOutputData()).doesNotContainKey("wrong");
    }

    // ------------------------------------------------------------------
    // 4. Workflow completion output: failure before COMPLETED
    // ------------------------------------------------------------------

    @Test
    public void workflowOutputSchemaFailureFailsBeforeCompletion() {
        WorkflowDef workflowDef = new WorkflowDef();
        workflowDef.setName("wf");
        workflowDef.setVersion(1);
        workflowDef.setEnforceSchema(true);
        workflowDef.setOutputSchema(inlineOrderSchema("OrderOutput"));

        WorkflowModel workflow = new WorkflowModel();
        workflow.setWorkflowId("wf-1");
        workflow.setStatus(WorkflowModel.Status.RUNNING);
        workflow.setWorkflowDefinition(workflowDef);
        workflow.setOutput(new HashMap<>(Map.of("wrong", "x")));

        // deciderService is a no-op mock, so the invalid output set above is what gets validated.
        assertThatThrownBy(() -> executor.completeWorkflow(workflow))
                .isInstanceOf(TerminateWorkflowException.class)
                .hasFieldOrPropertyWithValue("workflowStatus", WorkflowModel.Status.FAILED)
                .hasMessageContaining("workflow output")
                .hasMessageContaining("OrderOutput:1");

        // workflow must not be persisted as COMPLETED
        verify(executionDAOFacade, never()).updateWorkflow(any());
        assertThat(workflow.getStatus()).isNotEqualTo(WorkflowModel.Status.COMPLETED);
    }
}
