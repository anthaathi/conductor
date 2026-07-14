import AddIcon from "@mui/icons-material/Add";
import DeleteIcon from "@mui/icons-material/Delete";
import {
  Box,
  Button,
  Grid,
  IconButton,
  Stack,
  Typography,
} from "@mui/material";
import { ConductorCheckbox } from "components/ui/inputs/ConductorCheckbox";
import { ConductorCodeBlockInput } from "components/ui/inputs/ConductorCodeBlockInput";
import ConductorInput from "components/ui/inputs/ConductorInput";
import ConductorSelect from "components/ui/inputs/ConductorSelect";
import { fetchFormDefinitions } from "commonServices/forms";
import { useEffect, useMemo, useState } from "react";
import { FormDefinition } from "types/FormTypes";
import {
  AssigneeType,
  AssignmentCompletionStrategy,
  HumanTaskAssignment,
  HumanTaskDefinition,
  TriggerPolicy,
} from "types/HumanTaskTypes";
import { updateField } from "utils/fieldHelpers";
import { useAuthHeaders } from "utils/query";
import TaskFormSection from "./TaskFormSection";
import { TaskFormProps } from "./types";

const DEFINITION_PATH = "inputParameters.__humanTaskDefinition";
const newAssignment = (): HumanTaskAssignment => ({
  assignee: { userType: AssigneeType.CONDUCTOR_USER, user: "" },
  slaMinutes: 0,
});

export const HumanTaskForm = ({ task, onChange }: TaskFormProps) => {
  const authHeaders = useAuthHeaders();
  const definition =
    ((task.inputParameters as Record<string, unknown> | undefined)?.[
      "__humanTaskDefinition"
    ] as HumanTaskDefinition | undefined) || {};
  const assignments = definition.assignments || [];
  const [forms, setForms] = useState<FormDefinition[]>([]);
  const [triggerText, setTriggerText] = useState(
    JSON.stringify(definition.taskTriggers || [], null, 2),
  );
  const [triggerError, setTriggerError] = useState("");

  useEffect(() => {
    fetchFormDefinitions(true, authHeaders)
      .then(setForms)
      .catch(() => setForms([]));
  }, [authHeaders]);

  const selectedForm = definition.form
    ? `${definition.form.id}:${definition.form.version ?? "latest"}`
    : "";
  const formOptions = useMemo(
    () =>
      forms.map((form) => ({
        value: `${form.id}:${form.version}`,
        label: `${form.name || form.id} (${form.id}:v${form.version})`,
        form,
      })),
    [forms],
  );

  const updateDefinition = (next: HumanTaskDefinition) =>
    onChange(updateField(DEFINITION_PATH, next, task));

  const updateAssignment = (index: number, assignment: HumanTaskAssignment) => {
    const next = [...assignments];
    next[index] = assignment;
    updateDefinition({ ...definition, assignments: next });
  };

  return (
    <Box>
      <TaskFormSection
        title="User Task"
        accordionAdditionalProps={{ defaultExpanded: true }}
      >
        <Grid container spacing={2} sx={{ width: "100%" }}>
          <Grid size={{ xs: 12, md: 6 }}>
            <ConductorInput
              label="Display name"
              name="displayName"
              value={definition.displayName || ""}
              fullWidth
              onChange={(event) =>
                updateDefinition({
                  ...definition,
                  displayName: event.target.value,
                })
              }
            />
          </Grid>
          <Grid size={{ xs: 12, md: 6 }}>
            <ConductorSelect
              label="Form"
              name="form"
              value={selectedForm}
              fullWidth
              items={[
                { label: "No form", value: "" },
                ...formOptions.map(({ label, value }) => ({ label, value })),
              ]}
              onChange={(event) => {
                if (!event.target.value) {
                  const { form: _removed, ...withoutForm } = definition;
                  updateDefinition(withoutForm);
                  return;
                }
                const option = formOptions.find(
                  ({ value }) => value === event.target.value,
                );
                if (option) {
                  updateDefinition({
                    ...definition,
                    form: { id: option.form.id, version: option.form.version },
                  });
                }
              }}
            />
          </Grid>
          <Grid size={{ xs: 12, md: 6 }}>
            <ConductorSelect
              label="When assignments run out"
              name="assignmentCompletionStrategy"
              value={
                definition.assignmentCompletionStrategy ||
                AssignmentCompletionStrategy.LEAVE_OPEN
              }
              fullWidth
              items={[
                {
                  label: "Leave task open",
                  value: AssignmentCompletionStrategy.LEAVE_OPEN,
                },
                {
                  label: "Terminate task",
                  value: AssignmentCompletionStrategy.TERMINATE,
                },
              ]}
              onChange={(event) =>
                updateDefinition({
                  ...definition,
                  assignmentCompletionStrategy: event.target
                    .value as AssignmentCompletionStrategy,
                })
              }
            />
          </Grid>
          <Grid size={{ xs: 12, md: 6 }}>
            <ConductorCheckbox
              id="human-task-auto-claim"
              label="Automatically claim the first assignment"
              value={definition.autoClaim === true}
              onChange={(value) =>
                updateDefinition({
                  ...definition,
                  autoClaim: value,
                })
              }
            />
          </Grid>
        </Grid>
      </TaskFormSection>

      <TaskFormSection
        title="Assignments"
        accordionAdditionalProps={{ defaultExpanded: true }}
      >
        <Stack gap={1} sx={{ width: "100%" }}>
          {assignments.map((assignment, index) => (
            <Stack key={index} direction={{ xs: "column", md: "row" }} gap={1}>
              <ConductorSelect
                label="Actor type"
                name={`assignment-${index}-actor-type`}
                value={assignment.assignee.userType}
                sx={{ minWidth: 210 }}
                items={Object.values(AssigneeType)}
                onChange={(event) =>
                  updateAssignment(index, {
                    ...assignment,
                    assignee: {
                      ...assignment.assignee,
                      userType: event.target.value as AssigneeType,
                    },
                  })
                }
              />
              <ConductorInput
                label="User or group id"
                name={`assignment-${index}-user`}
                value={assignment.assignee.user}
                fullWidth
                onChange={(event) =>
                  updateAssignment(index, {
                    ...assignment,
                    assignee: {
                      ...assignment.assignee,
                      user: event.target.value,
                    },
                  })
                }
              />
              <ConductorInput
                label="SLA minutes"
                name={`assignment-${index}-sla-minutes`}
                type="number"
                value={assignment.slaMinutes || 0}
                onChange={(event) =>
                  updateAssignment(index, {
                    ...assignment,
                    slaMinutes: Math.max(0, Number(event.target.value)),
                  })
                }
              />
              <IconButton
                aria-label="Remove assignment"
                onClick={() =>
                  updateDefinition({
                    ...definition,
                    assignments: assignments.filter((_, row) => row !== index),
                  })
                }
              >
                <DeleteIcon />
              </IconButton>
            </Stack>
          ))}
          <Button
            variant="outlined"
            startIcon={<AddIcon />}
            onClick={() =>
              updateDefinition({
                ...definition,
                assignments: [...assignments, newAssignment()],
              })
            }
          >
            Add assignment
          </Button>
        </Stack>
      </TaskFormSection>

      <TaskFormSection title="Task triggers">
        <Box sx={{ width: "100%" }}>
          <ConductorCodeBlockInput
            label="Trigger policies JSON"
            language="json"
            value={triggerText}
            minHeight={200}
            error={Boolean(triggerError)}
            helperText={
              triggerError ||
              "Each policy contains triggerType and startWorkflowRequest."
            }
            onChange={(value) => {
              setTriggerText(value);
              try {
                const parsed = JSON.parse(value) as TriggerPolicy[];
                if (!Array.isArray(parsed)) throw new Error();
                setTriggerError("");
                updateDefinition({ ...definition, taskTriggers: parsed });
              } catch {
                setTriggerError("Enter a JSON array of trigger policies");
              }
            }}
          />
          <Typography color="text.secondary" variant="body2" sx={{ mt: 1 }}>
            The workflow wire type remains HUMAN; only the authoring label is
            User Task.
          </Typography>
        </Box>
      </TaskFormSection>
    </Box>
  );
};
