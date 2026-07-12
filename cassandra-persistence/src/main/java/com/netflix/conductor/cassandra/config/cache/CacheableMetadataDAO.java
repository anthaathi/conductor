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
package com.netflix.conductor.cassandra.config.cache;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;

import com.netflix.conductor.annotations.Trace;
import com.netflix.conductor.cassandra.config.CassandraProperties;
import com.netflix.conductor.cassandra.dao.CassandraMetadataDAO;
import com.netflix.conductor.common.metadata.SchemaDef;
import com.netflix.conductor.common.metadata.tasks.TaskDef;
import com.netflix.conductor.common.metadata.workflow.WorkflowDef;
import com.netflix.conductor.dao.MetadataDAO;
import com.netflix.conductor.metrics.Monitors;

import jakarta.annotation.PostConstruct;

import static com.netflix.conductor.cassandra.config.cache.CachingConfig.TASK_DEF_CACHE;

import static org.conductoross.conductor.core.tenant.TenantContext.getTenantId;

@Trace
public class CacheableMetadataDAO implements MetadataDAO {

    private static final String CLASS_NAME = CacheableMetadataDAO.class.getSimpleName();

    // Tenant-aware cache key delimiter. Using NUL avoids collisions with task names that contain
    // the delimiter character. Keys are tenantId + delimiter + name so a tenant switch never
    // resolves another tenant's task definition from the (shared) cache.
    private static final String KEY_DELIM = "\u0000";

    private static final Logger LOGGER = LoggerFactory.getLogger(CacheableMetadataDAO.class);

    private final CassandraMetadataDAO cassandraMetadataDAO;
    private final CassandraProperties properties;

    private final CacheManager cacheManager;

    public static String taskDefCacheKey(String name) {
        return getTenantId() + KEY_DELIM + name;
    }

    private static String tenantPrefix() {
        return getTenantId() + KEY_DELIM;
    }

    public CacheableMetadataDAO(
            CassandraMetadataDAO cassandraMetadataDAO,
            CassandraProperties properties,
            CacheManager cacheManager) {
        this.cassandraMetadataDAO = cassandraMetadataDAO;
        this.properties = properties;
        this.cacheManager = cacheManager;
    }

    @PostConstruct
    public void scheduleCacheRefresh() {
        long cacheRefreshTime = properties.getTaskDefCacheRefreshInterval().getSeconds();
        Executors.newSingleThreadScheduledExecutor()
                .scheduleWithFixedDelay(
                        this::refreshTaskDefsCache, 0, cacheRefreshTime, TimeUnit.SECONDS);
        LOGGER.info(
                "Scheduled cache refresh for Task Definitions, every {} seconds", cacheRefreshTime);
    }

    @Override
    @CachePut(
            value = TASK_DEF_CACHE,
            key =
                    "T(com.netflix.conductor.cassandra.config.cache.CacheableMetadataDAO).taskDefCacheKey(#taskDef.name)")
    public TaskDef createTaskDef(TaskDef taskDef) {
        cassandraMetadataDAO.createTaskDef(taskDef);
        return taskDef;
    }

    @Override
    @CachePut(
            value = TASK_DEF_CACHE,
            key =
                    "T(com.netflix.conductor.cassandra.config.cache.CacheableMetadataDAO).taskDefCacheKey(#taskDef.name)")
    public TaskDef updateTaskDef(TaskDef taskDef) {
        return cassandraMetadataDAO.updateTaskDef(taskDef);
    }

    @Override
    @Cacheable(
            value = TASK_DEF_CACHE,
            key =
                    "T(com.netflix.conductor.cassandra.config.cache.CacheableMetadataDAO).taskDefCacheKey(#name)")
    public TaskDef getTaskDef(String name) {
        return cassandraMetadataDAO.getTaskDef(name);
    }

    @Override
    public List<TaskDef> getAllTaskDefs() {
        Cache taskDefsCache = cacheManager.getCache(TASK_DEF_CACHE);
        Object nativeCache = taskDefsCache.getNativeCache();
        String prefix = tenantPrefix();
        if (nativeCache instanceof ConcurrentHashMap) {
            ConcurrentHashMap<Object, Object> cacheMap =
                    (ConcurrentHashMap<Object, Object>) nativeCache;
            List<TaskDef> taskDefs = new ArrayList<>();
            cacheMap.entrySet().stream()
                    .filter(
                            entry ->
                                    entry.getKey() != null
                                            && entry.getKey().toString().startsWith(prefix))
                    .filter(
                            entry ->
                                    entry.getValue() != null && entry.getValue() instanceof TaskDef)
                    .forEach(entry -> taskDefs.add((TaskDef) entry.getValue()));
            if (!taskDefs.isEmpty()) {
                return taskDefs;
            }
        }

        return refreshTaskDefsCache();
    }

    @Override
    @CacheEvict(
            value = TASK_DEF_CACHE,
            key =
                    "T(com.netflix.conductor.cassandra.config.cache.CacheableMetadataDAO).taskDefCacheKey(#name)")
    public void removeTaskDef(String name) {
        cassandraMetadataDAO.removeTaskDef(name);
    }

    @Override
    public SchemaDef createSchema(SchemaDef schemaDef) {
        return cassandraMetadataDAO.createSchema(schemaDef);
    }

    @Override
    public SchemaDef updateSchema(SchemaDef schemaDef) {
        return cassandraMetadataDAO.updateSchema(schemaDef);
    }

    @Override
    public Optional<SchemaDef> getSchema(String name, Integer version) {
        return cassandraMetadataDAO.getSchema(name, version);
    }

    @Override
    public List<SchemaDef> getAllSchemas(boolean allVersions) {
        return cassandraMetadataDAO.getAllSchemas(allVersions);
    }

    @Override
    public void removeSchema(String name, int version) {
        cassandraMetadataDAO.removeSchema(name, version);
    }

    @Override
    public void createWorkflowDef(WorkflowDef workflowDef) {
        cassandraMetadataDAO.createWorkflowDef(workflowDef);
    }

    @Override
    public void updateWorkflowDef(WorkflowDef workflowDef) {
        cassandraMetadataDAO.updateWorkflowDef(workflowDef);
    }

    @Override
    public Optional<WorkflowDef> getLatestWorkflowDef(String name) {
        return cassandraMetadataDAO.getLatestWorkflowDef(name);
    }

    @Override
    public Optional<WorkflowDef> getWorkflowDef(String name, int version) {
        return cassandraMetadataDAO.getWorkflowDef(name, version);
    }

    @Override
    public void removeWorkflowDef(String name, Integer version) {
        cassandraMetadataDAO.removeWorkflowDef(name, version);
    }

    @Override
    public List<WorkflowDef> getAllWorkflowDefs() {
        return cassandraMetadataDAO.getAllWorkflowDefs();
    }

    @Override
    public List<WorkflowDef> getAllWorkflowDefsLatestVersions() {
        return cassandraMetadataDAO.getAllWorkflowDefsLatestVersions();
    }

    private List<TaskDef> refreshTaskDefsCache() {
        try {
            Cache taskDefsCache = cacheManager.getCache(TASK_DEF_CACHE);
            String prefix = tenantPrefix();
            // Only evict the current tenant's entries; other tenants' cached defs are preserved.
            if (taskDefsCache.getNativeCache() instanceof ConcurrentHashMap) {
                ConcurrentHashMap<Object, Object> cacheMap =
                        (ConcurrentHashMap<Object, Object>) taskDefsCache.getNativeCache();
                cacheMap.keySet().stream()
                        .filter(k -> k != null && k.toString().startsWith(prefix))
                        .forEach(cacheMap::remove);
            }
            List<TaskDef> taskDefs = cassandraMetadataDAO.getAllTaskDefs();
            taskDefs.forEach(
                    taskDef -> taskDefsCache.put(taskDefCacheKey(taskDef.getName()), taskDef));
            LOGGER.debug("Refreshed task defs, total num: " + taskDefs.size());
            return taskDefs;
        } catch (Exception e) {
            Monitors.error(CLASS_NAME, "refreshTaskDefs");
            LOGGER.error("refresh TaskDefs failed ", e);
        }
        return Collections.emptyList();
    }
}
