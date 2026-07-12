/*
 * Copyright 2022 Conductor Authors.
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

import com.netflix.conductor.common.metadata.SchemaDef
import com.netflix.conductor.common.metadata.tasks.TaskDef
import com.netflix.conductor.common.metadata.workflow.WorkflowDef
import com.netflix.conductor.core.exception.ConflictException
import com.netflix.conductor.core.exception.NotFoundException

import spock.lang.Subject

class CassandraMetadataDAOSpec extends CassandraSpec {

    @Subject
    CassandraMetadataDAO metadataDAO

    def setup() {
        metadataDAO = new CassandraMetadataDAO(session, objectMapper, cassandraProperties, statements)
    }

    def cleanup() {

    }

    def "CRUD on WorkflowDef"() throws Exception {
        given:
        String name = "workflow_def_1"
        int version = 1

        WorkflowDef workflowDef = new WorkflowDef()
        workflowDef.setName(name)
        workflowDef.setVersion(version)
        workflowDef.setOwnerEmail("test@junit.com")

        when: 'create workflow definition'
        metadataDAO.createWorkflowDef(workflowDef)

        then: // fetch the workflow definition
        def defOptional = metadataDAO.getWorkflowDef(name, version)
        defOptional.present
        defOptional.get() == workflowDef

        and: // register a higher version
        int higherVersion = 2
        workflowDef.setVersion(higherVersion)
        workflowDef.setDescription("higher version")

        when: // register the higher version definition
        metadataDAO.createWorkflowDef(workflowDef)
        defOptional = metadataDAO.getWorkflowDef(name, higherVersion)

        then: // fetch the higher version
        defOptional.present
        defOptional.get() == workflowDef

        when: // fetch latest version
        defOptional = metadataDAO.getLatestWorkflowDef(name)

        then:
        defOptional && defOptional.present
        defOptional.get() == workflowDef

        when: // modify the definition
        workflowDef.setOwnerEmail("test@junit.com")
        metadataDAO.updateWorkflowDef(workflowDef)
        defOptional = metadataDAO.getWorkflowDef(name, higherVersion)

        then: // fetch the workflow definition
        defOptional.present
        defOptional.get() == workflowDef

        when: // delete workflow def
        metadataDAO.removeWorkflowDef(name, higherVersion)
        defOptional = metadataDAO.getWorkflowDef(name, higherVersion)

        then:
        defOptional.empty
    }

    def "CRUD on TaskDef"() {
        given:
        String task1Name = "task1"
        String task2Name = "task2"

        when: // fetch all task defs
        def taskDefList = metadataDAO.getAllTaskDefs()

        then:
        taskDefList.empty

        when: // register a task definition
        TaskDef taskDef = new TaskDef()
        taskDef.setName(task1Name)
        metadataDAO.createTaskDef(taskDef)
        taskDefList = metadataDAO.getAllTaskDefs()

        then: // fetch all task defs
        taskDefList && taskDefList.size() == 1

        when: // fetch the task def
        def returnTaskDef = metadataDAO.getTaskDef(task1Name)

        then:
        returnTaskDef == taskDef

        when: // register another task definition
        TaskDef taskDef1 = new TaskDef()
        taskDef1.setName(task2Name)
        metadataDAO.createTaskDef(taskDef1)
        // fetch all task defs
        taskDefList = metadataDAO.getAllTaskDefs()

        then:
        taskDefList && taskDefList.size() == 2

        when: // update task def
        taskDef.setOwnerEmail("juni@test.com")
        metadataDAO.updateTaskDef(taskDef)
        returnTaskDef = metadataDAO.getTaskDef(task1Name)

        then:
        returnTaskDef == taskDef

        when: // delete task def
        metadataDAO.removeTaskDef(task2Name)
        taskDefList = metadataDAO.getAllTaskDefs()

        then:
        taskDefList && taskDefList.size() == 1
        // fetch deleted task def
        metadataDAO.getTaskDef(task2Name) == null
    }

    def "set default response timeout when not set"() {
        given:
        String task1Name = "task1"

        when: // register a task definition
        TaskDef taskDef = new TaskDef()
        taskDef.setName(task1Name)
        taskDef.setResponseTimeoutSeconds(0)
        metadataDAO.createTaskDef(taskDef)
        def returnTaskDef = metadataDAO.getTaskDef(task1Name)

        then:
        returnTaskDef.getResponseTimeoutSeconds() == 3600

        when: // register another task definition
        taskDef.setTimeoutSeconds(200)
        taskDef.setResponseTimeoutSeconds(0)
        metadataDAO.updateTaskDef(taskDef)
        // fetch all task defs
        def taskDefList = metadataDAO.getAllTaskDefs()

        then:
        taskDefList && taskDefList.size() == 1
        taskDefList.get(0).getResponseTimeoutSeconds() == 199

    }

    def "Get All WorkflowDef"() {
        when:
        metadataDAO.removeWorkflowDef("workflow_def_1", 1)
        WorkflowDef workflowDef = new WorkflowDef()
        workflowDef.setName("workflow_def_1")
        workflowDef.setVersion(1)
        workflowDef.setOwnerEmail("test@junit.com")
        metadataDAO.createWorkflowDef(workflowDef)

        workflowDef.setName("workflow_def_2")
        metadataDAO.createWorkflowDef(workflowDef)
        workflowDef.setVersion(2)
        metadataDAO.createWorkflowDef(workflowDef)

        workflowDef.setName("workflow_def_3")
        workflowDef.setVersion(1)
        metadataDAO.createWorkflowDef(workflowDef)
        workflowDef.setVersion(2)
        metadataDAO.createWorkflowDef(workflowDef)
        workflowDef.setVersion(3)
        metadataDAO.createWorkflowDef(workflowDef)

        then: // fetch the workflow definition
        def allDefsLatestVersions = metadataDAO.getAllWorkflowDefsLatestVersions()
        Map<String, WorkflowDef> allDefsMap = allDefsLatestVersions.collectEntries {wfDef -> [wfDef.getName(), wfDef]}
        allDefsMap.get("workflow_def_1").getVersion() == 1
        allDefsMap.get("workflow_def_2").getVersion() == 2
        allDefsMap.get("workflow_def_3").getVersion() == 3
    }

    def "parse index string"() {
        expect:
        def pair = metadataDAO.getWorkflowNameAndVersion(nameVersionStr)
        pair.left == workflowName
        pair.right == version

        where:
        nameVersionStr << ['name/1', 'namespace/name/3', '/namespace/name_with_lodash/2', 'name//4', 'name-with$%/895']
        workflowName << ['name', 'namespace/name', '/namespace/name_with_lodash', 'name/', 'name-with$%']
        version << [1, 3, 2, 4, 895]
    }

    def "parse index string - incorrect values"() {
        when:
        metadataDAO.getWorkflowNameAndVersion("name_with_no_version")

        then:
        def ex = thrown(IllegalStateException.class)
        println(ex.message)

        when:
        metadataDAO.getWorkflowNameAndVersion("name_with_no_version/")

        then:
        ex = thrown(IllegalStateException.class)
        println(ex.message)

        when:
        metadataDAO.getWorkflowNameAndVersion("name/non_number_version")

        then:
        ex = thrown(IllegalStateException.class)
        println(ex.message)
    }

    def "Schema CRUD, versioning and nested data"() {
        given:
        String name = "schema_crud"
        Map<String, Object> data = [
            type      : "object",
            properties: [
                orderId: [type: "string"],
                nested : [type: "object", properties: [inner: [type: "integer"]]]
            ],
            required  : ["orderId"]
        ]

        when: 'create schema version 1'
        metadataDAO.createSchema(
                new SchemaDef(name: name, version: 1, type: SchemaDef.Type.JSON, data: data))

        and: 'create a higher version'
        metadataDAO.createSchema(
                new SchemaDef(name: name, version: 2, type: SchemaDef.Type.JSON, data: data))

        then: 'exact version lookup preserves nested data'
        def exact = metadataDAO.getSchema(name, 1)
        exact.present
        exact.get().getName() == name
        exact.get().getVersion() == 1
        exact.get().getType() == SchemaDef.Type.JSON
        exact.get().getData() == data

        and: 'latest lookup returns the highest version'
        def latest = metadataDAO.getSchema(name, null)
        latest.present
        latest.get().getVersion() == 2

        and: 'list latest returns a single entry per name'
        def latestList = metadataDAO.getAllSchemas(false)
        latestList.size() == 1
        latestList.get(0).getName() == name
        latestList.get(0).getVersion() == 2

        and: 'list all versions returns both, ordered by version'
        def allList = metadataDAO.getAllSchemas(true)
        allList.size() == 2
        allList.get(0).getVersion() == 1
        allList.get(1).getVersion() == 2

        when: 'update version 1 with new data'
        Map<String, Object> updatedData = [type: "object", properties: [:]]
        metadataDAO.updateSchema(
                new SchemaDef(name: name, version: 1, type: SchemaDef.Type.JSON, data: updatedData))
        def afterUpdate = metadataDAO.getSchema(name, 1)

        then: 'update persisted the new nested payload'
        afterUpdate.present
        afterUpdate.get().getData() == updatedData

        when: 'delete exact version 1'
        metadataDAO.removeSchema(name, 1)

        then: 'version 1 is gone but version 2 remains'
        !metadataDAO.getSchema(name, 1).present
        metadataDAO.getSchema(name, 2).present
        metadataDAO.getAllSchemas(true).size() == 1
    }

    def "Schema create rejects duplicate exact version with conflict"() {
        given:
        String name = "schema_conflict"
        metadataDAO.createSchema(
                new SchemaDef(name: name, version: 1, type: SchemaDef.Type.JSON, data: [type: "object"]))

        when: 'create the same name/version again'
        metadataDAO.createSchema(
                new SchemaDef(name: name, version: 1, type: SchemaDef.Type.JSON, data: [type: "object"]))

        then:
        def ex = thrown(ConflictException.class)
        ex.message.contains(name)
    }

    def "Schema update throws not found for missing version"() {
        when:
        metadataDAO.updateSchema(
                new SchemaDef(name: "missing_schema", version: 1, type: SchemaDef.Type.JSON, data: [type: "object"]))

        then:
        thrown(NotFoundException.class)
    }

    def "Schema remove throws not found for missing version"() {
        when:
        metadataDAO.removeSchema("missing_schema", 9)

        then:
        thrown(NotFoundException.class)
    }

    def "Schema definitions are isolated per tenant"() {
        given:
        String name = "shared_schema"
        SchemaDef acmeDef = new SchemaDef(
                name: name, version: 1, type: SchemaDef.Type.JSON, data: [acme: true])
        SchemaDef betaDef = new SchemaDef(
                name: name, version: 1, type: SchemaDef.Type.JSON, data: [beta: true])

        when: 'create the same name/version under two tenants'
        withTenant("acme") { metadataDAO.createSchema(acmeDef) }
        withTenant("beta") { metadataDAO.createSchema(betaDef) }

        then: 'each tenant sees only its own definition'
        withTenant("acme") { metadataDAO.getSchema(name, 1).get().getData() } == [acme: true]
        withTenant("beta") { metadataDAO.getSchema(name, 1).get().getData() } == [beta: true]

        and: 'a third tenant finds nothing'
        !withTenant("gamma") { metadataDAO.getSchema(name, 1).isPresent() }
        withTenant("gamma") { metadataDAO.getAllSchemas(true).isEmpty() }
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
