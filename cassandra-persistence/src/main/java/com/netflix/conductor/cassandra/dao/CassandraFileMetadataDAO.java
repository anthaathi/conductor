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

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.conductoross.conductor.dao.FileMetadataDAO;
import org.conductoross.conductor.model.FileModel;
import org.conductoross.conductor.model.file.FileUploadStatus;

import com.netflix.conductor.cassandra.config.CassandraProperties;

import com.datastax.driver.core.*;
import com.fasterxml.jackson.databind.ObjectMapper;

import static com.netflix.conductor.cassandra.util.Constants.FILE_ID_KEY;
import static com.netflix.conductor.cassandra.util.Constants.FILE_JSON_KEY;
import static com.netflix.conductor.cassandra.util.Constants.TABLE_FILE_METADATA;
import static com.netflix.conductor.cassandra.util.Constants.TASK_ID_KEY;
import static com.netflix.conductor.cassandra.util.Constants.TENANT_ID_KEY;
import static com.netflix.conductor.cassandra.util.Constants.WORKFLOW_ID_KEY;

import static org.conductoross.conductor.core.tenant.TenantContext.getTenantId;

public class CassandraFileMetadataDAO extends CassandraBaseDAO implements FileMetadataDAO {

    private final PreparedStatement insertStmt;
    private final PreparedStatement selectByIdStmt;
    private final PreparedStatement selectByWorkflowStmt;
    private final PreparedStatement selectByTaskStmt;

    private final Session session;
    private final ConsistencyLevel readConsistency;
    private final ConsistencyLevel writeConsistency;

    public CassandraFileMetadataDAO(
            Session session, ObjectMapper objectMapper, CassandraProperties properties) {
        super(session, objectMapper, properties);
        this.session = session;
        this.readConsistency = properties.getReadConsistencyLevel();
        this.writeConsistency = properties.getWriteConsistencyLevel();

        String table = properties.getKeyspace() + "." + TABLE_FILE_METADATA;
        // tenant_id is the first partition-key column; every statement binds it from TenantContext.
        insertStmt =
                session.prepare(
                                "INSERT INTO "
                                        + table
                                        + " ("
                                        + TENANT_ID_KEY
                                        + ", "
                                        + FILE_ID_KEY
                                        + ", "
                                        + FILE_JSON_KEY
                                        + ", "
                                        + WORKFLOW_ID_KEY
                                        + ", "
                                        + TASK_ID_KEY
                                        + ") VALUES (?, ?, ?, ?, ?)")
                        .setConsistencyLevel(writeConsistency);

        selectByIdStmt =
                session.prepare(
                                "SELECT "
                                        + FILE_JSON_KEY
                                        + " FROM "
                                        + table
                                        + " WHERE "
                                        + TENANT_ID_KEY
                                        + " = ? AND "
                                        + FILE_ID_KEY
                                        + " = ?")
                        .setConsistencyLevel(readConsistency);

        // workflow_id / task_id are non-key columns; ALLOW FILTERING keeps these lookups
        // tenant-scoped. File metadata counts are small, so the filtered scan is acceptable.
        selectByWorkflowStmt =
                session.prepare(
                                "SELECT "
                                        + FILE_JSON_KEY
                                        + " FROM "
                                        + table
                                        + " WHERE "
                                        + TENANT_ID_KEY
                                        + " = ? AND "
                                        + WORKFLOW_ID_KEY
                                        + " = ? ALLOW FILTERING")
                        .setConsistencyLevel(readConsistency);

        selectByTaskStmt =
                session.prepare(
                                "SELECT "
                                        + FILE_JSON_KEY
                                        + " FROM "
                                        + table
                                        + " WHERE "
                                        + TENANT_ID_KEY
                                        + " = ? AND "
                                        + TASK_ID_KEY
                                        + " = ? ALLOW FILTERING")
                        .setConsistencyLevel(readConsistency);
    }

    @Override
    public void createFileMetadata(FileModel fileModel) {
        session.execute(
                insertStmt.bind(
                        getTenantId(),
                        fileModel.getFileId(),
                        toJson(fileModel),
                        fileModel.getWorkflowId(),
                        fileModel.getTaskId()));
    }

    @Override
    public FileModel getFileMetadata(String fileId) {
        ResultSet rs = session.execute(selectByIdStmt.bind(getTenantId(), fileId));
        Row row = rs.one();
        if (row == null) return null;
        return readValue(row.getString(FILE_JSON_KEY), FileModel.class);
    }

    @Override
    public void updateUploadStatus(String fileId, FileUploadStatus status) {
        FileModel model = getFileMetadata(fileId);
        if (model == null) {
            return;
        }
        model.setUploadStatus(status);
        model.setUpdatedAt(Instant.now());
        session.execute(
                insertStmt.bind(
                        getTenantId(),
                        fileId,
                        toJson(model),
                        model.getWorkflowId(),
                        model.getTaskId()));
    }

    @Override
    public void updateUploadComplete(
            String fileId, FileUploadStatus status, String contentHash, long contentSize) {
        FileModel model = getFileMetadata(fileId);
        if (model == null) {
            return;
        }
        model.setUploadStatus(status);
        model.setStorageContentHash(contentHash);
        model.setStorageContentSize(contentSize);
        model.setUpdatedAt(Instant.now());
        session.execute(
                insertStmt.bind(
                        getTenantId(),
                        fileId,
                        toJson(model),
                        model.getWorkflowId(),
                        model.getTaskId()));
    }

    @Override
    public List<FileModel> getFilesByWorkflowId(String workflowId) {
        ResultSet rs = session.execute(selectByWorkflowStmt.bind(getTenantId(), workflowId));
        return toFileModelList(rs);
    }

    @Override
    public List<FileModel> getFilesByTaskId(String taskId) {
        ResultSet rs = session.execute(selectByTaskStmt.bind(getTenantId(), taskId));
        return toFileModelList(rs);
    }

    private List<FileModel> toFileModelList(ResultSet rs) {
        List<FileModel> list = new ArrayList<>();
        for (Row row : rs) {
            list.add(readValue(row.getString(FILE_JSON_KEY), FileModel.class));
        }
        return list;
    }
}
