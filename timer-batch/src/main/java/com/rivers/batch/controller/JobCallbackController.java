package com.rivers.batch.controller;

import com.rivers.batch.service.TaskLogSaveService;
import com.rivers.core.vo.ResultVO;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 批任务执行结果回调：执行端异步完成后回传真实结果，更新 task_execute_log。
 * 仅内网可达（timer-batch 未映射宿主机端口），由各业务服务通过服务发现调用。
 */
@Slf4j
@RestController
@RequestMapping("job")
public class JobCallbackController {

    private final TaskLogSaveService taskLogSaveService;

    public JobCallbackController(TaskLogSaveService taskLogSaveService) {
        this.taskLogSaveService = taskLogSaveService;
    }

    @PostMapping("callback")
    public ResultVO<Void> callback(@RequestBody JobCallbackReq req) {
        if (StringUtils.isBlank(req.executionId())) {
            return ResultVO.fail("缺少执行ID");
        }
        log.info("收到任务执行结果: executionId={}, success={}, executeTime={}ms",
                req.executionId(), req.success(), req.executeTime());
        taskLogSaveService.updateResult(req.executionId(), req.success(), req.errorMsg(), req.executeTime());
        return ResultVO.ok();
    }

    public record JobCallbackReq(String executionId, boolean success, String errorMsg, long executeTime) {
    }
}