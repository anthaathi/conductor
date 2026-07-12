/**
 * Infer a JSON Schema from sample data — similar to IntelliJ's "Generate JSON
 * Schema from JSON" action.
 *
 * - A single object: every key becomes a required property.
 * - An array of objects: keys present in *every* element are required; keys
 *   present in only some elements are optional (omitted from `required`).
 * - Nested objects and arrays are handled recursively.
 * - Mixed primitive types across array elements fall back to an unconstrained
 *   schema (`{}`).
 */
type Schema = Record<string, unknown>;

const DRAFT = "http://json-schema.org/draft-07/schema#";

export function generateJsonSchema(sample: unknown): Schema {
  return { $schema: DRAFT, ...inferSchema(sample) };
}

function inferSchema(value: unknown): Schema {
  if (value === null) return { type: "null" };
  if (typeof value === "boolean") return { type: "boolean" };
  if (typeof value === "number") {
    return Number.isInteger(value) ? { type: "integer" } : { type: "number" };
  }
  if (typeof value === "string") return { type: "string" };
  if (Array.isArray(value)) {
    if (value.length === 0) return { type: "array", items: {} };
    return { type: "array", items: mergeSchemas(value.map(inferSchema)) };
  }
  if (typeof value === "object") {
    return objectSchema(value as Record<string, unknown>);
  }
  return {};
}

function objectSchema(obj: Record<string, unknown>): Schema {
  const properties: Record<string, Schema> = {};
  for (const key of Object.keys(obj)) {
    properties[key] = inferSchema(obj[key]);
  }
  const required = Object.keys(obj);
  const result: Schema = {
    type: "object",
    properties,
    additionalProperties: false,
  };
  if (required.length > 0) result.required = required;
  return result;
}

function mergeSchemas(schemas: Schema[]): Schema {
  if (schemas.length === 0) return {};
  if (schemas.every((s) => s.type === "object")) {
    return mergeObjectSchemas(schemas);
  }
  const types = new Set(schemas.map((s) => s.type));
  if (types.size === 1) {
    if (schemas[0].type === "array") {
      const items = schemas
        .map((s) => s.items as Schema | undefined)
        .filter((s): s is Schema => s !== undefined);
      return { type: "array", items: mergeSchemas(items) };
    }
    return schemas[0];
  }
  return {};
}

function mergeObjectSchemas(schemas: Schema[]): Schema {
  const presence = new Map<string, number>();
  const mergedProps: Record<string, Schema> = {};
  for (const schema of schemas) {
    const props = (schema.properties ?? {}) as Record<string, Schema>;
    for (const key of Object.keys(props)) {
      presence.set(key, (presence.get(key) ?? 0) + 1);
      mergedProps[key] =
        key in mergedProps
          ? mergeSchemas([mergedProps[key], props[key]])
          : props[key];
    }
  }
  const total = schemas.length;
  const required = [...presence.keys()].filter(
    (k) => presence.get(k) === total,
  );
  const result: Schema = {
    type: "object",
    properties: mergedProps,
    additionalProperties: false,
  };
  if (required.length > 0) result.required = required;
  return result;
}
