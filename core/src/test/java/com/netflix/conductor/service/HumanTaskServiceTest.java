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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.netflix.conductor.common.config.ObjectMapperProvider;
import com.netflix.conductor.common.metadata.forms.FormDefinition;
import com.netflix.conductor.common.metadata.human.AssignmentCompletionStrategy;
import com.netflix.conductor.common.metadata.human.HumanTaskAssignee;
import com.netflix.conductor.common.metadata.human.HumanTaskClaimRequest;
import com.netflix.conductor.common.metadata.human.HumanTaskExecution;
import com.netflix.conductor.common.metadata.human.HumanTaskSearchRequest;
import com.netflix.conductor.common.metadata.human.HumanTaskSearchResponse;
import com.netflix.conductor.common.metadata.human.HumanTaskState;
import com.netflix.conductor.common.metadata.human.SearchType;
import com.netflix.conductor.common.metadata.tasks.Task;
import com.netflix.conductor.common.metadata.tasks.TaskResult;
import com.netflix.conductor.common.run.SearchResult;
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.core.exception.NotFoundException;

import com.fasterxml.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HumanTaskServiceTest {

    private final ExecutionService executionService = mock(ExecutionService.class);
    private final TaskService taskService = mock(TaskService.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);
    private final FormDefinitionService formService = mock(FormDefinitionService.class);
    private final ObjectMapper objectMapper = new ObjectMapperProvider().getObjectMapper();
    private final HumanTaskService service =
            new HumanTaskServiceImpl(
                    executionService, taskService, workflowService, formService, objectMapper);

    @BeforeEach
    void resetMocks() {
        reset(executionService, taskService, workflowService, formService);
    }

    @Test
    void userAssignmentCanBeClaimedAndReleased() {
        HumanTaskAssignee user = assignee("CONDUCTOR_USER", "alice");
        Task task = task("user-task", assignment(user, 0), false, null);
        when(executionService.getTask(task.getTaskId())).thenReturn(task);

        HumanTaskExecution claimed =
                service.claim(
                        task.getTaskId(),
                        HumanTaskClaimRequest.builder()
                                .claimant(user)
                                .assignees(List.of(user))
                                .build(),
                        false,
                        false);
        assertEquals(HumanTaskState.IN_PROGRESS, claimed.getState());
        assertEquals(user, claimed.getClaimant());

        HumanTaskExecution released = service.release(task.getTaskId());
        assertEquals(HumanTaskState.ASSIGNED, released.getState());
        assertNull(released.getClaimant());
        assertThrows(
                ConflictException.class,
                () ->
                        service.claim(
                                task.getTaskId(),
                                HumanTaskClaimRequest.builder()
                                        .claimant(assignee("CONDUCTOR_USER", "bob"))
                                        .build(),
                                false,
                                false));
    }

    @Test
    void groupAndOpenTasksAppearInMyTasksAndAllTasks() {
        HumanTaskAssignee group = assignee("CONDUCTOR_GROUP", "reviewers");
        HumanTaskAssignee user = assignee("CONDUCTOR_USER", "alice");
        Task assigned = task("assigned", assignment(group, 0), false, null);
        Task open = task("open", List.of(), false, null);
        when(executionService.getSearchTasksV2(
                        anyString(), anyString(), anyInt(), anyInt(), anyString()))
                .thenReturn(new SearchResult<>(2, List.of(assigned, open)));

        HumanTaskSearchRequest mine = new HumanTaskSearchRequest();
        mine.setSearchType(SearchType.MY_TASKS);
        mine.setAssignees(List.of(user, group));
        mine.setClaimants(List.of(user));
        mine.setSize(10);
        HumanTaskSearchResponse result = service.search(mine);
        assertEquals(2, result.getTotalHits());
        assertEquals(2, result.getHits().size());

        HumanTaskSearchRequest all = new HumanTaskSearchRequest();
        all.setSearchType(SearchType.ALL_TASKS);
        all.setStates(List.of(HumanTaskState.ASSIGNED));
        all.setSize(10);
        assertEquals(1, service.search(all).getTotalHits());
    }

    @Test
    void unclaimedTaskCannotBeSavedOrCompleted() {
        Task task = task("unclaimed", List.of(), false, null);
        when(executionService.getTask(task.getTaskId())).thenReturn(task);

        ConflictException saveError =
                assertThrows(
                        ConflictException.class,
                        () -> service.update(task.getTaskId(), Map.of("approved", true), false));
        assertEquals("Human task must be claimed before it can be updated", saveError.getMessage());
        ConflictException completeError =
                assertThrows(
                        ConflictException.class,
                        () -> service.update(task.getTaskId(), Map.of("approved", true), true));
        assertEquals(
                "Human task must be claimed before it can be updated", completeError.getMessage());
        assertTrue(task.getOutputData().isEmpty());
    }

    @Test
    void claimedTaskAllowsDraftAndCompletionWithArbitraryOutput() {
        HumanTaskAssignee user = assignee("CONDUCTOR_USER", "alice");
        Task task = task("no-form", List.of(), false, null);
        when(executionService.getTask(task.getTaskId())).thenReturn(task);
        service.claim(
                task.getTaskId(),
                HumanTaskClaimRequest.builder().claimant(user).build(),
                false,
                false);

        reset(taskService);
        service.update(task.getTaskId(), Map.of("approved", true), false);
        ArgumentCaptor<TaskResult> draft = ArgumentCaptor.forClass(TaskResult.class);
        verify(taskService).updateTask(draft.capture());
        assertEquals(TaskResult.Status.IN_PROGRESS, draft.getValue().getStatus());
        assertEquals(true, draft.getValue().getOutputData().get("approved"));

        reset(taskService);
        service.update(task.getTaskId(), Map.of("comments", "LGTM"), true);
        ArgumentCaptor<TaskResult> complete = ArgumentCaptor.forClass(TaskResult.class);
        verify(taskService).updateTask(complete.capture());
        assertEquals(TaskResult.Status.COMPLETED, complete.getValue().getStatus());
        assertEquals("LGTM", complete.getValue().getOutputData().get("comments"));
    }

    @Test
    void formIsResolvedAndMissingFormFailsTask() {
        FormDefinition form = new FormDefinition();
        form.setId("approval");
        form.setVersion(2);
        form.setSchema(Map.of("components", List.of()));
        when(formService.find("approval", null)).thenReturn(Optional.of(form));
        when(formService.get("approval", 2)).thenReturn(form);
        Task task = task("with-form", List.of(), false, Map.of("id", "approval"));
        when(executionService.getTask(task.getTaskId())).thenReturn(task);
        HumanTaskExecution execution = service.getTask(task.getTaskId(), true);
        assertEquals(2, execution.getHumanTaskDef().getForm().getVersion());
        assertEquals(form, execution.getFormDefinition());

        reset(taskService, formService);
        Task missing =
                task("missing-form", List.of(), false, Map.of("id", "missing", "version", 1));
        when(executionService.getTask(missing.getTaskId())).thenReturn(missing);
        when(formService.find("missing", 1)).thenReturn(Optional.empty());
        NotFoundException error =
                assertThrows(
                        NotFoundException.class, () -> service.getTask(missing.getTaskId(), true));
        assertEquals("Form definition not found: missing:1", error.getMessage());
        ArgumentCaptor<TaskResult> failure = ArgumentCaptor.forClass(TaskResult.class);
        verify(taskService).updateTask(failure.capture());
        assertEquals(TaskResult.Status.FAILED, failure.getValue().getStatus());
        assertEquals(
                "Form definition not found: missing:1",
                failure.getValue().getReasonForIncompletion());
    }

    @Test
    void skipHonorsLeaveOpenTerminateAndSla() {
        Task leaveOpen =
                task("leave-open", assignment(assignee("CONDUCTOR_USER", "alice"), 0), false, null);
        when(executionService.getTask(leaveOpen.getTaskId())).thenReturn(leaveOpen);
        service.skip(leaveOpen.getTaskId(), "not available");
        assertEquals(
                HumanTaskState.PENDING, service.getTask(leaveOpen.getTaskId(), false).getState());

        Task terminate =
                task("terminate", assignment(assignee("CONDUCTOR_USER", "alice"), 0), true, null);
        when(executionService.getTask(terminate.getTaskId())).thenReturn(terminate);
        service.skip(terminate.getTaskId(), null);
        ArgumentCaptor<TaskResult> result = ArgumentCaptor.forClass(TaskResult.class);
        verify(taskService, org.mockito.Mockito.atLeastOnce()).updateTask(result.capture());
        assertTrue(
                result.getAllValues().stream()
                        .anyMatch(value -> value.getStatus() == TaskResult.Status.FAILED));
    }

    private Task task(
            String id,
            List<Map<String, Object>> assignments,
            boolean terminate,
            Map<String, Object> form) {
        Task task = new Task();
        task.setTaskId(id);
        task.setTaskType("HUMAN");
        task.setTaskDefName("human-definition");
        task.setReferenceTaskName("approvalRef");
        task.setWorkflowInstanceId("workflow-1");
        task.setWorkflowType("approval-workflow");
        task.setStartTime(System.currentTimeMillis());
        task.setStatus(Task.Status.IN_PROGRESS);
        task.setOutputData(new HashMap<>());
        Map<String, Object> definition = new HashMap<>();
        definition.put("displayName", "Approval");
        definition.put("assignments", assignments);
        definition.put(
                "assignmentCompletionStrategy",
                terminate
                        ? AssignmentCompletionStrategy.TERMINATE.name()
                        : AssignmentCompletionStrategy.LEAVE_OPEN.name());
        if (form != null) definition.put("form", form);
        task.setInputData(new HashMap<>(Map.of("__humanTaskDefinition", definition)));
        return task;
    }

    private List<Map<String, Object>> assignment(HumanTaskAssignee assignee, int slaMinutes) {
        return List.of(
                Map.of(
                        "assignee",
                        Map.of("userType", assignee.getUserType(), "user", assignee.getUser()),
                        "slaMinutes",
                        slaMinutes));
    }

    private HumanTaskAssignee assignee(String type, String user) {
        return HumanTaskAssignee.builder().userType(type).user(user).build();
    }
}
