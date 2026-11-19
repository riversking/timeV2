package com.rivers.batch.aspect;

import com.rivers.batch.entity.TaskExecuteLog;
import com.rivers.batch.service.TaskLogSaveService;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.jspecify.annotations.Nullable;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.client.loadbalancer.*;
import org.springframework.cloud.commons.util.InetUtils;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 任务日志：分发前落 RUNNING（带 executionId），分发失败立即置 FAILED；
 * 分发成功仅代表任务已接收，最终 SUCCESS/FAILED 由执行端完成后回调更新。
 */
@Slf4j
@Aspect
@Component
public class TaskLogAspect {

    private static final int MAX_ERROR_MSG_LEN = 2000;

    private static final String EXECUTION_ID_KEY = "executionId";

    private final DiscoveryClient discoveryClient;
    private final LoadBalancerClient loadBalancerClient;
    private final TaskLogSaveService taskLogSaveService;
    private final String localIp;

    public TaskLogAspect(DiscoveryClient discoveryClient, LoadBalancerClient loadBalancerClient,
                         TaskLogSaveService taskLogSaveService,
                         InetUtils inetUtils) {
        this.discoveryClient = discoveryClient;
        this.loadBalancerClient = loadBalancerClient;
        this.taskLogSaveService = taskLogSaveService;
        this.localIp = inetUtils.findFirstNonLoopbackHostInfo().getIpAddress();
    }

    @Around("@annotation(com.rivers.batch.annotation.TaskLog) "
            + "|| @within(com.rivers.batch.annotation.TaskLog)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        var startTime = System.currentTimeMillis();
        var chunkContext = findChunkContext(joinPoint);
        var snapshot = snapshotOf(chunkContext);
        var targetIp = resolveTargetIpSync(snapshot.serverName);

        String executionId = UUID.randomUUID().toString().replace("-", "");
        if (chunkContext != null) {
            chunkContext.getStepContext().getStepExecution().getExecutionContext()
                    .put(EXECUTION_ID_KEY, executionId);
        }
        try {
            taskLogSaveService.saveSync(buildEntity(snapshot, targetIp, executionId, "RUNNING"));
        } catch (Exception e) {
            // 日志落库失败不阻断任务分发，但需暴露出来
            log.error("Failed to save task execution log before dispatch: task={}", snapshot.taskName, e);
        }

        try {
            return joinPoint.proceed();
        } catch (Throwable e) {
            try {
                taskLogSaveService.updateResult(executionId, false, truncate(e.getMessage()),
                        System.currentTimeMillis() - startTime);
            } catch (Exception updateError) {
                log.error("Failed to mark task log FAILED: executionId={}", executionId, updateError);
            }
            throw e;
        }
    }

    private static @Nullable ChunkContext findChunkContext(ProceedingJoinPoint joinPoint) {
        for (var arg : joinPoint.getArgs()) {
            if (arg instanceof ChunkContext chunkContext) {
                return chunkContext;
            }
        }
        return null;
    }

    private static JobSnapshot snapshotOf(@Nullable ChunkContext chunkContext) {
        if (chunkContext == null) {
            return JobSnapshot.EMPTY;
        }
        var params = chunkContext.getStepContext().getJobParameters();
        return new JobSnapshot(
                (String) params.get("jobName"),
                (String) params.get("taskName"),
                (String) params.get("serverName"),
                (String) params.get("trigger"));
    }

    private TaskExecuteLog buildEntity(JobSnapshot snapshot, String targetIp,
                                       String executionId, String status) {
        var entity = new TaskExecuteLog();
        entity.setExecutionId(executionId);
        entity.setJobName(snapshot.jobName);
        entity.setTaskName(snapshot.taskName);
        entity.setServerName(snapshot.serverName);
        entity.setExecutorIp(localIp);
        entity.setTargetIp(targetIp);
        entity.setExecuteTime(0L);
        entity.setStatus(status);
        entity.setTriggerType(snapshot.triggerType);
        return entity;
    }

    /**
     * 同步解析目标 IP——与 lb:// 走同一负载均衡器，全程在调用线程
     */
    private String resolveTargetIpSync(String serverName) {
        if (serverName == null || serverName.isBlank()) {
            return "";
        }
        // 主路径：LoadBalancerClient 同步选择（底层复用 lb:// 的 ReactorLoadBalancer）
        try {
            var instance = loadBalancerClient.choose(serverName);
            return resolveToIp(instance.getHost());
        } catch (Exception e) {
            log.warn("LoadBalancer failed for [{}], fallback", serverName, e);
        }
        // 降级：DiscoveryClient 全量列表
        var instances = discoveryClient.getInstances(serverName);
        if (instances.isEmpty()) {
            return "";
        }
        return instances.stream()
                .map(ServiceInstance::getHost)
                .distinct()
                .map(TaskLogAspect::resolveToIp)
                .collect(Collectors.joining(","));
    }

    private static String resolveToIp(String host) {
        try {
            return InetAddress.getByName(host).getHostAddress();
        } catch (UnknownHostException _) {
            return host;
        }
    }

    private static String truncate(String str) {
        if (str == null) {
            return null;
        }
        return str.length() <= MAX_ERROR_MSG_LEN
                ? str : str.substring(0, MAX_ERROR_MSG_LEN);
    }

    private record JobSnapshot(String jobName, String taskName, String serverName, String triggerType) {
        static final JobSnapshot EMPTY = new JobSnapshot(null, null, null, null);
    }
}