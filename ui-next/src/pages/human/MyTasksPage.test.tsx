import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import { AssigneeType, SearchType } from "types/HumanTaskTypes";
import { MyTasksPage } from "./MyTasksPage";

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
vi.mock("./HumanTaskTable", () => ({
  HumanTaskTable: ({ tasks }: any) => (
    <div>{tasks.map((task: any) => task.displayName).join(", ")}</div>
  ),
}));

describe("MyTasksPage", () => {
  it("searches with one user actor and group actors", async () => {
    search.mockResolvedValue({
      totalHits: 1,
      results: [
        {
          taskId: "task-1",
          state: "ASSIGNED",
          workflowId: "workflow-1",
          displayName: "Approval",
          humanTaskDef: {},
          input: {},
          output: {},
        },
      ],
    });
    render(
      <MemoryRouter>
        <MyTasksPage />
      </MemoryRouter>,
    );
    await screen.findByText("Approval");
    fireEvent.change(screen.getByLabelText("My user id"), {
      target: { value: "alice@example.com" },
    });
    fireEvent.change(screen.getByLabelText("My groups"), {
      target: { value: "reviewers,regional" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Search" }));
    await waitFor(() => {
      const query = search.mock.calls.at(-1)?.[0];
      expect(query.searchType).toBe(SearchType.MY_TASKS);
      expect(query.assignees).toEqual([
        { userType: AssigneeType.CONDUCTOR_USER, user: "alice@example.com" },
        { userType: AssigneeType.CONDUCTOR_GROUP, user: "reviewers" },
        { userType: AssigneeType.CONDUCTOR_GROUP, user: "regional" },
      ]);
    });
  });
});
