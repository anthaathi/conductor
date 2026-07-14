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
package com.netflix.conductor.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.netflix.conductor.common.metadata.forms.FormDefinition;
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.core.exception.NotFoundException;
import com.netflix.conductor.dao.FormDefinitionDAO;

@Service
public class FormDefinitionServiceImpl implements FormDefinitionService {

    private final FormDefinitionDAO formDefinitionDAO;

    public FormDefinitionServiceImpl(FormDefinitionDAO formDefinitionDAO) {
        this.formDefinitionDAO = formDefinitionDAO;
    }

    @Override
    public synchronized FormDefinition save(FormDefinition form, boolean newVersion) {
        validate(form);
        Optional<FormDefinition> existing;
        if (form.getVersion() > 0) {
            existing = formDefinitionDAO.get(form.getId(), form.getVersion());
            if (newVersion && existing.isPresent()) {
                throw new ConflictException(
                        "Form definition %s:%s already exists", form.getId(), form.getVersion());
            }
        } else {
            existing = formDefinitionDAO.get(form.getId(), null);
            form.setVersion(
                    existing.map(FormDefinition::getVersion)
                            .map(version -> newVersion ? version + 1 : version)
                            .orElse(1));
        }

        long now = System.currentTimeMillis();
        Optional<FormDefinition> target = formDefinitionDAO.get(form.getId(), form.getVersion());
        form.setCreateTime(target.map(FormDefinition::getCreateTime).orElse(now));
        form.setUpdateTime(now);
        if (form.getName() == null || form.getName().isBlank()) {
            form.setName(form.getId());
        }
        return formDefinitionDAO.save(form, newVersion);
    }

    @Override
    public FormDefinition get(String id, Integer version) {
        return find(id, version)
                .orElseThrow(
                        () ->
                                new NotFoundException(
                                        "Form definition not found: %s%s",
                                        id, version == null ? "" : ":" + version));
    }

    @Override
    public Optional<FormDefinition> find(String id, Integer version) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Form id cannot be blank");
        }
        return formDefinitionDAO.get(id, version);
    }

    @Override
    public List<FormDefinition> getAll(boolean allVersions) {
        return formDefinitionDAO.getAll(allVersions);
    }

    @Override
    public void delete(String id) {
        formDefinitionDAO.delete(id);
    }

    @Override
    public void deleteVersion(String id, int version) {
        formDefinitionDAO.deleteVersion(id, version);
    }

    private void validate(FormDefinition form) {
        if (form == null) throw new IllegalArgumentException("Form definition cannot be null");
        if (form.getId() == null || form.getId().isBlank()) {
            throw new IllegalArgumentException("Form id cannot be blank");
        }
        Map<String, Object> schema = form.getSchema();
        if (schema == null || schema.isEmpty()) {
            throw new IllegalArgumentException("Form schema cannot be empty");
        }
        Object components = schema.get("components");
        if (components != null && !(components instanceof List<?>)) {
            throw new IllegalArgumentException("Form schema components must be an array");
        }
    }
}
