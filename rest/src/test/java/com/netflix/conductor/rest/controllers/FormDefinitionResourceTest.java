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
package com.netflix.conductor.rest.controllers;

import java.util.List;

import org.junit.Before;
import org.junit.Test;

import com.netflix.conductor.common.metadata.forms.FormDefinition;
import com.netflix.conductor.service.FormDefinitionService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class FormDefinitionResourceTest {

    private FormDefinitionService service;
    private FormDefinitionResource resource;
    private FormDefinition form;

    @Before
    public void setUp() {
        service = mock(FormDefinitionService.class);
        resource = new FormDefinitionResource(service);
        form = new FormDefinition();
        form.setId("approval");
        form.setVersion(1);
    }

    @Test
    public void savesListsGetsAndDeletesForms() {
        when(service.save(form, false)).thenReturn(form);
        when(service.save(form, true)).thenReturn(form);
        when(service.getAll(false)).thenReturn(List.of(form));
        when(service.get("approval", null)).thenReturn(form);
        when(service.get("approval", 1)).thenReturn(form);

        assertThat(resource.save(form, false)).isSameAs(form);
        assertThat(resource.save(form, true)).isSameAs(form);
        assertThat(resource.getAll(false)).containsExactly(form);
        assertThat(resource.get("approval")).isSameAs(form);
        assertThat(resource.get("approval", 1)).isSameAs(form);
        resource.delete("approval");
        resource.delete("approval", 1);

        verify(service).save(form, false);
        verify(service).save(form, true);
        verify(service).getAll(false);
        verify(service).delete("approval");
        verify(service).deleteVersion("approval", 1);
    }
}
