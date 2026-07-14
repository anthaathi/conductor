import { FormEditor } from "@bpmn-io/form-js";
import "@bpmn-io/form-js/dist/assets/form-js-editor.css";
import "@bpmn-io/form-js/dist/assets/properties-panel.css";
import SaveIcon from "@mui/icons-material/Save";
import PreviewIcon from "@mui/icons-material/Visibility";
import {
  Box,
  Button,
  Chip,
  CircularProgress,
  Grid,
  Paper,
  Stack,
  Typography,
} from "@mui/material";
import { fetchFormDefinition, saveFormDefinition } from "commonServices/forms";
import { ConductorSectionHeader } from "components/layout/section/ConductorSectionHeader";
import SectionContainer from "components/ui/layout/SectionContainer";
import ConductorInput from "components/ui/inputs/ConductorInput";
import { useEffect, useRef, useState } from "react";
import { Helmet } from "react-helmet";
import { Link, useNavigate, useParams } from "react-router-dom";
import { FormDefinition } from "types/FormTypes";
import { FORMS_URL } from "utils/constants/route";
import { useAuthHeaders } from "utils/query";

const EMPTY_SCHEMA: Record<string, unknown> = {
  type: "default",
  schemaVersion: 8,
  components: [],
};

export const FormEditorPage = () => {
  const { formId, version } = useParams();
  const navigate = useNavigate();
  const authHeaders = useAuthHeaders();
  const editorContainer = useRef<HTMLDivElement>(null);
  const editorRef = useRef<FormEditor>();
  const [form, setForm] = useState<FormDefinition>({
    id: "",
    version: 1,
    name: "",
    description: "",
    schema: EMPTY_SCHEMA,
  });
  const [loading, setLoading] = useState(Boolean(formId));
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const createNewVersion = Boolean(formId);

  useEffect(() => {
    if (!formId) return;
    fetchFormDefinition(
      decodeURIComponent(formId),
      version ? Number(version) : undefined,
      authHeaders,
    )
      .then(setForm)
      .catch(() => setError("Unable to load the form"))
      .finally(() => setLoading(false));
  }, [authHeaders, formId, version]);

  useEffect(() => {
    if (loading || !editorContainer.current) return;

    const editor = new FormEditor({ container: editorContainer.current });
    editorRef.current = editor;
    void editor
      .importSchema(form.schema as never)
      .catch(() => setError("Unable to initialize the form editor"));
    return () => {
      editor.destroy();
      editorRef.current = undefined;
    };
  }, [form.schema, loading]);

  const save = async () => {
    if (!form.id.trim() || !editorRef.current) {
      setError("Form id is required");
      return;
    }
    setSaving(true);
    setError("");
    try {
      const schema = editorRef.current.saveSchema() as unknown as Record<
        string,
        unknown
      >;
      const saved = await saveFormDefinition(
        {
          ...form,
          id: form.id.trim(),
          name: form.name?.trim() || form.id.trim(),
          version: createNewVersion ? 0 : form.version,
          schema,
        },
        createNewVersion,
        authHeaders,
      );
      navigate(
        `${FORMS_URL.BASE}/${encodeURIComponent(saved.id)}/${saved.version}`,
      );
    } catch {
      setError("Unable to save the form");
    } finally {
      setSaving(false);
    }
  };

  const title = formId ? form.name || form.id : "Create form";
  const saveLabel = formId
    ? `Create version ${form.version + 1}`
    : "Create form";
  if (loading) {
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
            title={
              formId ? (
                <Stack direction="row" alignItems="center" gap={1}>
                  <span>{title}</span>
                  <Chip
                    label={`Version ${form.version}`}
                    size="small"
                    variant="outlined"
                  />
                </Stack>
              ) : (
                title
              )
            }
            breadcrumbItems={[
              { label: "Forms", to: FORMS_URL.BASE },
              { label: formId ? form.id : "Create", to: FORMS_URL.BASE },
            ]}
            buttonsComponent={
              <Stack direction="row" gap={1}>
                {formId && (
                  <Button
                    component={Link}
                    to={`${FORMS_URL.BASE}/${encodeURIComponent(form.id)}/${form.version}/preview`}
                    color="inherit"
                    startIcon={<PreviewIcon />}
                  >
                    Preview
                  </Button>
                )}
                <Button
                  onClick={save}
                  disabled={saving}
                  startIcon={<SaveIcon />}
                >
                  {saving ? "Saving…" : saveLabel}
                </Button>
              </Stack>
            }
          />
        }
      >
        <Stack gap={2}>
          <Paper variant="outlined" sx={{ borderRadius: 0, p: 2 }}>
            <Grid container spacing={3} sx={{ width: "100%" }} pt={2}>
              <Grid size={{ xs: 12, md: 3 }}>
                {formId ? (
                  <Box>
                    <Typography variant="caption" color="text.secondary">
                      Form ID
                    </Typography>
                    <Typography variant="body2" fontWeight={600}>
                      {form.id}
                    </Typography>
                  </Box>
                ) : (
                  <ConductorInput
                    id="form-id"
                    label="Form ID"
                    value={form.id}
                    required
                    fullWidth
                    showClearButton
                    onTextInputChange={(id) => setForm({ ...form, id })}
                  />
                )}
              </Grid>
              <Grid size={{ xs: 12, md: 3 }}>
                <ConductorInput
                  id="form-name"
                  label="Name"
                  value={form.name || ""}
                  fullWidth
                  showClearButton
                  onTextInputChange={(name) => setForm({ ...form, name })}
                />
              </Grid>
              <Grid size={{ xs: 12, md: 6 }}>
                <ConductorInput
                  id="form-description"
                  label="Description"
                  value={form.description || ""}
                  fullWidth
                  showClearButton
                  onTextInputChange={(description) =>
                    setForm({ ...form, description })
                  }
                />
              </Grid>
            </Grid>
            {error && (
              <Typography color="error" sx={{ mt: 1 }}>
                {error}
              </Typography>
            )}
          </Paper>
          <Paper
            variant="outlined"
            sx={{ borderRadius: 0, minHeight: 640, overflow: "hidden" }}
          >
            <Box ref={editorContainer} sx={{ minHeight: 640 }} />
          </Paper>
        </Stack>
      </SectionContainer>
    </Box>
  );
};
