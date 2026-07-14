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

import org.junit.Before;
import org.junit.Test;

import com.netflix.conductor.common.metadata.human.HumanTaskAssignee;
import com.netflix.conductor.common.metadata.human.HumanTaskAssignment;
import com.netflix.conductor.common.metadata.human.HumanTaskClaimRequest;
import com.netflix.conductor.common.metadata.human.HumanTaskExecution;
import com.netflix.conductor.common.metadata.human.HumanTaskSearchRequest;
import com.netflix.conductor.common.metadata.human.HumanTaskSearchResponse;
import com.netflix.conductor.common.metadata.human.SearchType;
import com.netflix.conductor.common.metadata.tasks.Task;
import com.netflix.conductor.service.HumanTaskService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class HumanTaskResourceTest {

    private HumanTaskService service;
    private HumanTaskResource resource;

    @Before
    public void setUp() {
        service = mock(HumanTaskService.class);
        resource = new HumanTaskResource(service);
    }

    @Test
    public void mapsGetSearchAndClaimBodies() {
        HumanTaskExecution execution = HumanTaskExecution.builder().taskId("task-1").build();
        Task conductorTask = new Task();
        conductorTask.setTaskId("task-1");
        HumanTaskSearchRequest search = new HumanTaskSearchRequest();
        search.setSearchType(SearchType.MY_TASKS);
        HumanTaskSearchResponse response =
                HumanTaskSearchResponse.builder().results(List.of(execution)).totalHits(1).build();
        HumanTaskAssignee claimant =
                HumanTaskAssignee.builder().userType("CONDUCTOR_USER").user("alice").build();
        HumanTaskClaimRequest claim =
                HumanTaskClaimRequest.builder()
                        .claimant(claimant)
                        .assignees(List.of(claimant))
                        .build();

        when(service.getTask("task-1", false)).thenReturn(execution);
        when(service.getConductorTask("task-1")).thenReturn(conductorTask);
        when(service.search(search)).thenReturn(response);
        when(service.claim("task-1", claim, false, true)).thenReturn(execution);

        assertThat(resource.getTask("task-1", false)).isSameAs(execution);
        assertThat(resource.getConductorTask("task-1")).isSameAs(conductorTask);
        assertThat(resource.search(search)).isSameAs(response);
        assertThat(resource.claim("task-1", claim, false, true)).isSameAs(execution);
        verify(service).search(search);
        verify(service).claim("task-1", claim, false, true);
    }

    @Test
    public void mapsNoBodyActionsAndExternalClaim() {
        Map<String, Object> output = Map.of("approved", true);
        List<HumanTaskAssignment> assignments = List.of(new HumanTaskAssignment());
        HumanTaskExecution execution = HumanTaskExecution.builder().taskId("task-1").build();
        when(service.claim(eq("task-1"), org.mockito.ArgumentMatchers.any(), eq(false), eq(false)))
                .thenReturn(execution);

        assertThat(resource.claimExternalUser("task-1", "external", false, false))
                .isSameAs(execution);
        resource.release("task-1");
        resource.reassign("task-1", assignments);
        resource.skip("task-1", "reason");
        resource.update("task-1", output, false);
        resource.updateByTaskRef("workflow-1", "approvalRef", 2, true, output);
        resource.delete("task-1");

        verify(service).release("task-1");
        verify(service).reassign("task-1", assignments);
        verify(service).skip("task-1", "reason");
        verify(service).update("task-1", output, false);
        verify(service).updateByWorkflowAndTaskRef("workflow-1", "approvalRef", 2, output, true);
        verify(service).delete("task-1");
    }
}
