import { renderHook } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { AUTH_HEADER_NAME, useAuthHeaders } from "./query";

const mocks = vi.hoisted(() => ({
  getAccessToken: vi.fn<() => string | null>(),
}));

vi.mock("plugins/registry", () => ({
  pluginRegistry: {
    getAccessToken: mocks.getAccessToken,
  },
}));

vi.mock("components/features/auth/tokenManagerJotai", () => ({
  getAccessToken: () => null,
}));

describe("useAuthHeaders", () => {
  it("keeps the headers reference stable while the access token is unchanged", () => {
    mocks.getAccessToken.mockReturnValue("token");
    const { result, rerender } = renderHook(() => useAuthHeaders());
    const initialHeaders = result.current;

    rerender();

    expect(result.current).toBe(initialHeaders);
    expect(result.current).toEqual({ [AUTH_HEADER_NAME]: "token" });
  });
});
