package com.rivers.nba.job;

import com.rivers.core.exception.BusinessException;
import com.rivers.core.vo.ResultVO;

import java.util.Objects;

/**
 * 定时任务结果裁决：服务层以 ResultVO.fail 表达失败时不抛异常，
 * handler 必须显式转成异常，否则异步执行会被记为成功。
 */
final class JobResults {

    private JobResults() {
    }

    static <T> void requireOk(ResultVO<T> result, String task) {
        if (result == null) {
            throw new BusinessException(task + "：执行结果为空");
        }
        if (!Objects.equals(200, result.getCode())) {
            throw new BusinessException(task + "：" + result.getMessage());
        }
    }
}