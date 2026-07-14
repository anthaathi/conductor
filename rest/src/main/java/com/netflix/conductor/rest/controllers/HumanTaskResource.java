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
package com.netflix.conductor.rest.controllers;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.netflix.conductor.common.metadata.human.HumanTaskAssignee;
import com.netflix.conductor.common.metadata.human.HumanTaskAssignment;
import com.netflix.conductor.common.metadata.human.HumanTaskClaimRequest;
import com.netflix.conductor.common.metadata.human.HumanTaskExecution;
import com.netflix.conductor.common.metadata.human.HumanTaskSearchRequest;
import com.netflix.conductor.common.metadata.human.HumanTaskSearchResponse;
import com.netflix.conductor.common.metadata.tasks.Task;
import com.netflix.conductor.rest.config.RequestMappingConstants;
import com.netflix.conductor.service.HumanTaskService;

import io.swagger.v3.oas.annotations.Operation;

@RestController
@RequestMapping(RequestMappingConstants.HUMAN)
public class HumanTaskResource {

    private final HumanTaskService humanTaskService;

    public HumanTaskResource(HumanTaskService humanTaskService) {
        this.humanTaskService = humanTaskService;
    }

    @GetMapping("/tasks/{taskId}")
    @Operation(summary = "Get a Human task execution")
    public HumanTaskExecution getTask(
            @PathVariable("taskId") String taskId,
            @RequestParam(value = "withForm", defaultValue = "false") boolean withForm) {
        return humanTaskService.getTask(taskId, withForm);
    }

    @GetMapping("/tasks/{taskId}/conductorTask")
    @Operation(summary = "Get the underlying Conductor task")
    public Task getConductorTask(@PathVariable("taskId") String taskId) {
        return humanTaskService.getConductorTask(taskId);
    }

    @PostMapping("/tasks/search")
    @Operation(summary = "Search Human tasks")
    public HumanTaskSearchResponse search(@RequestBody HumanTaskSearchRequest request) {
        return humanTaskService.search(request);
    }

    @PostMapping("/tasks/{taskId}/claim")
    @Operation(summary = "Claim a Human task")
    public HumanTaskExecution claim(
            @PathVariable("taskId") String taskId,
            @RequestBody HumanTaskClaimRequest request,
            @RequestParam(value = "overrideAssignment", defaultValue = "false")
                    boolean overrideAssignment,
            @RequestParam(value = "withForm", defaultValue = "false") boolean withForm) {
        return humanTaskService.claim(taskId, request, overrideAssignment, withForm);
    }

    @PostMapping("/tasks/{taskId}/externalUser/{userId}")
    @Operation(summary = "Claim a Human task as an external user")
    public HumanTaskExecution claimExternalUser(
            @PathVariable("taskId") String taskId,
            @PathVariable("userId") String userId,
            @RequestParam(value = "overrideAssignment", defaultValue = "false")
                    boolean overrideAssignment,
            @RequestParam(value = "withForm", defaultValue = "false") boolean withForm) {
        HumanTaskAssignee claimant =
                HumanTaskAssignee.builder().userType("EXTERNAL_USER").user(userId).build();
        return humanTaskService.claim(
                taskId,
                HumanTaskClaimRequest.builder()
                        .claimant(claimant)
                        .assignees(List.of(claimant))
                        .build(),
                overrideAssignment,
                withForm);
    }

    @PostMapping("/tasks/{taskId}/release")
    @Operation(summary = "Release a claimed Human task")
    public void release(@PathVariable("taskId") String taskId) {
        humanTaskService.release(taskId);
    }

    @PostMapping("/tasks/{taskId}/reassign")
    @Operation(summary = "Replace Human task assignments")
    public void reassign(
            @PathVariable("taskId") String taskId,
            @RequestBody List<HumanTaskAssignment> assignments) {
        humanTaskService.reassign(taskId, assignments);
    }

    @PostMapping("/tasks/{taskId}/skip")
    @Operation(summary = "Skip the current Human task assignment")
    public void skip(
            @PathVariable("taskId") String taskId,
            @RequestParam(value = "reason", required = false) String reason) {
        humanTaskService.skip(taskId, reason);
    }

    @PostMapping("/tasks/{taskId}/update")
    @Operation(summary = "Save or complete a Human task")
    public void update(
            @PathVariable("taskId") String taskId,
            @RequestBody Map<String, Object> output,
            @RequestParam(value = "complete", defaultValue = "false") boolean complete) {
        humanTaskService.update(taskId, output, complete);
    }

    @PostMapping("/tasks/update/taskRef")
    @Operation(summary = "Save or complete a Human task by workflow and task reference")
    public void updateByTaskRef(
            @RequestParam("workflowId") String workflowId,
            @RequestParam("taskRefName") String taskRefName,
            @RequestParam(value = "iteration", required = false) Integer iteration,
            @RequestParam(value = "complete", defaultValue = "false") boolean complete,
            @RequestBody Map<String, Object> output) {
        humanTaskService.updateByWorkflowAndTaskRef(
                workflowId, taskRefName, iteration, output, complete);
    }

    @DeleteMapping("/tasks/{taskId}")
    @Operation(summary = "Delete a Human task")
    public void delete(@PathVariable("taskId") String taskId) {
        humanTaskService.delete(taskId);
    }

    @GetMapping("/tasks/displayNames")
    @Operation(summary = "List Human task display names")
    public List<String> getDisplayNames() {
        return humanTaskService.getDisplayNames();
    }
}
