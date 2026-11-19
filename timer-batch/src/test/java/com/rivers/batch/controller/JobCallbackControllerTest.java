package com.rivers.batch.controller;

import com.rivers.batch.service.TaskLogSaveService;
import com.rivers.core.vo.ResultVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class JobCallbackControllerTest {

    @Mock
    private TaskLogSaveService taskLogSaveService;

    @Test
    void callbackUpdatesResult() {
        JobCallbackController controller = new JobCallbackController(taskLogSaveService);

        ResultVO<Void> result = controller.callback(
                new JobCallbackController.JobCallbackReq("exec-1", false, "boom", 1234));

        assertEquals(200, result.getCode());
        verify(taskLogSaveService).updateResult("exec-1", false, "boom", 1234);
    }

    @Test
    void blankExecutionIdIsRejected() {
        JobCallbackController controller = new JobCallbackController(taskLogSaveService);

        ResultVO<Void> result = controller.callback(
                new JobCallbackController.JobCallbackReq(" ", true, null, 0));

        assertEquals(500, result.getCode());
        verify(taskLogSaveService, never()).updateResult(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyBoolean(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyLong());
    }
}