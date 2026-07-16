import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { describe, expect, it, vi, beforeEach } from "vitest";
import { AssigneeType, HumanTaskState } from "types/HumanTaskTypes";
import { Provider as ThemeProvider } from "theme/material/provider";
import { TaskPage } from "./TaskPage";

const mocks = vi.hoisted(() => ({
  fetch: vi.fn(),
  claim: vi.fn(),
  update: vi.fn(),
  reassign: vi.fn(),
  release: vi.fn(),
  skip: vi.fn(),
}));
const headers = {};
vi.mock("commonServices/humanTasks", () => ({
  fetchHumanTask: mocks.fetch,
  claimHumanTask: mocks.claim,
  updateHumanTask: mocks.update,
  reassignHumanTask: mocks.reassign,
  releaseHumanTask: mocks.release,
  skipHumanTask: mocks.skip,
}));
vi.mock("utils/query", () => ({ useAuthHeaders: () => headers }));
vi.mock("react-router-dom", () => ({
  useParams: () => ({ taskId: "task-1" }),
}));
vi.mock("react-helmet", () => ({ Helmet: ({ children }: any) => children }));
vi.mock("components/ui/layout/SectionContainer", () => ({
  default: ({ header, children }: any) => (
    <div>
      {header}
      {children}
    </div>
  ),
}));
vi.mock("components/layout/section/ConductorSectionHeader", () => ({
  ConductorSectionHeader: ({ title, buttonsComponent }: any) => (
    <div>
      {title}
      {buttonsComponent}
    </div>
  ),
}));
vi.mock("../forms/FormPreview", () => ({
  FormPreview: ({ onReady, onSubmit }: any) => {
    const data = { approved: true };
    onReady?.({
      submit: () => {
        onSubmit?.(data);
        return { data, errors: {} };
      },
    });
    return <div data-testid="form-js-viewer">form viewer</div>;
  },
}));
vi.mock("components/ui/inputs/ConductorCodeBlockInput", () => ({
  ConductorCodeBlockInput: ({ label, value, onChange, disabled }: any) => (
    <label>
      {label}
      <textarea
        aria-label={label}
        value={value}
        disabled={disabled}
        onChange={(event) => onChange(event.target.value)}
      />
    </label>
  ),
}));

const baseTask = {
  taskId: "task-1",
  state: HumanTaskState.ASSIGNED,
  workflowId: "workflow-1",
  displayName: "Approval",
  humanTaskDef: {
    assignments: [
      {
        assignee: { userType: AssigneeType.CONDUCTOR_USER, user: "alice" },
        slaMinutes: 0,
      },
    ],
  },
  input: {},
  output: {},
};

const claimedTask = {
  ...baseTask,
  claimant: { userType: AssigneeType.CONDUCTOR_USER, user: "alice" },
};

const externalAssignedTask = {
  ...baseTask,
  assignee: { userType: AssigneeType.EXTERNAL_USER, user: "test" },
  humanTaskDef: {
    assignments: [
      {
        assignee: { userType: AssigneeType.EXTERNAL_USER, user: "test" },
        slaMinutes: 0,
      },
    ],
  },
};

describe("TaskPage", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.claim.mockResolvedValue(baseTask);
    mocks.update.mockResolvedValue(undefined);
    mocks.reassign.mockResolvedValue(undefined);
    mocks.release.mockResolvedValue(undefined);
    mocks.skip.mockResolvedValue(undefined);
  });

  it("renders form-js when a form definition is present", async () => {
    mocks.fetch.mockResolvedValue({
      ...baseTask,
      formDefinition: {
        id: "approval",
        version: 1,
        schema: { components: [] },
      },
    });
    render(
      <ThemeProvider>
        <TaskPage />
      </ThemeProvider>,
    );
    expect(await screen.findByTestId("form-js-viewer")).toBeInTheDocument();
    expect(
      screen.getByTestId("form-js-viewer").closest("fieldset"),
    ).toBeDisabled();
    expect(screen.getByRole("button", { name: "Save" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Submit" })).toBeDisabled();
  });

  it("submits a form-backed task exactly once", async () => {
    mocks.fetch.mockResolvedValue({
      ...claimedTask,
      formDefinition: {
        id: "approval",
        version: 1,
        schema: { components: [] },
      },
    });
    render(
      <ThemeProvider>
        <TaskPage />
      </ThemeProvider>,
    );
    await screen.findByTestId("form-js-viewer");

    fireEvent.click(screen.getByRole("button", { name: "Submit" }));

    await waitFor(() =>
      expect(mocks.update).toHaveBeenCalledWith(
        "task-1",
        { approved: true },
        true,
        headers,
      ),
    );
    expect(mocks.update).toHaveBeenCalledTimes(1);
  });

  it("claims a directly assigned external user with the assigned identity", async () => {
    mocks.fetch.mockResolvedValue(externalAssignedTask);
    render(
      <ThemeProvider>
        <TaskPage />
      </ThemeProvider>,
    );

    expect(await screen.findByLabelText("Assigned to")).toHaveValue(
      "EXTERNAL_USER: test",
    );
    expect(screen.getByLabelText("Claim as user")).toHaveValue("test");
    expect(screen.getByLabelText("Claim as user")).toBeDisabled();

    fireEvent.click(screen.getByRole("button", { name: "Claim" }));

    await waitFor(() =>
      expect(mocks.claim).toHaveBeenCalledWith(
        "task-1",
        {
          claimant: {
            userType: AssigneeType.EXTERNAL_USER,
            user: "test",
          },
          assignees: [
            {
              userType: AssigneeType.EXTERNAL_USER,
              user: "test",
            },
          ],
        },
        { overrideAssignment: false, withForm: true },
        headers,
      ),
    );
  });

  it("claims, saves, submits, and reassigns a form-less task", async () => {
    mocks.fetch.mockResolvedValue(baseTask);
    render(
      <ThemeProvider>
        <TaskPage />
      </ThemeProvider>,
    );
    await screen.findByLabelText("Output JSON");
    expect(screen.getByLabelText("Output JSON")).toBeDisabled();
    expect(screen.getByRole("button", { name: "Save" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Submit" })).toBeDisabled();
    fireEvent.change(screen.getByLabelText("Claim as user"), {
      target: { value: "alice" },
    });
    mocks.fetch.mockResolvedValue(claimedTask);
    fireEvent.click(screen.getByRole("button", { name: "Claim" }));
    await waitFor(() =>
      expect(mocks.claim).toHaveBeenCalledWith(
        "task-1",
        expect.objectContaining({
          claimant: { userType: AssigneeType.CONDUCTOR_USER, user: "alice" },
        }),
        { overrideAssignment: false, withForm: true },
        headers,
      ),
    );
    await waitFor(() =>
      expect(screen.getByLabelText("Output JSON")).not.toBeDisabled(),
    );

    fireEvent.change(screen.getByLabelText("Output JSON"), {
      target: { value: '{"approved":true}' },
    });
    mocks.fetch.mockResolvedValue({
      ...claimedTask,
      output: { approved: true },
    });
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await waitFor(() =>
      expect(mocks.update).toHaveBeenCalledWith(
        "task-1",
        { approved: true },
        false,
        headers,
      ),
    );
    fireEvent.click(screen.getByRole("button", { name: "Submit" }));
    await waitFor(() =>
      expect(mocks.update).toHaveBeenCalledWith(
        "task-1",
        { approved: true },
        true,
        headers,
      ),
    );
    fireEvent.click(screen.getByRole("button", { name: "Reassign" }));
    await waitFor(() =>
      expect(mocks.reassign).toHaveBeenCalledWith(
        "task-1",
        baseTask.humanTaskDef.assignments,
        headers,
      ),
    );
  });
});
