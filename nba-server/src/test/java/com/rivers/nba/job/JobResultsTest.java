package com.rivers.nba.job;

import com.rivers.core.task.JobResults;

import com.rivers.core.exception.BusinessException;
import com.rivers.core.vo.ResultVO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JobResultsTest {

    @Test
    void okResultPasses() {
        assertDoesNotThrow(() -> JobResults.requireOk(ResultVO.ok(), "同步"));
    }

    @Test
    void failResultBecomesException() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> JobResults.requireOk(ResultVO.fail("上游不可用"), "同步"));
        org.junit.jupiter.api.Assertions.assertTrue(e.getMessage().contains("上游不可用"));
    }

    @Test
    void nullResultBecomesException() {
        assertThrows(BusinessException.class, () -> JobResults.requireOk(null, "同步"));
    }
}