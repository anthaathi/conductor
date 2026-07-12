import { Dialog, DialogContent, DialogTitle } from "@mui/material";
import {
  SchemaEditDialogProps,
  SchemaPreviewDialogProps,
} from "plugins/registry";
import { SchemaDefinition } from "types/SchemaDefinition";
import { useFetch } from "utils/query";
import { SchemaEditorForm } from "./SchemaEditorForm";
import { SchemaPreviewDialog } from "./SchemaPreviewDialog";

export const OssSchemaEditDialog = ({
  open = false,
  onClose,
  initialData,
}: SchemaEditDialogProps) => {
  const path = initialData.isNewSchema
    ? ""
    : `/schema/${encodeURIComponent(initialData.schemaName)}${initialData.schemaVersion ? `/${initialData.schemaVersion}` : ""}`;
  const { data } = useFetch<SchemaDefinition>(path, {
    enabled: open && !initialData.isNewSchema,
  });
  return (
    <Dialog open={open} onClose={() => onClose?.()} fullWidth maxWidth="md">
      <DialogTitle>
        {initialData.isNewSchema ? "Register schema" : "Edit schema"}
      </DialogTitle>
      <DialogContent>
        <SchemaEditorForm
          initialData={initialData.isNewSchema ? undefined : data}
          onSaved={(saved) =>
            onClose?.({ name: saved.name, version: saved.version })
          }
        />
      </DialogContent>
    </Dialog>
  );
};

export const OssSchemaPreviewDialog = (props: SchemaPreviewDialogProps) => (
  <SchemaPreviewDialog {...props} />
);
