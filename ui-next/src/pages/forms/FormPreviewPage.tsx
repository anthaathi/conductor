import EditIcon from "@mui/icons-material/Edit";
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Paper,
  Stack,
  Typography,
} from "@mui/material";
import { fetchFormDefinition } from "commonServices/forms";
import { ConductorSectionHeader } from "components/layout/section/ConductorSectionHeader";
import SectionContainer from "components/ui/layout/SectionContainer";
import { useEffect, useState } from "react";
import { Helmet } from "react-helmet";
import { Link, useParams } from "react-router-dom";
import { FormDefinition } from "types/FormTypes";
import { FORMS_URL } from "utils/constants/route";
import { useAuthHeaders } from "utils/query";
import { FormPreview } from "./FormPreview";

const EMPTY_FORM_DATA: Record<string, unknown> = {};

export const FormPreviewPage = () => {
  const { formId, version } = useParams();
  const authHeaders = useAuthHeaders();
  const [form, setForm] = useState<FormDefinition>();
  const [error, setError] = useState("");
  const decodedFormId = formId ? decodeURIComponent(formId) : "";
  const formVersion = version ? Number(version) : undefined;

  useEffect(() => {
    if (!decodedFormId) return;

    let active = true;
    fetchFormDefinition(decodedFormId, formVersion, authHeaders)
      .then((result) => active && setForm(result))
      .catch(() => active && setError("Unable to load the form preview"));
    return () => {
      active = false;
    };
  }, [authHeaders, decodedFormId, formVersion]);

  if (!form && !error) {
    return (
      <Box sx={{ display: "flex", justifyContent: "center", py: 8 }}>
        <CircularProgress size={24} />
      </Box>
    );
  }

  const title = form?.name || decodedFormId;
  const editPath = form
    ? `${FORMS_URL.BASE}/${encodeURIComponent(form.id)}/${form.version}`
    : FORMS_URL.BASE;

  return (
    <Box>
      <Helmet>
        <title>{title} preview</title>
      </Helmet>
      <SectionContainer
        header={
          <ConductorSectionHeader
            title={
              <Stack direction="row" alignItems="center" gap={1}>
                <span>{title}</span>
                {form && (
                  <Chip
                    label={`Version ${form.version}`}
                    size="small"
                    variant="outlined"
                  />
                )}
              </Stack>
            }
            breadcrumbItems={[
              { label: "Forms", to: FORMS_URL.BASE },
              { label: title, to: editPath },
              { label: "Preview", to: editPath },
            ]}
            buttonsComponent={
              form ? (
                <Button component={Link} to={editPath} startIcon={<EditIcon />}>
                  Edit form
                </Button>
              ) : undefined
            }
          />
        }
      >
        {error ? (
          <Alert severity="error">{error}</Alert>
        ) : form ? (
          <Stack spacing={2} sx={{ maxWidth: 880, mx: "auto" }}>
            <Alert severity="info">
              Interactive preview. Values entered here are not saved.
            </Alert>
            <Paper variant="outlined" sx={{ p: { xs: 2, md: 4 } }}>
              <Typography variant="overline" color="text.secondary">
                Form preview
              </Typography>
              <Box sx={{ mt: 2 }}>
                <FormPreview schema={form.schema} data={EMPTY_FORM_DATA} />
              </Box>
            </Paper>
          </Stack>
        ) : null}
      </SectionContainer>
    </Box>
  );
};
