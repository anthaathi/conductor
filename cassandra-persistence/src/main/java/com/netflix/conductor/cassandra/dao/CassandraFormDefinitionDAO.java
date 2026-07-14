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
package com.netflix.conductor.cassandra.dao;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.netflix.conductor.cassandra.config.CassandraProperties;
import com.netflix.conductor.common.metadata.forms.FormDefinition;
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.dao.FormDefinitionDAO;

import com.datastax.driver.core.ConsistencyLevel;
import com.datastax.driver.core.PreparedStatement;
import com.datastax.driver.core.ResultSet;
import com.datastax.driver.core.Row;
import com.datastax.driver.core.Session;
import com.fasterxml.jackson.databind.ObjectMapper;

import static com.netflix.conductor.cassandra.util.Constants.FORM_ID_KEY;
import static com.netflix.conductor.cassandra.util.Constants.FORM_JSON_KEY;
import static com.netflix.conductor.cassandra.util.Constants.FORM_VERSION_KEY;
import static com.netflix.conductor.cassandra.util.Constants.TABLE_FORM_DEFINITIONS;
import static com.netflix.conductor.cassandra.util.Constants.TENANT_ID_KEY;

import static org.conductoross.conductor.core.tenant.TenantContext.getTenantId;

public class CassandraFormDefinitionDAO extends CassandraBaseDAO implements FormDefinitionDAO {

    private final Session session;
    private final PreparedStatement insert;
    private final PreparedStatement selectVersion;
    private final PreparedStatement selectLatest;
    private final PreparedStatement selectAll;
    private final PreparedStatement deleteAll;
    private final PreparedStatement deleteVersion;

    public CassandraFormDefinitionDAO(
            Session session, ObjectMapper objectMapper, CassandraProperties properties) {
        super(session, objectMapper, properties);
        this.session = session;
        String table = properties.getKeyspace() + "." + TABLE_FORM_DEFINITIONS;
        ConsistencyLevel read = properties.getReadConsistencyLevel();
        ConsistencyLevel write = properties.getWriteConsistencyLevel();
        insert =
                session.prepare(
                                "INSERT INTO "
                                        + table
                                        + " ("
                                        + TENANT_ID_KEY
                                        + ", "
                                        + FORM_ID_KEY
                                        + ", "
                                        + FORM_VERSION_KEY
                                        + ", "
                                        + FORM_JSON_KEY
                                        + ") VALUES (?, ?, ?, ?)")
                        .setConsistencyLevel(write);
        selectVersion =
                session.prepare(
                                "SELECT "
                                        + FORM_JSON_KEY
                                        + " FROM "
                                        + table
                                        + " WHERE "
                                        + TENANT_ID_KEY
                                        + " = ? AND "
                                        + FORM_ID_KEY
                                        + " = ? AND "
                                        + FORM_VERSION_KEY
                                        + " = ?")
                        .setConsistencyLevel(read);
        selectLatest =
                session.prepare(
                                "SELECT "
                                        + FORM_JSON_KEY
                                        + " FROM "
                                        + table
                                        + " WHERE "
                                        + TENANT_ID_KEY
                                        + " = ? AND "
                                        + FORM_ID_KEY
                                        + " = ?")
                        .setConsistencyLevel(read);
        selectAll =
                session.prepare(
                                "SELECT "
                                        + FORM_JSON_KEY
                                        + " FROM "
                                        + table
                                        + " WHERE "
                                        + TENANT_ID_KEY
                                        + " = ?")
                        .setConsistencyLevel(read);
        deleteAll =
                session.prepare(
                                "DELETE FROM "
                                        + table
                                        + " WHERE "
                                        + TENANT_ID_KEY
                                        + " = ? AND "
                                        + FORM_ID_KEY
                                        + " = ?")
                        .setConsistencyLevel(write);
        deleteVersion =
                session.prepare(
                                "DELETE FROM "
                                        + table
                                        + " WHERE "
                                        + TENANT_ID_KEY
                                        + " = ? AND "
                                        + FORM_ID_KEY
                                        + " = ? AND "
                                        + FORM_VERSION_KEY
                                        + " = ?")
                        .setConsistencyLevel(write);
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
        session.execute(insert.bind(getTenantId(), form.getId(), form.getVersion(), toJson(form)));
        return form;
    }

    @Override
    public Optional<FormDefinition> get(String id, Integer version) {
        ResultSet result =
                version == null
                        ? session.execute(selectLatest.bind(getTenantId(), id))
                        : session.execute(selectVersion.bind(getTenantId(), id, version));
        List<FormDefinition> matches = new ArrayList<>();
        for (Row row : result) {
            matches.add(readValue(row.getString(FORM_JSON_KEY), FormDefinition.class));
        }
        return matches.stream().max(Comparator.comparingInt(FormDefinition::getVersion));
    }

    @Override
    public List<FormDefinition> getAll(boolean allVersions) {
        List<FormDefinition> forms = new ArrayList<>();
        for (Row row : session.execute(selectAll.bind(getTenantId()))) {
            forms.add(readValue(row.getString(FORM_JSON_KEY), FormDefinition.class));
        }
        forms.sort(
                Comparator.comparing(FormDefinition::getId)
                        .thenComparing(
                                Comparator.comparingInt(FormDefinition::getVersion).reversed()));
        if (allVersions) return forms;
        List<FormDefinition> latest = new ArrayList<>();
        String previousId = null;
        for (FormDefinition form : forms) {
            if (!form.getId().equals(previousId)) latest.add(form);
            previousId = form.getId();
        }
        return latest;
    }

    @Override
    public void delete(String id) {
        session.execute(deleteAll.bind(getTenantId(), id));
    }

    @Override
    public void deleteVersion(String id, int version) {
        session.execute(deleteVersion.bind(getTenantId(), id, version));
    }
}
