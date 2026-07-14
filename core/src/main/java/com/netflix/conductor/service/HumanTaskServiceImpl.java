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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.netflix.conductor.common.metadata.forms.FormDefinition;
import com.netflix.conductor.common.metadata.human.AssignmentCompletionStrategy;
import com.netflix.conductor.common.metadata.human.HumanTaskAssignee;
import com.netflix.conductor.common.metadata.human.HumanTaskAssignment;
import com.netflix.conductor.common.metadata.human.HumanTaskClaimRequest;
import com.netflix.conductor.common.metadata.human.HumanTaskDefinition;
import com.netflix.conductor.common.metadata.human.HumanTaskExecution;
import com.netflix.conductor.common.metadata.human.HumanTaskFormRef;
import com.netflix.conductor.common.metadata.human.HumanTaskSearchRequest;
import com.netflix.conductor.common.metadata.human.HumanTaskSearchResponse;
import com.netflix.conductor.common.metadata.human.HumanTaskState;
import com.netflix.conductor.common.metadata.human.HumanTaskTriggerPolicy;
import com.netflix.conductor.common.metadata.human.HumanTaskTriggerType;
import com.netflix.conductor.common.metadata.human.SearchType;
import com.netflix.conductor.common.metadata.tasks.Task;
import com.netflix.conductor.common.metadata.tasks.TaskResult;
import com.netflix.conductor.common.run.SearchResult;
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.core.exception.NotFoundException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import static com.netflix.conductor.common.metadata.tasks.TaskType.TASK_TYPE_HUMAN;

@Service
public class HumanTaskServiceImpl implements HumanTaskService {

    public static final String DEFINITION_KEY = "__humanTaskDefinition";
    public static final String PROCESS_CONTEXT_KEY = "__humanTaskProcessContext";
    private static final int SEARCH_FETCH_LIMIT = 10_000;
    private static final Set<HumanTaskState> TERMINAL_STATES =
            Set.of(HumanTaskState.COMPLETED, HumanTaskState.DELETED);
    private static final Pattern IN_EXPRESSION =
            Pattern.compile(
                    "^\\s*([A-Za-z0-9_.-]+)\\s+IN\\s*\\((.*)\\)\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern EQUALS_EXPRESSION =
            Pattern.compile("^\\s*([A-Za-z0-9_.-]+)\\s*=\\s*(.*?)\\s*$", Pattern.CASE_INSENSITIVE);

    private final ExecutionService executionService;
    private final TaskService taskService;
    private final WorkflowService workflowService;
    private final FormDefinitionService formDefinitionService;
    private final ObjectMapper objectMapper;

    public HumanTaskServiceImpl(
            ExecutionService executionService,
            TaskService taskService,
            WorkflowService workflowService,
            FormDefinitionService formDefinitionService,
            ObjectMapper objectMapper) {
        this.executionService = executionService;
        this.taskService = taskService;
        this.workflowService = workflowService;
        this.formDefinitionService = formDefinitionService;
        this.objectMapper = objectMapper;
    }

    @Override
    public synchronized HumanTaskExecution getTask(String taskId, boolean withForm) {
        Task task = requireHumanTask(taskId);
        ProcessContext context = initialize(task);
        advanceExpiredAssignment(task, context, System.currentTimeMillis());
        return toExecution(task, definition(task), context, withForm);
    }

    @Override
    public Task getConductorTask(String humanTaskId) {
        return requireHumanTask(humanTaskId);
    }

    @Override
    public HumanTaskSearchResponse search(HumanTaskSearchRequest request) {
        HumanTaskSearchRequest effective = request == null ? new HumanTaskSearchRequest() : request;
        int start = effective.getStart() == null ? 0 : Math.max(0, effective.getStart());
        int size = effective.getSize() == null ? 20 : Math.max(0, effective.getSize());
        SearchResult<Task> taskResult =
                executionService.getSearchTasksV2(
                        "taskType = " + TASK_TYPE_HUMAN,
                        effective.getFullTextQuery() == null ? "*" : effective.getFullTextQuery(),
                        0,
                        SEARCH_FETCH_LIMIT,
                        "updateTime:DESC");
        List<HumanTaskExecution> matches = new ArrayList<>();
        for (Task task : taskResult.getResults()) {
            if (!TASK_TYPE_HUMAN.equals(task.getTaskType())) continue;
            ProcessContext context = initialize(task);
            advanceExpiredAssignment(task, context, System.currentTimeMillis());
            HumanTaskExecution execution = toExecution(task, definition(task), context, false);
            if (matches(effective, execution)) matches.add(execution);
        }
        matches.sort(
                Comparator.comparing(
                        HumanTaskExecution::getUpdatedOn,
                        Comparator.nullsLast(Comparator.reverseOrder())));
        long total = matches.size();
        List<HumanTaskExecution> page =
                start >= matches.size()
                        ? List.of()
                        : new ArrayList<>(
                                matches.subList(start, Math.min(matches.size(), start + size)));
        return HumanTaskSearchResponse.builder()
                .totalHits(total)
                .results(page)
                .start(start)
                .pageSizeLimit(size)
                .build();
    }

    @Override
    public synchronized HumanTaskExecution claim(
            String taskId,
            HumanTaskClaimRequest request,
            boolean overrideAssignment,
            boolean withForm) {
        if (request == null || !validAssignee(request.getClaimant())) {
            throw new IllegalArgumentException("A concrete claimant is required");
        }
        Task task = requireHumanTask(taskId);
        ProcessContext context = initialize(task);
        advanceExpiredAssignment(task, context, System.currentTimeMillis());
        ensureNonTerminal(context);
        HumanTaskAssignee assignee = currentAssignee(definition(task), context);
        if (!overrideAssignment && assignee != null) {
            if (isGroup(assignee)) {
                if (!containsAssignee(request.getAssignees(), assignee)) {
                    throw new ConflictException("Claimant is not a member of the assigned group");
                }
            } else if (!assignee.equals(request.getClaimant())) {
                throw new ConflictException("Task is assigned to another user");
            }
        }
        context.claimant = request.getClaimant();
        context.state = HumanTaskState.IN_PROGRESS;
        touch(context, "CLAIM", null);
        persist(task, context);
        fire(definition(task), HumanTaskTriggerType.CLAIMANT_CHANGED);
        fire(definition(task), HumanTaskTriggerType.IN_PROGRESS);
        return toExecution(task, definition(task), context, withForm);
    }

    @Override
    public synchronized HumanTaskExecution release(String taskId) {
        Task task = requireHumanTask(taskId);
        ProcessContext context = initialize(task);
        ensureNonTerminal(context);
        context.claimant = null;
        context.state =
                currentAssignee(definition(task), context) == null
                        ? HumanTaskState.PENDING
                        : HumanTaskState.ASSIGNED;
        touch(context, "RELEASE", null);
        persist(task, context);
        fire(definition(task), HumanTaskTriggerType.CLAIMANT_CHANGED);
        return toExecution(task, definition(task), context, false);
    }

    @Override
    public synchronized void reassign(String taskId, List<HumanTaskAssignment> assignments) {
        Task task = requireHumanTask(taskId);
        ProcessContext context = initialize(task);
        ensureNonTerminal(context);
        if (context.claimant != null)
            throw new ConflictException("Claimed tasks cannot be reassigned");
        HumanTaskDefinition definition = definition(task);
        definition.setAssignments(assignments == null ? List.of() : new ArrayList<>(assignments));
        context.assigneeIndex = 0;
        context.skippedAssigneeIndexes.clear();
        context.assignmentsCompleted.clear();
        context.state =
                definition.getAssignments().isEmpty()
                        ? HumanTaskState.PENDING
                        : HumanTaskState.ASSIGNED;
        task.getInputData()
                .put(
                        DEFINITION_KEY,
                        objectMapper.convertValue(
                                definition, new TypeReference<Map<String, Object>>() {}));
        touch(context, "REASSIGN", null);
        persist(task, context);
        fire(definition, HumanTaskTriggerType.ASSIGNEE_CHANGED);
    }

    @Override
    public synchronized void skip(String taskId, String reason) {
        Task task = requireHumanTask(taskId);
        ProcessContext context = initialize(task);
        ensureNonTerminal(context);
        advanceAssignment(task, definition(task), context, false, reason);
    }

    @Override
    public synchronized void update(String taskId, Map<String, Object> output, boolean complete) {
        Task task = requireHumanTask(taskId);
        ProcessContext context = initialize(task);
        advanceExpiredAssignment(task, context, System.currentTimeMillis());
        ensureNonTerminal(context);
        if (context.claimant == null) {
            throw new ConflictException("Human task must be claimed before it can be updated");
        }
        if (output != null) task.getOutputData().putAll(output);
        if (complete) {
            context.state = HumanTaskState.COMPLETED;
            touch(context, "COMPLETE", null);
            task.getInputData().put(PROCESS_CONTEXT_KEY, context.toMap(objectMapper));
            executionService.updateTaskData(task);
            TaskResult result = new TaskResult(task);
            result.setStatus(TaskResult.Status.COMPLETED);
            result.setOutputData(task.getOutputData());
            taskService.updateTask(result);
            fire(definition(task), HumanTaskTriggerType.COMPLETED);
        } else {
            if (context.state == HumanTaskState.PENDING
                    || context.state == HumanTaskState.ASSIGNED) {
                context.state = HumanTaskState.IN_PROGRESS;
            }
            touch(context, "SAVE", null);
            persist(task, context);
        }
    }

    @Override
    public void updateByWorkflowAndTaskRef(
            String workflowId,
            String taskRefName,
            Integer iteration,
            Map<String, Object> output,
            boolean complete) {
        Task task = executionService.getPendingTaskForWorkflow(taskRefName, workflowId);
        if (task == null) {
            throw new NotFoundException(
                    "No pending task found for workflow %s and task ref %s",
                    workflowId, taskRefName);
        }
        update(task.getTaskId(), output, complete);
    }

    @Override
    public synchronized void delete(String taskId) {
        Task task = requireHumanTask(taskId);
        ProcessContext context = initialize(task);
        ensureNonTerminal(context);
        context.state = HumanTaskState.DELETED;
        touch(context, "DELETE", "Human task deleted");
        failTask(task, context, "Human task deleted");
    }

    @Override
    public List<String> getDisplayNames() {
        HumanTaskSearchRequest request = new HumanTaskSearchRequest();
        request.setSearchType(SearchType.ALL_TASKS);
        request.setSize(SEARCH_FETCH_LIMIT);
        return search(request).getResults().stream()
                .map(HumanTaskExecution::getDisplayName)
                .filter(name -> name != null && !name.isBlank())
                .distinct()
                .sorted()
                .collect(Collectors.toList());
    }

    private Task requireHumanTask(String taskId) {
        Task task = executionService.getTask(taskId);
        if (task == null) throw new NotFoundException("Human task not found: %s", taskId);
        if (!TASK_TYPE_HUMAN.equals(task.getTaskType())) {
            throw new IllegalArgumentException("Task is not a Human task: " + taskId);
        }
        if (task.getInputData() == null) task.setInputData(new HashMap<>());
        if (task.getOutputData() == null) task.setOutputData(new HashMap<>());
        return task;
    }

    private HumanTaskDefinition definition(Task task) {
        Object raw = task.getInputData().get(DEFINITION_KEY);
        return raw == null
                ? new HumanTaskDefinition()
                : objectMapper.convertValue(raw, HumanTaskDefinition.class);
    }

    private ProcessContext initialize(Task task) {
        Object raw = task.getInputData().get(PROCESS_CONTEXT_KEY);
        ProcessContext context =
                raw == null
                        ? new ProcessContext()
                        : objectMapper.convertValue(raw, ProcessContext.class);
        context.normalize();
        if (raw == null) {
            HumanTaskDefinition definition = definition(task);
            List<HumanTaskAssignment> assignments = assignments(definition);
            context.assigneeIndex = 0;
            if (assignments.isEmpty()) {
                context.state = HumanTaskState.PENDING;
            } else if (Boolean.TRUE.equals(definition.getAutoClaim())) {
                context.state = HumanTaskState.IN_PROGRESS;
                context.claimant = assignments.get(0).getAssignee();
            } else {
                context.state = HumanTaskState.ASSIGNED;
            }
            context.lastUpdated =
                    task.getStartTime() > 0 ? task.getStartTime() : System.currentTimeMillis();
            resolveForm(task, definition, context);
            task.getInputData()
                    .put(
                            DEFINITION_KEY,
                            objectMapper.convertValue(
                                    definition, new TypeReference<Map<String, Object>>() {}));
            touch(context, "INITIALIZE", null);
            persist(task, context);
            fire(
                    definition,
                    switch (context.state) {
                        case PENDING -> HumanTaskTriggerType.PENDING;
                        case ASSIGNED -> HumanTaskTriggerType.ASSIGNED;
                        default -> HumanTaskTriggerType.IN_PROGRESS;
                    });
        }
        return context;
    }

    private void resolveForm(Task task, HumanTaskDefinition definition, ProcessContext context) {
        HumanTaskFormRef ref = definition.getForm();
        if (ref == null) return;
        if (ref.getId() == null || ref.getId().isBlank()) {
            failTask(
                    task,
                    context,
                    "Form definition not found: " + ref.getId() + ":" + ref.getVersion());
            throw new NotFoundException(
                    "Form definition not found: %s:%s", ref.getId(), ref.getVersion());
        }
        FormDefinition form =
                formDefinitionService.find(ref.getId(), ref.getVersion()).orElse(null);
        if (form == null) {
            String reason = "Form definition not found: " + ref.getId() + ":" + ref.getVersion();
            failTask(task, context, reason);
            throw new NotFoundException(reason);
        }
        ref.setVersion(form.getVersion());
    }

    private HumanTaskExecution toExecution(
            Task task, HumanTaskDefinition definition, ProcessContext context, boolean withForm) {
        FormDefinition form = null;
        if (withForm && definition.getForm() != null) {
            HumanTaskFormRef ref = definition.getForm();
            form = formDefinitionService.get(ref.getId(), ref.getVersion());
        }
        return HumanTaskExecution.builder()
                .taskId(task.getTaskId())
                .workflowId(task.getWorkflowInstanceId())
                .workflowName(task.getWorkflowType())
                .taskRefName(task.getReferenceTaskName())
                .definitionName(task.getTaskDefName())
                .displayName(definition.getDisplayName())
                .state(context.state)
                .assignee(currentAssignee(definition, context))
                .claimant(context.claimant)
                .humanTaskDef(definition)
                .formDefinition(form)
                .input(task.getInputData())
                .output(task.getOutputData())
                .createdOn(task.getStartTime())
                .updatedOn(context.lastUpdated)
                .build();
    }

    private void persist(Task task, ProcessContext context) {
        task.getInputData().put(PROCESS_CONTEXT_KEY, context.toMap(objectMapper));
        task.setStatus(Task.Status.IN_PROGRESS);
        executionService.updateTaskData(task);
        TaskResult result = new TaskResult(task);
        result.setStatus(TaskResult.Status.IN_PROGRESS);
        result.setOutputData(task.getOutputData());
        taskService.updateTask(result);
    }

    private void failTask(Task task, ProcessContext context, String reason) {
        task.getInputData().put(PROCESS_CONTEXT_KEY, context.toMap(objectMapper));
        executionService.updateTaskData(task);
        TaskResult result = new TaskResult(task);
        result.setStatus(TaskResult.Status.FAILED);
        result.setReasonForIncompletion(reason);
        result.setOutputData(task.getOutputData());
        taskService.updateTask(result);
    }

    private void advanceExpiredAssignment(Task task, ProcessContext context, long now) {
        if (context.state != HumanTaskState.ASSIGNED) return;
        HumanTaskDefinition definition = definition(task);
        HumanTaskAssignment assignment = currentAssignment(definition, context);
        if (assignment == null || assignment.getSlaMinutes() <= 0) return;
        long base = context.lastUpdated > 0 ? context.lastUpdated : task.getStartTime();
        if (base + assignment.getSlaMinutes() * 60_000L <= now) {
            fire(definition, HumanTaskTriggerType.TIMED_OUT);
            advanceAssignment(task, definition, context, true, "Assignment SLA expired");
        }
    }

    private void advanceAssignment(
            Task task,
            HumanTaskDefinition definition,
            ProcessContext context,
            boolean timedOut,
            String reason) {
        List<HumanTaskAssignment> assignments = assignments(definition);
        if (context.assigneeIndex < assignments.size()) {
            context.skippedAssigneeIndexes.add(context.assigneeIndex);
        }
        context.assigneeIndex++;
        context.claimant = null;
        if (context.assigneeIndex < assignments.size()) {
            context.state = HumanTaskState.ASSIGNED;
            touch(context, timedOut ? "TIMEOUT" : "SKIP", reason);
            persist(task, context);
            fire(definition, HumanTaskTriggerType.ASSIGNEE_CHANGED);
            return;
        }
        AssignmentCompletionStrategy strategy =
                definition.getAssignmentCompletionStrategy() == null
                        ? AssignmentCompletionStrategy.LEAVE_OPEN
                        : definition.getAssignmentCompletionStrategy();
        if (strategy == AssignmentCompletionStrategy.TERMINATE) {
            context.state = HumanTaskState.DELETED;
            String failure =
                    "Task terminated as no more assignments pending and completion strategy is TERMINATE";
            touch(context, timedOut ? "TIMEOUT" : "SKIP", reason);
            failTask(task, context, failure);
        } else {
            context.state = HumanTaskState.PENDING;
            touch(context, timedOut ? "TIMEOUT" : "SKIP", reason);
            persist(task, context);
        }
    }

    private void fire(HumanTaskDefinition definition, HumanTaskTriggerType triggerType) {
        if (definition.getTaskTriggers() == null) return;
        for (HumanTaskTriggerPolicy policy : definition.getTaskTriggers()) {
            if (policy != null
                    && policy.getTriggerType() == triggerType
                    && policy.getStartWorkflowRequest() != null) {
                workflowService.startWorkflow(policy.getStartWorkflowRequest());
            }
        }
    }

    private boolean matches(HumanTaskSearchRequest request, HumanTaskExecution execution) {
        boolean myTasks = request.getSearchType() == SearchType.MY_TASKS;
        if (myTasks && !matchesMyTasks(request, execution)) return false;
        if (!containsOrEmpty(request.getStates(), execution.getState())) return false;
        if (!myTasks && !containsOrEmpty(request.getAssignees(), execution.getAssignee()))
            return false;
        if (!myTasks && !containsOrEmpty(request.getClaimants(), execution.getClaimant()))
            return false;
        if (!containsOrEmpty(request.getDefinitionNames(), execution.getDefinitionName()))
            return false;
        if (!containsOrEmpty(request.getDisplayNames(), execution.getDisplayName())) return false;
        if (!containsOrEmpty(request.getTaskRefNames(), execution.getTaskRefName())) return false;
        if (!containsOrEmpty(request.getWorkflowIds(), execution.getWorkflowId())) return false;
        if (!containsOrEmpty(request.getWorkflowNames(), execution.getWorkflowName())) return false;
        if (request.getUpdateStartTime() != null
                && value(execution.getUpdatedOn()) < request.getUpdateStartTime()) return false;
        if (request.getUpdateEndTime() != null
                && value(execution.getUpdatedOn()) > request.getUpdateEndTime()) return false;
        if (!queryMatches(request.getTaskInputQuery(), execution.getInput())) return false;
        if (!queryMatches(request.getTaskOutputQuery(), execution.getOutput())) return false;
        return fullTextMatches(request.getFullTextQuery(), execution);
    }

    private boolean matchesMyTasks(HumanTaskSearchRequest request, HumanTaskExecution execution) {
        boolean open = execution.getAssignee() == null && execution.getClaimant() == null;
        boolean assigned = containsAssignee(request.getAssignees(), execution.getAssignee());
        boolean claimed = containsAssignee(request.getClaimants(), execution.getClaimant());
        return open || assigned || claimed;
    }

    private boolean fullTextMatches(String query, HumanTaskExecution execution) {
        if (query == null || query.isBlank() || "*".equals(query)) return true;
        try {
            return wildcardMatch(objectMapper.writeValueAsString(execution), query);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Unable to evaluate full text query", e);
        }
    }

    private boolean queryMatches(String query, Map<String, Object> values) {
        if (query == null || query.isBlank() || "*".equals(query)) return true;
        String[] orParts = query.split("(?i)\\s+OR\\s+");
        for (String orPart : orParts) {
            boolean all = true;
            for (String andPart : orPart.split("(?i)\\s+AND\\s+")) {
                if (!expressionMatches(andPart, values == null ? Map.of() : values)) {
                    all = false;
                    break;
                }
            }
            if (all) return true;
        }
        return false;
    }

    private boolean expressionMatches(String expression, Map<String, Object> values) {
        Matcher in = IN_EXPRESSION.matcher(expression);
        if (in.matches()) {
            Object actual = topLevel(values, in.group(1));
            for (String expected : in.group(2).split(",")) {
                if (wildcardMatch(String.valueOf(actual), stripQuotes(expected.trim())))
                    return true;
            }
            return false;
        }
        Matcher equals = EQUALS_EXPRESSION.matcher(expression);
        if (!equals.matches())
            throw new IllegalArgumentException("Unsupported task query: " + expression);
        Object actual = topLevel(values, equals.group(1));
        return wildcardMatch(String.valueOf(actual), stripQuotes(equals.group(2)));
    }

    private Object topLevel(Map<String, Object> values, String field) {
        return values.get(
                field.contains(".") ? field.substring(field.lastIndexOf('.') + 1) : field);
    }

    private boolean wildcardMatch(String actual, String expected) {
        String regex = Pattern.quote(expected).replace("*", "\\E.*\\Q");
        return actual != null && actual.matches("(?is)" + regex);
    }

    private String stripQuotes(String value) {
        if (value.length() >= 2
                && ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'")))) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    private <T> boolean containsOrEmpty(List<T> filters, T value) {
        return filters == null || filters.isEmpty() || (value != null && filters.contains(value));
    }

    private boolean containsAssignee(List<HumanTaskAssignee> candidates, HumanTaskAssignee value) {
        return value != null && candidates != null && candidates.contains(value);
    }

    private boolean validAssignee(HumanTaskAssignee assignee) {
        if (assignee == null || assignee.getUser() == null || assignee.getUser().isBlank())
            return false;
        return Set.of("EXTERNAL_USER", "EXTERNAL_GROUP", "CONDUCTOR_USER", "CONDUCTOR_GROUP")
                .contains(assignee.getUserType());
    }

    private boolean isGroup(HumanTaskAssignee assignee) {
        return assignee.getUserType() != null && assignee.getUserType().endsWith("_GROUP");
    }

    private HumanTaskAssignment currentAssignment(
            HumanTaskDefinition definition, ProcessContext context) {
        List<HumanTaskAssignment> assignments = assignments(definition);
        return context.assigneeIndex >= 0 && context.assigneeIndex < assignments.size()
                ? assignments.get(context.assigneeIndex)
                : null;
    }

    private HumanTaskAssignee currentAssignee(
            HumanTaskDefinition definition, ProcessContext context) {
        HumanTaskAssignment assignment = currentAssignment(definition, context);
        return assignment == null ? null : assignment.getAssignee();
    }

    private List<HumanTaskAssignment> assignments(HumanTaskDefinition definition) {
        return definition.getAssignments() == null ? List.of() : definition.getAssignments();
    }

    private void ensureNonTerminal(ProcessContext context) {
        if (TERMINAL_STATES.contains(context.state)) {
            throw new ConflictException("Human task is already terminal: " + context.state);
        }
    }

    private long value(Long value) {
        return value == null ? 0 : value;
    }

    private void touch(ProcessContext context, String action, String reason) {
        context.lastUpdated = System.currentTimeMillis();
        Map<String, Object> log = new LinkedHashMap<>();
        log.put("action", action);
        log.put("timestamp", context.lastUpdated);
        if (reason != null && !reason.isBlank()) log.put("reason", reason);
        context.humanTaskActionLogs.add(log);
    }

    public static class ProcessContext {
        public HumanTaskState state;
        public long lastUpdated;
        public int assigneeIndex;
        public HumanTaskAssignee claimant;
        public List<Map<String, Object>> humanTaskActionLogs = new ArrayList<>();
        public Set<Integer> assignmentsCompleted = new HashSet<>();
        public Set<Integer> skippedAssigneeIndexes = new HashSet<>();

        public ProcessContext() {}

        void normalize() {
            if (state == null) state = HumanTaskState.PENDING;
            if (humanTaskActionLogs == null) humanTaskActionLogs = new ArrayList<>();
            if (assignmentsCompleted == null) assignmentsCompleted = new HashSet<>();
            if (skippedAssigneeIndexes == null) skippedAssigneeIndexes = new HashSet<>();
        }

        Map<String, Object> toMap(ObjectMapper mapper) {
            return mapper.convertValue(this, new TypeReference<Map<String, Object>>() {});
        }
    }
}
