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
package com.netflix.conductor.redis.dao;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

import com.netflix.conductor.common.metadata.forms.FormDefinition;
import com.netflix.conductor.core.config.ConductorProperties;
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.dao.FormDefinitionDAO;
import com.netflix.conductor.redis.config.AnyRedisCondition;
import com.netflix.conductor.redis.config.RedisProperties;
import com.netflix.conductor.redis.jedis.JedisProxy;

import com.fasterxml.jackson.databind.ObjectMapper;

@Component
@Conditional(AnyRedisCondition.class)
public class RedisFormDefinitionDAO extends BaseDynoDAO implements FormDefinitionDAO {

    private static final String FORM_DEFINITION = "FORM_DEFINITION";
    private static final String FORM_DEFINITION_IDS = "FORM_DEFINITION_IDS";

    public RedisFormDefinitionDAO(
            JedisProxy jedisProxy,
            ObjectMapper objectMapper,
            ConductorProperties conductorProperties,
            RedisProperties properties) {
        super(jedisProxy, objectMapper, conductorProperties, properties);
    }

    @Override
    public synchronized FormDefinition save(FormDefinition form, boolean newVersion) {
        Optional<FormDefinition> existing =
                get(form.getId(), form.getVersion() > 0 ? form.getVersion() : null);
        if (form.getVersion() > 0 && newVersion && existing.isPresent()) {
            throw new ConflictException(
                    "Form definition %s:%s already exists", form.getId(), form.getVersion());
        }
        if (form.getVersion() <= 0) {
            form.setVersion(
                    existing.map(FormDefinition::getVersion)
                            .map(v -> newVersion ? v + 1 : v)
                            .orElse(1));
        }
        jedisProxy.hset(
                tenantScopedNsKey(FORM_DEFINITION, form.getId()),
                String.valueOf(form.getVersion()),
                toJson(form));
        jedisProxy.sadd(tenantScopedNsKey(FORM_DEFINITION_IDS), form.getId());
        return form;
    }

    @Override
    public Optional<FormDefinition> get(String id, Integer version) {
        Map<String, String> versions = jedisProxy.hgetAll(tenantScopedNsKey(FORM_DEFINITION, id));
        if (versions.isEmpty()) return Optional.empty();
        String selected =
                version == null
                        ? versions.keySet().stream()
                                .max(Comparator.comparingInt(Integer::parseInt))
                                .orElse(null)
                        : version.toString();
        String payload = versions.get(selected);
        return payload == null
                ? Optional.empty()
                : Optional.of(readValue(payload, FormDefinition.class));
    }

    @Override
    public List<FormDefinition> getAll(boolean allVersions) {
        List<FormDefinition> forms = new ArrayList<>();
        for (String id : jedisProxy.smembers(tenantScopedNsKey(FORM_DEFINITION_IDS))) {
            if (allVersions) {
                jedisProxy.hgetAll(tenantScopedNsKey(FORM_DEFINITION, id)).values().stream()
                        .map(value -> readValue(value, FormDefinition.class))
                        .forEach(forms::add);
            } else {
                get(id, null).ifPresent(forms::add);
            }
        }
        forms.sort(
                Comparator.comparing(FormDefinition::getId)
                        .thenComparingInt(FormDefinition::getVersion));
        return forms;
    }

    @Override
    public void delete(String id) {
        Map<String, String> versions = jedisProxy.hgetAll(tenantScopedNsKey(FORM_DEFINITION, id));
        if (!versions.isEmpty()) {
            jedisProxy.hdel(
                    tenantScopedNsKey(FORM_DEFINITION, id),
                    versions.keySet().toArray(String[]::new));
        }
        jedisProxy.srem(tenantScopedNsKey(FORM_DEFINITION_IDS), id);
    }

    @Override
    public void deleteVersion(String id, int version) {
        String key = tenantScopedNsKey(FORM_DEFINITION, id);
        jedisProxy.hdel(key, String.valueOf(version));
        if (jedisProxy.hgetAll(key).isEmpty()) {
            jedisProxy.srem(tenantScopedNsKey(FORM_DEFINITION_IDS), id);
        }
    }
}
