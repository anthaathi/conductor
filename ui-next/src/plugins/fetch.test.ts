import { beforeEach, describe, expect, it, vi } from "vitest";

// Mock global fetch — each test configures the response.
const mockFetch = vi.fn();

vi.mock("./env", () => ({
  useEnv: () => ({ stack: "test" }),
}));

vi.mock("components/providers/messageContext", () => ({
  MessageContext: { Provider: ({ children }: { children: unknown }) => children },
}));

import { fetchWithContext } from "./fetch";

function mockOkResponse(body: unknown) {
  const text = typeof body === "string" ? body : JSON.stringify(body);
  return {
    ok: true,
    text: () => Promise.resolve(text),
  };
}

describe("fetchWithContext — X-Tenant-ID injection", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
    mockFetch.mockReset();
    mockFetch.mockResolvedValue(mockOkResponse({ ok: true }));
    vi.stubGlobal("fetch", mockFetch);
  });

  it("sends X-Tenant-ID from persisted activeTenantId", async () => {
    localStorage.setItem(
      "userSettings",
      JSON.stringify({ activeTenantId: "acme" }),
    );

    await fetchWithContext("test", null, {});

    const callArgs = mockFetch.mock.calls[0];
    const params = callArgs[1];
    expect(params.headers["X-Tenant-ID"]).toBe("acme");
  });

  it("defaults to 'default' when no stored tenant exists", async () => {
    await fetchWithContext("test", null, {});

    const params = mockFetch.mock.calls[0][1];
    expect(params.headers["X-Tenant-ID"]).toBe("default");
  });

  it("defaults to 'default' when stored tenant is blank", async () => {
    localStorage.setItem(
      "userSettings",
      JSON.stringify({ activeTenantId: "  " }),
    );

    await fetchWithContext("test", null, {});

    const params = mockFetch.mock.calls[0][1];
    expect(params.headers["X-Tenant-ID"]).toBe("default");
  });

  it("preserves caller Content-Type header", async () => {
    localStorage.setItem(
      "userSettings",
      JSON.stringify({ activeTenantId: "acme" }),
    );

    await fetchWithContext("test", null, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: "{}",
    });

    const params = mockFetch.mock.calls[0][1];
    expect(params.headers["Content-Type"]).toBe("application/json");
    expect(params.headers["X-Tenant-ID"]).toBe("acme");
    expect(params.method).toBe("POST");
  });

  it("preserves caller X-Authorization header", async () => {
    localStorage.setItem(
      "userSettings",
      JSON.stringify({ activeTenantId: "acme" }),
    );

    await fetchWithContext("test", null, {
      headers: { "X-Authorization": "token123" },
    });

    const params = mockFetch.mock.calls[0][1];
    expect(params.headers["X-Authorization"]).toBe("token123");
    expect(params.headers["X-Tenant-ID"]).toBe("acme");
  });

  it("does not mutate the caller header object", async () => {
    localStorage.setItem(
      "userSettings",
      JSON.stringify({ activeTenantId: "acme" }),
    );

    const callerHeaders = { "Content-Type": "application/json" };
    const callerParams = { method: "POST", headers: callerHeaders };

    await fetchWithContext("test", null, callerParams);

    // The original object must be untouched
    expect(callerHeaders).toEqual({ "Content-Type": "application/json" });
    expect(callerParams.headers).toBe(callerHeaders);
    expect(
      (callerParams.headers as Record<string, string>)["X-Tenant-ID"],
    ).toBeUndefined();
  });

  it("handles null fetchParams", async () => {
    localStorage.setItem(
      "userSettings",
      JSON.stringify({ activeTenantId: "acme" }),
    );

    await fetchWithContext("test", null, null);

    const params = mockFetch.mock.calls[0][1];
    expect(params.headers["X-Tenant-ID"]).toBe("acme");
  });

  it("handles undefined fetchParams", async () => {
    await fetchWithContext("test", null, undefined);

    const params = mockFetch.mock.calls[0][1];
    expect(params.headers["X-Tenant-ID"]).toBe("default");
  });

  it("handles undefined context", async () => {
    await fetchWithContext("test", undefined, {});

    const params = mockFetch.mock.calls[0][1];
    expect(params.headers["X-Tenant-ID"]).toBe("default");
  });

  it("returns parsed JSON on success", async () => {
    mockFetch.mockResolvedValue(mockOkResponse({ id: "t1", name: "Test" }));

    const result = await fetchWithContext("test", null, {});
    expect(result).toEqual({ id: "t1", name: "Test" });
  });

  it("returns null for empty response body", async () => {
    mockFetch.mockResolvedValue({
      ok: true,
      text: () => Promise.resolve(""),
    });

    const result = await fetchWithContext("test", null, {});
    expect(result).toBeNull();
  });

  it("returns text when isText is true", async () => {
    mockFetch.mockResolvedValue({
      ok: true,
      text: () => Promise.resolve("plain text"),
    });

    const result = await fetchWithContext("test", null, {}, true);
    expect(result).toBe("plain text");
  });

  it("throws on non-ok response when context has no setMessage", async () => {
    mockFetch.mockResolvedValue({
      ok: false,
      status: 400,
      text: () => Promise.resolve("error"),
    });

    await expect(
      fetchWithContext("test", null, {}),
    ).rejects.toBeDefined();
  });
});
