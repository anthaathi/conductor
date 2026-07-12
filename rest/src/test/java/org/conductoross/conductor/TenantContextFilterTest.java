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
package org.conductoross.conductor;

import java.io.IOException;

import org.conductoross.conductor.core.tenant.TenantContext;
import org.conductoross.conductor.core.tenant.TenantService;
import org.conductoross.conductor.model.tenant.Tenant;
import org.conductoross.conductor.model.tenant.TenantCreateRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.netflix.conductor.common.run.SearchResult;

import jakarta.servlet.ServletException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantContextFilterTest {

    private final TenantContextFilter filter = new TenantContextFilter(new FixedTenantService());

    @AfterEach
    void clear() {
        TenantContext.unset();
    }

    @Test
    void defaultsTenantAndClearsContext() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/workflow");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(
                request,
                response,
                (req, res) -> assertThat(TenantContext.getTenantId()).isEqualTo("default"));

        assertThat(TenantContext.getExplicitTenantId()).isEmpty();
    }

    @Test
    void exposesExplicitTenantAndClearsAfterDownstreamFailure() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/workflow");
        request.addHeader(TenantContext.HEADER, "acme");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(
                        () ->
                                filter.doFilter(
                                        request,
                                        response,
                                        (req, res) -> {
                                            assertThat(TenantContext.getTenantId())
                                                    .isEqualTo("acme");
                                            throw new ServletException("boom");
                                        }))
                .isInstanceOf(ServletException.class);
        assertThat(TenantContext.getExplicitTenantId()).isEmpty();
    }

    @Test
    void rejectsUnknownTenantBeforeChain() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/workflow");
        request.addHeader(TenantContext.HEADER, "missing");
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean[] called = {false};

        filter.doFilter(request, response, (req, res) -> called[0] = true);

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentAsString()).isEqualTo("Unknown tenant: missing");
        assertThat(called[0]).isFalse();
    }

    @Test
    void tenantRegistryDoesNotRequireExistingTenant() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/tenants");
        request.addHeader(TenantContext.HEADER, "bootstrap");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(
                request,
                response,
                (req, res) -> assertThat(TenantContext.getTenantId()).isEqualTo("bootstrap"));
    }

    private static final class FixedTenantService implements TenantService {
        @Override
        public Tenant createTenant(TenantCreateRequest request) {
            throw new UnsupportedOperationException();
        }

        @Override
        public SearchResult<Tenant> listTenants(int start, int size, String search) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void validateTenantExists(String tenantId) {
            if (!tenantId.equals("default") && !tenantId.equals("acme")) {
                throw new IllegalArgumentException("Unknown tenant: " + tenantId);
            }
        }
    }
}
