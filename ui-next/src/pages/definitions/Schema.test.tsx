import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import type { SchemaDefinition } from "types/SchemaDefinition";
import { SCHEMAS_URL } from "utils/constants/route";

// --- Hoisted mocks -------------------------------------------------------

const mocks = vi.hoisted(() => {
  const row = (name: string, version: number): SchemaDefinition => ({
    name,
    version,
    type: "JSON",
    createdBy: "app",
    updatedBy: "",
    createTime: 1700000000000,
    updateTime: 0,
    tags: [],
  });
  return {
    latestQuery: {
      data: [row("OrderInput", 1)],
      isFetching: false,
      refetch: vi.fn(),
    },
    allQuery: {
      data: [row("OrderInput", 1), row("OrderInput", 2)],
      isFetching: false,
      refetch: vi.fn(),
    },
    mockPushHistory: vi.fn(),
    mockFetchWithContext: vi.fn().mockResolvedValue(null),
  };
});

vi.mock("utils/hooks/useGetSchemas", () => ({
  useGetSchemas: () => mocks.latestQuery,
}));

vi.mock("utils/query", () => ({
  useFetch: vi.fn(() => mocks.allQuery),
}));

vi.mock("utils/hooks/usePushHistory", () => ({
  usePushHistory: () => mocks.mockPushHistory,
}));

vi.mock("plugins/fetch", () => ({
  fetchWithContext: (...args: unknown[]) =>
    mocks.mockFetchWithContext(...(args as Parameters<typeof fetch>)),
  fetchContextNonHook: () => ({ stack: "test", ready: true }),
}));

vi.mock("@phosphor-icons/react", () => ({
  ArrowClockwise: () => <span data-testid="refresh-icon" />,
  Eye: () => <span data-testid="preview-icon" />,
  Trash: () => <span data-testid="delete-icon" />,
}));

vi.mock("components/icons/AddIcon", () => ({
  default: () => <span data-testid="add-icon" />,
}));

vi.mock("react-helmet", () => ({
  Helmet: ({ children }: { children: React.ReactNode }) => <>{children}</>,
}));

// --- UI component mocks --------------------------------------------------

vi.mock("components/ui/layout/SectionContainer", () => ({
  default: ({ children }: { children: React.ReactNode }) => (
    <div data-testid="section-container">{children}</div>
  ),
}));

vi.mock("components/layout/SectionHeader", () => ({
  default: ({
    title,
    actions,
  }: {
    title: string;
    actions?: React.ReactNode;
  }) => (
    <div data-testid="section-header">
      <span>{title}</span>
      {actions}
    </div>
  ),
}));

vi.mock("components/ui/layout/SectionHeaderActions", () => ({
  default: ({
    buttons,
  }: {
    buttons: Array<{ id?: string; label?: string; onClick?: () => void }>;
  }) => (
    <div>
      {buttons.map((btn, i) => (
        <button
          key={i}
          id={btn.id}
          data-testid={`header-btn-${i}`}
          onClick={btn.onClick}
        >
          {btn.label}
        </button>
      ))}
    </div>
  ),
}));

vi.mock("components/ui/Header", () => ({
  default: () => <div data-testid="header" />,
}));

vi.mock("components/ui/NoDataComponent", () => ({
  default: ({
    buttonText,
    buttonHandler,
  }: {
    buttonText?: string;
    buttonHandler?: () => void;
  }) => (
    <div data-testid="no-data">
      <button onClick={buttonHandler}>{buttonText}</button>
    </div>
  ),
}));

vi.mock("components/ui/SnackbarMessage", () => ({
  SnackbarMessage: ({ message }: { message?: string }) => (
    <div data-testid="snackbar">{message}</div>
  ),
}));

vi.mock("components/ui/dialogs/ConfirmChoiceDialog", () => ({
  default: ({
    handleConfirmationValue,
    valueToBeDeleted,
  }: {
    handleConfirmationValue: (confirmed: boolean) => void;
    valueToBeDeleted?: string;
  }) => (
    <div data-testid="confirm-dialog">
      <span data-testid="confirm-value">{valueToBeDeleted}</span>
      <button
        data-testid="confirm-delete-btn"
        onClick={() => handleConfirmationValue(true)}
      >
        Confirm
      </button>
    </div>
  ),
}));

vi.mock("../definition/schema/SchemaPreviewDialog", () => ({
  SchemaPreviewDialog: ({
    schemaName,
    schemaVersion,
  }: {
    schemaName: string;
    schemaVersion?: number;
  }) => (
    <div data-testid="schema-preview-dialog">
      {schemaName}:{schemaVersion}
    </div>
  ),
}));

vi.mock("components", () => ({
  NavLink: ({
    path,
    children,
  }: {
    path: string;
    children: React.ReactNode;
  }) => (
    <a href={path} data-testid="schema-name-link">
      {children}
    </a>
  ),
  Paper: ({ children }: { children: React.ReactNode }) => (
    <div data-testid="paper">{children}</div>
  ),
  Button: ({
    children,
    onClick,
  }: {
    children?: React.ReactNode;
    onClick?: () => void;
  }) => <button onClick={onClick}>{children}</button>,
  IconButton: ({
    id,
    onClick,
    children,
  }: {
    id?: string;
    onClick?: () => void;
    children?: React.ReactNode;
  }) => (
    <button id={id} data-testid={id} onClick={onClick}>
      {children}
    </button>
  ),
  DataTable: (props: {
    data: Array<Record<string, unknown>>;
    columns: Array<{
      id: string;
      name: string;
      renderer?: (
        value: unknown,
        row: Record<string, unknown>,
      ) => React.ReactNode;
    }>;
    customActions?: React.ReactNode;
    noDataComponent?: React.ReactNode;
  }) => (
    <div data-testid="schema-data-table">
      {props.customActions}
      {props.data.length === 0 ? props.noDataComponent : null}
      {props.data.map((row) => (
        <div key={String(row.id)} data-testid={`row-${String(row.id)}`}>
          {props.columns.map((col) => (
            <span key={col.id} data-testid={`cell-${String(row.id)}-${col.id}`}>
              {col.renderer
                ? col.renderer(row[col.name], row)
                : String(row[col.name] ?? "")}
            </span>
          ))}
        </div>
      ))}
    </div>
  ),
}));

// --- Test ----------------------------------------------------------------

import Schema from "./Schema";
import { useFetch } from "utils/query";

describe("Schema list page", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.mockFetchWithContext.mockResolvedValue(null);
    mocks.latestQuery.data = [
      {
        name: "OrderInput",
        version: 1,
        type: "JSON",
        createdBy: "app",
        updatedBy: "",
        createTime: 1700000000000,
        updateTime: 0,
        tags: [],
      },
    ];
    mocks.allQuery.data = [
      {
        name: "OrderInput",
        version: 1,
        type: "JSON",
        createdBy: "app",
        updatedBy: "",
        createTime: 1700000000000,
        updateTime: 0,
        tags: [],
      },
      {
        name: "OrderInput",
        version: 2,
        type: "JSON",
        createdBy: "app",
        updatedBy: "",
        createTime: 1700000000001,
        updateTime: 0,
        tags: [],
      },
    ];
  });

  it("renders fetched schema rows from the latest-by-name query", () => {
    render(<Schema />);

    expect(screen.getByTestId("row-OrderInput:1")).toBeDefined();
    expect(screen.getByTestId("schema-name-link").textContent).toBe(
      "OrderInput",
    );
  });

  it("navigates to SCHEMAS_URL.DEF on 'Register schema'", () => {
    render(<Schema />);

    fireEvent.click(screen.getByTestId("header-btn-0"));

    expect(mocks.mockPushHistory).toHaveBeenCalledWith(SCHEMAS_URL.DEF);
  });

  it("wires the all-versions query to /schema?allVersions=true", () => {
    render(<Schema />);

    expect(useFetch).toHaveBeenCalledWith("/schema?allVersions=true", {
      enabled: false,
    });
  });

  it("switches to all-versions data when the toggle is enabled", () => {
    render(<Schema />);

    // Latest-by-name default shows a single row.
    expect(screen.queryByTestId("row-OrderInput:2")).toBeNull();

    const toggle = screen.getByLabelText("Show all versions");
    fireEvent.click(toggle);

    expect(useFetch).toHaveBeenLastCalledWith("/schema?allVersions=true", {
      enabled: true,
    });
    expect(screen.getByTestId("row-OrderInput:2")).toBeDefined();
  });

  it("opens the preview dialog for a schema row", () => {
    render(<Schema />);

    expect(screen.queryByTestId("schema-preview-dialog")).toBeNull();

    fireEvent.click(screen.getByTestId("preview-OrderInput-1-btn"));

    expect(screen.getByTestId("schema-preview-dialog")).toBeDefined();
    expect(screen.getByTestId("schema-preview-dialog").textContent).toBe(
      "OrderInput:1",
    );
  });

  it("deletes a schema after typed confirmation", async () => {
    render(<Schema />);

    fireEvent.click(screen.getByTestId("delete-OrderInput-1-btn"));

    // Confirmation dialog appears with the required typed value.
    expect(screen.getByTestId("confirm-dialog")).toBeDefined();
    expect(screen.getByTestId("confirm-value").textContent).toBe(
      "OrderInput:1",
    );

    fireEvent.click(screen.getByTestId("confirm-delete-btn"));

    await waitFor(() => {
      expect(mocks.mockFetchWithContext).toHaveBeenCalledTimes(1);
    });

    const [path, , params] = mocks.mockFetchWithContext.mock.calls[0];
    expect(path).toBe("/schema/OrderInput/1");
    expect(params.method).toBe("DELETE");
  });
});
