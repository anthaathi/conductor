import { fetchContextNonHook, fetchWithContext } from "plugins/fetch";
import { FormDefinition } from "types/FormTypes";
import { AuthHeaders } from "types/common";

export type ApiHeaders = AuthHeaders;

const context = fetchContextNonHook();
const jsonHeaders = (headers?: ApiHeaders) => ({
  "Content-Type": "application/json",
  ...headers,
});

export const saveFormDefinition = (
  form: FormDefinition,
  newVersion = false,
  authHeaders?: ApiHeaders,
): Promise<FormDefinition> =>
  fetchWithContext(`/forms?newVersion=${newVersion}`, context, {
    method: "POST",
    headers: jsonHeaders(authHeaders),
    body: JSON.stringify(form),
  });

export const fetchFormDefinition = (
  id: string,
  version?: number,
  authHeaders?: ApiHeaders,
): Promise<FormDefinition> =>
  fetchWithContext(
    `/forms/${encodeURIComponent(id)}${version == null ? "" : `/${version}`}`,
    context,
    { headers: authHeaders },
  );

export const fetchFormDefinitions = (
  allVersions = false,
  authHeaders?: ApiHeaders,
): Promise<FormDefinition[]> =>
  fetchWithContext(`/forms?allVersions=${allVersions}`, context, {
    headers: authHeaders,
  });

export const deleteFormDefinition = (
  id: string,
  version?: number,
  authHeaders?: ApiHeaders,
): Promise<void> =>
  fetchWithContext(
    `/forms/${encodeURIComponent(id)}${version == null ? "" : `/${version}`}`,
    context,
    { method: "DELETE", headers: authHeaders },
  );
