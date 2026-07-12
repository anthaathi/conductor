import { beforeEach, describe, expect, it, vi } from "vitest";
import { render, screen, fireEvent, waitFor } from "@testing-library/react";
import type { TenantSearchResult } from "types/Tenant";

// --- Hoisted mocks (vi.mock factories are hoisted above const/let) -------

const mocks = vi.hoisted(() => {
  const data: { value: TenantSearchResult } = {
    value: {
      totalHits: 2,
      results: [
        { id: "default", name: "Default" },
        { id: "acme", name: "Acme" },
      ],
    },
  };
  return {
    mockRefetch: vi.fn(),
    mockSetActiveTenantId: vi.fn(),
    mockQueryClientClear: vi.fn(),
    mockFetchWithContext: vi.fn(),
    mockData: data,
  };
});

vi.mock("utils/query", () => ({
  useFetch: vi.fn(() => ({
    data: mocks.mockData.value,
    isFetching: false,
    refetch: mocks.mockRefetch,
  })),
}));

vi.mock("shared/useUserSettings", () => ({
  useUserSettings: () => ({
    activeTenantId: "default",
    setActiveTenantId: mocks.mockSetActiveTenantId,
    userSettings: { activeTenantId: "default" },
    isShowingConfetti: false,
    send: vi.fn(),
    service: {},
  }),
}));

vi.mock("queryClient", () => ({
  queryClient: { clear: mocks.mockQueryClientClear },
}));

vi.mock("plugins/fetch", () => ({
  fetchWithContext: (...args: unknown[]) => mocks.mockFetchWithContext(...args),
  fetchContextNonHook: () => ({ stack: "test", ready: true }),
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
    buttons: Array<{ label?: string; onClick?: () => void }>;
  }) => (
    <div>
      {buttons.map((btn, i) => (
        <button key={i} onClick={btn.onClick} data-testid={`header-btn-${i}`}>
          {btn.label}
        </button>
      ))}
    </div>
  ),
}));

vi.mock("react-helmet", () => ({
  Helmet: ({ children }: { children: React.ReactNode }) => <>{children}</>,
}));

vi.mock("components", () => ({
  DataTable: ({
    data,
    columns,
  }: {
    data: Array<Record<string, string>>;
    columns: Array<{
      id: string;
      name: string;
      label: string;
      renderer?: (
        value: string,
        row: Record<string, string>,
      ) => React.ReactNode;
    }>;
  }) => (
    <table data-testid="tenant-table">
      <thead>
        <tr>
          {columns.map((c) => (
            <th key={c.id}>{c.label}</th>
          ))}
        </tr>
      </thead>
      <tbody>
        {data.map((row) => (
          <tr key={row.id} data-testid={`row-${row.id}`}>
            {columns.map((col) => {
              const val = row[col.name];
              return (
                <td key={col.id} data-testid={`cell-${row.id}-${col.id}`}>
                  {col.renderer ? col.renderer(val, row) : val}
                </td>
              );
            })}
          </tr>
        ))}
      </tbody>
    </table>
  ),
}));

// --- Test ----------------------------------------------------------------

import { Tenants } from "./Tenants";
import { useFetch } from "utils/query";

describe("Tenants page", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.mockData.value = {
      totalHits: 2,
      results: [
        { id: "default", name: "Default" },
        { id: "acme", name: "Acme" },
      ],
    };
  });

  it("renders tenant rows from SearchResult", () => {
    render(<Tenants />);

    expect(screen.getByTestId("row-default")).toBeDefined();
    expect(screen.getByTestId("row-acme")).toBeDefined();
    expect(screen.getByTestId("cell-default-id").textContent).toBe("default");
    expect(screen.getByTestId("cell-acme-name").textContent).toBe("Acme");
  });

  it("sends start, size, and search params via useFetch", () => {
    render(<Tenants />);

    const fetchPath = (useFetch as ReturnType<typeof vi.fn>).mock.calls[0][0];
    expect(fetchPath).toContain("start=0");
    expect(fetchPath).toContain("size=10");
    expect(fetchPath).toContain("search=");
  });

  it("marks the active tenant row with 'Active' status", () => {
    render(<Tenants />);

    expect(screen.getByTestId("cell-default-status").textContent).toBe(
      "Active",
    );
    expect(screen.getByTestId("cell-acme-status").textContent).toBe("");
  });

  it("opens create dialog on 'Create Tenant' button click", () => {
    render(<Tenants />);

    fireEvent.click(screen.getByTestId("header-btn-0"));

    expect(screen.getByLabelText("Tenant ID")).toBeDefined();
    expect(screen.getByLabelText("Tenant Name")).toBeDefined();
  });

  it("submits {id, name} on create and refetches", async () => {
    mocks.mockFetchWithContext.mockResolvedValue({
      id: "beta",
      name: "Beta",
    });

    render(<Tenants />);

    fireEvent.click(screen.getByTestId("header-btn-0"));

    const idInput = screen.getByLabelText("Tenant ID");
    const nameInput = screen.getByLabelText("Tenant Name");

    fireEvent.change(idInput, { target: { value: "beta" } });
    fireEvent.change(nameInput, { target: { value: "Beta" } });

    fireEvent.click(screen.getByRole("button", { name: "Create tenant" }));

    await waitFor(() => {
      expect(mocks.mockFetchWithContext).toHaveBeenCalledTimes(1);
    });

    const callArgs = mocks.mockFetchWithContext.mock.calls[0];
    expect(callArgs[0]).toBe("/tenants");
    const body = JSON.parse(callArgs[2].body);
    expect(body).toEqual({ id: "beta", name: "Beta" });
    expect(callArgs[2].method).toBe("POST");

    await waitFor(() => {
      expect(mocks.mockRefetch).toHaveBeenCalled();
    });
  });

  it("displays create error and keeps dialog open on failure", async () => {
    mocks.mockFetchWithContext.mockRejectedValue(
      new Response("Tenant already exists", { status: 409 }),
    );

    render(<Tenants />);

    fireEvent.click(screen.getByTestId("header-btn-0"));

    fireEvent.change(screen.getByLabelText("Tenant ID"), {
      target: { value: "acme" },
    });
    fireEvent.change(screen.getByLabelText("Tenant Name"), {
      target: { value: "Acme" },
    });

    fireEvent.click(screen.getByRole("button", { name: "Create tenant" }));

    await waitFor(() => {
      expect(screen.getByRole("alert")).toBeDefined();
    });
  });

  it("switch button sends SET_ACTIVE_TENANT and clears queryClient", () => {
    render(<Tenants />);

    const switchBtn = screen
      .getByTestId("cell-acme-actions")
      .querySelector("button");
    expect(switchBtn).toBeDefined();
    expect(switchBtn?.disabled).toBe(false);

    fireEvent.click(switchBtn!);

    expect(mocks.mockSetActiveTenantId).toHaveBeenCalledWith("acme");
    expect(mocks.mockQueryClientClear).toHaveBeenCalled();
  });

  it("switch button is disabled for the active tenant", () => {
    render(<Tenants />);

    const switchBtn = screen
      .getByTestId("cell-default-actions")
      .querySelector("button");
    expect(switchBtn?.disabled).toBe(true);
  });

  it("updates search params when Search button is clicked", () => {
    render(<Tenants />);

    const searchInput = screen.getByLabelText("Search tenants");
    fireEvent.change(searchInput, { target: { value: "ac" } });
    fireEvent.click(screen.getByText("Search"));

    const allCalls = (useFetch as ReturnType<typeof vi.fn>).mock.calls;
    const latestCall = allCalls[allCalls.length - 1];
    const fetchPath = latestCall[0];
    expect(fetchPath).toContain("search=ac");
    expect(fetchPath).toContain("start=0");
  });
});
