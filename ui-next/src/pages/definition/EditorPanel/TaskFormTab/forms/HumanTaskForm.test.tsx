import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { Provider as ThemeProvider } from "theme/material/provider";
import { HumanTaskForm } from "./HumanTaskForm";

const fetchForms = vi.hoisted(() => vi.fn());
const headers = {};
vi.mock("commonServices/forms", () => ({ fetchFormDefinitions: fetchForms }));
vi.mock("utils/query", () => ({ useAuthHeaders: () => headers }));
vi.mock("./TaskFormSection", () => ({
  default: ({ title, children }: any) => (
    <section>
      <h2>{title}</h2>
      {children}
    </section>
  ),
}));

describe("HumanTaskForm", () => {
  it("selects a form, adds an assignment, and preserves unrelated input", async () => {
    fetchForms.mockResolvedValue([
      {
        id: "approval",
        version: 2,
        name: "Approval",
        schema: { components: [] },
      },
    ]);
    const task = {
      type: "HUMAN",
      inputParameters: {
        untouched: "keep-me",
        __humanTaskDefinition: {
          displayName: "User Task",
          assignments: [],
        },
      },
    };
    const onChange = vi.fn();
    render(
      <ThemeProvider>
        <HumanTaskForm task={task as any} onChange={onChange} />
      </ThemeProvider>,
    );
    await waitFor(() => expect(fetchForms).toHaveBeenCalledWith(true, headers));

    fireEvent.mouseDown(screen.getByRole("combobox", { name: "Form" }));
    fireEvent.click(await screen.findByText(/Approval \(approval:v2\)/));
    expect(onChange).toHaveBeenLastCalledWith(
      expect.objectContaining({
        inputParameters: expect.objectContaining({
          untouched: "keep-me",
          __humanTaskDefinition: expect.objectContaining({
            form: { id: "approval", version: 2 },
          }),
        }),
      }),
    );

    fireEvent.click(screen.getByRole("button", { name: "Add assignment" }));
    expect(onChange).toHaveBeenLastCalledWith(
      expect.objectContaining({
        inputParameters: expect.objectContaining({
          untouched: "keep-me",
          __humanTaskDefinition: expect.objectContaining({
            assignments: [
              expect.objectContaining({
                assignee: expect.objectContaining({
                  userType: "CONDUCTOR_USER",
                }),
              }),
            ],
          }),
        }),
      }),
    );
  });
});
