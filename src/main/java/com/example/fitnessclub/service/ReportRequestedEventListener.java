package com.example.fitnessclub.service;

import com.example.fitnessclub.exception.ServiceMessages;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
@Slf4j
public class ReportRequestedEventListener {

    private final ReportWorker reportWorker;
    private final ReportTaskService reportTaskService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReportRequested(ReportRequestedEvent event) {
        try {
            reportWorker.process(event);
        } catch (TaskRejectedException exception) {
            log.warn(ServiceMessages.REPORT_EXECUTOR_REJECTED_LOG.formatted(event.taskId()), exception);
            reportTaskService.markFailedBeforeStart(event.taskId());
        }
    }
}
