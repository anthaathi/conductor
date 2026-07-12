export type Tenant = { id: string; name: string };

export type TenantCreateRequest = { id: string; name: string };

export type TenantSearchResult = { totalHits: number; results: Tenant[] };
