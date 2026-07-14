import { render, screen } from "@testing-library/react";
import type { ReactNode } from "react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import { FormPreviewPage } from "./FormPreviewPage";

const mocks = vi.hoisted(() => ({
  headers: {},
  fetch: vi.fn(),
}));

vi.mock("commonServices/forms", () => ({
  fetchFormDefinition: mocks.fetch,
}));
vi.mock("utils/query", () => ({ useAuthHeaders: () => mocks.headers }));
vi.mock("react-helmet", () => ({
  Helmet: ({ children }: { children: ReactNode }) => children,
}));
vi.mock("components/ui/layout/SectionContainer", () => ({
  default: ({
    header,
    children,
  }: {
    header: ReactNode;
    children: ReactNode;
  }) => (
    <div>
      {header}
      {children}
    </div>
  ),
}));
vi.mock("components/layout/section/ConductorSectionHeader", () => ({
  ConductorSectionHeader: ({
    title,
    buttonsComponent,
  }: {
    title: ReactNode;
    buttonsComponent?: ReactNode;
  }) => (
    <header>
      {title}
      {buttonsComponent}
    </header>
  ),
}));
vi.mock("./FormPreview", () => ({
  FormPreview: ({ schema }: { schema: Record<string, unknown> }) => (
    <div data-testid="form-preview">{String(schema.type)}</div>
  ),
}));

const form = {
  id: "approval",
  version: 2,
  name: "Approval",
  schema: { type: "default", schemaVersion: 8, components: [] },
};

describe("FormPreviewPage", () => {
  it("loads the requested version and links back to its editor", async () => {
    mocks.fetch.mockResolvedValue(form);

    render(
      <MemoryRouter initialEntries={["/forms/approval/2/preview"]}>
        <Routes>
          <Route
            path="/forms/:formId/:version/preview"
            element={<FormPreviewPage />}
          />
        </Routes>
      </MemoryRouter>,
    );

    expect(await screen.findByTestId("form-preview")).toHaveTextContent(
      "default",
    );
    expect(mocks.fetch).toHaveBeenCalledWith("approval", 2, mocks.headers);
    expect(screen.getByRole("link", { name: "Edit form" })).toHaveAttribute(
      "href",
      "/forms/approval/2",
    );
    expect(
      screen.getByText(
        "Interactive preview. Values entered here are not saved.",
      ),
    ).toBeVisible();
  });
});
