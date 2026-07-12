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
package com.netflix.conductor.cassandra.util;

import com.datastax.driver.core.querybuilder.QueryBuilder;

import static com.netflix.conductor.cassandra.util.Constants.ENTITY_KEY;
import static com.netflix.conductor.cassandra.util.Constants.ENTITY_TYPE_TASK;
import static com.netflix.conductor.cassandra.util.Constants.ENTITY_TYPE_WORKFLOW;
import static com.netflix.conductor.cassandra.util.Constants.EVENT_EXECUTION_ID_KEY;
import static com.netflix.conductor.cassandra.util.Constants.EVENT_HANDLER_KEY;
import static com.netflix.conductor.cassandra.util.Constants.EVENT_HANDLER_NAME_KEY;
import static com.netflix.conductor.cassandra.util.Constants.HANDLERS_KEY;
import static com.netflix.conductor.cassandra.util.Constants.MESSAGE_ID_KEY;
import static com.netflix.conductor.cassandra.util.Constants.PAYLOAD_KEY;
import static com.netflix.conductor.cassandra.util.Constants.SCHEMA_DEFINITION_KEY;
import static com.netflix.conductor.cassandra.util.Constants.SCHEMA_NAME_KEY;
import static com.netflix.conductor.cassandra.util.Constants.SCHEMA_VERSION_KEY;
import static com.netflix.conductor.cassandra.util.Constants.SHARD_ID_KEY;
import static com.netflix.conductor.cassandra.util.Constants.TABLE_EVENT_EXECUTIONS;
import static com.netflix.conductor.cassandra.util.Constants.TABLE_EVENT_HANDLERS;
import static com.netflix.conductor.cassandra.util.Constants.TABLE_SCHEMA_DEFS;
import static com.netflix.conductor.cassandra.util.Constants.TABLE_SCHEMA_DEFS_INDEX;
import static com.netflix.conductor.cassandra.util.Constants.TABLE_TASK_DEFS;
import static com.netflix.conductor.cassandra.util.Constants.TABLE_TASK_DEF_LIMIT;
import static com.netflix.conductor.cassandra.util.Constants.TABLE_TASK_LOOKUP;
import static com.netflix.conductor.cassandra.util.Constants.TABLE_WORKFLOWS;
import static com.netflix.conductor.cassandra.util.Constants.TABLE_WORKFLOW_DEFS;
import static com.netflix.conductor.cassandra.util.Constants.TABLE_WORKFLOW_DEFS_INDEX;
import static com.netflix.conductor.cassandra.util.Constants.TASK_DEFINITION_KEY;
import static com.netflix.conductor.cassandra.util.Constants.TASK_DEFS_KEY;
import static com.netflix.conductor.cassandra.util.Constants.TASK_DEF_NAME_KEY;
import static com.netflix.conductor.cassandra.util.Constants.TASK_ID_KEY;
import static com.netflix.conductor.cassandra.util.Constants.TENANT_ID_KEY;
import static com.netflix.conductor.cassandra.util.Constants.TOTAL_PARTITIONS_KEY;
import static com.netflix.conductor.cassandra.util.Constants.TOTAL_TASKS_KEY;
import static com.netflix.conductor.cassandra.util.Constants.WORKFLOW_DEFINITION_KEY;
import static com.netflix.conductor.cassandra.util.Constants.WORKFLOW_DEF_INDEX_KEY;
import static com.netflix.conductor.cassandra.util.Constants.WORKFLOW_DEF_INDEX_VALUE;
import static com.netflix.conductor.cassandra.util.Constants.WORKFLOW_DEF_NAME_KEY;
import static com.netflix.conductor.cassandra.util.Constants.WORKFLOW_DEF_NAME_VERSION_KEY;
import static com.netflix.conductor.cassandra.util.Constants.WORKFLOW_ID_KEY;
import static com.netflix.conductor.cassandra.util.Constants.WORKFLOW_VERSION_KEY;

import static com.datastax.driver.core.querybuilder.QueryBuilder.bindMarker;
import static com.datastax.driver.core.querybuilder.QueryBuilder.eq;
import static com.datastax.driver.core.querybuilder.QueryBuilder.set;

/**
 * DML statements.
 *
 * <p>Every tenant-scoped statement binds {@code tenant_id} as the first bind marker of its
 * partition-key predicate (for INSERT the first value, for SELECT/DELETE the first WHERE marker,
 * for UPDATE the first WHERE marker after the SET markers). Callers bind {@code
 * TenantContext.getTenantId()} in that position. Fixed partition literals ({@code task_defs},
 * {@code handlers}, {@code workflow_def_version_index}) are inlined, not bound.
 *
 * <p><em>MetadataDAO</em>
 *
 * <ul>
 *   <li>INSERT INTO conductor.workflow_definitions (tenant_id,workflow_def_name,version,
 *       workflow_definition) VALUES (?,?,?,?) IF NOT EXISTS;
 *   <li>INSERT INTO conductor.workflow_defs_index (tenant_id,workflow_def_version_index,
 *       workflow_def_name_version, workflow_def_index_value) VALUES
 *       (?,'workflow_def_version_index',?,?);
 *   <li>INSERT INTO conductor.task_definitions (tenant_id,task_defs,task_def_name, task_definition)
 *       VALUES (?,'task_defs',?,?);
 *   <li>SELECT workflow_definition FROM conductor.workflow_definitions WHERE tenant_id=? AND
 *       workflow_def_name=? AND version=?;
 *   <li>SELECT * FROM conductor.workflow_definitions WHERE tenant_id=? AND workflow_def_name=?;
 *   <li>SELECT * FROM conductor.workflow_defs_index WHERE tenant_id=? AND
 *       workflow_def_version_index='workflow_def_version_index';
 *   <li>SELECT task_definition FROM conductor.task_definitions WHERE tenant_id=? AND
 *       task_defs='task_defs' AND task_def_name=?;
 *   <li>SELECT * FROM conductor.task_definitions WHERE tenant_id=? AND task_defs='task_defs';
 *   <li>UPDATE conductor.workflow_definitions SET workflow_definition=? WHERE tenant_id=? AND
 *       workflow_def_name=? AND version=?;
 *   <li>DELETE FROM conductor.workflow_definitions WHERE tenant_id=? AND workflow_def_name=? AND
 *       version=?;
 *   <li>DELETE FROM conductor.workflow_defs_index WHERE tenant_id=? AND
 *       workflow_def_version_index='workflow_def_version_index' AND workflow_def_name_version=?;
 *   <li>DELETE FROM conductor.task_definitions WHERE tenant_id=? AND task_defs='task_defs' AND
 *       task_def_name=?;
 *   <li>INSERT INTO conductor.schema_definitions (tenant_id,schema_name,schema_version,
 *       schema_definition) VALUES (?,?,?,?) IF NOT EXISTS;
 *   <li>INSERT INTO conductor.schema_definitions_index (tenant_id,schema_name,schema_version,
 *       schema_definition) VALUES (?,?,?,?);
 *   <li>SELECT schema_definition FROM conductor.schema_definitions WHERE tenant_id=? AND
 *       schema_name=? AND schema_version=?;
 *   <li>SELECT schema_definition FROM conductor.schema_definitions WHERE tenant_id=? AND
 *       schema_name=?;
 *   <li>SELECT schema_definition FROM conductor.schema_definitions_index WHERE tenant_id=?;
 *   <li>UPDATE conductor.schema_definitions SET schema_definition=? WHERE tenant_id=? AND
 *       schema_name=? AND schema_version=?;
 *   <li>DELETE FROM conductor.schema_definitions WHERE tenant_id=? AND schema_name=? AND
 *       schema_version=?;
 *   <li>DELETE FROM conductor.schema_definitions_index WHERE tenant_id=? AND schema_name=? AND
 *       schema_version=?;
 * </ul>
 *
 * <em>ExecutionDAO</em>
 *
 * <ul>
 *   <li>INSERT INTO conductor.workflows (tenant_id,workflow_id,shard_id,task_id,entity,payload,
 *       total_tasks,total_partitions) VALUES (?,?,?,?,'workflow',?,?,?);
 *   <li>INSERT INTO conductor.workflows (tenant_id,workflow_id,shard_id,task_id,entity,payload)
 *       VALUES (?,?,?,?,'task',?);
 *   <li>INSERT INTO conductor.event_executions
 *       (tenant_id,message_id,event_handler_name,event_execution_id,payload) VALUES (?,?,?,?,?) IF
 *       NOT EXISTS;
 *   <li>SELECT total_tasks,total_partitions FROM conductor.workflows WHERE tenant_id=? AND
 *       workflow_id=? AND shard_id=1;
 *   <li>SELECT payload FROM conductor.workflows WHERE tenant_id=? AND workflow_id=? AND shard_id=?
 *       AND entity='task' AND task_id=?;
 *   <li>SELECT payload FROM conductor.workflows WHERE tenant_id=? AND workflow_id=? AND shard_id=1
 *       AND entity='workflow';
 *   <li>SELECT * FROM conductor.workflows WHERE tenant_id=? AND workflow_id=? AND shard_id=?;
 *   <li>SELECT workflow_id FROM conductor.task_lookup WHERE tenant_id=? AND task_id=?;
 *   <li>SELECT * FROM conductor.task_def_limit WHERE tenant_id=? AND task_def_name=?;
 *   <li>SELECT * FROM conductor.event_executions WHERE tenant_id=? AND message_id=? AND
 *       event_handler_name=?;
 *   <li>UPDATE conductor.workflows SET payload=? WHERE tenant_id=? AND workflow_id=? AND shard_id=1
 *       AND entity='workflow' AND task_id='';
 *   <li>UPDATE conductor.workflows SET total_tasks=? WHERE tenant_id=? AND workflow_id=? AND
 *       shard_id=?;
 *   <li>UPDATE conductor.workflows SET total_partitions=?,total_tasks=? WHERE tenant_id=? AND
 *       workflow_id=? AND shard_id=1;
 *   <li>UPDATE conductor.task_lookup SET workflow_id=? WHERE tenant_id=? AND task_id=?;
 *   <li>UPDATE conductor.task_def_limit SET workflow_id=? WHERE tenant_id=? AND task_def_name=? AND
 *       task_id=?;
 *   <li>UPDATE conductor.event_executions USING TTL ? SET payload=? WHERE tenant_id=? AND
 *       message_id=? AND event_handler_name=? AND event_execution_id=?;
 *   <li>DELETE FROM conductor.workflows WHERE tenant_id=? AND workflow_id=? AND shard_id=?;
 *   <li>DELETE FROM conductor.workflows WHERE tenant_id=? AND workflow_id=? AND shard_id=? AND
 *       entity='task' AND task_id=?;
 *   <li>DELETE FROM conductor.task_lookup WHERE tenant_id=? AND task_id=?;
 *   <li>DELETE FROM conductor.task_def_limit WHERE tenant_id=? AND task_def_name=? AND task_id=?;
 *   <li>DELETE FROM conductor.event_executions WHERE tenant_id=? AND message_id=? AND
 *       event_handler_name=? AND event_execution_id=?;
 * </ul>
 *
 * <em>EventHandlerDAO</em>
 *
 * <ul>
 *   <li>INSERT INTO conductor.event_handlers (tenant_id,handlers,event_handler_name, event_handler)
 *       VALUES (?,'handlers',?,?);
 *   <li>SELECT * FROM conductor.event_handlers WHERE tenant_id=? AND handlers='handlers';
 *   <li>DELETE FROM conductor.event_handlers WHERE tenant_id=? AND handlers='handlers' AND
 *       event_handler_name=?;
 * </ul>
 */
public class Statements {

    private final String keyspace;

    public Statements(String keyspace) {
        this.keyspace = keyspace;
    }

    // MetadataDAO
    // Insert Statements

    /**
     * @return cql query statement to insert a new workflow definition into the
     *     "workflow_definitions" table
     */
    public String getInsertWorkflowDefStatement() {
        return QueryBuilder.insertInto(keyspace, TABLE_WORKFLOW_DEFS)
                .value(TENANT_ID_KEY, bindMarker())
                .value(WORKFLOW_DEF_NAME_KEY, bindMarker())
                .value(WORKFLOW_VERSION_KEY, bindMarker())
                .value(WORKFLOW_DEFINITION_KEY, bindMarker())
                .ifNotExists()
                .getQueryString();
    }

    /**
     * @return cql query statement to insert a workflow def name version index into the
     *     "workflow_defs_index" table
     */
    public String getInsertWorkflowDefVersionIndexStatement() {
        return QueryBuilder.insertInto(keyspace, TABLE_WORKFLOW_DEFS_INDEX)
                .value(TENANT_ID_KEY, bindMarker())
                .value(WORKFLOW_DEF_INDEX_KEY, WORKFLOW_DEF_INDEX_KEY)
                .value(WORKFLOW_DEF_NAME_VERSION_KEY, bindMarker())
                .value(WORKFLOW_DEF_INDEX_VALUE, bindMarker())
                .getQueryString();
    }

    /**
     * @return cql query statement to insert a new task definition into the "task_definitions" table
     */
    public String getInsertTaskDefStatement() {
        return QueryBuilder.insertInto(keyspace, TABLE_TASK_DEFS)
                .value(TENANT_ID_KEY, bindMarker())
                .value(TASK_DEFS_KEY, TASK_DEFS_KEY)
                .value(TASK_DEF_NAME_KEY, bindMarker())
                .value(TASK_DEFINITION_KEY, bindMarker())
                .getQueryString();
    }

    // Select Statements

    /**
     * @return cql query statement to fetch a workflow definition by name and version from the
     *     "workflow_definitions" table
     */
    public String getSelectWorkflowDefStatement() {
        return QueryBuilder.select(WORKFLOW_DEFINITION_KEY)
                .from(keyspace, TABLE_WORKFLOW_DEFS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_DEF_NAME_KEY, bindMarker()))
                .and(eq(WORKFLOW_VERSION_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to retrieve all versions of a workflow definition by name from
     *     the "workflow_definitions" table
     */
    public String getSelectAllWorkflowDefVersionsByNameStatement() {
        return QueryBuilder.select()
                .all()
                .from(keyspace, TABLE_WORKFLOW_DEFS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_DEF_NAME_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to fetch all workflow def names and version from the
     *     "workflow_defs_index" table
     */
    public String getSelectAllWorkflowDefsStatement() {
        return QueryBuilder.select()
                .all()
                .from(keyspace, TABLE_WORKFLOW_DEFS_INDEX)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_DEF_INDEX_KEY, WORKFLOW_DEF_INDEX_KEY))
                .getQueryString();
    }

    public String getSelectAllWorkflowDefsLatestVersionsStatement() {
        return QueryBuilder.select()
                .all()
                .from(keyspace, TABLE_WORKFLOW_DEFS_INDEX)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_DEF_INDEX_KEY, WORKFLOW_DEF_INDEX_KEY))
                .getQueryString();
    }

    /**
     * @return cql query statement to fetch a task definition by name from the "task_definitions"
     *     table
     */
    public String getSelectTaskDefStatement() {
        return QueryBuilder.select(TASK_DEFINITION_KEY)
                .from(keyspace, TABLE_TASK_DEFS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(TASK_DEFS_KEY, TASK_DEFS_KEY))
                .and(eq(TASK_DEF_NAME_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to retrieve all task definitions from the "task_definitions"
     *     table
     */
    public String getSelectAllTaskDefsStatement() {
        return QueryBuilder.select()
                .all()
                .from(keyspace, TABLE_TASK_DEFS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(TASK_DEFS_KEY, TASK_DEFS_KEY))
                .getQueryString();
    }

    // Update Statement

    /**
     * @return cql query statement to update a workflow definitinos in the "workflow_definitions"
     *     table
     */
    public String getUpdateWorkflowDefStatement() {
        return QueryBuilder.update(keyspace, TABLE_WORKFLOW_DEFS)
                .with(set(WORKFLOW_DEFINITION_KEY, bindMarker()))
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_DEF_NAME_KEY, bindMarker()))
                .and(eq(WORKFLOW_VERSION_KEY, bindMarker()))
                .getQueryString();
    }

    // Delete Statements

    /**
     * @return cql query statement to delete a workflow definition by name and version from the
     *     "workflow_definitions" table
     */
    public String getDeleteWorkflowDefStatement() {
        return QueryBuilder.delete()
                .from(keyspace, TABLE_WORKFLOW_DEFS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_DEF_NAME_KEY, bindMarker()))
                .and(eq(WORKFLOW_VERSION_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to delete a workflow def name/version from the
     *     "workflow_defs_index" table
     */
    public String getDeleteWorkflowDefIndexStatement() {
        return QueryBuilder.delete()
                .from(keyspace, TABLE_WORKFLOW_DEFS_INDEX)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_DEF_INDEX_KEY, WORKFLOW_DEF_INDEX_KEY))
                .and(eq(WORKFLOW_DEF_NAME_VERSION_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to delete a task definition by name from the "task_definitions"
     *     table
     */
    public String getDeleteTaskDefStatement() {
        return QueryBuilder.delete()
                .from(keyspace, TABLE_TASK_DEFS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(TASK_DEFS_KEY, TASK_DEFS_KEY))
                .and(eq(TASK_DEF_NAME_KEY, bindMarker()))
                .getQueryString();
    }

    // SchemaDef
    // Insert Statements

    /**
     * @return cql query statement to insert a new schema definition into the "schema_definitions"
     *     table, failing the LWT if the exact name/version already exists
     */
    public String getInsertSchemaDefStatement() {
        return QueryBuilder.insertInto(keyspace, TABLE_SCHEMA_DEFS)
                .value(TENANT_ID_KEY, bindMarker())
                .value(SCHEMA_NAME_KEY, bindMarker())
                .value(SCHEMA_VERSION_KEY, bindMarker())
                .value(SCHEMA_DEFINITION_KEY, bindMarker())
                .ifNotExists()
                .getQueryString();
    }

    /**
     * @return cql query statement to upsert a schema definition name/version index entry into the
     *     "schema_definitions_index" table. The index holds the serialized payload so that all
     *     schemas for a tenant are listed by a single partition-key lookup.
     */
    public String getInsertSchemaDefIndexStatement() {
        return QueryBuilder.insertInto(keyspace, TABLE_SCHEMA_DEFS_INDEX)
                .value(TENANT_ID_KEY, bindMarker())
                .value(SCHEMA_NAME_KEY, bindMarker())
                .value(SCHEMA_VERSION_KEY, bindMarker())
                .value(SCHEMA_DEFINITION_KEY, bindMarker())
                .getQueryString();
    }

    // Select Statements

    /**
     * @return cql query statement to fetch the exact version of a schema definition by name and
     *     version from the "schema_definitions" table
     */
    public String getSelectSchemaDefStatement() {
        return QueryBuilder.select(SCHEMA_DEFINITION_KEY)
                .from(keyspace, TABLE_SCHEMA_DEFS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(SCHEMA_NAME_KEY, bindMarker()))
                .and(eq(SCHEMA_VERSION_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to retrieve every version of a schema definition by name from the
     *     "schema_definitions" table (used to compute the latest version)
     */
    public String getSelectAllSchemaDefVersionsByNameStatement() {
        return QueryBuilder.select(SCHEMA_DEFINITION_KEY)
                .from(keyspace, TABLE_SCHEMA_DEFS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(SCHEMA_NAME_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to fetch all schema definitions for a tenant from the
     *     "schema_definitions_index" table (single partition-key lookup, ordered by name then
     *     version via clustering columns)
     */
    public String getSelectAllSchemaDefsIndexStatement() {
        return QueryBuilder.select(SCHEMA_DEFINITION_KEY)
                .from(keyspace, TABLE_SCHEMA_DEFS_INDEX)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .getQueryString();
    }

    // Update Statement

    /**
     * @return cql query statement to update the payload of an exact schema definition version in
     *     the "schema_definitions" table
     */
    public String getUpdateSchemaDefStatement() {
        return QueryBuilder.update(keyspace, TABLE_SCHEMA_DEFS)
                .with(set(SCHEMA_DEFINITION_KEY, bindMarker()))
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(SCHEMA_NAME_KEY, bindMarker()))
                .and(eq(SCHEMA_VERSION_KEY, bindMarker()))
                .getQueryString();
    }

    // Delete Statements

    /**
     * @return cql query statement to delete an exact schema definition version by name and version
     *     from the "schema_definitions" table
     */
    public String getDeleteSchemaDefStatement() {
        return QueryBuilder.delete()
                .from(keyspace, TABLE_SCHEMA_DEFS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(SCHEMA_NAME_KEY, bindMarker()))
                .and(eq(SCHEMA_VERSION_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to delete an exact schema definition version from the
     *     "schema_definitions_index" table
     */
    public String getDeleteSchemaDefIndexStatement() {
        return QueryBuilder.delete()
                .from(keyspace, TABLE_SCHEMA_DEFS_INDEX)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(SCHEMA_NAME_KEY, bindMarker()))
                .and(eq(SCHEMA_VERSION_KEY, bindMarker()))
                .getQueryString();
    }

    // ExecutionDAO
    // Insert Statements

    /**
     * @return cql query statement to insert a new workflow into the "workflows" table
     */
    public String getInsertWorkflowStatement() {
        return QueryBuilder.insertInto(keyspace, TABLE_WORKFLOWS)
                .value(TENANT_ID_KEY, bindMarker())
                .value(WORKFLOW_ID_KEY, bindMarker())
                .value(SHARD_ID_KEY, bindMarker())
                .value(TASK_ID_KEY, bindMarker())
                .value(ENTITY_KEY, ENTITY_TYPE_WORKFLOW)
                .value(PAYLOAD_KEY, bindMarker())
                .value(TOTAL_TASKS_KEY, bindMarker())
                .value(TOTAL_PARTITIONS_KEY, bindMarker())
                .getQueryString();
    }

    /**
     * @return cql query statement to insert a new task into the "workflows" table
     */
    public String getInsertTaskStatement() {
        return QueryBuilder.insertInto(keyspace, TABLE_WORKFLOWS)
                .value(TENANT_ID_KEY, bindMarker())
                .value(WORKFLOW_ID_KEY, bindMarker())
                .value(SHARD_ID_KEY, bindMarker())
                .value(TASK_ID_KEY, bindMarker())
                .value(ENTITY_KEY, ENTITY_TYPE_TASK)
                .value(PAYLOAD_KEY, bindMarker())
                .getQueryString();
    }

    /**
     * @return cql query statement to insert a new event execution into the "event_executions" table
     */
    public String getInsertEventExecutionStatement() {
        return QueryBuilder.insertInto(keyspace, TABLE_EVENT_EXECUTIONS)
                .value(TENANT_ID_KEY, bindMarker())
                .value(MESSAGE_ID_KEY, bindMarker())
                .value(EVENT_HANDLER_NAME_KEY, bindMarker())
                .value(EVENT_EXECUTION_ID_KEY, bindMarker())
                .value(PAYLOAD_KEY, bindMarker())
                .ifNotExists()
                .getQueryString();
    }

    // Select Statements

    /**
     * @return cql query statement to retrieve the total_tasks and total_partitions for a workflow
     *     from the "workflows" table
     */
    public String getSelectTotalStatement() {
        return QueryBuilder.select(TOTAL_TASKS_KEY, TOTAL_PARTITIONS_KEY)
                .from(keyspace, TABLE_WORKFLOWS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_ID_KEY, bindMarker()))
                .and(eq(SHARD_ID_KEY, 1))
                .getQueryString();
    }

    /**
     * @return cql query statement to retrieve a task from the "workflows" table
     */
    public String getSelectTaskStatement() {
        return QueryBuilder.select(PAYLOAD_KEY)
                .from(keyspace, TABLE_WORKFLOWS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_ID_KEY, bindMarker()))
                .and(eq(SHARD_ID_KEY, bindMarker()))
                .and(eq(ENTITY_KEY, ENTITY_TYPE_TASK))
                .and(eq(TASK_ID_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to retrieve a workflow (without its tasks) from the "workflows"
     *     table
     */
    public String getSelectWorkflowStatement() {
        return QueryBuilder.select(PAYLOAD_KEY)
                .from(keyspace, TABLE_WORKFLOWS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_ID_KEY, bindMarker()))
                .and(eq(SHARD_ID_KEY, 1))
                .and(eq(ENTITY_KEY, ENTITY_TYPE_WORKFLOW))
                .getQueryString();
    }

    /**
     * @return cql query statement to retrieve a workflow with its tasks from the "workflows" table
     */
    public String getSelectWorkflowWithTasksStatement() {
        return QueryBuilder.select()
                .all()
                .from(keyspace, TABLE_WORKFLOWS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_ID_KEY, bindMarker()))
                .and(eq(SHARD_ID_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to retrieve the workflow_id for a particular task_id from the
     *     "task_lookup" table
     */
    public String getSelectTaskFromLookupTableStatement() {
        return QueryBuilder.select(WORKFLOW_ID_KEY)
                .from(keyspace, TABLE_TASK_LOOKUP)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(TASK_ID_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to retrieve all task ids for a given taskDefName with concurrent
     *     execution limit configured from the "task_def_limit" table
     */
    public String getSelectTasksFromTaskDefLimitStatement() {
        return QueryBuilder.select()
                .all()
                .from(keyspace, TABLE_TASK_DEF_LIMIT)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(TASK_DEF_NAME_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to retrieve all event executions for a given message and event
     *     handler from the "event_executions" table
     */
    public String getSelectAllEventExecutionsForMessageFromEventExecutionsStatement() {
        return QueryBuilder.select()
                .all()
                .from(keyspace, TABLE_EVENT_EXECUTIONS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(MESSAGE_ID_KEY, bindMarker()))
                .and(eq(EVENT_HANDLER_NAME_KEY, bindMarker()))
                .getQueryString();
    }

    // Update Statements

    /**
     * @return cql query statement to update a workflow in the "workflows" table
     */
    public String getUpdateWorkflowStatement() {
        return QueryBuilder.update(keyspace, TABLE_WORKFLOWS)
                .with(set(PAYLOAD_KEY, bindMarker()))
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_ID_KEY, bindMarker()))
                .and(eq(SHARD_ID_KEY, 1))
                .and(eq(ENTITY_KEY, ENTITY_TYPE_WORKFLOW))
                .and(eq(TASK_ID_KEY, ""))
                .getQueryString();
    }

    /**
     * @return cql query statement to update the total_tasks in a shard for a workflow in the
     *     "workflows" table
     */
    public String getUpdateTotalTasksStatement() {
        return QueryBuilder.update(keyspace, TABLE_WORKFLOWS)
                .with(set(TOTAL_TASKS_KEY, bindMarker()))
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_ID_KEY, bindMarker()))
                .and(eq(SHARD_ID_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to update the total_partitions for a workflow in the "workflows"
     *     table
     */
    public String getUpdateTotalPartitionsStatement() {
        return QueryBuilder.update(keyspace, TABLE_WORKFLOWS)
                .with(set(TOTAL_PARTITIONS_KEY, bindMarker()))
                .and(set(TOTAL_TASKS_KEY, bindMarker()))
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_ID_KEY, bindMarker()))
                .and(eq(SHARD_ID_KEY, 1))
                .getQueryString();
    }

    /**
     * @return cql query statement to add a new task_id to workflow_id mapping to the "task_lookup"
     *     table
     */
    public String getUpdateTaskLookupStatement() {
        return QueryBuilder.update(keyspace, TABLE_TASK_LOOKUP)
                .with(set(WORKFLOW_ID_KEY, bindMarker()))
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(TASK_ID_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to add a new task_id to the "task_def_limit" table
     */
    public String getUpdateTaskDefLimitStatement() {
        return QueryBuilder.update(keyspace, TABLE_TASK_DEF_LIMIT)
                .with(set(WORKFLOW_ID_KEY, bindMarker()))
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(TASK_DEF_NAME_KEY, bindMarker()))
                .and(eq(TASK_ID_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to update an event execution in the "event_executions" table
     */
    public String getUpdateEventExecutionStatement() {
        return QueryBuilder.update(keyspace, TABLE_EVENT_EXECUTIONS)
                .using(QueryBuilder.ttl(bindMarker()))
                .with(set(PAYLOAD_KEY, bindMarker()))
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(MESSAGE_ID_KEY, bindMarker()))
                .and(eq(EVENT_HANDLER_NAME_KEY, bindMarker()))
                .and(eq(EVENT_EXECUTION_ID_KEY, bindMarker()))
                .getQueryString();
    }

    // Delete statements

    /**
     * @return cql query statement to delete a workflow from the "workflows" table
     */
    public String getDeleteWorkflowStatement() {
        return QueryBuilder.delete()
                .from(keyspace, TABLE_WORKFLOWS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_ID_KEY, bindMarker()))
                .and(eq(SHARD_ID_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to delete a task_id to workflow_id mapping from the "task_lookup"
     *     table
     */
    public String getDeleteTaskLookupStatement() {
        return QueryBuilder.delete()
                .from(keyspace, TABLE_TASK_LOOKUP)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(TASK_ID_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to delete a task from the "workflows" table
     */
    public String getDeleteTaskStatement() {
        return QueryBuilder.delete()
                .from(keyspace, TABLE_WORKFLOWS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(WORKFLOW_ID_KEY, bindMarker()))
                .and(eq(SHARD_ID_KEY, bindMarker()))
                .and(eq(ENTITY_KEY, ENTITY_TYPE_TASK))
                .and(eq(TASK_ID_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to delete a task_id from the "task_def_limit" table
     */
    public String getDeleteTaskDefLimitStatement() {
        return QueryBuilder.delete()
                .from(keyspace, TABLE_TASK_DEF_LIMIT)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(TASK_DEF_NAME_KEY, bindMarker()))
                .and(eq(TASK_ID_KEY, bindMarker()))
                .getQueryString();
    }

    /**
     * @return cql query statement to delete an event execution from the "event_execution" table
     */
    public String getDeleteEventExecutionsStatement() {
        return QueryBuilder.delete()
                .from(keyspace, TABLE_EVENT_EXECUTIONS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(MESSAGE_ID_KEY, bindMarker()))
                .and(eq(EVENT_HANDLER_NAME_KEY, bindMarker()))
                .and(eq(EVENT_EXECUTION_ID_KEY, bindMarker()))
                .getQueryString();
    }

    // EventHandlerDAO
    // Insert Statements

    /**
     * @return cql query statement to insert an event handler into the "event_handlers" table
     */
    public String getInsertEventHandlerStatement() {
        return QueryBuilder.insertInto(keyspace, TABLE_EVENT_HANDLERS)
                .value(TENANT_ID_KEY, bindMarker())
                .value(HANDLERS_KEY, HANDLERS_KEY)
                .value(EVENT_HANDLER_NAME_KEY, bindMarker())
                .value(EVENT_HANDLER_KEY, bindMarker())
                .getQueryString();
    }

    // Select Statements

    /**
     * @return cql query statement to retrieve all event handlers from the "event_handlers" table
     */
    public String getSelectAllEventHandlersStatement() {
        return QueryBuilder.select()
                .all()
                .from(keyspace, TABLE_EVENT_HANDLERS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(HANDLERS_KEY, HANDLERS_KEY))
                .getQueryString();
    }

    // Delete Statements

    /**
     * @return cql query statement to delete an event handler by name from the "event_handlers"
     *     table
     */
    public String getDeleteEventHandlerStatement() {
        return QueryBuilder.delete()
                .from(keyspace, TABLE_EVENT_HANDLERS)
                .where(eq(TENANT_ID_KEY, bindMarker()))
                .and(eq(HANDLERS_KEY, HANDLERS_KEY))
                .and(eq(EVENT_HANDLER_NAME_KEY, bindMarker()))
                .getQueryString();
    }
}
