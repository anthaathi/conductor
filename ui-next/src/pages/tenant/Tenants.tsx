import { FormEvent, useState } from "react";
import {
  Alert,
  Box,
  Button,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  TextField,
  Typography,
} from "@mui/material";
import { Helmet } from "react-helmet";
import { DataTable } from "components";
import { LegacyColumn } from "components/ui/DataTable/types";
import SectionContainer from "components/ui/layout/SectionContainer";
import SectionHeader from "components/layout/SectionHeader";
import SectionHeaderActions from "components/ui/layout/SectionHeaderActions";
import { Tenant, TenantSearchResult } from "types/Tenant";
import { TENANTS_API_BASE_URL } from "utils/constants/api";
import { fetchWithContext, fetchContextNonHook } from "plugins/fetch";
import { useFetch } from "utils/query";
import { useUserSettings } from "shared/useUserSettings";
import { queryClient } from "queryClient";
import { getErrorMessage } from "utils/utils";

const DEFAULT_PAGE_SIZE = 10;

export function Tenants() {
  const { activeTenantId, setActiveTenantId } = useUserSettings();

  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(DEFAULT_PAGE_SIZE);
  const [searchInput, setSearchInput] = useState("");
  const [search, setSearch] = useState("");

  const [createOpen, setCreateOpen] = useState(false);
  const [formId, setFormId] = useState("");
  const [formName, setFormName] = useState("");
  const [createError, setCreateError] = useState("");
  const [creating, setCreating] = useState(false);

  const listPath = `${TENANTS_API_BASE_URL}?start=${page * pageSize}&size=${pageSize}&search=${encodeURIComponent(search)}`;
  const { data, isFetching, refetch } = useFetch<TenantSearchResult>(listPath, {
    staleTime: 0,
  });

  const tenants = data?.results ?? [];
  const totalHits = data?.totalHits ?? 0;

  const handleSearch = () => {
    setSearch(searchInput);
    setPage(0);
  };

  const handleSwitch = (tenantId: string) => {
    setActiveTenantId(tenantId);
    queryClient.clear();
  };

  const handleCreate = async () => {
    setCreating(true);
    setCreateError("");
    try {
      await fetchWithContext(
        TENANTS_API_BASE_URL,
        fetchContextNonHook(),
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            id: formId.trim(),
            name: formName.trim(),
          }),
        },
        false,
        false,
      );
      setCreateOpen(false);
      setFormId("");
      setFormName("");
      refetch();
    } catch (error) {
      const msg =
        error instanceof Response
          ? await getErrorMessage(error).catch(() => "Failed to create tenant")
          : "Failed to create tenant";
      setCreateError(msg);
    } finally {
      setCreating(false);
    }
  };

  const columns: LegacyColumn[] = [
    { id: "id", name: "id", label: "ID", sortable: true, grow: 1 },
    { id: "name", name: "name", label: "Name", sortable: true, grow: 2 },
    {
      id: "status",
      name: "id",
      label: "Status",
      sortable: false,
      renderer: (value: string) => (value === activeTenantId ? "Active" : ""),
    },
    {
      id: "actions",
      name: "id",
      label: "Actions",
      sortable: false,
      renderer: (value: string) => (
        <Button
          size="small"
          variant="outlined"
          disabled={value === activeTenantId}
          onClick={() => handleSwitch(value)}
        >
          Switch
        </Button>
      ),
    },
  ];

  return (
    <>
      <Helmet>
        <title>Tenants</title>
      </Helmet>
      <SectionHeader
        _deprecate_marginTop={0}
        title="Tenants"
        actions={
          <SectionHeaderActions
            buttons={[
              {
                label: "Create Tenant",
                color: "primary",
                onClick: () => {
                  setCreateError("");
                  setCreateOpen(true);
                },
              },
            ]}
          />
        }
      />
      <SectionContainer>
        <Box
          sx={{
            display: "flex",
            gap: 2,
            marginBottom: 2,
            alignItems: "center",
          }}
        >
          <TextField
            label="Search tenants"
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === "Enter") handleSearch();
            }}
            size="small"
          />
          <Button variant="contained" onClick={handleSearch}>
            Search
          </Button>
        </Box>
        <DataTable
          columns={columns}
          data={tenants}
          keyField="id"
          pagination
          paginationServer
          paginationTotalRows={totalHits}
          paginationPerPage={pageSize}
          paginationDefaultPage={page + 1}
          onChangePage={(nextPage: number) => setPage(nextPage - 1)}
          onChangeRowsPerPage={(newSize: number) => {
            setPageSize(newSize);
            setPage(0);
          }}
          progressPending={isFetching && tenants.length === 0}
          hideSearch
        />
      </SectionContainer>

      <Dialog
        open={createOpen}
        onClose={() => creating || setCreateOpen(false)}
        maxWidth="sm"
        fullWidth
        PaperProps={{
          component: "form",
          onSubmit: (event: FormEvent<HTMLFormElement>) => {
            event.preventDefault();
            void handleCreate();
          },
          sx: { maxWidth: 520 },
        }}
      >
        <DialogTitle sx={{ px: 3, py: 2.5 }}>Create Tenant</DialogTitle>
        <DialogContent sx={{ px: 3, pt: "24px !important", pb: 4 }}>
          <Box
            sx={{
              display: "flex",
              flexDirection: "column",
              gap: 3,
            }}
          >
            <Box>
              <Typography
                component="label"
                htmlFor="tenant-id"
                variant="body2"
                sx={{ display: "block", mb: 1, fontWeight: 500 }}
              >
                Tenant ID
              </Typography>
              <TextField
                id="tenant-id"
                autoFocus
                fullWidth
                value={formId}
                onChange={(e) => setFormId(e.target.value)}
                helperText="Use letters, numbers, dots, underscores, or hyphens (maximum 128 characters)."
                size="small"
                disabled={creating}
              />
            </Box>
            <Box>
              <Typography
                component="label"
                htmlFor="tenant-name"
                variant="body2"
                sx={{ display: "block", mb: 1, fontWeight: 500 }}
              >
                Tenant Name
              </Typography>
              <TextField
                id="tenant-name"
                fullWidth
                value={formName}
                onChange={(e) => setFormName(e.target.value)}
                size="small"
                disabled={creating}
              />
            </Box>
            {createError && <Alert severity="error">{createError}</Alert>}
          </Box>
        </DialogContent>
        <DialogActions sx={{ px: 3, py: 2.5, gap: 1.5 }}>
          <Button
            onClick={() => setCreateOpen(false)}
            disabled={creating}
            color="inherit"
          >
            Cancel
          </Button>
          <Button
            type="submit"
            variant="contained"
            disabled={creating || !formId.trim() || !formName.trim()}
            startIcon={creating ? <CircularProgress size={16} /> : undefined}
          >
            Create tenant
          </Button>
        </DialogActions>
      </Dialog>
    </>
  );
}

export default Tenants;
