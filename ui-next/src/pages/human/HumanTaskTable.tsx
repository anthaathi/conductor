import { DataTable, NavLink } from "components";
import NoDataComponent from "components/ui/NoDataComponent";
import TagChip from "components/ui/TagChip";
import { ColumnCustomType } from "components/ui/DataTable/types";
import { useMemo } from "react";
import { HumanExecutionTask } from "types/HumanTaskTypes";
import { HUMAN_TASK_URL } from "utils/constants/route";

type HumanTaskTableProps = {
  tasks: HumanExecutionTask[];
  localStorageKey: string;
};

export const HumanTaskTable = ({
  tasks,
  localStorageKey,
}: HumanTaskTableProps) => {
  const columns = useMemo(
    () => [
      {
        id: "displayName",
        name: "displayName",
        label: "Task",
        minWidth: "220px",
        renderer: (_displayName: string, task: HumanExecutionTask) => (
          <NavLink
            path={`${HUMAN_TASK_URL.TASK}/${encodeURIComponent(task.taskId)}`}
          >
            {task.displayName ||
              task.definitionName ||
              task.taskRefName ||
              task.taskId}
          </NavLink>
        ),
        tooltip: "User Task",
      },
      {
        id: "state",
        name: "state",
        label: "State",
        renderer: (state: string) => <TagChip label={state} />,
        tooltip: "Current User Task state",
      },
      {
        id: "assignee",
        name: "assignee",
        label: "Assigned to",
        renderer: (assignee: HumanExecutionTask["assignee"] | undefined) =>
          assignee?.user || "Open",
        tooltip: "User or group assigned to the task",
      },
      {
        id: "claimant",
        name: "claimant",
        label: "Claimed by",
        renderer: (claimant: HumanExecutionTask["claimant"] | undefined) =>
          claimant?.user || "—",
        tooltip: "User who claimed the task",
      },
      {
        id: "workflowName",
        name: "workflowName",
        label: "Workflow",
        renderer: (_workflowName: string, task: HumanExecutionTask) =>
          task.workflowName || task.workflowId,
        tooltip: "Workflow containing the task",
      },
      {
        id: "updatedOn",
        name: "updatedOn",
        label: "Updated",
        type: ColumnCustomType.DATE,
        tooltip: "Last updated time",
      },
    ],
    [],
  );

  return (
    <DataTable
      localStorageKey={localStorageKey}
      quickSearchEnabled
      quickSearchPlaceholder="Search User Tasks"
      defaultShowColumns={[
        "displayName",
        "state",
        "assignee",
        "claimant",
        "workflowName",
        "updatedOn",
      ]}
      keyField="taskId"
      data={tasks}
      columns={columns}
      noDataComponent={
        <NoDataComponent
          title="User Task"
          description="No User Tasks match the current actor and task filters."
        />
      }
    />
  );
};
