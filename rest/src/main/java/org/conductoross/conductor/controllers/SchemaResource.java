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

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.netflix.conductor.common.metadata.SchemaDef;
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.rest.config.RequestMappingConstants;
import com.netflix.conductor.service.MetadataService;

import io.swagger.v3.oas.annotations.Operation;

@RestController
@RequestMapping(RequestMappingConstants.SCHEMA)
public class SchemaResource {

    private final MetadataService metadataService;

    public SchemaResource(MetadataService metadataService) {
        this.metadataService = metadataService;
    }

    @GetMapping
    @Operation(summary = "Get registered schemas")
    public List<SchemaDef> getSchemas(
            @RequestParam(value = "allVersions", defaultValue = "false") boolean allVersions,
            @RequestParam(value = "short", defaultValue = "false") boolean shortFormat) {
        return metadataService.getSchemas(allVersions);
    }

    @GetMapping("/{name}")
    @Operation(summary = "Get the latest registered schema version")
    public SchemaDef getSchema(@PathVariable("name") String name) {
        return metadataService.getSchema(name, null);
    }

    @GetMapping("/{name}/{version}")
    @Operation(summary = "Get an exact registered schema version")
    public SchemaDef getSchema(
            @PathVariable("name") String name, @PathVariable("version") Integer version) {
        return metadataService.getSchema(name, version);
    }

    @PostMapping
    @Operation(summary = "Register a schema")
    public SchemaDef registerSchema(
            @RequestBody SchemaDef schemaDef,
            @RequestParam(value = "overwrite", defaultValue = "false") boolean overwrite) {
        int version = schemaDef.getVersion() == 0 ? 1 : schemaDef.getVersion();
        Optional<SchemaDef> existing = metadataService.findSchema(schemaDef.getName(), version);
        if (existing.isEmpty()) {
            return metadataService.registerSchema(schemaDef);
        }
        if (overwrite) {
            return metadataService.updateSchema(schemaDef);
        }
        throw new ConflictException(
                "Schema with name %s and version %d already exists", schemaDef.getName(), version);
    }

    @PutMapping
    @Operation(summary = "Update a registered schema")
    public SchemaDef updateSchema(@RequestBody SchemaDef schemaDef) {
        return metadataService.updateSchema(schemaDef);
    }

    @DeleteMapping("/{name}/{version}")
    @Operation(summary = "Delete an exact registered schema version")
    public void unregisterSchema(
            @PathVariable("name") String name, @PathVariable("version") Integer version) {
        metadataService.unregisterSchema(name, version);
    }
}
