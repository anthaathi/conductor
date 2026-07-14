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

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.netflix.conductor.common.metadata.forms.FormDefinition;
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.dao.FormDefinitionDAO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormDefinitionServiceTest {

    private final FormDefinitionService service =
            new FormDefinitionServiceImpl(new InMemoryFormDefinitionDAO());

    @Test
    void savesVersionsUpdatesExactVersionAndPreservesCreateTime() throws Exception {
        FormDefinition first = form(0, "First");
        service.save(first, false);
        assertEquals(1, first.getVersion());
        long created = first.getCreateTime();
        long firstUpdate = first.getUpdateTime();

        Thread.sleep(2);
        FormDefinition second = form(0, "Second");
        service.save(second, true);
        assertEquals(2, second.getVersion());
        assertEquals(2, service.getAll(false).get(0).getVersion());

        Thread.sleep(2);
        FormDefinition updated = form(1, "Updated");
        service.save(updated, false);
        assertEquals(created, updated.getCreateTime());
        assertTrue(updated.getUpdateTime() > firstUpdate);
        assertEquals("Updated", service.get("approval", 1).getName());

        assertThrows(ConflictException.class, () -> service.save(form(1, "Duplicate"), true));
    }

    @Test
    void rejectsMalformedFormsAndDefaultsName() {
        assertThrows(IllegalArgumentException.class, () -> service.save(formWithId(" "), false));
        FormDefinition empty = formWithId("empty");
        empty.setSchema(Map.of());
        assertThrows(IllegalArgumentException.class, () -> service.save(empty, false));
        FormDefinition malformed = formWithId("bad-components");
        malformed.setSchema(Map.of("components", "not-an-array"));
        assertThrows(IllegalArgumentException.class, () -> service.save(malformed, false));

        FormDefinition unnamed = formWithId("unnamed");
        service.save(unnamed, false);
        assertEquals("unnamed", unnamed.getName());
    }

    private FormDefinition form(int version, String name) {
        FormDefinition form = formWithId("approval");
        form.setVersion(version);
        form.setName(name);
        return form;
    }

    private FormDefinition formWithId(String id) {
        FormDefinition form = new FormDefinition();
        form.setId(id);
        form.setVersion(0);
        form.setSchema(Map.of("type", "default", "components", List.of()));
        return form;
    }

    private static final class InMemoryFormDefinitionDAO implements FormDefinitionDAO {
        private final Map<String, FormDefinition> values = new LinkedHashMap<>();

        @Override
        public FormDefinition save(FormDefinition form, boolean newVersion) {
            values.put(key(form.getId(), form.getVersion()), copy(form));
            return form;
        }

        @Override
        public Optional<FormDefinition> get(String id, Integer version) {
            if (version != null)
                return Optional.ofNullable(values.get(key(id, version))).map(this::copy);
            return values.values().stream()
                    .filter(form -> form.getId().equals(id))
                    .max(Comparator.comparingInt(FormDefinition::getVersion))
                    .map(this::copy);
        }

        @Override
        public List<FormDefinition> getAll(boolean allVersions) {
            if (allVersions) return values.values().stream().map(this::copy).toList();
            Map<String, FormDefinition> latest = new LinkedHashMap<>();
            values.values().stream()
                    .sorted(Comparator.comparingInt(FormDefinition::getVersion))
                    .forEach(form -> latest.put(form.getId(), form));
            return latest.values().stream().map(this::copy).toList();
        }

        @Override
        public void delete(String id) {
            values.entrySet().removeIf(entry -> entry.getValue().getId().equals(id));
        }

        @Override
        public void deleteVersion(String id, int version) {
            values.remove(key(id, version));
        }

        private String key(String id, int version) {
            return id + ':' + version;
        }

        private FormDefinition copy(FormDefinition form) {
            FormDefinition copy = new FormDefinition();
            copy.setId(form.getId());
            copy.setVersion(form.getVersion());
            copy.setName(form.getName());
            copy.setDescription(form.getDescription());
            copy.setSchema(form.getSchema());
            copy.setCreatedBy(form.getCreatedBy());
            copy.setUpdatedBy(form.getUpdatedBy());
            copy.setCreateTime(form.getCreateTime());
            copy.setUpdateTime(form.getUpdateTime());
            return copy;
        }
    }
}
