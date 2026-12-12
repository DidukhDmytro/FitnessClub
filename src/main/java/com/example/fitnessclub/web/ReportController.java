package com.example.fitnessclub.web;

import java.net.URI;
import java.util.UUID;

import com.example.fitnessclub.service.ReportTaskService;
import com.example.fitnessclub.web.dto.ReportTaskAcceptedResponseDto;
import com.example.fitnessclub.web.dto.ReportTaskResponseDto;
import com.example.fitnessclub.web.dto.TrainerWorkloadRequestDto;
import com.example.fitnessclub.web.mapper.ReportMapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ReportController.BASE_PATH)
@RequiredArgsConstructor
public class ReportController {

    public static final String BASE_PATH = "/api/reports";
    private static final String TRAINER_WORKLOAD_PATH = "/trainer-workload";
    private static final String REPORT_ID_PATH = "/{id}";

    private final ReportTaskService reportTaskService;
    private final ReportMapper reportMapper;

    @PostMapping(TRAINER_WORKLOAD_PATH)
    public ResponseEntity<ReportTaskAcceptedResponseDto> requestTrainerWorkload(
            @Valid @RequestBody TrainerWorkloadRequestDto request
    ) {
        ReportTaskAcceptedResponseDto response = reportMapper.toAcceptedResponse(
                reportTaskService.requestTrainerWorkload(request.from(), request.to())
        );
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(BASE_PATH)
                .path(REPORT_ID_PATH)
                .buildAndExpand(response.id())
                .toUri();
        return ResponseEntity.accepted()
                .location(location)
                .body(response);
    }

    @GetMapping(REPORT_ID_PATH)
    public ReportTaskResponseDto get(@PathVariable("id") UUID id) {
        return reportMapper.toResponse(reportTaskService.get(id));
    }
}
