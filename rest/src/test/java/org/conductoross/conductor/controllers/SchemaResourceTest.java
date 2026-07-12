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
package org.conductoross.conductor.controllers;

import java.util.List;
import java.util.Optional;

import org.junit.Before;
import org.junit.Test;

import com.netflix.conductor.common.metadata.SchemaDef;
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.service.MetadataService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class SchemaResourceTest {

    private MetadataService metadataService;
    private SchemaResource resource;
    private SchemaDef schema;

    @Before
    public void setUp() {
        metadataService = mock(MetadataService.class);
        resource = new SchemaResource(metadataService);
        schema = SchemaDef.builder().name("orders").version(1).type(SchemaDef.Type.JSON).build();
    }

    @Test
    public void listsAndGetsSchemas() {
        when(metadataService.getSchemas(false)).thenReturn(List.of(schema));
        when(metadataService.getSchema("orders", null)).thenReturn(schema);
        when(metadataService.getSchemas(true)).thenReturn(List.of(schema));
        when(metadataService.getSchema("orders", 1)).thenReturn(schema);
        assertThat(resource.getSchemas(false, true)).containsExactly(schema);
        assertThat(resource.getSchema("orders")).isSameAs(schema);
        assertThat(resource.getSchemas(true, false)).containsExactly(schema);
        assertThat(resource.getSchema("orders", 1)).isSameAs(schema);
        verify(metadataService).getSchemas(false);
        verify(metadataService).getSchemas(true);
        verify(metadataService).getSchema("orders", 1);
    }

    @Test
    public void createsOverwritesUpdatesAndDeletes() {
        when(metadataService.findSchema("orders", 1)).thenReturn(Optional.empty());
        when(metadataService.registerSchema(schema)).thenReturn(schema);
        assertThat(resource.registerSchema(schema, false)).isSameAs(schema);

        when(metadataService.findSchema("orders", 1)).thenReturn(Optional.of(schema));
        assertThatThrownBy(() -> resource.registerSchema(schema, false))
                .isInstanceOf(ConflictException.class);
        resource.registerSchema(schema, true);
        resource.updateSchema(schema);
        resource.unregisterSchema("orders", 1);
        verify(metadataService, times(2)).updateSchema(schema);
        verify(metadataService).unregisterSchema("orders", 1);
    }
}
