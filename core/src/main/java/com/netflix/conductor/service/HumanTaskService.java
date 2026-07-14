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

import java.util.List;
import java.util.Map;

import com.netflix.conductor.common.metadata.human.HumanTaskAssignment;
import com.netflix.conductor.common.metadata.human.HumanTaskClaimRequest;
import com.netflix.conductor.common.metadata.human.HumanTaskExecution;
import com.netflix.conductor.common.metadata.human.HumanTaskSearchRequest;
import com.netflix.conductor.common.metadata.human.HumanTaskSearchResponse;
import com.netflix.conductor.common.metadata.tasks.Task;

public interface HumanTaskService {
    HumanTaskExecution getTask(String taskId, boolean withForm);

    Task getConductorTask(String humanTaskId);

    HumanTaskSearchResponse search(HumanTaskSearchRequest request);

    HumanTaskExecution claim(
            String taskId,
            HumanTaskClaimRequest request,
            boolean overrideAssignment,
            boolean withForm);

    HumanTaskExecution release(String taskId);

    void reassign(String taskId, List<HumanTaskAssignment> assignments);

    void skip(String taskId, String reason);

    void update(String taskId, Map<String, Object> output, boolean complete);

    void updateByWorkflowAndTaskRef(
            String workflowId,
            String taskRefName,
            Integer iteration,
            Map<String, Object> output,
            boolean complete);

    void delete(String taskId);

    List<String> getDisplayNames();
}
