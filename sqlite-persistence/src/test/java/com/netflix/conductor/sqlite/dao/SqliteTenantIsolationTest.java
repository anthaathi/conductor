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
package com.netflix.conductor.sqlite.dao;

import java.util.List;

import org.conductoross.conductor.core.tenant.TenantContext;
import org.conductoross.conductor.sqlite.dao.SqliteSkillMetadataDAO;
import org.conductoross.conductor.sqlite.dao.SqliteSkillPackageDAO;
import org.flywaydb.core.Flyway;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit4.SpringRunner;

import com.netflix.conductor.common.config.TestObjectMapperConfiguration;
import com.netflix.conductor.common.metadata.events.EventExecution;
import com.netflix.conductor.common.metadata.workflow.WorkflowDef;
import com.netflix.conductor.model.TaskModel;
import com.netflix.conductor.model.WorkflowModel;
import com.netflix.conductor.sqlite.config.SqliteConfiguration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Focused tenant-isolation tests for the SQLite execution, event-execution, and skill DAOs. Proves
 * identical workflow/task/event/skill identities coexist across tenants and that wrong-tenant reads
 * miss.
 */
@ContextConfiguration(
        classes = {
            TestObjectMapperConfiguration.class,
            SqliteConfiguration.class,
            FlywayAutoConfiguration.class
        })
@RunWith(SpringRunner.class)
@SpringBootTest(
        properties = {
            "spring.flyway.clean-disabled=false",
            "conductor.integrations.ai.enabled=true"
        })
public class SqliteTenantIsolationTest {

    private static final String TENANT_A = "acme";
    private static final String TENANT_B = "beta";

    @Autowired private SqliteExecutionDAO executionDAO;
    @Autowired private SqliteSkillMetadataDAO skillMetadataDAO;
    @Autowired private SqliteSkillPackageDAO skillPackageDAO;
    @Autowired private Flyway flyway;

    @Before
    public void before() {
        flyway.migrate();
        TenantContext.unset();
    }

    @After
    public void after() {
        TenantContext.unset();
    }

    // ------------------------------------------------------------------
    // Workflow + Task isolation
    // ------------------------------------------------------------------

    @Test
    public void workflowWithSameIdCoexistsAcrossTenants() {
        String workflowId = "shared-wf-" + System.nanoTime();
        String defName = "iso_wf_def";

        // Create identical-id workflow in each tenant.
        TenantContext.runWithTenant(
                TENANT_A, () -> executionDAO.createWorkflow(buildWorkflow(workflowId, defName)));
        TenantContext.runWithTenant(
                TENANT_B, () -> executionDAO.createWorkflow(buildWorkflow(workflowId, defName)));

        // Each tenant sees its own copy.
        WorkflowModel wfA =
                TenantContext.callWithTenant(
                        TENANT_A, () -> executionDAO.getWorkflow(workflowId, false));
        assertNotNull(wfA);
        assertEquals(workflowId, wfA.getWorkflowId());

        WorkflowModel wfB =
                TenantContext.callWithTenant(
                        TENANT_B, () -> executionDAO.getWorkflow(workflowId, false));
        assertNotNull(wfB);
        assertEquals(workflowId, wfB.getWorkflowId());
    }

    @Test
    public void wrongTenantWorkflowReadMisses() {
        String wfIdA = "wf-only-a-" + System.nanoTime();

        TenantContext.runWithTenant(
                TENANT_A, () -> executionDAO.createWorkflow(buildWorkflow(wfIdA, "def_a")));

        // Tenant B must not see tenant A's workflow.
        WorkflowModel miss =
                TenantContext.callWithTenant(
                        TENANT_B, () -> executionDAO.getWorkflow(wfIdA, false));
        assertNull(miss);
    }

    @Test
    public void pendingWorkflowCountIsPerTenant() {
        String defName = "pending_count_iso_" + System.nanoTime();
        long baseA =
                TenantContext.callWithTenant(
                        TENANT_A, () -> executionDAO.getPendingWorkflowCount(defName));
        long baseB =
                TenantContext.callWithTenant(
                        TENANT_B, () -> executionDAO.getPendingWorkflowCount(defName));

        // Add 2 pending workflows in A, 3 in B.
        for (int i = 0; i < 2; i++) {
            String id = "p-a-" + i + "-" + System.nanoTime();
            String finalId = id;
            TenantContext.runWithTenant(
                    TENANT_A, () -> executionDAO.createWorkflow(buildWorkflow(finalId, defName)));
        }
        for (int i = 0; i < 3; i++) {
            String id = "p-b-" + i + "-" + System.nanoTime();
            String finalId = id;
            TenantContext.runWithTenant(
                    TENANT_B, () -> executionDAO.createWorkflow(buildWorkflow(finalId, defName)));
        }

        long countA =
                TenantContext.callWithTenant(
                        TENANT_A, () -> executionDAO.getPendingWorkflowCount(defName));
        long countB =
                TenantContext.callWithTenant(
                        TENANT_B, () -> executionDAO.getPendingWorkflowCount(defName));

        assertEquals(baseA + 2, countA);
        assertEquals(baseB + 3, countB);
    }

    @Test
    public void runningWorkflowIdsArePerTenant() {
        String defName = "running_ids_iso";

        String idA = "run-a-" + System.nanoTime();
        String idB = "run-b-" + System.nanoTime();

        TenantContext.runWithTenant(
                TENANT_A, () -> executionDAO.createWorkflow(buildWorkflow(idA, defName)));
        TenantContext.runWithTenant(
                TENANT_B, () -> executionDAO.createWorkflow(buildWorkflow(idB, defName)));

        List<String> idsA =
                TenantContext.callWithTenant(
                        TENANT_A, () -> executionDAO.getRunningWorkflowIds(defName, 1));
        List<String> idsB =
                TenantContext.callWithTenant(
                        TENANT_B, () -> executionDAO.getRunningWorkflowIds(defName, 1));

        assertTrue("tenant A should see its workflow", idsA.contains(idA));
        assertFalse("tenant A should not see tenant B", idsA.contains(idB));
        assertTrue("tenant B should see its workflow", idsB.contains(idB));
        assertFalse("tenant B should not see tenant A", idsB.contains(idA));
    }

    @Test
    public void taskWithSameIdCoexistsAcrossTenants() {
        String workflowId = "task-iso-wf-" + System.nanoTime();
        String taskId = "shared-task-" + System.nanoTime();

        // Create parent workflow + task under each tenant.
        TenantContext.runWithTenant(
                TENANT_A,
                () -> {
                    executionDAO.createWorkflow(buildWorkflow(workflowId, "task_def_iso"));
                    executionDAO.createTasks(List.of(buildTask(taskId, workflowId, "ref1")));
                });
        TenantContext.runWithTenant(
                TENANT_B,
                () -> {
                    executionDAO.createWorkflow(buildWorkflow(workflowId, "task_def_iso"));
                    executionDAO.createTasks(List.of(buildTask(taskId, workflowId, "ref1")));
                });

        // Each tenant reads its own task by the same id.
        TaskModel tA = TenantContext.callWithTenant(TENANT_A, () -> executionDAO.getTask(taskId));
        TaskModel tB = TenantContext.callWithTenant(TENANT_B, () -> executionDAO.getTask(taskId));

        assertNotNull(tA);
        assertEquals(taskId, tA.getTaskId());
        assertNotNull(tB);
        assertEquals(taskId, tB.getTaskId());
    }

    @Test
    public void wrongTenantTaskReadMisses() {
        String workflowId = "task-miss-wf-" + System.nanoTime();
        String taskId = "task-miss-" + System.nanoTime();

        TenantContext.runWithTenant(
                TENANT_A,
                () -> {
                    executionDAO.createWorkflow(buildWorkflow(workflowId, "def_miss"));
                    executionDAO.createTasks(List.of(buildTask(taskId, workflowId, "ref1")));
                });

        TaskModel miss = TenantContext.callWithTenant(TENANT_B, () -> executionDAO.getTask(taskId));
        assertNull(miss);
    }

    @Test
    public void pendingTasksForTaskTypeIsPerTenant() {
        String defName = "pending_type_iso_" + System.nanoTime();
        String wfA = "pending-wf-a-" + System.nanoTime();
        String wfB = "pending-wf-b-" + System.nanoTime();

        TenantContext.runWithTenant(
                TENANT_A,
                () -> {
                    executionDAO.createWorkflow(buildWorkflow(wfA, defName));
                    executionDAO.createTasks(List.of(buildTask("pt-a-1", wfA, defName)));
                });
        TenantContext.runWithTenant(
                TENANT_B,
                () -> {
                    executionDAO.createWorkflow(buildWorkflow(wfB, defName));
                    executionDAO.createTasks(
                            List.of(
                                    buildTask("pt-b-1", wfB, defName),
                                    buildTask("pt-b-2", wfB, defName + "2")));
                });

        // getPendingTasksForTaskType joins task_in_progress + task scoped by tenant.
        List<TaskModel> pendingA =
                TenantContext.callWithTenant(
                        TENANT_A, () -> executionDAO.getPendingTasksForTaskType(defName));
        List<TaskModel> pendingB =
                TenantContext.callWithTenant(
                        TENANT_B, () -> executionDAO.getPendingTasksForTaskType(defName));

        assertEquals(1, pendingA.size());
        assertEquals("pt-a-1", pendingA.get(0).getTaskId());
        assertEquals(1, pendingB.size());
        assertEquals("pt-b-1", pendingB.get(0).getTaskId());
    }

    // ------------------------------------------------------------------
    // Event execution isolation
    // ------------------------------------------------------------------

    @Test
    public void eventExecutionIsolation() {
        String handler = "evt_handler_iso";
        String event = "evt_iso";
        String messageId = "msg-iso-" + System.nanoTime();
        String executionId = messageId + "_0";

        EventExecution eeA = buildEventExecution(handler, event, messageId, executionId);
        EventExecution eeB = buildEventExecution(handler, event, messageId, executionId);

        boolean addedA =
                TenantContext.callWithTenant(TENANT_A, () -> executionDAO.addEventExecution(eeA));
        boolean addedB =
                TenantContext.callWithTenant(TENANT_B, () -> executionDAO.addEventExecution(eeB));

        assertTrue(addedA);
        assertTrue(addedB);

        // Each tenant sees only its own event execution for the identical key.
        List<EventExecution> aExecs =
                TenantContext.callWithTenant(
                        TENANT_A,
                        () -> executionDAO.getEventExecutions(handler, event, messageId, 1));
        List<EventExecution> bExecs =
                TenantContext.callWithTenant(
                        TENANT_B,
                        () -> executionDAO.getEventExecutions(handler, event, messageId, 1));

        assertEquals(1, aExecs.size());
        assertEquals(1, bExecs.size());
    }

    // ------------------------------------------------------------------
    // Skill metadata isolation
    // ------------------------------------------------------------------

    @Test
    public void skillMetadataIsolation() {
        String owner = "owner_iso";
        String name = "skill_iso";
        String version = "1.0.0";

        // Identical (owner, name, version) in each tenant.
        TenantContext.runWithTenant(
                TENANT_A,
                () -> skillMetadataDAO.save(owner, name, version, true, "{\"a\":1}", 1L, 2L));
        TenantContext.runWithTenant(
                TENANT_B,
                () -> skillMetadataDAO.save(owner, name, version, true, "{\"b\":2}", 3L, 4L));

        // Each tenant finds its own detail JSON.
        String detailA =
                TenantContext.callWithTenant(
                                TENANT_A, () -> skillMetadataDAO.find(owner, name, version))
                        .orElse(null);
        String detailB =
                TenantContext.callWithTenant(
                                TENANT_B, () -> skillMetadataDAO.find(owner, name, version))
                        .orElse(null);

        assertEquals("{\"a\":1}", detailA);
        assertEquals("{\"b\":2}", detailB);

        // Deleting in A does not affect B.
        TenantContext.runWithTenant(TENANT_A, () -> skillMetadataDAO.delete(owner, name, version));
        boolean stillInB =
                TenantContext.callWithTenant(
                        TENANT_B, () -> skillMetadataDAO.find(owner, name, version).isPresent());
        assertTrue(stillInB);
    }

    @Test
    public void skillMetadataListIsPerTenant() {
        String owner = "owner_list_iso";
        String name = "skill_list";

        TenantContext.runWithTenant(
                TENANT_A,
                () -> {
                    skillMetadataDAO.save(owner, name, "1", true, "{\"v\":1}", 1L, 1L);
                    skillMetadataDAO.save(owner, name, "2", false, "{\"v\":2}", 2L, 2L);
                });
        TenantContext.runWithTenant(
                TENANT_B,
                () -> skillMetadataDAO.save(owner, name, "1", true, "{\"v\":\"b\"}", 1L, 1L));

        List<String> allA =
                TenantContext.callWithTenant(TENANT_A, () -> skillMetadataDAO.list(owner, true));
        List<String> latestA =
                TenantContext.callWithTenant(TENANT_A, () -> skillMetadataDAO.list(owner, false));
        List<String> allB =
                TenantContext.callWithTenant(TENANT_B, () -> skillMetadataDAO.list(owner, true));

        assertEquals(2, allA.size());
        assertEquals(1, latestA.size());
        assertEquals(1, allB.size());
    }

    // ------------------------------------------------------------------
    // Skill package isolation
    // ------------------------------------------------------------------

    @Test
    public void skillPackageIsolation() {
        String handle = "pkg_iso_" + System.nanoTime();
        byte[] dataA = "tenant-a-bytes".getBytes();
        byte[] dataB = "tenant-b-bytes".getBytes();

        TenantContext.runWithTenant(TENANT_A, () -> skillPackageDAO.put(handle, dataA));
        TenantContext.runWithTenant(TENANT_B, () -> skillPackageDAO.put(handle, dataB));

        byte[] gotA = TenantContext.callWithTenant(TENANT_A, () -> skillPackageDAO.get(handle));
        byte[] gotB = TenantContext.callWithTenant(TENANT_B, () -> skillPackageDAO.get(handle));

        assertArrayEquals(dataA, gotA);
        assertArrayEquals(dataB, gotB);

        // Delete in A; B unaffected.
        TenantContext.runWithTenant(TENANT_A, () -> skillPackageDAO.delete(handle));
        boolean existsB =
                TenantContext.callWithTenant(TENANT_B, () -> skillPackageDAO.exists(handle));
        assertTrue(existsB);
    }

    // ------------------------------------------------------------------
    // Default-tenant fallback
    // ------------------------------------------------------------------

    @Test
    public void unsetTenantDefaultsToDefaultTenant() {
        String workflowId = "default-wf-" + System.nanoTime();

        // No TenantContext set → should resolve to "default".
        executionDAO.createWorkflow(buildWorkflow(workflowId, "default_def"));

        TenantContext.unset();
        WorkflowModel wf = executionDAO.getWorkflow(workflowId, false);
        assertNotNull(wf);
        assertEquals(workflowId, wf.getWorkflowId());
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static void assertArrayEquals(byte[] expected, byte[] actual) {
        assertEquals(expected.length, actual.length);
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], actual[i]);
        }
    }

    private WorkflowModel buildWorkflow(String workflowId, String defName) {
        WorkflowDef def = new WorkflowDef();
        def.setName(defName);
        def.setVersion(1);
        def.setSchemaVersion(2);

        WorkflowModel wf = new WorkflowModel();
        wf.setWorkflowDefinition(def);
        wf.setWorkflowId(workflowId);
        wf.setCorrelationId("corr-" + workflowId);
        wf.setStatus(WorkflowModel.Status.RUNNING);
        wf.setCreateTime(System.currentTimeMillis());
        return wf;
    }

    private TaskModel buildTask(String taskId, String workflowId, String refName) {
        TaskModel task = new TaskModel();
        task.setTaskId(taskId);
        task.setWorkflowInstanceId(workflowId);
        task.setReferenceTaskName(refName);
        task.setTaskDefName(refName);
        task.setSeq(1);
        task.setRetryCount(0);
        task.setStatus(TaskModel.Status.SCHEDULED);
        task.setScheduledTime(1L);
        return task;
    }

    private TaskModel buildTaskWithStatus(
            String taskId, String workflowId, String refName, TaskModel.Status status) {
        TaskModel task = buildTask(taskId, workflowId, refName);
        task.setStatus(status);
        return task;
    }

    private EventExecution buildEventExecution(
            String handler, String event, String messageId, String executionId) {
        EventExecution ee = new EventExecution();
        ee.setName(handler);
        ee.setEvent(event);
        ee.setMessageId(messageId);
        ee.setId(executionId);
        ee.setCreated(System.currentTimeMillis());
        ee.setStatus(EventExecution.Status.COMPLETED);
        return ee;
    }
}
