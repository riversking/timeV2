package com.rivers.batch.task;

import com.rivers.batch.annotation.TaskLog;
import com.rivers.core.client.DynamicServiceClient;
import com.rivers.core.entity.JobParamReq;
import com.rivers.core.exception.BusinessException;
import com.rivers.core.util.JsonUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NullMarked;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeoutException;

@Component
@Slf4j
@TaskLog
public class BusinessTasklet implements Tasklet {

    private static final Duration DISPATCH_TIMEOUT = Duration.ofSeconds(60);

    private static final Duration BLOCK_TIMEOUT = Duration.ofSeconds(90);

    @Value("${spring.application.name:batch-server}")
    private String applicationName;

    private final DynamicServiceClient dynamicServiceClient;

    public BusinessTasklet(DynamicServiceClient dynamicServiceClient) {
        this.dynamicServiceClient = dynamicServiceClient;
    }


    @Override
    @NullMarked
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        JobParameters jobParameters = contribution.getStepExecution().getJobParameters();
        log.info("Job parameters: {}", jobParameters);
        String taskName = jobParameters.getString("taskName");
        String serverName = jobParameters.getString("serverName");
        log.info("Executing business task for job: {}", taskName);
        log.info("Executing business task for service: {}", serverName);
        Map<String, Object> parameters = new HashMap<>(chunkContext.getStepContext().getJobParameters());
        // 执行端完成后按此 ID 回传真实结果
        Object executionId = contribution.getStepExecution().getExecutionContext().get("executionId");
        if (executionId != null) {
            parameters.put("executionId", executionId.toString());
        }
        // 执行端按注册名回调本服务，避免环境间服务名差异
        parameters.put("callbackService", applicationName);
        JobParamReq jobParamReq = new JobParamReq();
        jobParamReq.setTaskName(taskName);
        jobParamReq.setParams(parameters);
        String res;
        try {
            res = dynamicServiceClient.post(serverName, "/job/execute", jobParamReq, String.class)
                    .timeout(DISPATCH_TIMEOUT)
                    .onErrorMap(TimeoutException.class, e -> new BusinessException(
                            "任务分发超时(" + DISPATCH_TIMEOUT.toSeconds() + "s): "
                                    + taskName + " -> " + serverName, e))
                    .block(BLOCK_TIMEOUT);
        } catch (IllegalStateException e) {
            log.error("任务分发等待超时: task={}, server={}", taskName, serverName);
            throw new BusinessException("任务分发等待超时(" + BLOCK_TIMEOUT.toSeconds() + "s): "
                    + taskName + " -> " + serverName, e);
        }
        log.info("Result: {}", res);
        if (StringUtils.isBlank(res)) {
            throw new BusinessException("Result is null");
        }
        JsonNode resultJson = JsonUtils.readTree(res);
        Integer code = JsonUtils.intOrNull(resultJson, "code");
        if (code == null || code != 200) {
            throw new BusinessException("Result is error");
        }
        ExecutionContext executionContext = contribution.getStepExecution().getExecutionContext();
        executionContext.put("jobParameters", jobParameters);
        log.info("Execution context: {}", executionContext);
        return RepeatStatus.FINISHED;
    }
}
