package com.rivers.approval.repository;

import com.rivers.approval.record.ReviewTaskVO;

import com.rivers.approval.record.ReviewPageReq;

import lombok.extern.slf4j.Slf4j;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * <p>
 * 审核中心任务查询（flow_task + flow_instance）
 * </p>
 *
 * @author rivers
 * @since 2026-11-17
 */
@Repository
@Slf4j
public class ReviewTaskRepository {

    private static final String PAGE_SQL = """
            SELECT t.task_no, t.instance_id, t.status, t.assignee, t.create_time,
                   i.title, i.business_key, i.variables
            FROM flow_task t
            JOIN flow_instance i ON t.instance_id = i.id
            WHERE t.is_deleted = 0 AND i.is_deleted = 0
              AND t.status IN ('PENDING', 'CLAIMED')
              AND i.status = 'RUNNING'
              AND i.definition_key = :definitionKey
              AND (:assignee = '' OR t.assignee = :assignee)
              AND (:keyword = '' OR i.title LIKE CONCAT('%', :keyword, '%')
                   OR i.business_key LIKE CONCAT('%', :keyword, '%'))
              AND (:riskLevel = '' OR JSON_UNQUOTE(JSON_EXTRACT(i.variables, '$.riskLevel')) = :riskLevel)
            ORDER BY t.create_time DESC, t.id DESC
            LIMIT :limit OFFSET :offset
            """;

    private static final String COUNT_SQL = """
            SELECT COUNT(*)
            FROM flow_task t
            JOIN flow_instance i ON t.instance_id = i.id
            WHERE t.is_deleted = 0 AND i.is_deleted = 0
              AND t.status IN ('PENDING', 'CLAIMED')
              AND i.status = 'RUNNING'
              AND i.definition_key = :definitionKey
              AND (:assignee = '' OR t.assignee = :assignee)
              AND (:keyword = '' OR i.title LIKE CONCAT('%', :keyword, '%')
                   OR i.business_key LIKE CONCAT('%', :keyword, '%'))
              AND (:riskLevel = '' OR JSON_UNQUOTE(JSON_EXTRACT(i.variables, '$.riskLevel')) = :riskLevel)
            """;

    private static final String ALLOWED_SQL = """
            SELECT t.task_no
            FROM flow_task t
            JOIN flow_instance i ON t.instance_id = i.id
            WHERE t.is_deleted = 0 AND i.is_deleted = 0
              AND t.task_no IN (:taskNos)
              AND i.definition_key = :definitionKey
            """;

    private final DatabaseClient databaseClient;

    public ReviewTaskRepository(DatabaseClient databaseClient) {
        this.databaseClient = databaseClient;
    }

    public record ReviewTaskQuery(String definitionKey, String assignee, String keyword,
                                  String riskLevel, int limit, long offset) {
    }

    public Flux<ReviewTaskRow> page(ReviewTaskQuery query) {
        return databaseClient.sql(PAGE_SQL)
                .bind("definitionKey", query.definitionKey())
                .bind("assignee", query.assignee())
                .bind("keyword", query.keyword())
                .bind("riskLevel", query.riskLevel())
                .bind("limit", query.limit())
                .bind("offset", query.offset())
                .map((row, meta) -> new ReviewTaskRow(
                        row.get("task_no", String.class),
                        row.get("instance_id", Long.class),
                        row.get("status", String.class),
                        row.get("assignee", String.class),
                        row.get("create_time", LocalDateTime.class),
                        row.get("title", String.class),
                        row.get("business_key", String.class),
                        row.get("variables", String.class)))
                .all();
    }

    public Mono<Long> count(String definitionKey, String assignee, String keyword, String riskLevel) {
        return databaseClient.sql(COUNT_SQL)
                .bind("definitionKey", definitionKey)
                .bind("assignee", assignee)
                .bind("keyword", keyword)
                .bind("riskLevel", riskLevel)
                .map((row, meta) -> row.get(0, Long.class))
                .one();
    }

    /** 批量操作前的流程归属校验，防止越权审批其他业务 */
    public Flux<String> filterAllowed(Collection<String> taskNos, String definitionKey) {
        if (taskNos.isEmpty()) {
            return Flux.empty();
        }
        List<String> taskNoList = List.copyOf(taskNos);
        String placeholders = java.util.stream.IntStream.range(0, taskNoList.size())
                .mapToObj(index -> ":taskNo" + index)
                .collect(java.util.stream.Collectors.joining(","));
        var spec = databaseClient.sql(ALLOWED_SQL.replace(":taskNos", placeholders))
                .bind("definitionKey", definitionKey);
        for (int i = 0; i < taskNoList.size(); i++) {
            spec = spec.bind("taskNo" + i, taskNoList.get(i));
        }
        return spec.map((row, meta) -> row.get("task_no", String.class)).all();
    }

    public record ReviewTaskRow(String taskNo, Long instanceId, String status, String assignee,
                                LocalDateTime createTime, String title, String businessKey,
                                String variables) {
    }
}