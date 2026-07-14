import { describe, it, expect, vi } from "vitest";

vi.mock("@mui/icons-material/Code", () => ({ default: () => null }));
vi.mock("@mui/icons-material/AssignmentIndOutlined", () => ({
  default: () => null,
}));
vi.mock("@mui/icons-material/PlayArrowOutlined", () => ({
  default: () => null,
}));
vi.mock("@mui/icons-material/PlaylistPlay", () => ({ default: () => null }));
vi.mock("@mui/icons-material/Support", () => ({ default: () => null }));
vi.mock("@mui/icons-material/WebhookOutlined", () => ({ default: () => null }));
vi.mock("@mui/icons-material/SmartToyOutlined", () => ({
  default: () => null,
}));
vi.mock("@mui/icons-material/BusinessOutlined", () => ({
  default: () => null,
}));
vi.mock("components/providers/sidebar/RunWorkflowButton", () => ({
  default: () => null,
}));

vi.mock("utils", () => ({
  FEATURES: {
    PLAYGROUND: "PLAYGROUND",
    SHOW_FEEDBACK_FORM: "SHOW_FEEDBACK_FORM",
    SCHEDULER: "SCHEDULER",
    AGENTSPAN_ENABLED: "AGENTSPAN_ENABLED",
    HUMAN_TASK: "HUMAN_TASK",
  },
  featureFlags: {
    isEnabled: vi.fn(
      (feature: string) => feature === "SCHEDULER" || feature === "HUMAN_TASK",
    ),
    getValue: vi.fn(() => undefined),
  },
}));

vi.mock("utils/constants/route", () => ({
  EVENT_HANDLERS_URL: {
    BASE: "/eventHandlers",
    NAME: "/eventHandlers/:name",
    NEW: "/eventHandlers/new",
  },
  FORMS_URL: {
    BASE: "/forms",
    NEW: "/forms/new",
    ID_VERSION: "/forms/:formId/:version?",
  },
  HUMAN_TASK_URL: {
    MY_TASKS: "/human/my-tasks",
    ALL_TASKS: "/human/all-tasks",
    TASK_ID: "/human/task/:taskId?",
  },
  NEW_TASK_DEF_URL: "/taskDef/new",
  RUN_WORKFLOW_URL: "/runWorkflow",
  SCHEDULER_DEFINITION_URL: {
    BASE: "/scheduleDef",
    NAME: "/scheduleDef/:name?",
    NEW: "/newScheduleDef",
  },
  SCHEDULER_EXECUTION_URL: "/schedulerExecs",
  AGENT_DEFINITION_URL: { BASE: "/agents" },
  AGENT_EXECUTIONS_URL: {
    BASE: "/agentExecutions",
    ID_TASK_ID: "/agentExecutions/:id/:taskId?",
  },
  AGENT_SECRETS_URL: "/agentSecrets",
  SKILLS_URL: { BASE: "/skills" },
  TASK_DEF_URL: { BASE: "/taskDef", NAME: "/taskDef/:name" },
  TASK_QUEUE_URL: { BASE: "/taskQueue" },
  SCHEMAS_URL: {
    BASE: "/schemas",
    DEF: "/schemas/schemaDef",
    EDIT: "/schemas/:schemaName/:version?",
  },
  TENANTS_URL: { BASE: "/tenants" },
  WORKFLOW_DEFINITION_URL: {
    BASE: "/workflowDef",
    NAME_VERSION: "/workflowDef/:name/:version",
    NEW: "/workflowDef/new",
  },
  WORKFLOW_EXECUTION_URL: { WF_ID_TASK_ID: "/execution/:id/:taskId?" },
}));

import { getCoreSidebarItems } from "../sidebarCoreItems";
import type { MenuItemType } from "../types";

function findItem(items: MenuItemType[], id: string): MenuItemType | undefined {
  return items.find((i) => i.id === id);
}

function findNestedItem(
  items: MenuItemType[],
  parentId: string,
  childId: string,
): MenuItemType | undefined {
  const parent = findItem(items, parentId);
  return parent?.items?.find((i) => i.id === childId);
}

describe("getCoreSidebarItems", () => {
  let items: MenuItemType[];

  beforeEach(() => {
    items = getCoreSidebarItems(true);
  });

  describe("scheduler execution item", () => {
    it("is present in the executionsSubMenu", () => {
      const schedulerExe = findNestedItem(
        items,
        "executionsSubMenu",
        "schedulerExeItem",
      );
      expect(schedulerExe).toBeDefined();
    });

    it("links to the scheduler executions page", () => {
      const schedulerExe = findNestedItem(
        items,
        "executionsSubMenu",
        "schedulerExeItem",
      );
      expect(schedulerExe?.linkTo).toBe("/schedulerExecs");
    });

    it("is visible (not hidden) by default", () => {
      const schedulerExe = findNestedItem(
        items,
        "executionsSubMenu",
        "schedulerExeItem",
      );
      expect(schedulerExe?.hidden).toBe(false);
    });

    it("is titled Scheduler", () => {
      const schedulerExe = findNestedItem(
        items,
        "executionsSubMenu",
        "schedulerExeItem",
      );
      expect(schedulerExe?.title).toBe("Scheduler");
    });

    it("is positioned after workflowExeItem (100) and before queueMonitorItem (200)", () => {
      const execMenu = findItem(items, "executionsSubMenu");
      const schedulerExe = execMenu?.items?.find(
        (i) => i.id === "schedulerExeItem",
      );
      const workflowExe = execMenu?.items?.find(
        (i) => i.id === "workflowExeItem",
      );
      const queueMonitor = execMenu?.items?.find(
        (i) => i.id === "queueMonitorItem",
      );
      expect(schedulerExe?.position).toBeGreaterThan(
        workflowExe?.position ?? 0,
      );
      expect(schedulerExe?.position).toBeLessThan(
        queueMonitor?.position ?? Infinity,
      );
    });
  });

  describe("scheduler definition item", () => {
    it("is present in the definitionsSubMenu", () => {
      const schedulerDef = findNestedItem(
        items,
        "definitionsSubMenu",
        "schedulerDefItem",
      );
      expect(schedulerDef).toBeDefined();
    });

    it("links to the scheduler definitions page", () => {
      const schedulerDef = findNestedItem(
        items,
        "definitionsSubMenu",
        "schedulerDefItem",
      );
      expect(schedulerDef?.linkTo).toBe("/scheduleDef");
    });

    it("is visible (not hidden) by default", () => {
      const schedulerDef = findNestedItem(
        items,
        "definitionsSubMenu",
        "schedulerDefItem",
      );
      expect(schedulerDef?.hidden).toBe(false);
    });

    it("is titled Scheduler", () => {
      const schedulerDef = findNestedItem(
        items,
        "definitionsSubMenu",
        "schedulerDefItem",
      );
      expect(schedulerDef?.title).toBe("Scheduler");
    });

    it("includes activeRoutes for scheduler name and new routes", () => {
      const schedulerDef = findNestedItem(
        items,
        "definitionsSubMenu",
        "schedulerDefItem",
      );
      expect(schedulerDef?.activeRoutes).toContain("/newScheduleDef");
      expect(schedulerDef?.activeRoutes).toContain("/scheduleDef/:name?");
    });

    it("is positioned after eventHandlerDefItem (300)", () => {
      const defMenu = findItem(items, "definitionsSubMenu");
      const schedulerDef = defMenu?.items?.find(
        (i) => i.id === "schedulerDefItem",
      );
      const eventHandler = defMenu?.items?.find(
        (i) => i.id === "eventHandlerDefItem",
      );
      expect(schedulerDef?.position).toBeGreaterThan(
        eventHandler?.position ?? 0,
      );
    });
  });

  describe("schemas item", () => {
    it("is present in the definitionsSubMenu", () => {
      const schemas = findNestedItem(
        items,
        "definitionsSubMenu",
        "schemasItem",
      );
      expect(schemas).toBeDefined();
    });

    it("links to the schemas page", () => {
      const schemas = findNestedItem(
        items,
        "definitionsSubMenu",
        "schemasItem",
      );
      expect(schemas?.linkTo).toBe("/schemas");
    });

    it("is titled Schemas", () => {
      const schemas = findNestedItem(
        items,
        "definitionsSubMenu",
        "schemasItem",
      );
      expect(schemas?.title).toBe("Schemas");
    });

    it("is visible (not hidden) by default", () => {
      const schemas = findNestedItem(
        items,
        "definitionsSubMenu",
        "schemasItem",
      );
      expect(schemas?.hidden).toBe(false);
    });

    it("includes activeRoutes for schema def and edit routes", () => {
      const schemas = findNestedItem(
        items,
        "definitionsSubMenu",
        "schemasItem",
      );
      expect(schemas?.activeRoutes).toContain("/schemas/schemaDef");
      expect(schemas?.activeRoutes).toContain("/schemas/:schemaName/:version?");
    });

    it("is positioned after eventHandlerDefItem (300) and before schedulerDefItem (350)", () => {
      const defMenu = findItem(items, "definitionsSubMenu");
      const schemas = defMenu?.items?.find((i) => i.id === "schemasItem");
      const eventHandler = defMenu?.items?.find(
        (i) => i.id === "eventHandlerDefItem",
      );
      const scheduler = defMenu?.items?.find(
        (i) => i.id === "schedulerDefItem",
      );
      expect(schemas?.position).toBeGreaterThan(eventHandler?.position ?? 0);
      expect(schemas?.position).toBeLessThan(scheduler?.position ?? Infinity);
    });
  });

  describe("User Tasks and Forms", () => {
    it("registers My Tasks and All Tasks in the User Tasks section", () => {
      const humanMenu = findItem(items, "humanTasksSubMenu");
      expect(humanMenu?.hidden).toBe(false);
      expect(humanMenu?.items?.map((item) => item.linkTo)).toEqual([
        "/human/my-tasks",
        "/human/all-tasks",
      ]);
    });

    it("registers Forms in Definitions", () => {
      const forms = findNestedItem(items, "definitionsSubMenu", "formsItem");
      expect(forms?.linkTo).toBe("/forms");
      expect(forms?.activeRoutes).toContain("/forms/:formId/:version?");
    });
  });

  describe("tenants item", () => {
    it("is present as a root-level item", () => {
      const tenants = findItem(items, "tenantsItem");
      expect(tenants).toBeDefined();
    });

    it("links to the tenants page", () => {
      const tenants = findItem(items, "tenantsItem");
      expect(tenants?.linkTo).toBe("/tenants");
    });

    it("is titled Tenants", () => {
      const tenants = findItem(items, "tenantsItem");
      expect(tenants?.title).toBe("Tenants");
    });

    it("is visible (not hidden) by default", () => {
      const tenants = findItem(items, "tenantsItem");
      expect(tenants?.hidden).toBe(false);
    });

    it("is positioned after definitions (300) and before help (400)", () => {
      const tenants = findItem(items, "tenantsItem");
      const definitions = findItem(items, "definitionsSubMenu");
      const help = findItem(items, "helpMenu");
      expect(tenants?.position).toBeGreaterThan(definitions?.position ?? 0);
      expect(tenants?.position).toBeLessThan(help?.position ?? Infinity);
    });
  });

  describe("overall structure", () => {
    it("returns executionsSubMenu with workflow, scheduler, and queue monitor", () => {
      const execMenu = findItem(items, "executionsSubMenu");
      const childIds = execMenu?.items?.map((i) => i.id) ?? [];
      expect(childIds).toContain("workflowExeItem");
      expect(childIds).toContain("schedulerExeItem");
      expect(childIds).toContain("queueMonitorItem");
    });

    it("returns definitionsSubMenu with workflow, task, event handler, and scheduler", () => {
      const defMenu = findItem(items, "definitionsSubMenu");
      const childIds = defMenu?.items?.map((i) => i.id) ?? [];
      expect(childIds).toContain("workflowDefItem");
      expect(childIds).toContain("taskDefItem");
      expect(childIds).toContain("eventHandlerDefItem");
      expect(childIds).toContain("schedulerDefItem");
    });
  });
});
