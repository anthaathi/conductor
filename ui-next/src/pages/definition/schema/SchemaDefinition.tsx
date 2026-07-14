import { Box, CircularProgress, Paper } from "@mui/material";
import { ConductorSectionHeader } from "components/layout/section/ConductorSectionHeader";
import SectionContainer from "components/ui/layout/SectionContainer";
import { queryClient } from "queryClient";
import { useFetchContext } from "plugins/fetch";
import { Helmet } from "react-helmet";
import { useLocation, useNavigate, useParams } from "react-router-dom";
import { SchemaDefinition as SchemaDefinitionType } from "types/SchemaDefinition";
import { SCHEMAS_URL } from "utils/constants/route";
import { useFetch } from "utils/query";
import { SchemaEditorForm } from "./SchemaEditorForm";

export const SchemaDefinition = () => {
  const { schemaName, version } = useParams();
  const location = useLocation();
  const navigate = useNavigate();
  const { setMessage } = useFetchContext();
  const createMode = location.pathname === SCHEMAS_URL.DEF || !schemaName;
  const decodedName = schemaName ? decodeURIComponent(schemaName) : "";
  const path = createMode
    ? ""
    : `/schema/${encodeURIComponent(decodedName)}${version ? `/${version}` : ""}`;
  const { data, isLoading } = useFetch<SchemaDefinitionType>(path, {
    enabled: !createMode,
  });

  const title = createMode ? "Register schema" : decodedName;

  if (!createMode && isLoading) {
    return (
      <Box sx={{ display: "flex", justifyContent: "center", py: 8 }}>
        <CircularProgress size={24} />
      </Box>
    );
  }

  return (
    <Box>
      <Helmet>
        <title>{title}</title>
      </Helmet>
      <SectionContainer
        header={
          <ConductorSectionHeader
            title={title}
            breadcrumbItems={[
              { label: "Schemas", to: SCHEMAS_URL.BASE },
              {
                label: createMode ? "Register" : decodedName,
                to: SCHEMAS_URL.BASE,
              },
            ]}
          />
        }
      >
        <Paper variant="outlined" sx={{ borderRadius: 0 }}>
          <Box sx={{ height: "100%", padding: 6 }}>
            <SchemaEditorForm
              initialData={createMode ? undefined : data}
              onSaved={(saved) => {
                // Invalidate every query keyed to a /schema path (list,
                // all-versions, detail) so the registry reflects the change.
                queryClient.invalidateQueries({
                  predicate: (query) =>
                    Array.isArray(query.queryKey) &&
                    query.queryKey.some(
                      (segment) =>
                        typeof segment === "string" &&
                        segment.startsWith("/schema"),
                    ),
                });
                setMessage({
                  text: createMode
                    ? "Schema registered successfully"
                    : "Schema updated successfully",
                  severity: "success",
                });
                navigate(
                  `${SCHEMAS_URL.BASE}/${encodeURIComponent(saved.name)}/${saved.version}`,
                );
              }}
            />
          </Box>
        </Paper>
      </SectionContainer>
    </Box>
  );
};
