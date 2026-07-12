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
package com.netflix.conductor.redis.dao;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

import com.netflix.conductor.common.metadata.SchemaDef;
import com.netflix.conductor.common.metadata.tasks.TaskDef;
import com.netflix.conductor.common.metadata.workflow.WorkflowDef;
import com.netflix.conductor.core.config.ConductorProperties;
import com.netflix.conductor.core.exception.ConflictException;
import com.netflix.conductor.core.exception.NotFoundException;
import com.netflix.conductor.dao.MetadataDAO;
import com.netflix.conductor.metrics.Monitors;
import com.netflix.conductor.redis.config.AnyRedisCondition;
import com.netflix.conductor.redis.config.RedisProperties;
import com.netflix.conductor.redis.jedis.JedisProxy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.base.Preconditions;
import jakarta.annotation.PreDestroy;

import static com.netflix.conductor.common.metadata.tasks.TaskDef.ONE_HOUR;

@Component
@Conditional(AnyRedisCondition.class)
public class RedisMetadataDAO extends BaseDynoDAO implements MetadataDAO {

    private static final Logger LOGGER = LoggerFactory.getLogger(RedisMetadataDAO.class);

    // Keys Families
    private static final String ALL_TASK_DEFS = "TASK_DEFS";
    private static final String WORKFLOW_DEF_NAMES = "WORKFLOW_DEF_NAMES";
    private static final String WORKFLOW_DEF = "WORKFLOW_DEF";
    private static final String SCHEMA_DEF_NAMES = "SCHEMA_DEF_NAMES";
    private static final String SCHEMA_DEF = "SCHEMA_DEF";
    private static final String LATEST = "latest";
    private static final String className = RedisMetadataDAO.class.getSimpleName();
    private volatile Map<String, TaskDef> taskDefCache = new HashMap<>();
    private volatile List<WorkflowDef> workflowDefCache = new ArrayList<>();
    private final boolean workflowDefCacheEnabled;
    private final ScheduledExecutorService cacheRefreshExecutor =
            Executors.newScheduledThreadPool(2, r -> new Thread(r, "redis-metadata-cache-refresh"));

    public RedisMetadataDAO(
            JedisProxy jedisProxy,
            ObjectMapper objectMapper,
            ConductorProperties conductorProperties,
            RedisProperties properties) {
        super(jedisProxy, objectMapper, conductorProperties, properties);
        this.workflowDefCacheEnabled = properties.isWorkflowDefCacheEnabled();
        refreshTaskDefs();
        long taskCacheRefreshTime = properties.getTaskDefCacheRefreshInterval().getSeconds();
        cacheRefreshExecutor.scheduleWithFixedDelay(
                this::refreshTaskDefs,
                taskCacheRefreshTime,
                taskCacheRefreshTime,
                TimeUnit.SECONDS);
        if (workflowDefCacheEnabled) {
            refreshWorkflowDefs();
            long metadataCacheRefreshTime =
                    properties.getMetadataCacheRefreshInterval().getSeconds();
            cacheRefreshExecutor.scheduleWithFixedDelay(
                    this::refreshWorkflowDefs,
                    metadataCacheRefreshTime,
                    metadataCacheRefreshTime,
                    TimeUnit.SECONDS);
        }
    }

    @PreDestroy
    public void shutdown() {
        cacheRefreshExecutor.shutdown();
        try {
            if (!cacheRefreshExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                cacheRefreshExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            cacheRefreshExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public TaskDef createTaskDef(TaskDef taskDef) {
        return insertOrUpdateTaskDef(taskDef);
    }

    @Override
    public TaskDef updateTaskDef(TaskDef taskDef) {
        return insertOrUpdateTaskDef(taskDef);
    }

    private TaskDef insertOrUpdateTaskDef(TaskDef taskDef) {
        // Store all task def in under one key
        String payload = toJson(taskDef);
        jedisProxy.hset(tenantScopedNsKey(ALL_TASK_DEFS), taskDef.getName(), payload);
        recordRedisDaoRequests("storeTaskDef");
        recordRedisDaoPayloadSize("storeTaskDef", payload.length(), taskDef.getName(), "n/a");
        refreshTaskDefs();
        return taskDef;
    }

    private void refreshTaskDefs() {
        try {
            Map<String, TaskDef> map = new HashMap<>();
            getAllTaskDefs().forEach(taskDef -> map.put(taskDef.getName(), taskDef));
            this.taskDefCache = map;
            LOGGER.debug("Refreshed task defs: {}", this.taskDefCache.size());
        } catch (Exception e) {
            Monitors.error(className, "refreshTaskDefs");
            LOGGER.error("refresh TaskDefs failed ", e);
        }
    }

    private void refreshWorkflowDefs() {
        try {
            this.workflowDefCache = loadAllWorkflowDefsFromDB();
            LOGGER.debug("Refreshed workflow defs: {}", workflowDefCache.size());
        } catch (Exception e) {
            Monitors.error(className, "refreshWorkflowDefs");
            LOGGER.error("refresh WorkflowDefs failed", e);
        }
    }

    @Override
    public TaskDef getTaskDef(String name) {
        return getTaskDefFromDB(name);
    }

    private TaskDef getTaskDefFromDB(String name) {
        Preconditions.checkNotNull(name, "TaskDef name cannot be null");

        TaskDef taskDef = null;
        String taskDefJsonStr = jedisProxy.hget(tenantScopedNsKey(ALL_TASK_DEFS), name);
        if (taskDefJsonStr != null) {
            taskDef = readValue(taskDefJsonStr, TaskDef.class);
            recordRedisDaoRequests("getTaskDef");
            recordRedisDaoPayloadSize(
                    "getTaskDef", taskDefJsonStr.length(), taskDef.getName(), "n/a");
        }
        setDefaults(taskDef);
        return taskDef;
    }

    private void setDefaults(TaskDef taskDef) {
        if (taskDef != null && taskDef.getResponseTimeoutSeconds() == 0) {
            taskDef.setResponseTimeoutSeconds(
                    taskDef.getTimeoutSeconds() == 0 ? ONE_HOUR : taskDef.getTimeoutSeconds() - 1);
        }
    }

    @Override
    public List<TaskDef> getAllTaskDefs() {
        List<TaskDef> allTaskDefs = new LinkedList<>();

        recordRedisDaoRequests("getAllTaskDefs");
        Map<String, String> taskDefs = jedisProxy.hgetAll(tenantScopedNsKey(ALL_TASK_DEFS));
        int size = 0;
        if (taskDefs.size() > 0) {
            for (String taskDefJsonStr : taskDefs.values()) {
                if (taskDefJsonStr != null) {
                    TaskDef taskDef = readValue(taskDefJsonStr, TaskDef.class);
                    setDefaults(taskDef);
                    allTaskDefs.add(taskDef);
                    size += taskDefJsonStr.length();
                }
            }
            recordRedisDaoPayloadSize("getAllTaskDefs", size, "n/a", "n/a");
        }

        return allTaskDefs;
    }

    @Override
    public void removeTaskDef(String name) {
        Preconditions.checkNotNull(name, "TaskDef name cannot be null");
        Long result = jedisProxy.hdel(tenantScopedNsKey(ALL_TASK_DEFS), name);
        if (!result.equals(1L)) {
            throw new NotFoundException("Cannot remove the task - no such task definition");
        }
        recordRedisDaoRequests("removeTaskDef");
        refreshTaskDefs();
    }

    @Override
    public SchemaDef createSchema(SchemaDef schemaDef) {
        String versionsKey = tenantScopedNsKey(SCHEMA_DEF, schemaDef.getName());
        String version = String.valueOf(schemaDef.getVersion());
        if (jedisProxy.hexists(versionsKey, version)) {
            throw new ConflictException(
                    "Schema with name %s and version %d already exists",
                    schemaDef.getName(), schemaDef.getVersion());
        }
        String payload = toJson(schemaDef);
        jedisProxy.hset(versionsKey, version, payload);
        jedisProxy.sadd(tenantScopedNsKey(SCHEMA_DEF_NAMES), schemaDef.getName());
        recordRedisDaoRequests("storeSchema");
        recordRedisDaoPayloadSize("storeSchema", payload.length(), schemaDef.getName(), "n/a");
        return schemaDef;
    }

    @Override
    public SchemaDef updateSchema(SchemaDef schemaDef) {
        String versionsKey = tenantScopedNsKey(SCHEMA_DEF, schemaDef.getName());
        String version = String.valueOf(schemaDef.getVersion());
        if (!jedisProxy.hexists(versionsKey, version)) {
            throw new NotFoundException(
                    "No such schema found by name: %s, version: %d",
                    schemaDef.getName(), schemaDef.getVersion());
        }
        String payload = toJson(schemaDef);
        jedisProxy.hset(versionsKey, version, payload);
        recordRedisDaoRequests("storeSchema");
        recordRedisDaoPayloadSize("storeSchema", payload.length(), schemaDef.getName(), "n/a");
        return schemaDef;
    }

    @Override
    public Optional<SchemaDef> getSchema(String name, Integer version) {
        recordRedisDaoRequests("getSchema");
        Map<String, String> versions = jedisProxy.hgetAll(tenantScopedNsKey(SCHEMA_DEF, name));
        if (versions.isEmpty()) {
            return Optional.empty();
        }
        String selectedVersion =
                version == null
                        ? versions.keySet().stream()
                                .max(Comparator.comparingInt(Integer::parseInt))
                                .orElse(null)
                        : version.toString();
        String payload = versions.get(selectedVersion);
        return payload == null
                ? Optional.empty()
                : Optional.of(readValue(payload, SchemaDef.class));
    }

    @Override
    public List<SchemaDef> getAllSchemas(boolean allVersions) {
        recordRedisDaoRequests("getAllSchemas");
        List<SchemaDef> schemas = new ArrayList<>();
        for (String name : jedisProxy.smembers(tenantScopedNsKey(SCHEMA_DEF_NAMES))) {
            if (allVersions) {
                jedisProxy
                        .hgetAll(tenantScopedNsKey(SCHEMA_DEF, name))
                        .values()
                        .forEach(value -> schemas.add(readValue(value, SchemaDef.class)));
            } else {
                getSchema(name, null).ifPresent(schemas::add);
            }
        }
        schemas.sort(
                Comparator.comparing(SchemaDef::getName).thenComparingInt(SchemaDef::getVersion));
        return schemas;
    }

    @Override
    public void removeSchema(String name, int version) {
        String versionsKey = tenantScopedNsKey(SCHEMA_DEF, name);
        if (jedisProxy.hdel(versionsKey, String.valueOf(version)) != 1L) {
            throw new NotFoundException(
                    "No such schema found by name: %s, version: %d", name, version);
        }
        if (jedisProxy.hgetAll(versionsKey).isEmpty()) {
            jedisProxy.srem(tenantScopedNsKey(SCHEMA_DEF_NAMES), name);
        }
        recordRedisDaoRequests("removeSchema");
    }

    @Override
    public void createWorkflowDef(WorkflowDef def) {
        if (jedisProxy.hexists(
                tenantScopedNsKey(WORKFLOW_DEF, def.getName()), String.valueOf(def.getVersion()))) {
            throw new ConflictException("Workflow with %s already exists!", def.key());
        }
        _createOrUpdate(def);
    }

    @Override
    public void updateWorkflowDef(WorkflowDef def) {
        _createOrUpdate(def);
    }

    @Override
    /*
     * @param name Name of the workflow definition
     * @return     Latest version of workflow definition
     * @see        WorkflowDef
     */
    public Optional<WorkflowDef> getLatestWorkflowDef(String name) {
        Preconditions.checkNotNull(name, "WorkflowDef name cannot be null");
        WorkflowDef workflowDef = null;

        Optional<Integer> optionalMaxVersion = getWorkflowMaxVersion(name);

        if (optionalMaxVersion.isPresent()) {
            String latestdata =
                    jedisProxy.hget(
                            tenantScopedNsKey(WORKFLOW_DEF, name),
                            optionalMaxVersion.get().toString());
            if (latestdata != null) {
                workflowDef = readValue(latestdata, WorkflowDef.class);
            }
        }

        return Optional.ofNullable(workflowDef);
    }

    private Optional<Integer> getWorkflowMaxVersion(String workflowName) {
        return jedisProxy.hkeys(tenantScopedNsKey(WORKFLOW_DEF, workflowName)).stream()
                .filter(key -> !key.equals(LATEST))
                .map(Integer::valueOf)
                .max(Comparator.naturalOrder());
    }

    public List<WorkflowDef> getAllVersions(String name) {
        Preconditions.checkNotNull(name, "WorkflowDef name cannot be null");
        List<WorkflowDef> workflows = new LinkedList<>();

        recordRedisDaoRequests("getAllWorkflowDefsByName");
        Map<String, String> workflowDefs =
                jedisProxy.hgetAll(tenantScopedNsKey(WORKFLOW_DEF, name));
        int size = 0;
        for (String key : workflowDefs.keySet()) {
            if (key.equals(LATEST)) {
                continue;
            }
            String workflowDef = workflowDefs.get(key);
            workflows.add(readValue(workflowDef, WorkflowDef.class));
            size += workflowDef.length();
        }
        recordRedisDaoPayloadSize("getAllWorkflowDefsByName", size, "n/a", name);

        return workflows;
    }

    @Override
    public Optional<WorkflowDef> getWorkflowDef(String name, int version) {
        Preconditions.checkNotNull(name, "WorkflowDef name cannot be null");
        WorkflowDef def = null;

        recordRedisDaoRequests("getWorkflowDef");
        String workflowDefJsonString =
                jedisProxy.hget(tenantScopedNsKey(WORKFLOW_DEF, name), String.valueOf(version));
        if (workflowDefJsonString != null) {
            def = readValue(workflowDefJsonString, WorkflowDef.class);
            recordRedisDaoPayloadSize(
                    "getWorkflowDef", workflowDefJsonString.length(), "n/a", name);
        }
        return Optional.ofNullable(def);
    }

    @Override
    public void removeWorkflowDef(String name, Integer version) {
        Preconditions.checkArgument(
                StringUtils.isNotBlank(name), "WorkflowDef name cannot be null");
        Preconditions.checkNotNull(version, "Input version cannot be null");
        Long result =
                jedisProxy.hdel(tenantScopedNsKey(WORKFLOW_DEF, name), String.valueOf(version));
        if (!result.equals(1L)) {
            throw new NotFoundException(
                    "Cannot remove the workflow - no such workflow" + " definition: %s version: %d",
                    name, version);
        }

        // check if there are any more versions remaining if not delete the
        // workflow name
        Optional<Integer> optionMaxVersion = getWorkflowMaxVersion(name);

        // delete workflow name
        if (optionMaxVersion.isEmpty()) {
            jedisProxy.srem(tenantScopedNsKey(WORKFLOW_DEF_NAMES), name);
        }

        recordRedisDaoRequests("removeWorkflowDef");
        if (workflowDefCacheEnabled) {
            refreshWorkflowDefs();
        }
    }

    public List<String> findAll() {
        Set<String> wfNames = jedisProxy.smembers(tenantScopedNsKey(WORKFLOW_DEF_NAMES));
        return new ArrayList<>(wfNames);
    }

    @Override
    public List<WorkflowDef> getAllWorkflowDefs() {
        return loadAllWorkflowDefsFromDB();
    }

    private List<WorkflowDef> loadAllWorkflowDefsFromDB() {
        List<WorkflowDef> workflows = new LinkedList<>();

        recordRedisDaoRequests("getAllWorkflowDefs");
        Set<String> wfNames = jedisProxy.smembers(tenantScopedNsKey(WORKFLOW_DEF_NAMES));
        int size = 0;
        for (String wfName : wfNames) {
            Map<String, String> workflowDefs =
                    jedisProxy.hgetAll(tenantScopedNsKey(WORKFLOW_DEF, wfName));
            for (String key : workflowDefs.keySet()) {
                if (key.equals(LATEST)) {
                    continue;
                }
                String workflowDef = workflowDefs.get(key);
                workflows.add(readValue(workflowDef, WorkflowDef.class));
                size += workflowDef.length();
            }
        }
        recordRedisDaoPayloadSize("getAllWorkflowDefs", size, "n/a", "n/a");
        return workflows;
    }

    @Override
    public List<WorkflowDef> getAllWorkflowDefsLatestVersions() {
        recordRedisDaoRequests("getAllWorkflowLatestVersionsDefs");
        List<WorkflowDef> source = loadAllWorkflowDefsFromDB();
        Map<String, WorkflowDef> latestByName = new HashMap<>();
        for (WorkflowDef def : source) {
            latestByName.merge(
                    def.getName(),
                    def,
                    (existing, candidate) ->
                            candidate.getVersion() > existing.getVersion() ? candidate : existing);
        }
        return new ArrayList<>(latestByName.values());
    }

    private void _createOrUpdate(WorkflowDef workflowDef) {
        // First set the workflow def
        jedisProxy.hset(
                tenantScopedNsKey(WORKFLOW_DEF, workflowDef.getName()),
                String.valueOf(workflowDef.getVersion()),
                toJson(workflowDef));

        jedisProxy.sadd(tenantScopedNsKey(WORKFLOW_DEF_NAMES), workflowDef.getName());
        recordRedisDaoRequests("storeWorkflowDef", "n/a", workflowDef.getName());
        if (workflowDefCacheEnabled) {
            refreshWorkflowDefs();
        }
    }
}
