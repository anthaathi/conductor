/*
 * Copyright 2022 Conductor Authors.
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
package com.netflix.conductor.core.execution.mapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.netflix.conductor.common.metadata.forms.FormDefinition;
import com.netflix.conductor.common.metadata.human.HumanTaskAssignment;
import com.netflix.conductor.common.metadata.human.HumanTaskDefinition;
import com.netflix.conductor.common.metadata.human.HumanTaskState;
import com.netflix.conductor.common.metadata.tasks.TaskType;
import com.netflix.conductor.common.metadata.workflow.WorkflowTask;
import com.netflix.conductor.core.execution.tasks.Human;
import com.netflix.conductor.core.utils.ParametersUtils;
import com.netflix.conductor.model.TaskModel;
import com.netflix.conductor.model.WorkflowModel;
import com.netflix.conductor.service.FormDefinitionService;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import static com.netflix.conductor.common.metadata.tasks.TaskType.TASK_TYPE_HUMAN;

/**
 * An implementation of {@link TaskMapper} to map a {@link WorkflowTask} of type {@link
 * TaskType#HUMAN} to a {@link TaskModel} of type {@link Human} with {@link
 * TaskModel.Status#IN_PROGRESS}
 */
@Component
public class HumanTaskMapper implements TaskMapper {

    public static final Logger LOGGER = LoggerFactory.getLogger(HumanTaskMapper.class);

    private final ParametersUtils parametersUtils;
    private final FormDefinitionService formDefinitionService;
    private final ObjectMapper objectMapper;

    public HumanTaskMapper(ParametersUtils parametersUtils) {
        this(parametersUtils, null, null);
    }

    @Autowired
    public HumanTaskMapper(
            ParametersUtils parametersUtils,
            FormDefinitionService formDefinitionService,
            ObjectMapper objectMapper) {
        this.parametersUtils = parametersUtils;
        this.formDefinitionService = formDefinitionService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String getTaskType() {
        return TaskType.HUMAN.name();
    }

    @Override
    public List<TaskModel> getMappedTasks(TaskMapperContext taskMapperContext) {
        LOGGER.debug("TaskMapperContext {} in HumanTaskMapper", taskMapperContext);

        WorkflowModel workflowModel = taskMapperContext.getWorkflowModel();
        String taskId = taskMapperContext.getTaskId();
        Map<String, Object> humanTaskInput =
                parametersUtils.getTaskInputV2(
                        taskMapperContext.getWorkflowTask().getInputParameters(),
                        workflowModel,
                        taskId,
                        null);

        TaskModel humanTask = taskMapperContext.createTaskModel();
        humanTask.setTaskType(TASK_TYPE_HUMAN);
        humanTask.setInputData(humanTaskInput);
        humanTask.setStartTime(System.currentTimeMillis());
        humanTask.setStatus(TaskModel.Status.IN_PROGRESS);
        initializeHumanTask(humanTask, humanTaskInput);
        return List.of(humanTask);
    }

    private void initializeHumanTask(TaskModel task, Map<String, Object> input) {
        if (objectMapper == null) {
            return;
        }
        HumanTaskDefinition definition =
                objectMapper.convertValue(
                        input.get("__humanTaskDefinition"), HumanTaskDefinition.class);
        if (definition == null) {
            definition = new HumanTaskDefinition();
        }
        if (definition.getForm() != null) {
            String id = definition.getForm().getId();
            Integer version = definition.getForm().getVersion();
            Optional<FormDefinition> form =
                    id == null || formDefinitionService == null
                            ? Optional.empty()
                            : formDefinitionService.find(id, version);
            if (form.isEmpty()) {
                task.setStatus(TaskModel.Status.FAILED);
                task.setReasonForIncompletion("Form definition not found: " + id + ":" + version);
                return;
            }
            definition.getForm().setVersion(form.get().getVersion());
        }

        List<HumanTaskAssignment> assignments =
                definition.getAssignments() == null ? List.of() : definition.getAssignments();
        HumanTaskState state =
                assignments.isEmpty()
                        ? HumanTaskState.PENDING
                        : Boolean.TRUE.equals(definition.getAutoClaim())
                                ? HumanTaskState.IN_PROGRESS
                                : HumanTaskState.ASSIGNED;
        Map<String, Object> context = new HashMap<>();
        context.put("state", state);
        context.put("lastUpdated", task.getStartTime());
        context.put("assigneeIndex", 0);
        context.put(
                "claimant",
                Boolean.TRUE.equals(definition.getAutoClaim()) && !assignments.isEmpty()
                        ? assignments.get(0).getAssignee()
                        : null);
        context.put("humanTaskActionLogs", new ArrayList<>());
        context.put("assignmentsCompleted", new HashSet<>());
        context.put("skippedAssigneeIndexes", new HashSet<>());
        input.put(
                "__humanTaskDefinition",
                objectMapper.convertValue(definition, new TypeReference<Map<String, Object>>() {}));
        input.put("__humanTaskProcessContext", context);
    }
}
