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

import com.netflix.conductor.common.metadata.events.EventHandler
import com.netflix.conductor.common.metadata.tasks.TaskDef
import com.netflix.conductor.common.metadata.workflow.WorkflowDef
import com.netflix.conductor.core.utils.IDGenerator
import com.netflix.conductor.dao.QueueDAO
import com.netflix.conductor.model.WorkflowModel

import spock.lang.Subject

/**
 * Verifies that tenant-scoped Cassandra tables isolate data by tenant: identical workflow/task
 * definition names and event handler names can coexist across tenants, and a wrong-tenant lookup
 * misses. Relies on Testcontainers Cassandra (see {@link CassandraSpec}).
 */
class CassandraTenantIsolationSpec extends CassandraSpec {

    @Subject
    CassandraMetadataDAO metadataDAO

    @Subject
    CassandraEventHandlerDAO eventHandlerDAO

    @Subject
    CassandraExecutionDAO executionDAO

    def setup() {
        metadataDAO = new CassandraMetadataDAO(session, objectMapper, cassandraProperties, statements)
        eventHandlerDAO =
                new CassandraEventHandlerDAO(session, objectMapper, cassandraProperties, statements)
        executionDAO =
                new CassandraExecutionDAO(session, objectMapper, cassandraProperties, statements, Mock(QueueDAO))
    }

    def "workflow def with same name/version is isolated per tenant"() {
        given:
        String name = "shared_workflow"
        WorkflowDef acmeDef = new WorkflowDef(name: name, version: 1, ownerEmail: "acme@x.com")
        WorkflowDef betaDef = new WorkflowDef(name: name, version: 1, ownerEmail: "beta@x.com")

        when: 'create the same name/version under two different tenants'
        withTenant("acme") { metadataDAO.createWorkflowDef(acmeDef) }
        withTenant("beta") { metadataDAO.createWorkflowDef(betaDef) }

        then: 'each tenant sees only its own definition'
        withTenant("acme") { metadataDAO.getWorkflowDef(name, 1).get() } == acmeDef
        withTenant("beta") { metadataDAO.getWorkflowDef(name, 1).get() } == betaDef

        and: 'a third tenant and the default tenant do not see it'
        !withTenant("gamma") { metadataDAO.getWorkflowDef(name, 1).isPresent() }
        !withTenant("default") { metadataDAO.getWorkflowDef(name, 1).isPresent() }
    }

    def "task def with same name is isolated per tenant"() {
        given:
        String name = "shared_task"

        when:
        withTenant("acme") {
            metadataDAO.createTaskDef(new TaskDef(name: name, ownerEmail: "acme@x.com"))
        }
        withTenant("beta") {
            metadataDAO.createTaskDef(new TaskDef(name: name, ownerEmail: "beta@x.com"))
        }

        then: 'each tenant lists exactly its own task def'
        withTenant("acme") { metadataDAO.getAllTaskDefs().size() } == 1
        withTenant("beta") { metadataDAO.getAllTaskDefs().size() } == 1
        withTenant("acme") { metadataDAO.getTaskDef(name) != null }
        withTenant("beta") { metadataDAO.getTaskDef(name) != null }

        and: 'a wrong tenant finds nothing'
        withTenant("gamma") { metadataDAO.getTaskDef(name) } == null
        withTenant("gamma") { metadataDAO.getAllTaskDefs().isEmpty() }
    }

    def "event handler with same name is isolated per tenant"() {
        given:
        String name = "shared_handler"
        String event = "kafka:topic"

        when:
        withTenant("acme") {
            eventHandlerDAO.addEventHandler(new EventHandler(name: name, event: event, active: true))
        }
        withTenant("beta") {
            eventHandlerDAO.addEventHandler(new EventHandler(name: name, event: event, active: true))
        }

        then: 'each tenant lists exactly its own handler'
        withTenant("acme") { eventHandlerDAO.getAllEventHandlers().size() } == 1
        withTenant("beta") { eventHandlerDAO.getAllEventHandlers().size() } == 1

        and: 'a wrong tenant finds nothing'
        withTenant("gamma") { eventHandlerDAO.getAllEventHandlers().isEmpty() }
    }

    def "workflow execution is isolated per tenant"() {
        given:
        String workflowId = new IDGenerator().generate()
        WorkflowDef defn = new WorkflowDef(name: "iso_wf", version: 1)
        WorkflowModel workflow = new WorkflowModel(
                workflowDefinition: defn,
                workflowId: workflowId,
                input: new HashMap(),
                status: WorkflowModel.Status.RUNNING,
                createTime: System.currentTimeMillis())

        when: 'create a workflow under the acme tenant'
        withTenant("acme") { executionDAO.createWorkflow(workflow) }

        then: 'acme can read it back'
        withTenant("acme") { executionDAO.getWorkflow(workflowId) != null }

        and: 'a different tenant cannot see it (different tenant_id partition)'
        withTenant("beta") { executionDAO.getWorkflow(workflowId) } == null
        withTenant("default") { executionDAO.getWorkflow(workflowId) } == null
    }

    private def withTenant(String tenantId, Closure closure) {
        TenantContext.setTenantId(tenantId)
        try {
            return closure()
        } finally {
            TenantContext.unset()
        }
    }
}
