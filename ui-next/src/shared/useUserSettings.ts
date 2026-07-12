import { useSelector } from "@xstate/react";
import { useContext } from "react";
import { UserSettingsContext } from "./UserSettingsContext";
import { UserSettingsMachineContext } from "./state/userSettingsMachine";
import { UserSettingsEventTypes } from "./state/userSettingsMachine/types";
import {
  DEFAULT_TENANT_ID,
  setActiveTenantIdInStorage,
} from "./tenantStorage";

export const useUserSettings = () => {
  const context = useContext(UserSettingsContext);
  if (!context) {
    throw new Error("useUserSettings must be used within UserSettingsProvider");
  }

  const { userSettingsService } = context;

  const userSettings = useSelector(
    userSettingsService,
    (state) => state.context as UserSettingsMachineContext,
  );

  const isShowingConfetti = useSelector(
    userSettingsService,
    (state) => state.context.isShowingConfettiThisSession,
  );

  const activeTenantId = useSelector(
    userSettingsService,
    (state) => state.context.activeTenantId || DEFAULT_TENANT_ID,
  );

  const setActiveTenantId = (tenantId: string) => {
    // Persist synchronously before cache clearing/refetch so the next request cannot race the
    // asynchronous XState storage service and reuse the previous tenant boundary.
    setActiveTenantIdInStorage(tenantId);
    userSettingsService.send({
      type: UserSettingsEventTypes.SET_ACTIVE_TENANT,
      tenantId,
    });
  };

  return {
    userSettings,
    isShowingConfetti,
    activeTenantId,
    setActiveTenantId,
    send: userSettingsService.send,
    service: userSettingsService,
  };
};
