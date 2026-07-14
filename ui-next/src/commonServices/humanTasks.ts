import { fetchContextNonHook, fetchWithContext } from "plugins/fetch";
import {
  HumanExecutionTask,
  HumanTaskAssignment,
  HumanTaskClaimRequest,
  HumanTaskSearchQuery,
  HumanTaskSearchResponse,
} from "types/HumanTaskTypes";
import { ApiHeaders } from "./forms";

const context = fetchContextNonHook();
const options = (method: string, body?: unknown, headers?: ApiHeaders) => ({
  method,
  headers: { "Content-Type": "application/json", ...headers },
  ...(body === undefined ? {} : { body: JSON.stringify(body) }),
});

export const searchHumanTasks = (
  query: HumanTaskSearchQuery,
  authHeaders?: ApiHeaders,
): Promise<HumanTaskSearchResponse> =>
  fetchWithContext(
    "/human/tasks/search",
    context,
    options("POST", query, authHeaders),
  );

export const fetchHumanTask = (
  taskId: string,
  withForm = false,
  authHeaders?: ApiHeaders,
): Promise<HumanExecutionTask> =>
  fetchWithContext(
    `/human/tasks/${encodeURIComponent(taskId)}?withForm=${withForm}`,
    context,
    { headers: authHeaders },
  );

export const claimHumanTask = (
  taskId: string,
  request: HumanTaskClaimRequest,
  claimOptions: { overrideAssignment?: boolean; withForm?: boolean } = {},
  authHeaders?: ApiHeaders,
): Promise<HumanExecutionTask> =>
  fetchWithContext(
    `/human/tasks/${encodeURIComponent(taskId)}/claim?overrideAssignment=${claimOptions.overrideAssignment ?? false}&withForm=${claimOptions.withForm ?? false}`,
    context,
    options("POST", request, authHeaders),
  );

export const claimExternalHumanTask = (
  taskId: string,
  userId: string,
  claimOptions: { overrideAssignment?: boolean; withForm?: boolean } = {},
  authHeaders?: ApiHeaders,
): Promise<HumanExecutionTask> =>
  fetchWithContext(
    `/human/tasks/${encodeURIComponent(taskId)}/externalUser/${encodeURIComponent(userId)}?overrideAssignment=${claimOptions.overrideAssignment ?? false}&withForm=${claimOptions.withForm ?? false}`,
    context,
    options("POST", undefined, authHeaders),
  );

export const releaseHumanTask = (
  taskId: string,
  authHeaders?: ApiHeaders,
): Promise<void> =>
  fetchWithContext(
    `/human/tasks/${encodeURIComponent(taskId)}/release`,
    context,
    options("POST", undefined, authHeaders),
  );

export const reassignHumanTask = (
  taskId: string,
  assignments: HumanTaskAssignment[],
  authHeaders?: ApiHeaders,
): Promise<void> =>
  fetchWithContext(
    `/human/tasks/${encodeURIComponent(taskId)}/reassign`,
    context,
    options("POST", assignments, authHeaders),
  );

export const skipHumanTask = (
  taskId: string,
  reason?: string,
  authHeaders?: ApiHeaders,
): Promise<void> =>
  fetchWithContext(
    `/human/tasks/${encodeURIComponent(taskId)}/skip${reason ? `?reason=${encodeURIComponent(reason)}` : ""}`,
    context,
    options("POST", undefined, authHeaders),
  );

export const updateHumanTask = (
  taskId: string,
  output: Record<string, unknown>,
  complete = false,
  authHeaders?: ApiHeaders,
): Promise<void> =>
  fetchWithContext(
    `/human/tasks/${encodeURIComponent(taskId)}/update?complete=${complete}`,
    context,
    options("POST", output, authHeaders),
  );
