import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import { SearchType } from "types/HumanTaskTypes";
import { AllTasksPage } from "./AllTasksPage";

const search = vi.hoisted(() => vi.fn());
const headers = {};
vi.mock("commonServices/humanTasks", () => ({ searchHumanTasks: search }));
vi.mock("utils/query", () => ({ useAuthHeaders: () => headers }));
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
  ConductorSectionHeader: ({ title }: any) => <div>{title}</div>,
}));
vi.mock("components/layout/SectionHeader", () => ({
  default: ({ title }: any) => <div>{title}</div>,
}));
vi.mock("components/ui/Header", () => ({ default: () => null }));
vi.mock("components/ui/inputs/ConductorInput", () => ({
  default: ({ label, value, onTextInputChange }: any) => (
    <input
      aria-label={label}
      value={value}
      onChange={(event) => onTextInputChange(event.target.value)}
    />
  ),
}));
vi.mock("components/ui/inputs/ConductorSelect", () => ({
  default: ({ label, value, onChange }: any) => (
    <select aria-label={label} value={value} onChange={onChange} />
  ),
}));
vi.mock("components/ui/date-time/ConductorDateTimePicker", () => ({
  default: ({ label }: any) => <input aria-label={label} />,
}));
vi.mock("./HumanTaskTable", () => ({
  HumanTaskTable: ({ tasks }: any) => (
    <div>{tasks.map((task: any) => task.displayName).join(", ")}</div>
  ),
}));

describe("AllTasksPage", () => {
  it("sends ALL_TASKS with workflow filters and renders results", async () => {
    search.mockResolvedValue({
      totalHits: 1,
      results: [
        {
          taskId: "task-1",
          state: "PENDING",
          workflowId: "workflow-1",
          workflowName: "loan-workflow",
          displayName: "Approval",
          humanTaskDef: {},
          input: {},
          output: {},
        },
      ],
    });
    render(
      <MemoryRouter>
        <AllTasksPage />
      </MemoryRouter>,
    );
    await screen.findByText("Approval");
    fireEvent.change(screen.getByLabelText("Workflow name"), {
      target: { value: "loan-workflow" },
    });
    fireEvent.change(screen.getByLabelText("Workflow id"), {
      target: { value: "workflow-1" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Search" }));
    await waitFor(() => {
      const query = search.mock.calls.at(-1)?.[0];
      expect(query).toMatchObject({
        searchType: SearchType.ALL_TASKS,
        workflowNames: ["loan-workflow"],
        workflowIds: ["workflow-1"],
      });
    });
  });
});
