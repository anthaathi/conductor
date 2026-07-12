import {
  Dialog,
  DialogContent,
  DialogTitle,
  Stack,
  Typography,
} from "@mui/material";
import { ConductorCodeBlockInput } from "components/ui/inputs/ConductorCodeBlockInput";
import ConductorInput from "components/ui/inputs/ConductorInput";
import { SchemaPreviewDialogProps } from "plugins/registry";
import { SchemaDefinition } from "types/SchemaDefinition";
import { useFetch } from "utils/query";

export const SchemaPreviewDialog = ({
  schemaName,
  schemaVersion,
  open = false,
  onClose,
}: SchemaPreviewDialogProps) => {
  const path = `/schema/${encodeURIComponent(schemaName)}${schemaVersion ? `/${schemaVersion}` : ""}`;
  const { data } = useFetch<SchemaDefinition>(path, {
    enabled: open,
  });
  return (
    <Dialog open={open} onClose={onClose} fullWidth maxWidth="md">
      <DialogTitle>
        {data ? `${data.name}:${data.version}` : "Schema preview"}
      </DialogTitle>
      <DialogContent>
        <Stack spacing={2}>
          <Stack direction="row" spacing={4} flexWrap="wrap" rowGap={1}>
            <Typography variant="body2">
              Type: <strong>{data?.type ?? ""}</strong>
            </Typography>
            <Typography variant="body2">
              Version: <strong>{data?.version ?? ""}</strong>
            </Typography>
            {data?.createdBy && (
              <Typography variant="body2">
                Created by: <strong>{data.createdBy}</strong>
              </Typography>
            )}
          </Stack>
          {data?.type === "JSON" ? (
            <ConductorCodeBlockInput
              language="json"
              label="Schema JSON"
              minHeight={480}
              value={JSON.stringify(data.data, null, 2)}
              disabled
              enableCopy
              showLangLabel
              options={{ automaticLayout: false }}
            />
          ) : (
            <ConductorInput
              fullWidth
              label="External reference"
              value={data?.externalRef ?? ""}
              slotProps={{ input: { readOnly: true } }}
            />
          )}
        </Stack>
      </DialogContent>
    </Dialog>
  );
};
