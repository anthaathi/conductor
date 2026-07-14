import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { FormEditorPage } from "./FormEditorPage";

const mocks = vi.hoisted(() => ({
  save: vi.fn(),
  fetch: vi.fn(),
  importSchema: vi.fn(),
  navigate: vi.fn(),
  params: {} as { formId?: string; version?: string },
}));

vi.mock("@bpmn-io/form-js", () => ({
  FormEditor: class {
    importSchema = mocks.importSchema;
    saveSchema = vi.fn(() => ({ type: "default", components: [] }));
    destroy = vi.fn();
  },
}));
vi.mock("commonServices/forms", () => ({
  saveFormDefinition: mocks.save,
  fetchFormDefinition: mocks.fetch,
}));
vi.mock("utils/query", () => ({ useAuthHeaders: () => ({}) }));
vi.mock("react-router-dom", () => ({
  useParams: () => mocks.params,
  useNavigate: () => mocks.navigate,
  Link: ({ children, to }: { children: ReactNode; to: string }) => (
    <a href={to}>{children}</a>
  ),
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
vi.mock("components/ui/inputs/ConductorInput", () => ({
  default: ({
    label,
    value,
    disabled,
    onTextInputChange,
  }: {
    label: string;
    value: string;
    disabled?: boolean;
    onTextInputChange?: (value: string) => void;
  }) => (
    <input
      aria-label={label}
      value={value}
      disabled={disabled}
      onChange={(event) => onTextInputChange?.(event.target.value)}
    />
  ),
}));

const form = {
  id: "approval",
  version: 1,
  name: "Approval",
  schema: { type: "default", components: [] },
};

describe("FormEditorPage", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.params = {};
    mocks.save.mockResolvedValue(form);
    mocks.fetch.mockResolvedValue(form);
    mocks.importSchema.mockResolvedValue({ warnings: [] });
  });

  it("initializes a new editor with a versioned form-js schema", async () => {
    render(<FormEditorPage />);

    await waitFor(() => expect(mocks.importSchema).toHaveBeenCalledTimes(1));
    expect(mocks.importSchema).toHaveBeenCalledWith(
      expect.objectContaining({ type: "default", schemaVersion: 8 }),
    );
  });

  it("creates version 1 through newVersion=false", async () => {
    render(<FormEditorPage />);
    fireEvent.change(screen.getByLabelText(/Form ID/), {
      target: { value: "approval" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Create form" }));
    await waitFor(() => expect(mocks.save).toHaveBeenCalled());
    expect(mocks.save.mock.calls[0][1]).toBe(false);
    expect(mocks.save.mock.calls[0][0]).toMatchObject({
      id: "approval",
      version: 1,
    });
  });

  it("always saves an existing form as a new version", async () => {
    mocks.params = { formId: "approval", version: "1" };
    render(<FormEditorPage />);
    await screen.findByDisplayValue("Approval");
    expect(screen.queryByLabelText("Save mode")).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Create version 2" }));

    await waitFor(() => expect(mocks.save).toHaveBeenCalled());
    expect(mocks.save.mock.calls[0][1]).toBe(true);
    expect(mocks.save.mock.calls[0][0].version).toBe(0);
  });
});
