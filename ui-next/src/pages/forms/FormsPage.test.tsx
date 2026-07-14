import { render, screen } from "@testing-library/react";
import type { ReactNode } from "react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";
import type { FormDefinition } from "types/FormTypes";
import { FormsPage } from "./FormsPage";

const headers = vi.hoisted(() => ({}));

vi.mock("commonServices/forms", () => ({
  fetchFormDefinitions: vi.fn().mockResolvedValue([
    {
      id: "approval",
      version: 2,
      name: "Approval Form",
      schema: { components: [] },
    },
  ]),
}));
vi.mock("utils/query", () => ({ useAuthHeaders: () => headers }));

vi.mock("components", () => ({
  Button: ({
    children,
    component: Component = "button",
    startIcon,
    ...props
  }: any) => (
    <Component {...props}>
      {startIcon}
      {children}
    </Component>
  ),
  Paper: ({ children }: { children: ReactNode }) => <div>{children}</div>,
  NavLink: ({ children, path }: { children: ReactNode; path: string }) => (
    <a href={path}>{children}</a>
  ),
  DataTable: ({
    data,
    columns,
  }: {
    data: Array<FormDefinition & { rowId: string }>;
    columns: Array<{
      id: string;
      renderer?: (value: string | undefined, row: FormDefinition) => ReactNode;
    }>;
  }) => {
    const nameColumn = columns.find((column) => column.id === "name");
    return (
      <div>
        {data.map((row) => (
          <div key={row.rowId}>{nameColumn?.renderer?.(row.name, row)}</div>
        ))}
      </div>
    );
  },
}));
vi.mock("react-helmet", () => ({
  Helmet: ({ children }: { children: ReactNode }) => children,
}));
vi.mock("components/ui/layout/SectionContainer", () => ({
  default: ({ children }: { children: ReactNode }) => <div>{children}</div>,
}));
vi.mock("components/layout/SectionHeader", () => ({
  default: ({ title, actions }: { title: ReactNode; actions?: ReactNode }) => (
    <div>
      {title}
      {actions}
    </div>
  ),
}));
vi.mock("components/ui/layout/SectionHeaderActions", () => ({
  default: ({ buttons }: { buttons: any[] }) => (
    <>{buttons.map((button) => button.customButtonElement)}</>
  ),
}));
vi.mock("components/ui/Header", () => ({ default: () => null }));
vi.mock("components/ui/NoDataComponent", () => ({ default: () => null }));

describe("FormsPage", () => {
  it("lists latest forms and links to id/version", async () => {
    render(
      <MemoryRouter>
        <FormsPage />
      </MemoryRouter>,
    );
    const link = await screen.findByRole("link", { name: "Approval Form" });
    expect(link).toHaveAttribute("href", "/forms/approval/2");
  });
});
