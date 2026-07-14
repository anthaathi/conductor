export type FormDefinition = {
  id: string;
  version: number;
  name?: string;
  description?: string;
  schema: Record<string, unknown>;
  createdBy?: string;
  createTime?: number;
  updatedBy?: string;
  updateTime?: number;
};
