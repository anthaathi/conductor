import { tryToJson } from "utils/utils";

export const DEFAULT_TENANT_ID = "default";

const USER_SETTINGS_STORAGE_KEY = "userSettings";

interface StoredUserSettings {
  activeTenantId?: string;
}

/**
 * Synchronously read the persisted active tenant id from localStorage.
 *
 * This is used by `fetchWithContext` at request time so that first-render
 * requests carry the correct `X-Tenant-ID` without waiting for XState
 * hydration to complete.
 */
export function getActiveTenantIdFromStorage(): string {
  try {
    const raw = window.localStorage.getItem(USER_SETTINGS_STORAGE_KEY);
    if (raw) {
      const parsed = tryToJson<StoredUserSettings>(raw);
      const id = parsed?.activeTenantId;
      if (id && typeof id === "string" && id.trim().length > 0) {
        return id.trim();
      }
    }
  } catch {
    // fall through to default
  }
  return DEFAULT_TENANT_ID;
}

/**
 * Write the active tenant id into the persisted `userSettings` object,
 * preserving any other keys already stored.
 *
 * The XState machine is the primary writer; this helper is provided for
 * non-React code paths that need to set the tenant without going through
 * the machine.
 */
export function setActiveTenantIdInStorage(tenantId: string): void {
  try {
    const raw = window.localStorage.getItem(USER_SETTINGS_STORAGE_KEY);
    const parsed = raw
      ? (tryToJson<StoredUserSettings & Record<string, unknown>>(raw) ?? {})
      : {};
    parsed.activeTenantId = tenantId;
    window.localStorage.setItem(
      USER_SETTINGS_STORAGE_KEY,
      JSON.stringify(parsed),
    );
  } catch {
    // best-effort write
  }
}
