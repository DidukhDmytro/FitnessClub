package com.example.fitnessclub.service;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.TaskRejectedException;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
class ReportRequestedEventListenerTest {

    private static final UUID TASK_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final ReportRequestedEvent EVENT = new ReportRequestedEvent(TASK_ID);

    @Mock
    private ReportWorker reportWorker;
    @Mock
    private ReportTaskService reportTaskService;

    @Test
    void marksTaskFailedWhenWorkerSubmissionIsRejected() {
        // Given
        ReportRequestedEventListener listener = new ReportRequestedEventListener(reportWorker, reportTaskService);
        doThrow(new TaskRejectedException("executor saturated")).when(reportWorker).process(EVENT);

        listener.onReportRequested(EVENT);

        // When
        // Then
        verify(reportWorker).process(EVENT);
        verify(reportTaskService).markFailedBeforeStart(TASK_ID);
        verifyNoMoreInteractions(reportWorker, reportTaskService);
    }

    @Test
    void dispatchesEventToWorker() {
        // Given
        ReportRequestedEventListener listener = new ReportRequestedEventListener(reportWorker, reportTaskService);

        listener.onReportRequested(EVENT);

        // When
        // Then
        verify(reportWorker).process(EVENT);
        verifyNoMoreInteractions(reportWorker, reportTaskService);
    }
}