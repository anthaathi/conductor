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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TenantContextTest {

    @AfterEach
    void clear() {
        TenantContext.unset();
    }

    @Test
    void defaultsAndRestoresNestedTenantContext() {
        assertThat(TenantContext.getTenantId()).isEqualTo("default");

        TenantContext.setTenantId("acme");
        String nested = TenantContext.callWithTenant("beta", TenantContext::getTenantId);

        assertThat(nested).isEqualTo("beta");
        assertThat(TenantContext.getTenantId()).isEqualTo("acme");
    }

    @Test
    void clearsContextWhenTenantCallThrows() {
        try {
            TenantContext.runWithTenant(
                    "acme",
                    () -> {
                        throw new IllegalStateException("boom");
                    });
        } catch (IllegalStateException ignored) {
            // Expected: the finally path is the behavior under test.
        }

        assertThat(TenantContext.getExplicitTenantId()).isEmpty();
    }
}
