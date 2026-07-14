import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Grid,
  MenuItem,
  Stack,
  Typography,
} from "@mui/material";
import { UploadSimple as ImportIcon } from "@phosphor-icons/react";
import { ConductorCodeBlockInput } from "components/ui/inputs/ConductorCodeBlockInput";
import ConductorInput from "components/ui/inputs/ConductorInput";
import ConductorSelect from "components/ui/inputs/ConductorSelect";
import { fetchContextNonHook, fetchWithContext } from "plugins/fetch";
import type { editor } from "monaco-editor";
import { useEffect, useMemo, useRef, useState } from "react";
import { SchemaDefinition } from "types/SchemaDefinition";
import { generateJsonSchema } from "./generateJsonSchema";

/** Narrow an untyped network response into a SchemaDefinition at the boundary. */
function isSchemaDefinition(value: unknown): value is SchemaDefinition {
  return (
    typeof value === "object" &&
    value !== null &&
    "name" in value &&
    typeof value.name === "string" &&
    "version" in value &&
    typeof value.version === "number" &&
    "type" in value &&
    (value.type === "JSON" ||
      value.type === "AVRO" ||
      value.type === "PROTOBUF")
  );
}

const DEFAULT_SCHEMA = `{
  "$schema": "http://json-schema.org/draft-07/schema#",
  "type": "object",
  "properties": {},
  "additionalProperties": true
}`;

type Props = {
  initialData?: SchemaDefinition;
  onSaved: (schema: SchemaDefinition) => void;
};

export const SchemaEditorForm = ({ initialData, onSaved }: Props) => {
  const [name, setName] = useState(initialData?.name ?? "");
  // Editing is append-only: seed the form with the next version instead of mutating
  // the registered version that supplied the initial schema contents.
  const [version, setVersion] = useState(
    initialData ? initialData.version + 1 : 1,
  );
  const [type, setType] = useState<SchemaDefinition["type"]>(
    initialData?.type ?? "JSON",
  );
  const [externalRef, setExternalRef] = useState(
    initialData?.externalRef ?? "",
  );
  const [dataText, setDataText] = useState(
    initialData?.data
      ? JSON.stringify(initialData.data, null, 2)
      : DEFAULT_SCHEMA,
  );
  const [error, setError] = useState("");
  const [conflict, setConflict] = useState(false);
  const [showImport, setShowImport] = useState(false);
  const [sampleText, setSampleText] = useState("");
  const [sampleError, setSampleError] = useState("");
  const schemaEditorRef = useRef<editor.IStandaloneCodeEditor | null>(null);

  useEffect(() => {
    if (!initialData) return;
    setName(initialData.name);
    setVersion(initialData.version + 1);
    setType(initialData.type);
    setExternalRef(initialData.externalRef ?? "");
    setDataText(
      initialData.data
        ? JSON.stringify(initialData.data, null, 2)
        : DEFAULT_SCHEMA,
    );
  }, [initialData]);

  const jsonError = useMemo(() => {
    if (type !== "JSON") return "";
    try {
      JSON.parse(dataText);
      return "";
    } catch (cause) {
      return cause instanceof Error ? cause.message : "Invalid JSON";
    }
  }, [dataText, type]);

  const importFromSample = () => {
    setSampleError("");
    try {
      const generatedText = JSON.stringify(
        generateJsonSchema(JSON.parse(sampleText)),
        null,
        2,
      );
      // Update both React state and the mounted Monaco model. The explicit model update
      // prevents a pending Monaco change event from restoring the pre-import value.
      setDataText(generatedText);
      schemaEditorRef.current?.setValue(generatedText);
      setShowImport(false);
      setSampleText("");
    } catch (cause) {
      setSampleError(
        cause instanceof Error ? cause.message : "Invalid JSON sample",
      );
    }
  };

  const closeImport = () => {
    setShowImport(false);
    setSampleError("");
  };

  const save = async (overwrite = false) => {
    setError("");
    setConflict(false);
    const payload: Partial<SchemaDefinition> = {
      name: name.trim(),
      version,
      type,
    };
    if (type === "JSON") payload.data = JSON.parse(dataText);
    else payload.externalRef = externalRef.trim();
    try {
      const result = await fetchWithContext(
        `/schema?overwrite=${overwrite}`,
        fetchContextNonHook(),
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(payload),
        },
        false,
        false,
      );
      if (!isSchemaDefinition(result)) {
        setError("Invalid schema response from server");
        return;
      }
      onSaved(result);
    } catch (cause) {
      const status = cause instanceof Response ? cause.status : 0;
      setConflict(status === 409);
      setError(
        cause instanceof Error ? cause.message : "Unable to save schema",
      );
    }
  };

  const disabled =
    !name.trim() ||
    version < 1 ||
    Boolean(jsonError) ||
    (type !== "JSON" && !externalRef.trim());

  return (
    <Stack spacing={3}>
      {error && (
        <Alert severity="error" onClose={() => setError("")}>
          {error}
        </Alert>
      )}

      {initialData ? (
        <Grid container spacing={3} sx={{ width: "100%" }} pt={2}>
          <Grid size={{ xs: 12, md: 6 }}>
            <ConductorInput label="Name" value={name} disabled fullWidth />
          </Grid>
          <Grid size={{ xs: 6, md: 2 }}>
            <ConductorInput
              label="Version"
              value={version}
              disabled
              fullWidth
            />
          </Grid>
          <Grid size={{ xs: 6, md: 4 }}>
            <ConductorSelect
              label="Type"
              value={type}
              onTextInputChange={(value) => {
                if (
                  value === "JSON" ||
                  value === "AVRO" ||
                  value === "PROTOBUF"
                ) {
                  setType(value);
                }
              }}
              fullWidth
            >
              <MenuItem value="JSON">JSON</MenuItem>
              <MenuItem value="AVRO">AVRO</MenuItem>
              <MenuItem value="PROTOBUF">PROTOBUF</MenuItem>
            </ConductorSelect>
          </Grid>
        </Grid>
      ) : (
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 6 }}>
            <ConductorInput
              label="Name"
              value={name}
              onTextInputChange={setName}
              required
              fullWidth
            />
          </Grid>
          <Grid size={{ xs: 6, md: 2 }}>
            <ConductorInput
              label="Version"
              type="number"
              value={version}
              onTextInputChange={(value) => setVersion(Number(value))}
              required
              fullWidth
            />
          </Grid>
          <Grid size={{ xs: 6, md: 4 }}>
            <ConductorSelect
              label="Type"
              value={type}
              onTextInputChange={(value) => {
                if (
                  value === "JSON" ||
                  value === "AVRO" ||
                  value === "PROTOBUF"
                ) {
                  setType(value);
                }
              }}
              fullWidth
            >
              <MenuItem value="JSON">JSON</MenuItem>
              <MenuItem value="AVRO">AVRO</MenuItem>
              <MenuItem value="PROTOBUF">PROTOBUF</MenuItem>
            </ConductorSelect>
          </Grid>
        </Grid>
      )}

      {type === "JSON" ? (
        <Stack spacing={1.5}>
          <Box
            sx={{
              display: "flex",
              alignItems: "center",
              justifyContent: "space-between",
            }}
          >
            <Typography variant="body2" color="text.secondary">
              Schema JSON
            </Typography>
            <Button
              size="small"
              color="inherit"
              startIcon={<ImportIcon size={16} />}
              onClick={() => setShowImport(true)}
            >
              Import sample JSON
            </Button>
          </Box>
          <ConductorCodeBlockInput
            language="json"
            label="Schema JSON"
            minHeight={480}
            autoformat
            enableCopy
            showLangLabel
            value={dataText}
            onChange={setDataText}
            onMount={(mountedEditor) => {
              schemaEditorRef.current = mountedEditor;
            }}
            error={Boolean(jsonError)}
            helperText={jsonError}
            options={{
              minimap: { enabled: false },
              formatOnPaste: true,
              formatOnType: true,
              scrollBeyondLastLine: false,
              automaticLayout: false,
            }}
          />
        </Stack>
      ) : (
        <Stack spacing={2}>
          <ConductorInput
            label="External reference"
            value={externalRef}
            onTextInputChange={setExternalRef}
            required
            fullWidth
            helperText="Registry URL or path to the AVRO/PROTOBUF definition"
          />
          <Alert severity="info">
            External schema types use External reference and cannot be enforced
            by the OSS runtime validator.
          </Alert>
        </Stack>
      )}

      {/* Action bar — sticky so Save is always reachable without scrolling
          past the 480px editor. */}
      <Box
        sx={{
          position: "sticky",
          bottom: 0,
          bgcolor: "background.paper",
          borderTop: 1,
          borderColor: "divider",
          pt: 2,
          zIndex: 1,
          display: "flex",
          gap: 1,
          justifyContent: "flex-end",
        }}
      >
        <Button
          variant="contained"
          disabled={disabled}
          onClick={() => save(false)}
        >
          {initialData ? `Create version ${version}` : "Register schema"}
        </Button>
        {conflict && (
          <Button
            variant="outlined"
            disabled={disabled}
            onClick={() => save(true)}
          >
            Overwrite existing version
          </Button>
        )}
      </Box>

      {/* Import sample JSON dialog */}
      <Dialog open={showImport} onClose={closeImport} fullWidth maxWidth="md">
        <DialogTitle>Import sample JSON</DialogTitle>
        <DialogContent sx={{ pt: 2 }}>
          <ConductorCodeBlockInput
            autoFocus
            language="json"
            label="Paste sample JSON data"
            minHeight={320}
            autoformat
            enableCopy
            showLangLabel
            value={sampleText}
            onChange={setSampleText}
            error={Boolean(sampleError)}
            helperText={
              sampleError ||
              "Paste a JSON object or array. Array elements are merged to detect optional fields."
            }
            options={{
              minimap: { enabled: false },
              formatOnPaste: true,
              formatOnType: true,
              scrollBeyondLastLine: false,
              automaticLayout: false,
            }}
          />
        </DialogContent>
        <DialogActions>
          <Button onClick={closeImport}>Cancel</Button>
          <Button
            variant="contained"
            disabled={!sampleText.trim()}
            onClick={importFromSample}
          >
            Generate schema
          </Button>
        </DialogActions>
      </Dialog>
    </Stack>
  );
};
