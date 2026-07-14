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
package com.netflix.conductor.cassandra.dao

import org.conductoross.conductor.core.tenant.TenantContext

import com.netflix.conductor.common.metadata.forms.FormDefinition

import spock.lang.Subject

class CassandraFormDefinitionDAOTest extends CassandraSpec {

    @Subject
    CassandraFormDefinitionDAO dao

    def setup() {
        TenantContext.unset()
        dao = new CassandraFormDefinitionDAO(session, objectMapper, cassandraProperties)
    }

    def cleanup() {
        TenantContext.unset()
    }

    def "versions and tenant isolation"() {
        given:
        def id = "approval-${UUID.randomUUID()}"
        def first = form(id, 0)

        when:
        dao.save(first, false)
        def second = form(id, 0)
        dao.save(second, true)

        then:
        second.version == 2
        dao.get(id, null).get().version == 2
        dao.getAll(true).findAll { it.id == id }.size() == 2

        when:
        TenantContext.setTenantId("other-${UUID.randomUUID()}")

        then:
        dao.get(id, null).empty
    }

    private static FormDefinition form(String id, int version) {
        def form = new FormDefinition()
        form.id = id
        form.version = version
        form.schema = [components: []]
        return form
    }
}
