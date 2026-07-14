import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import type { SchemaDefinition } from "types/SchemaDefinition";
import { Provider } from "theme/material/provider";

// --- Hoisted mocks -------------------------------------------------------

const mocks = vi.hoisted(() => ({
  fetchWithContext: vi.fn(),
  onSaved: vi.fn(),
}));

vi.mock("plugins/fetch", () => ({
  fetchWithContext: mocks.fetchWithContext,
  fetchContextNonHook: () => ({ stack: "test", ready: true }),
}));

// Mock the Monaco-backed editor as a controlled textarea so invalid JSON can
// remain visible without driving real Monaco in jsdom.
vi.mock("components/ui/inputs/ConductorCodeBlockInput", () => ({
  ConductorCodeBlockInput: ({
    value,
    onChange,
    label,
    onMount,
  }: {
    value?: string;
    onChange?: (value: string) => void;
    label?: string;
    onMount?: (editor: { setValue: (nextValue: string) => void }) => void;
  }) => (
    <textarea
      ref={(node) => {
        if (node) {
          onMount?.({ setValue: (nextValue) => onChange?.(nextValue) });
        }
      }}
      data-testid={
        label === "Paste sample JSON data"
          ? "sample-json-editor"
          : "schema-json-editor"
      }
      aria-label={typeof label === "string" ? label : "Schema JSON"}
      value={value ?? ""}
      onChange={(e) => onChange?.(e.target.value)}
    />
  ),
}));

vi.mock("@phosphor-icons/react", () => ({
  UploadSimple: () => null,
}));

import { generateJsonSchema } from "./generateJsonSchema";

import { SchemaEditorForm } from "./SchemaEditorForm";

const VALID_SCHEMA_RESPONSE: SchemaDefinition = {
  name: "OrderInput",
  version: 1,
  type: "JSON",
  data: { type: "object" },
  createdBy: "app",
  updatedBy: "",
  createTime: 0,
  updateTime: 0,
  tags: [],
};

describe("SchemaEditorForm", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.fetchWithContext.mockResolvedValue(VALID_SCHEMA_RESPONSE);
  });

  it("keeps invalid JSON visible and disables registration", () => {
    render(<SchemaEditorForm onSaved={mocks.onSaved} />, { wrapper: Provider });

    fireEvent.change(screen.getByLabelText(/Name/), {
      target: { value: "OrderInput" },
    });

    const editor = screen.getByTestId("schema-json-editor");
    fireEvent.change(editor, { target: { value: "{ not valid json" } });

    // Invalid text is preserved in the editor.
    expect(editor).toHaveValue("{ not valid json");
    // Save is disabled while the JSON is invalid.
    expect(
      screen.getByRole("button", { name: "Register schema" }),
    ).toHaveProperty("disabled", true);
  });

  it("calls POST /schema?overwrite=false with parsed data on create", async () => {
    render(<SchemaEditorForm onSaved={mocks.onSaved} />, { wrapper: Provider });

    fireEvent.change(screen.getByLabelText(/Name/), {
      target: { value: "OrderInput" },
    });
    fireEvent.change(screen.getByTestId("schema-json-editor"), {
      target: { value: '{"type":"object","properties":{}}' },
    });

    fireEvent.click(screen.getByRole("button", { name: "Register schema" }));

    await waitFor(() => {
      expect(mocks.fetchWithContext).toHaveBeenCalledTimes(1);
    });

    const [path, , params] = mocks.fetchWithContext.mock.calls[0];
    expect(path).toBe("/schema?overwrite=false");
    const body = JSON.parse(params.body);
    expect(body.name).toBe("OrderInput");
    expect(body.version).toBe(1);
    expect(body.type).toBe("JSON");
    expect(body.data).toEqual({ type: "object", properties: {} });
    expect(body.externalRef).toBeUndefined();

    expect(mocks.onSaved).toHaveBeenCalledWith(VALID_SCHEMA_RESPONSE);
  });

  it("reveals an overwrite button on conflict (409)", async () => {
    mocks.fetchWithContext.mockRejectedValue(
      new Response("conflict", { status: 409 }),
    );

    render(<SchemaEditorForm onSaved={mocks.onSaved} />, { wrapper: Provider });

    fireEvent.change(screen.getByLabelText(/Name/), {
      target: { value: "OrderInput" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Register schema" }));

    await waitFor(() => {
      expect(
        screen.getByRole("button", { name: "Overwrite existing version" }),
      ).toBeDefined();
    });

    // Resubmitting with overwrite=true hits the overwrite endpoint.
    mocks.fetchWithContext.mockResolvedValue(VALID_SCHEMA_RESPONSE);
    fireEvent.click(
      screen.getByRole("button", { name: "Overwrite existing version" }),
    );

    await waitFor(() => {
      const lastCall =
        mocks.fetchWithContext.mock.calls[
          mocks.fetchWithContext.mock.calls.length - 1
        ];
      expect(lastCall[0]).toBe("/schema?overwrite=true");
    });
  });

  it("registers the next version instead of overwriting the edited version", async () => {
    const initial: SchemaDefinition = {
      name: "OrderInput",
      version: 1,
      type: "JSON",
      data: { type: "object" },
      createdBy: "app",
      updatedBy: "",
      createTime: 0,
      updateTime: 0,
      tags: [],
    };
    const versionTwo = { ...VALID_SCHEMA_RESPONSE, version: 2 };
    mocks.fetchWithContext.mockResolvedValue(versionTwo);

    render(<SchemaEditorForm initialData={initial} onSaved={mocks.onSaved} />, {
      wrapper: Provider,
    });

    expect(screen.getByLabelText("Name")).toHaveValue("OrderInput");
    expect(screen.getByLabelText("Name")).toBeDisabled();
    expect(screen.getByLabelText("Version")).toHaveValue("2");
    expect(screen.getByLabelText("Version")).toBeDisabled();
    fireEvent.click(screen.getByRole("button", { name: "Create version 2" }));

    await waitFor(() => {
      expect(mocks.fetchWithContext).toHaveBeenCalledTimes(1);
    });

    const [path, , params] = mocks.fetchWithContext.mock.calls[0];
    expect(path).toBe("/schema?overwrite=false");
    expect(params.method).toBe("POST");
    expect(JSON.parse(params.body).version).toBe(2);
    expect(mocks.onSaved).toHaveBeenCalledWith(versionTwo);
  });

  it("requires externalRef for non-JSON schema types and omits data", async () => {
    const initial: SchemaDefinition = {
      name: "AvroSchema",
      version: 1,
      type: "AVRO",
      externalRef: "",
      data: undefined,
      createdBy: "app",
      updatedBy: "",
      createTime: 0,
      updateTime: 0,
      tags: [],
    };

    render(<SchemaEditorForm initialData={initial} onSaved={mocks.onSaved} />, {
      wrapper: Provider,
    });

    // The Monaco editor is hidden for external schema types.
    expect(screen.queryByTestId("schema-json-editor")).toBeNull();

    // Save is disabled while externalRef is empty.
    expect(
      screen.getByRole("button", { name: "Create version 2" }),
    ).toHaveProperty("disabled", true);

    fireEvent.change(screen.getByLabelText(/External reference/), {
      target: { value: "https://example.com/schema.avsc" },
    });

    expect(
      screen.getByRole("button", { name: "Create version 2" }),
    ).toHaveProperty("disabled", false);

    fireEvent.click(screen.getByRole("button", { name: "Create version 2" }));

    await waitFor(() => {
      expect(mocks.fetchWithContext).toHaveBeenCalledTimes(1);
    });

    const [path, , params] = mocks.fetchWithContext.mock.calls[0];
    expect(path).toBe("/schema?overwrite=false");
    const body = JSON.parse(params.body);
    expect(body.externalRef).toBe("https://example.com/schema.avsc");
    expect(body.data).toBeUndefined();
    expect(body.type).toBe("AVRO");
    expect(body.version).toBe(2);
  });

  it("imports valid sample JSON and generates a schema", async () => {
    render(<SchemaEditorForm onSaved={mocks.onSaved} />, { wrapper: Provider });

    fireEvent.click(screen.getByText("Import sample JSON"));

    const sampleInput = await screen.findByLabelText("Paste sample JSON data");
    fireEvent.change(sampleInput, {
      target: { value: '{"orderId":"A-1","total":42}' },
    });
    const generateButton = screen.getByRole("button", {
      name: "Generate schema",
    });
    await waitFor(() => expect(generateButton).not.toBeDisabled());
    fireEvent.click(generateButton);
    await waitFor(() =>
      expect(
        screen.queryByRole("heading", { name: "Import sample JSON" }),
      ).toBeNull(),
    );

    const expected = JSON.stringify(
      generateJsonSchema({ orderId: "A-1", total: 42 }),
      null,
      2,
    );
    expect(screen.getByTestId("schema-json-editor")).toHaveValue(expected);
    fireEvent.change(screen.getByLabelText(/Name/), {
      target: { value: "ImportedOrder" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Register schema" }));
    await waitFor(() =>
      expect(mocks.fetchWithContext).toHaveBeenCalledTimes(1),
    );
    const [, , params] = mocks.fetchWithContext.mock.calls[0];
    expect(JSON.parse(params.body).data).toEqual(
      generateJsonSchema({ orderId: "A-1", total: 42 }),
    );
  });

  it("keeps the editor unchanged on invalid sample JSON", async () => {
    render(<SchemaEditorForm onSaved={mocks.onSaved} />, { wrapper: Provider });

    const editor = screen.getByTestId(
      "schema-json-editor",
    ) as HTMLTextAreaElement;
    const original = editor.value;

    fireEvent.click(screen.getByText("Import sample JSON"));

    const sampleInput = await screen.findByLabelText("Paste sample JSON data");
    fireEvent.change(sampleInput, { target: { value: "{ not valid" } });
    const generateButton = screen.getByRole("button", {
      name: "Generate schema",
    });
    await waitFor(() => expect(generateButton).not.toBeDisabled());
    fireEvent.click(generateButton);

    // Dialog stays open (Generate button still present) and editor is untouched.
    expect(
      screen.getByRole("button", { name: "Generate schema" }),
    ).toBeDefined();
    expect(editor).toHaveValue(original);
  });
});
