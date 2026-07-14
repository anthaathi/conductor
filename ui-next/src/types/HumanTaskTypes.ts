import { JsonSchema, Layout } from "@jsonforms/core";
import { CommonTaskDef } from "./TaskType";
import { FormDefinition } from "./FormTypes";
import { TagDto } from "./Tag";

export interface FormRenderProperties {
  jsonSchema?: JsonSchema;
  templateUI?: Layout;
}

// Legacy cloud-template shape retained for read-only import compatibility.
export interface HumanTemplate extends FormRenderProperties {
  name: string;
  version: number;
  createdBy?: string;
  createTime?: number;
  updatedBy?: string;
  updateTime?: number;
  tags?: TagDto[];
}

export enum AssigneeType {
  CONDUCTOR_USER = "CONDUCTOR_USER",
  CONDUCTOR_GROUP = "CONDUCTOR_GROUP",
  EXTERNAL_USER = "EXTERNAL_USER",
  EXTERNAL_GROUP = "EXTERNAL_GROUP",
}

export enum TriggerType {
  PENDING = "PENDING",
  ASSIGNED = "ASSIGNED",
  IN_PROGRESS = "IN_PROGRESS",
  COMPLETED = "COMPLETED",
  TIMED_OUT = "TIMED_OUT",
  ASSIGNEE_CHANGED = "ASSIGNEE_CHANGED",
  CLAIMANT_CHANGED = "CLAIMANT_CHANGED",
}

export type TriggerPolicy = {
  startWorkflowRequest: {
    correlationId?: string;
    input?: Record<string, unknown>;
    name: string;
    taskToDomain?: Record<string, string>;
    version?: number;
  };
  triggerType?: TriggerType;
};

export enum AssignmentCompletionStrategy {
  LEAVE_OPEN = "LEAVE_OPEN",
  TERMINATE = "TERMINATE",
}

export type HumanTaskAssignee = {
  userType: AssigneeType;
  user: string;
};

export type HumanTaskAssignment = {
  assignee: HumanTaskAssignee;
  slaMinutes?: number;
};

export type HumanTaskDefinition = {
  assignmentCompletionStrategy?: AssignmentCompletionStrategy;
  assignments?: HumanTaskAssignment[];
  form?: { id: string; version?: number };
  taskTriggers?: TriggerPolicy[];
  displayName?: string;
  autoClaim?: boolean;
};

export type HumanTaskInputParams = {
  __humanTaskDefinition: HumanTaskDefinition;
};

export interface HumanTaskDef extends CommonTaskDef {
  inputParameters: HumanTaskInputParams & Record<string, unknown>;
}

export enum HumanTaskState {
  IN_PROGRESS = "IN_PROGRESS",
  PENDING = "PENDING",
  ASSIGNED = "ASSIGNED",
  COMPLETED = "COMPLETED",
  TIMED_OUT = "TIMED_OUT",
  DELETED = "DELETED",
}

export type HumanExecutionTask = {
  assignee?: HumanTaskAssignee;
  claimant?: HumanTaskAssignee;
  createdBy?: string;
  createdOn?: number;
  updatedBy?: string;
  updatedOn?: number;
  definitionName?: string;
  displayName?: string;
  humanTaskDef: HumanTaskDefinition;
  formDefinition?: FormDefinition;
  input: HumanTaskInputParams & Record<string, unknown>;
  taskId: string;
  state: HumanTaskState;
  workflowId: string;
  workflowName?: string;
  taskRefName?: string;
  output: Record<string, unknown>;
};

export enum SearchType {
  MY_TASKS = "MY_TASKS",
  ALL_TASKS = "ALL_TASKS",
}

export interface HumanTaskSearchQuery {
  assignees?: HumanTaskAssignee[];
  claimants?: HumanTaskAssignee[];
  definitionNames?: string[];
  displayNames?: string[];
  taskOutputQuery?: string;
  taskInputQuery?: string;
  fullTextQuery?: string;
  states?: HumanTaskState[];
  taskRefNames?: string[];
  workflowIds?: string[];
  workflowNames?: string[];
  size?: number;
  start?: number;
  updateStartTime?: number;
  updateEndTime?: number;
  searchType: SearchType;
}

export type HumanTaskSearchResponse = {
  totalHits: number;
  results: HumanExecutionTask[];
  hits?: HumanExecutionTask[];
  start?: number;
  pageSizeLimit?: number;
};

export type HumanTaskClaimRequest = {
  claimant: HumanTaskAssignee;
  assignees?: HumanTaskAssignee[];
};
