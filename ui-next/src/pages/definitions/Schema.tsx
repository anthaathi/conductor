import { Box, FormControlLabel, Switch, Tooltip } from "@mui/material";
import {
  ArrowClockwise as RefreshIcon,
  Eye as PreviewIcon,
  Trash as DeleteIcon,
} from "@phosphor-icons/react";
import { Button, DataTable, IconButton, NavLink, Paper } from "components";
import { ColumnCustomType } from "components/ui/DataTable/types";
import ConfirmChoiceDialog from "components/ui/dialogs/ConfirmChoiceDialog";
import Header from "components/ui/Header";
import NoDataComponent from "components/ui/NoDataComponent";
import { SnackbarMessage } from "components/ui/SnackbarMessage";
import { SchemaPreviewDialog } from "../definition/schema/SchemaPreviewDialog";
import AddIcon from "components/icons/AddIcon";
import { fetchContextNonHook, fetchWithContext } from "plugins/fetch";
import { useCallback, useMemo, useState } from "react";
import SectionContainer from "components/ui/layout/SectionContainer";
import SectionHeader from "components/layout/SectionHeader";
import SectionHeaderActions from "components/ui/layout/SectionHeaderActions";
import { Helmet } from "react-helmet";
import { SchemaDefinition } from "types/SchemaDefinition";
import { PopoverMessage } from "types/Messages";
import { SCHEMAS_URL } from "utils/constants/route";
import { useGetSchemas } from "utils/hooks/useGetSchemas";
import { usePushHistory } from "utils/hooks/usePushHistory";
import { useFetch } from "utils/query";

const SCHEMA_EMPTY_DESCRIPTION = `A **schema definition** registers a JSON Schema used to validate workflow and task input and output data, ensuring data integrity throughout workflow execution.`;

async function readErrorMessage(cause: unknown): Promise<string> {
  if (cause instanceof Response) {
    try {
      const body: unknown = await cause.json();
      if (
        body &&
        typeof body === "object" &&
        "message" in body &&
        typeof body.message === "string"
      ) {
        return body.message;
      }
    } catch {
      // ignore parse failure and fall through to the default
    }
  }
  return cause instanceof Error ? cause.message : "Unable to delete schema";
}

const Schema = () => {
  const [allVersions, setAllVersions] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState<SchemaDefinition | null>(
    null,
  );
  const [toastMessage, setToastMessage] = useState<PopoverMessage | null>(null);
  const [previewSchema, setPreviewSchema] = useState<SchemaDefinition | null>(
    null,
  );

  const pushHistory = usePushHistory();

  // Default list is latest-by-name (useGetSchemas fetches /schema). The toggle
  // switches to /schema?allVersions=true via a dedicated query.
  const latestQuery = useGetSchemas();
  const allQuery = useFetch<SchemaDefinition[]>("/schema?allVersions=true", {
    enabled: allVersions,
  });
  const data = (allVersions ? allQuery.data : latestQuery.data) ?? [];
  const isFetching = allVersions ? allQuery.isFetching : latestQuery.isFetching;
  const refetch = allVersions ? allQuery.refetch : latestQuery.refetch;

  const tableData = useMemo(
    () =>
      data.map((schema) => ({
        ...schema,
        // Composite key since name repeats across versions.
        id: `${schema.name}:${schema.version}`,
      })),
    [data],
  );

  const columns = useMemo(
    () => [
      {
        id: "name",
        name: "name",
        label: "Name",
        minWidth: "240px",
        renderer: (name: string, row: SchemaDefinition) => (
          <NavLink
            path={`${SCHEMAS_URL.BASE}/${encodeURIComponent(name)}/${row.version}`}
          >
            {name}
          </NavLink>
        ),
        tooltip: "Schema name",
      },
      {
        id: "version",
        name: "version",
        label: "Version",
        grow: 0.5,
        tooltip: "Schema version",
      },
      {
        id: "type",
        name: "type",
        label: "Type",
        grow: 0.5,
        tooltip: "Schema type",
      },
      {
        id: "createdBy",
        name: "createdBy",
        label: "Created by",
        tooltip: "Schema created by",
      },
      {
        id: "createTime",
        name: "createTime",
        label: "Created time",
        type: ColumnCustomType.DATE,
        tooltip: "Schema created time",
      },
      {
        id: "updatedBy",
        name: "updatedBy",
        label: "Updated by",
        tooltip: "Schema updated by",
      },
      {
        id: "updateTime",
        name: "updateTime",
        label: "Last updated",
        type: ColumnCustomType.DATE,
        tooltip: "Schema updated time",
      },
      {
        id: "actions",
        name: "name",
        label: "Actions",
        sortable: false,
        searchable: false,
        grow: 0.5,
        minWidth: "100px",
        tooltip: "Actions that can be performed on the schema",
        renderer: (_name: string, row: SchemaDefinition) => (
          <Box sx={{ display: "flex", gap: 1 }}>
            <Tooltip title="Preview schema">
              <IconButton
                id={`preview-${row.name}-${row.version}-btn`}
                size="small"
                onClick={() => setPreviewSchema(row)}
              >
                <PreviewIcon size={20} />
              </IconButton>
            </Tooltip>
            <Tooltip title="Delete schema">
              <IconButton
                id={`delete-${row.name}-${row.version}-btn`}
                size="small"
                color="error"
                onClick={() => setConfirmDelete(row)}
              >
                <DeleteIcon size={20} />
              </IconButton>
            </Tooltip>
          </Box>
        ),
      },
    ],
    [],
  );

  const handleConfirmDelete = useCallback(
    async (confirmed: boolean) => {
      const target = confirmDelete;
      setConfirmDelete(null);
      if (!confirmed || !target) return;
      try {
        await fetchWithContext(
          `/schema/${encodeURIComponent(target.name)}/${target.version}`,
          fetchContextNonHook(),
          { method: "DELETE" },
          false,
          false,
        );
        setToastMessage({
          text: "Schema deleted successfully",
          severity: "success",
        });
        refetch();
      } catch (cause) {
        setToastMessage({
          text: await readErrorMessage(cause),
          severity: "error",
        });
      }
    },
    [confirmDelete, refetch],
  );

  return (
    <>
      <Helmet>
        <title>Schemas</title>
      </Helmet>
      {confirmDelete && (
        <ConfirmChoiceDialog
          header="Deletion Confirmation"
          message={
            <>
              Are you sure you want to delete{" "}
              <strong style={{ color: "red" }}>
                {confirmDelete.name} version {confirmDelete.version}
              </strong>{" "}
              schema? This cannot be undone.
              <div style={{ marginTop: "15px" }}>
                Please type{" "}
                <strong>
                  {confirmDelete.name}:{confirmDelete.version}
                </strong>{" "}
                to confirm.
              </div>
            </>
          }
          handleConfirmationValue={handleConfirmDelete}
          isInputConfirmation
          valueToBeDeleted={`${confirmDelete.name}:${confirmDelete.version}`}
        />
      )}
      {previewSchema && (
        <SchemaPreviewDialog
          open
          schemaName={previewSchema.name}
          schemaVersion={previewSchema.version}
          onClose={() => setPreviewSchema(null)}
        />
      )}
      <SectionHeader
        title="Schemas"
        _deprecate_marginTop={0}
        actions={
          <SectionHeaderActions
            buttons={[
              {
                id: "define-schema-btn",
                label: "Register schema",
                onClick: () => pushHistory(SCHEMAS_URL.DEF),
                startIcon: <AddIcon />,
              },
            ]}
          />
        }
      />
      <SectionContainer>
        {/*@ts-ignore*/}
        <Paper variant="outlined">
          <Header loading={isFetching} />
          <DataTable
            localStorageKey="schemasTableV2"
            quickSearchEnabled
            quickSearchPlaceholder="Search schemas"
            defaultShowColumns={[
              "name",
              "version",
              "type",
              "updateTime",
              "actions",
            ]}
            keyField="id"
            data={tableData}
            columns={columns}
            customActions={[
              <FormControlLabel
                key="all-versions-toggle"
                control={
                  <Switch
                    checked={allVersions}
                    onChange={(_, checked) => setAllVersions(checked)}
                    size="small"
                  />
                }
                label="Show all versions"
              />,
              <Tooltip title="Refresh Schemas" key="refresh-schemas">
                <Button
                  variant="text"
                  color="inherit"
                  size="small"
                  startIcon={<RefreshIcon />}
                  key="refresh"
                  onClick={() => refetch()}
                >
                  Refresh
                </Button>
              </Tooltip>,
            ]}
            noDataComponent={
              <NoDataComponent
                title="Schema"
                description={SCHEMA_EMPTY_DESCRIPTION}
                buttonText="Register a Schema"
                buttonHandler={() => pushHistory(SCHEMAS_URL.DEF)}
              />
            }
          />
        </Paper>
      </SectionContainer>
      {toastMessage && (
        <SnackbarMessage
          autoHideDuration={3000}
          id="schema-list-toast-message"
          message={toastMessage.text}
          severity={toastMessage.severity}
          onDismiss={() => setToastMessage(null)}
        />
      )}
    </>
  );
};

export default Schema;
