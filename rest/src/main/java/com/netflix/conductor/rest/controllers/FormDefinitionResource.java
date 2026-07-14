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

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.netflix.conductor.common.metadata.forms.FormDefinition;
import com.netflix.conductor.rest.config.RequestMappingConstants;
import com.netflix.conductor.service.FormDefinitionService;

import io.swagger.v3.oas.annotations.Operation;

@RestController
@RequestMapping(RequestMappingConstants.FORMS)
public class FormDefinitionResource {

    private final FormDefinitionService formDefinitionService;

    public FormDefinitionResource(FormDefinitionService formDefinitionService) {
        this.formDefinitionService = formDefinitionService;
    }

    @PostMapping
    @Operation(summary = "Create or update a form definition")
    public FormDefinition save(
            @RequestBody FormDefinition form,
            @RequestParam(value = "newVersion", defaultValue = "false") boolean newVersion) {
        return formDefinitionService.save(form, newVersion);
    }

    @GetMapping
    @Operation(summary = "List form definitions")
    public List<FormDefinition> getAll(
            @RequestParam(value = "allVersions", defaultValue = "false") boolean allVersions) {
        return formDefinitionService.getAll(allVersions);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get the latest form definition")
    public FormDefinition get(@PathVariable("id") String id) {
        return formDefinitionService.get(id, null);
    }

    @GetMapping("/{id}/{version}")
    @Operation(summary = "Get an exact form definition version")
    public FormDefinition get(
            @PathVariable("id") String id, @PathVariable("version") Integer version) {
        return formDefinitionService.get(id, version);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete every version of a form definition")
    public void delete(@PathVariable("id") String id) {
        formDefinitionService.delete(id);
    }

    @DeleteMapping("/{id}/{version}")
    @Operation(summary = "Delete an exact form definition version")
    public void delete(@PathVariable("id") String id, @PathVariable("version") Integer version) {
        formDefinitionService.deleteVersion(id, version);
    }
}
