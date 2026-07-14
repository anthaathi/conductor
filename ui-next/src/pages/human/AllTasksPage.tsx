import { Box, Grid, Typography } from "@mui/material";
import { MagnifyingGlass as SearchIcon } from "@phosphor-icons/react";
import { Button, Paper } from "components";
import SectionHeader from "components/layout/SectionHeader";
import Header from "components/ui/Header";
import ConductorDateTimePicker from "components/ui/date-time/ConductorDateTimePicker";
import ConductorInput from "components/ui/inputs/ConductorInput";
import ConductorSelect from "components/ui/inputs/ConductorSelect";
import SectionContainer from "components/ui/layout/SectionContainer";
import { searchHumanTasks } from "commonServices/humanTasks";
import { useCallback, useEffect, useState } from "react";
import { Helmet } from "react-helmet";
import {
  AssigneeType,
  HumanExecutionTask,
  HumanTaskState,
  SearchType,
} from "types/HumanTaskTypes";
import { useAuthHeaders } from "utils/query";
import { HumanTaskTable } from "./HumanTaskTable";

const ALL_STATES = Object.values(HumanTaskState);

export const AllTasksPage = () => {
  const authHeaders = useAuthHeaders();
  const [states, setStates] = useState<HumanTaskState[]>([]);
  const [assigneeType, setAssigneeType] = useState(AssigneeType.CONDUCTOR_USER);
  const [assignee, setAssignee] = useState("");
  const [claimant, setClaimant] = useState("");
  const [workflowName, setWorkflowName] = useState("");
  const [workflowId, setWorkflowId] = useState("");
  const [taskRef, setTaskRef] = useState("");
  const [displayName, setDisplayName] = useState("");
  const [updatedAfter, setUpdatedAfter] = useState<Date | null>(null);
  const [updatedBefore, setUpdatedBefore] = useState<Date | null>(null);
  const [tasks, setTasks] = useState<HumanExecutionTask[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  const search = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const result = await searchHumanTasks(
        {
          searchType: SearchType.ALL_TASKS,
          start: 0,
          size: 100,
          states: states.length ? states : undefined,
          assignees: assignee.trim()
            ? [{ userType: assigneeType, user: assignee.trim() }]
            : undefined,
          claimants: claimant.trim()
            ? [
                {
                  userType: AssigneeType.CONDUCTOR_USER,
                  user: claimant.trim(),
                },
              ]
            : undefined,
          workflowNames: workflowName.trim()
            ? [workflowName.trim()]
            : undefined,
          workflowIds: workflowId.trim() ? [workflowId.trim()] : undefined,
          taskRefNames: taskRef.trim() ? [taskRef.trim()] : undefined,
          displayNames: displayName.trim() ? [displayName.trim()] : undefined,
          updateStartTime: updatedAfter?.getTime(),
          updateEndTime: updatedBefore?.getTime(),
        },
        authHeaders,
      );
      setTasks(result.results || result.hits || []);
    } catch {
      setError("Unable to search User Tasks");
    } finally {
      setLoading(false);
    }
  }, [
    assignee,
    assigneeType,
    authHeaders,
    claimant,
    displayName,
    states,
    taskRef,
    updatedAfter,
    updatedBefore,
    workflowId,
    workflowName,
  ]);

  useEffect(() => {
    void search();
  }, [search]);

  return (
    <>
      <Helmet>
        <title>All Tasks</title>
      </Helmet>
      <SectionHeader title="All Tasks" _deprecate_marginTop={0} />
      <SectionContainer>
        <Paper variant="outlined">
          <Box padding={6}>
            <Grid container spacing={3} sx={{ width: "100%" }} pt={2}>
              <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
                <ConductorSelect
                  id="human-task-states"
                  fullWidth
                  label="States"
                  value={states}
                  items={ALL_STATES}
                  SelectProps={{ multiple: true }}
                  onChange={(event) =>
                    setStates(event.target.value as unknown as HumanTaskState[])
                  }
                />
              </Grid>
              <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
                <ConductorSelect
                  id="human-task-assignee-type"
                  fullWidth
                  label="Assignee type"
                  value={assigneeType}
                  items={Object.values(AssigneeType)}
                  onChange={(event) =>
                    setAssigneeType(event.target.value as AssigneeType)
                  }
                />
              </Grid>
              <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
                <ConductorInput
                  id="human-task-assignee"
                  fullWidth
                  label="Assignee user or group"
                  value={assignee}
                  onTextInputChange={setAssignee}
                  showClearButton
                />
              </Grid>
              <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
                <ConductorInput
                  id="human-task-claimant"
                  fullWidth
                  label="Claimant"
                  value={claimant}
                  onTextInputChange={setClaimant}
                  showClearButton
                />
              </Grid>
              <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
                <ConductorInput
                  id="human-task-workflow-name"
                  fullWidth
                  label="Workflow name"
                  value={workflowName}
                  onTextInputChange={setWorkflowName}
                  showClearButton
                />
              </Grid>
              <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
                <ConductorInput
                  id="human-task-workflow-id"
                  fullWidth
                  label="Workflow id"
                  value={workflowId}
                  onTextInputChange={setWorkflowId}
                  showClearButton
                />
              </Grid>
              <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
                <ConductorInput
                  id="human-task-reference"
                  fullWidth
                  label="Task reference"
                  value={taskRef}
                  onTextInputChange={setTaskRef}
                  showClearButton
                />
              </Grid>
              <Grid size={{ xs: 12, sm: 6, lg: 3 }}>
                <ConductorInput
                  id="human-task-display-name"
                  fullWidth
                  label="Display name"
                  value={displayName}
                  onTextInputChange={setDisplayName}
                  showClearButton
                />
              </Grid>
              <Grid size={{ xs: 12, md: 6 }}>
                <ConductorDateTimePicker
                  label="Updated after"
                  value={updatedAfter}
                  onChange={setUpdatedAfter}
                  inputProps={{ fullWidth: true }}
                />
              </Grid>
              <Grid size={{ xs: 12, md: 6 }}>
                <ConductorDateTimePicker
                  label="Updated before"
                  value={updatedBefore}
                  onChange={setUpdatedBefore}
                  inputProps={{ fullWidth: true }}
                />
              </Grid>
              <Grid
                display="flex"
                justifyContent="end"
                alignItems="center"
                size={{ xs: 12 }}
              >
                <Button
                  id="search-all-tasks-btn"
                  type="button"
                  onClick={search}
                  startIcon={<SearchIcon />}
                  disabled={loading}
                >
                  Search
                </Button>
              </Grid>
            </Grid>
          </Box>
          <Header loading={loading} />
          {error ? (
            <Typography color="error" sx={{ p: 3 }}>
              {error}
            </Typography>
          ) : (
            <HumanTaskTable
              tasks={tasks}
              localStorageKey="allHumanTasksTable"
            />
          )}
        </Paper>
      </SectionContainer>
    </>
  );
};
