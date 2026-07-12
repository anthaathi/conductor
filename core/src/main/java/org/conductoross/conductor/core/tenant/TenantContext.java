/*
 * Copyright 2026 Conductor Authors.
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 * <p>
 * http://www.apache.org/licenses/LICENSE-2.0
 * <p>
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 */
package org.conductoross.conductor.core.tenant;

import java.util.Optional;
import java.util.function.Supplier;

public final class TenantContext {

    public static final String HEADER = "X-Tenant-ID";
    public static final String DEFAULT_TENANT_ID = "default";

    private static final ThreadLocal<String> TENANT_ID = new ThreadLocal<>();

    private TenantContext() {}

    public static String getTenantId() {
        return getExplicitTenantId().orElse(DEFAULT_TENANT_ID);
    }

    public static Optional<String> getExplicitTenantId() {
        return Optional.ofNullable(TENANT_ID.get());
    }

    public static void setTenantId(String tenantId) {
        if (tenantId == null || tenantId.trim().isEmpty()) {
            unset();
            return;
        }
        TENANT_ID.set(tenantId.trim());
    }

    public static void unset() {
        TENANT_ID.remove();
    }

    public static <T> T callWithTenant(String tenantId, Supplier<T> supplier) {
        String previous = TENANT_ID.get();
        try {
            setTenantId(tenantId);
            return supplier.get();
        } finally {
            restore(previous);
        }
    }

    public static void runWithTenant(String tenantId, Runnable runnable) {
        callWithTenant(
                tenantId,
                () -> {
                    runnable.run();
                    return null;
                });
    }

    private static void restore(String tenantId) {
        if (tenantId == null) {
            unset();
        } else {
            TENANT_ID.set(tenantId);
        }
    }
}
