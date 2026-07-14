import { Typography } from "@mui/material";
import {
  ArrowClockwiseIcon as RefreshIcon,
  EyeIcon as PreviewIcon,
} from "@phosphor-icons/react";
import { Button, DataTable, NavLink, Paper } from "components";
import AddIcon from "components/icons/AddIcon";
import SectionHeader from "components/layout/SectionHeader";
import Header from "components/ui/Header";
import NoDataComponent from "components/ui/NoDataComponent";
import { ColumnCustomType } from "components/ui/DataTable/types";
import SectionContainer from "components/ui/layout/SectionContainer";
import SectionHeaderActions from "components/ui/layout/SectionHeaderActions";
import { fetchFormDefinitions } from "commonServices/forms";
import { useCallback, useEffect, useMemo, useState } from "react";
import { Helmet } from "react-helmet";
import { Link } from "react-router-dom";
import { FormDefinition } from "types/FormTypes";
import { FORMS_URL } from "utils/constants/route";
import { useAuthHeaders } from "utils/query";

export const FormsPage = () => {
  const authHeaders = useAuthHeaders();
  const [forms, setForms] = useState<FormDefinition[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const tableData = useMemo(
    () =>
      forms.map((form) => ({
        ...form,
        rowId: `${form.id}:${form.version}`,
      })),
    [forms],
  );
  const columns = useMemo(
    () => [
      {
        id: "name",
        name: "name",
        label: "Name",
        minWidth: "240px",
        renderer: (name: string | undefined, row: FormDefinition) => (
          <NavLink
            path={`${FORMS_URL.BASE}/${encodeURIComponent(row.id)}/${row.version}`}
          >
            {name || row.id}
          </NavLink>
        ),
      },
      {
        id: "id",
        name: "id",
        label: "Form ID",
        minWidth: "220px",
      },
      {
        id: "version",
        name: "version",
        label: "Version",
        grow: 0.5,
      },
      {
        id: "updateTime",
        name: "updateTime",
        label: "Last updated",
        type: ColumnCustomType.DATE,
      },
      {
        id: "actions",
        name: "id",
        label: "Actions",
        sortable: false,
        searchable: false,
        grow: 0.5,
        minWidth: "120px",
        renderer: (_id: string, row: FormDefinition) => (
          <Button
            component={Link}
            to={`${FORMS_URL.BASE}/${encodeURIComponent(row.id)}/${row.version}/preview`}
            size="small"
            variant="text"
            startIcon={<PreviewIcon />}
          >
            Preview
          </Button>
        ),
      },
    ],
    [],
  );

  const loadForms = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      setForms(await fetchFormDefinitions(false, authHeaders));
    } catch {
      setError("Unable to load forms");
    } finally {
      setLoading(false);
    }
  }, [authHeaders]);

  useEffect(() => {
    void loadForms();
  }, [loadForms]);

  return (
    <>
      <Helmet>
        <title>Forms</title>
      </Helmet>
      <SectionHeader
        title="Forms"
        _deprecate_marginTop={0}
        actions={
          <SectionHeaderActions
            buttons={[
              {
                customButtonElement: (
                  <Button
                    component={Link}
                    to={FORMS_URL.NEW}
                    startIcon={<AddIcon />}
                  >
                    Create form
                  </Button>
                ),
              },
            ]}
          />
        }
      />
      <SectionContainer>
        <Paper variant="outlined">
          <Header loading={loading} />
          {error ? (
            <Typography color="error" sx={{ p: 3 }}>
              {error}
            </Typography>
          ) : (
            <DataTable
              localStorageKey="formsTable"
              quickSearchEnabled
              quickSearchPlaceholder="Search forms"
              defaultShowColumns={[
                "name",
                "id",
                "version",
                "updateTime",
                "actions",
              ]}
              keyField="rowId"
              data={tableData}
              columns={columns}
              customActions={[
                <Button
                  variant="text"
                  color="inherit"
                  size="small"
                  startIcon={<RefreshIcon />}
                  key="refresh"
                  onClick={loadForms}
                >
                  Refresh
                </Button>,
              ]}
              noDataComponent={
                <NoDataComponent
                  title="Form"
                  description="A **form definition** creates a versioned form for User Tasks and other workflow interactions."
                  buttonText="Create a Form"
                  buttonHandler={() => window.location.assign(FORMS_URL.NEW)}
                />
              }
            />
          )}
        </Paper>
      </SectionContainer>
    </>
  );
};
