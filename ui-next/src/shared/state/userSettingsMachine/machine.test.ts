import { beforeEach, describe, expect, it } from "vitest";
import { interpret, InterpreterFrom } from "xstate";
import {
  userSettingsMachine,
  UserSettingsStates,
  UserSettingsEventTypes,
} from "./index";

type SettingsService = InterpreterFrom<typeof userSettingsMachine>;

function waitForReady(service: SettingsService, afterCount = 1): Promise<void> {
  const { promise, resolve } = Promise.withResolvers<void>();
  let count = 0;
  const sub = service.subscribe((state) => {
    if (state.matches(UserSettingsStates.READY)) {
      count++;
      if (count === afterCount) {
        sub.unsubscribe();
        resolve();
      }
    }
  });
  return promise;
}

describe("userSettingsMachine — tenant support", () => {
  let service: SettingsService;

  beforeEach(() => {
    service = interpret(userSettingsMachine);
  });

  it("initializes activeTenantId to 'default'", async () => {
    service.start();
    await waitForReady(service);

    expect(service.state.context.activeTenantId).toBe("default");
    service.stop();
  });

  it("hydrates activeTenantId from localStorage", async () => {
    localStorage.setItem(
      "userSettings",
      JSON.stringify({
        activeTenantId: "acme",
        firstWorkflowExecuted: true,
      }),
    );

    service.start();
    await waitForReady(service);

    expect(service.state.context.activeTenantId).toBe("acme");
    expect(service.state.context.firstWorkflowExecuted).toBe(true);
    service.stop();
  });

  it("falls back to 'default' when stored activeTenantId is absent", async () => {
    localStorage.setItem(
      "userSettings",
      JSON.stringify({ firstWorkflowExecuted: true }),
    );

    service.start();
    await waitForReady(service);

    expect(service.state.context.activeTenantId).toBe("default");
    service.stop();
  });

  it("persists SET_ACTIVE_TENANT and writes to localStorage", async () => {
    service.start();
    await waitForReady(service);

    expect(service.state.context.activeTenantId).toBe("default");

    service.send({
      type: UserSettingsEventTypes.SET_ACTIVE_TENANT,
      tenantId: "beta",
    });

    // Machine goes READY -> SAVING_TO_STORAGE -> READY
    await waitForReady(service);

    expect(service.state.context.activeTenantId).toBe("beta");

    const stored = JSON.parse(localStorage.getItem("userSettings")!);
    expect(stored.activeTenantId).toBe("beta");

    service.stop();
  });

  it("trims blank tenantId to default on SET_ACTIVE_TENANT", async () => {
    service.start();
    await waitForReady(service);

    service.send({
      type: UserSettingsEventTypes.SET_ACTIVE_TENANT,
      tenantId: "  ",
    });

    await waitForReady(service);

    expect(service.state.context.activeTenantId).toBe("default");
    service.stop();
  });

  it("keeps existing firstWorkflowExecuted persistence unchanged", async () => {
    service.start();
    await waitForReady(service);

    service.send({
      type: UserSettingsEventTypes.SET_FIRST_WORKFLOW_EXECUTED,
      value: true,
    });

    // Goes through SHOWING_CONFETTI -> SAVING_TO_STORAGE -> READY
    await waitForReady(service);

    expect(service.state.context.firstWorkflowExecuted).toBe(true);

    const stored = JSON.parse(localStorage.getItem("userSettings")!);
    expect(stored.firstWorkflowExecuted).toBe(true);
    expect(stored.activeTenantId).toBe("default");

    service.stop();
  });

  it("keeps dismissedMessages persistence unchanged", async () => {
    service.start();
    await waitForReady(service);

    service.send({
      type: UserSettingsEventTypes.ADD_DISMISSED_MESSAGE,
      messageId: "msg1",
    });

    await waitForReady(service);

    expect(service.state.context.dismissedMessages).toContain("msg1");

    const stored = JSON.parse(localStorage.getItem("userSettings")!);
    expect(stored.dismissedMessages).toContain("msg1");

    service.stop();
  });
});
