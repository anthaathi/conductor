import { Form } from "@bpmn-io/form-js";
import AddIcon from "@mui/icons-material/Add";
import DeleteIcon from "@mui/icons-material/Delete";
import {
  Box,
  Button,
  Chip,
  CircularProgress,
  IconButton,
  Paper,
  Stack,
  Typography,
} from "@mui/material";
import {
  claimHumanTask,
  fetchHumanTask,
  reassignHumanTask,
  releaseHumanTask,
  skipHumanTask,
  updateHumanTask,
} from "commonServices/humanTasks";
import { ConductorSectionHeader } from "components/layout/section/ConductorSectionHeader";
import { ConductorCodeBlockInput } from "components/ui/inputs/ConductorCodeBlockInput";
import ConductorInput from "components/ui/inputs/ConductorInput";
import ConductorSelect from "components/ui/inputs/ConductorSelect";
import SectionContainer from "components/ui/layout/SectionContainer";
import { useCallback, useEffect, useRef, useState } from "react";
import { Helmet } from "react-helmet";
import { useParams } from "react-router-dom";
import {
  AssigneeType,
  HumanExecutionTask,
  HumanTaskAssignment,
  HumanTaskState,
} from "types/HumanTaskTypes";
import { useAuthHeaders } from "utils/query";
import { FormPreview } from "../forms/FormPreview";

const emptyAssignment = (): HumanTaskAssignment => ({
  assignee: { userType: AssigneeType.CONDUCTOR_USER, user: "" },
  slaMinutes: 0,
});

export const TaskPage = () => {
  const { taskId } = useParams();
  const authHeaders = useAuthHeaders();
  const formRef = useRef<Form>();
  const [task, setTask] = useState<HumanExecutionTask>();
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [claimant, setClaimant] = useState("");
  const [claimantType, setClaimantType] = useState<AssigneeType>(
    AssigneeType.CONDUCTOR_USER,
  );
  const [claimGroup, setClaimGroup] = useState("");
  const [output, setOutput] = useState("{}");
  const [skipReason, setSkipReason] = useState("");
  const [assignments, setAssignments] = useState<HumanTaskAssignment[]>([]);

  const load = useCallback(async () => {
    if (!taskId) return;
    setLoading(true);
    setError("");
    setClaimant("");
    setClaimantType(AssigneeType.CONDUCTOR_USER);
    setClaimGroup("");
    try {
      const result = await fetchHumanTask(taskId, true, authHeaders);
      setTask(result);
      setOutput(JSON.stringify(result.output || {}, null, 2));
      setAssignments(result.humanTaskDef.assignments || []);
      // Surface the claimant, or when unclaimed the nominated non-group
      // assignee, so the claim payload carries the matching userType. The
      // backend compares both userType and user, so an EXTERNAL_USER assignee
      // must be claimed as EXTERNAL_USER or the claim is rejected.
      const nominated =
        result.claimant ??
        (result.assignee && !result.assignee.userType.endsWith("_GROUP")
          ? result.assignee
          : undefined);
      if (nominated?.user) {
        setClaimant(nominated.user);
        if (nominated.userType) setClaimantType(nominated.userType);
      }
    } catch {
      setError("Unable to load the User Task");
    } finally {
      setLoading(false);
    }
  }, [authHeaders, taskId]);

  useEffect(() => {
    void load();
  }, [load]);

  const run = async (action: () => Promise<unknown>) => {
    setBusy(true);
    setError("");
    try {
      await action();
      await load();
    } catch (cause) {
      setError(
        cause instanceof Error ? cause.message : "User Task action failed",
      );
    } finally {
      setBusy(false);
    }
  };

  const currentOutput = (validate: boolean) => {
    if (task?.formDefinition && formRef.current) {
      const result = formRef.current.submit();
      if (validate && Object.keys(result.errors || {}).length > 0) {
        throw new Error("Complete the required form fields before submitting");
      }
      return result.data as Record<string, unknown>;
    }
    const parsed = JSON.parse(output) as unknown;
    if (!parsed || Array.isArray(parsed) || typeof parsed !== "object") {
      throw new Error("Output must be a JSON object");
    }
    return parsed as Record<string, unknown>;
  };

  if (loading) {
    return (
      <Box sx={{ display: "flex", justifyContent: "center", py: 8 }}>
        <CircularProgress size={24} />
      </Box>
    );
  }
  if (!task) return <Typography color="error">{error}</Typography>;

  const terminal = [HumanTaskState.COMPLETED, HumanTaskState.DELETED].includes(
    task.state,
  );
  const formDisabled = terminal || !task.claimant;
  const assignedGroup = task.assignee?.userType.endsWith("_GROUP")
    ? task.assignee
    : undefined;
  const assignedUser =
    task.assignee && !assignedGroup ? task.assignee : undefined;

  return (
    <Box>
      <Helmet>
        <title>{task.displayName || "User Task"}</title>
      </Helmet>
      <SectionContainer
        header={
          <ConductorSectionHeader
            title={task.displayName || task.definitionName || "User Task"}
            breadcrumbItems={[
              { label: "My Tasks", to: "/human/my-tasks" },
              { label: task.taskId, to: "/human/my-tasks" },
            ]}
            buttonsComponent={<Chip label={task.state} variant="outlined" />}
          />
        }
      >
        <Stack gap={2}>
          {error && <Typography color="error">{error}</Typography>}
          <Paper variant="outlined" sx={{ borderRadius: 0, p: 2 }}>
            <Stack gap={2}>
              {(task.assignee || task.claimant) && (
                <Stack direction={{ xs: "column", md: "row" }} gap={2}>
                  <ConductorInput
                    label="Assigned to"
                    name="assignee"
                    value={
                      task.assignee
                        ? `${task.assignee.userType}: ${task.assignee.user}`
                        : "—"
                    }
                    disabled
                  />
                  <ConductorInput
                    label="Claimed by"
                    name="claimedBy"
                    value={
                      task.claimant
                        ? `${task.claimant.userType}: ${task.claimant.user}`
                        : "—"
                    }
                    disabled
                  />
                </Stack>
              )}
              <Stack direction={{ xs: "column", md: "row" }} gap={2}>
                <ConductorSelect
                  label="Actor type"
                  name="claimant-type"
                  value={claimantType}
                  sx={{ minWidth: 210 }}
                  items={Object.values(AssigneeType)}
                  onChange={(event) =>
                    setClaimantType(event.target.value as AssigneeType)
                  }
                  disabled={terminal || Boolean(assignedUser)}
                />
                <ConductorInput
                  label="Claim as user"
                  name="claimant"
                  value={claimant}
                  onChange={(event) => setClaimant(event.target.value)}
                  disabled={terminal || Boolean(assignedUser)}
                />
                {assignedGroup && (
                  <ConductorInput
                    label="Group membership"
                    name="claimGroup"
                    value={claimGroup || assignedGroup.user}
                    onChange={(event) => setClaimGroup(event.target.value)}
                    helperText={`Assigned group: ${assignedGroup.user}`}
                  />
                )}
                <Button
                  disabled={
                    busy || terminal || !(assignedUser?.user || claimant.trim())
                  }
                  onClick={() =>
                    run(() => {
                      const actor = assignedUser ?? {
                        userType: claimantType,
                        user: claimant.trim(),
                      };
                      const group = claimGroup.trim() || assignedGroup?.user;
                      return claimHumanTask(
                        task.taskId,
                        {
                          claimant: actor,
                          assignees: [
                            actor,
                            ...(group && assignedGroup
                              ? [{ ...assignedGroup, user: group }]
                              : []),
                          ],
                        },
                        { overrideAssignment: false, withForm: true },
                        authHeaders,
                      );
                    })
                  }
                >
                  Claim
                </Button>
                <Button
                  variant="outlined"
                  disabled={busy || terminal || !task.claimant}
                  onClick={() =>
                    run(() => releaseHumanTask(task.taskId, authHeaders))
                  }
                >
                  Release
                </Button>
              </Stack>
            </Stack>
          </Paper>

          <Paper variant="outlined" sx={{ borderRadius: 0, p: 2 }}>
            <Typography variant="h6" sx={{ mb: 2 }}>
              {task.formDefinition?.name || "Task output"}
            </Typography>
            {task.formDefinition ? (
              <fieldset
                disabled={formDisabled}
                style={{ border: 0, margin: 0, minWidth: 0, padding: 0 }}
              >
                <FormPreview
                  schema={task.formDefinition.schema}
                  data={task.output}
                  onReady={(form) => {
                    formRef.current = form;
                  }}
                />
              </fieldset>
            ) : (
              <ConductorCodeBlockInput
                label="Output JSON"
                language="json"
                value={output}
                onChange={setOutput}
                minHeight={280}
                disabled={formDisabled}
              />
            )}
            <Stack direction="row" gap={1} sx={{ mt: 2 }}>
              <Button
                variant="outlined"
                disabled={busy || formDisabled}
                onClick={() =>
                  run(() =>
                    updateHumanTask(
                      task.taskId,
                      currentOutput(false),
                      false,
                      authHeaders,
                    ),
                  )
                }
              >
                Save
              </Button>
              <Button
                disabled={busy || formDisabled}
                onClick={() =>
                  run(() =>
                    updateHumanTask(
                      task.taskId,
                      currentOutput(true),
                      true,
                      authHeaders,
                    ),
                  )
                }
              >
                Submit
              </Button>
            </Stack>
          </Paper>

          {!terminal && (
            <Paper variant="outlined" sx={{ borderRadius: 0, p: 2 }}>
              <Typography variant="h6">Assignments</Typography>
              <Typography color="text.secondary" variant="body2" sx={{ mb: 2 }}>
                Order controls fallback assignment. SLA 0 means the assignment
                does not expire.
              </Typography>
              <Stack gap={1}>
                {assignments.map((assignment, index) => (
                  <Stack
                    key={index}
                    direction={{ xs: "column", md: "row" }}
                    gap={1}
                  >
                    <ConductorSelect
                      label="Actor type"
                      name={`assignment-${index}-actor-type`}
                      value={assignment.assignee.userType}
                      sx={{ minWidth: 210 }}
                      items={Object.values(AssigneeType)}
                      onChange={(event) => {
                        const next = [...assignments];
                        next[index] = {
                          ...assignment,
                          assignee: {
                            ...assignment.assignee,
                            userType: event.target.value as AssigneeType,
                          },
                        };
                        setAssignments(next);
                      }}
                    />
                    <ConductorInput
                      label="User or group id"
                      name={`assignment-${index}-user`}
                      value={assignment.assignee.user}
                      fullWidth
                      onChange={(event) => {
                        const next = [...assignments];
                        next[index] = {
                          ...assignment,
                          assignee: {
                            ...assignment.assignee,
                            user: event.target.value,
                          },
                        };
                        setAssignments(next);
                      }}
                    />
                    <ConductorInput
                      label="SLA minutes"
                      name={`assignment-${index}-sla-minutes`}
                      type="number"
                      value={assignment.slaMinutes || 0}
                      onChange={(event) => {
                        const next = [...assignments];
                        next[index] = {
                          ...assignment,
                          slaMinutes: Math.max(0, Number(event.target.value)),
                        };
                        setAssignments(next);
                      }}
                    />
                    <IconButton
                      aria-label="Remove assignment"
                      onClick={() =>
                        setAssignments(
                          assignments.filter((_, row) => row !== index),
                        )
                      }
                    >
                      <DeleteIcon />
                    </IconButton>
                  </Stack>
                ))}
                <Stack direction="row" gap={1}>
                  <Button
                    variant="outlined"
                    startIcon={<AddIcon />}
                    onClick={() =>
                      setAssignments([...assignments, emptyAssignment()])
                    }
                  >
                    Add assignment
                  </Button>
                  <Button
                    disabled={busy}
                    onClick={() =>
                      run(() =>
                        reassignHumanTask(
                          task.taskId,
                          assignments,
                          authHeaders,
                        ),
                      )
                    }
                  >
                    Reassign
                  </Button>
                </Stack>
              </Stack>
            </Paper>
          )}

          {!terminal && (
            <Paper variant="outlined" sx={{ borderRadius: 0, p: 2 }}>
              <Stack direction={{ xs: "column", md: "row" }} gap={2}>
                <ConductorInput
                  label="Skip reason"
                  name="skipReason"
                  value={skipReason}
                  fullWidth
                  onChange={(event) => setSkipReason(event.target.value)}
                />
                <Button
                  color="warning"
                  variant="outlined"
                  disabled={busy}
                  onClick={() =>
                    run(() =>
                      skipHumanTask(task.taskId, skipReason, authHeaders),
                    )
                  }
                >
                  Skip assignment
                </Button>
              </Stack>
            </Paper>
          )}
        </Stack>
      </SectionContainer>
    </Box>
  );
};
