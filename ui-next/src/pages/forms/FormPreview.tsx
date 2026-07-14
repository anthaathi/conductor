import { Form } from "@bpmn-io/form-js";
import "@bpmn-io/form-js/dist/assets/form-js.css";
import { Box } from "@mui/material";
import { useEffect, useRef } from "react";

export type FormPreviewProps = {
  schema: Record<string, unknown>;
  data?: Record<string, unknown>;
  onSubmit?: (data: Record<string, unknown>) => void;
  onReady?: (form: Form) => void;
};

export const FormPreview = ({
  schema,
  data = {},
  onSubmit,
  onReady,
}: FormPreviewProps) => {
  const containerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!containerRef.current) return;
    const form = new Form({ container: containerRef.current });
    void form.importSchema(schema, data);
    onReady?.(form);
    if (onSubmit) {
      form.on("submit", (event: { data: Record<string, unknown> }) =>
        onSubmit(event.data),
      );
    }
    return () => form.destroy();
  }, [data, onReady, onSubmit, schema]);

  return (
    <Box
      ref={containerRef}
      sx={{ minHeight: 240, "& .fjs-container": { minHeight: 240 } }}
    />
  );
};
