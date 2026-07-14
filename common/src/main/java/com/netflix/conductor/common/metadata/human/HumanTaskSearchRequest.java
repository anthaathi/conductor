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
package com.netflix.conductor.common.metadata.human;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HumanTaskSearchRequest {
    private SearchType searchType;
    private Integer start;
    private Integer size;
    private List<HumanTaskAssignee> assignees;
    private List<HumanTaskAssignee> claimants;
    private List<String> definitionNames;
    private List<String> displayNames;
    private List<String> taskRefNames;
    private List<String> workflowIds;
    private List<String> workflowNames;
    private List<HumanTaskState> states;
    private String fullTextQuery;
    private String taskInputQuery;
    private String taskOutputQuery;
    private Long updateStartTime;
    private Long updateEndTime;
}
