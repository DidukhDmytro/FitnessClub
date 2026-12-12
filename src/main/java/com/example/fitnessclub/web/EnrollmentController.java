package com.example.fitnessclub.web;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import com.example.fitnessclub.service.EnrollmentService;
import com.example.fitnessclub.web.dto.EnrollmentRequestDto;
import com.example.fitnessclub.web.dto.EnrollmentResponseDto;
import com.example.fitnessclub.web.mapper.EnrollmentMapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(EnrollmentController.BASE_PATH)
@RequiredArgsConstructor
public class EnrollmentController {

    public static final String BASE_PATH = "/api/sessions/{sessionId}/enrollments";
    private static final String MEMBER_ID_PATH = "/{memberId}";

    private final EnrollmentService enrollmentService;
    private final EnrollmentMapper enrollmentMapper;

    @PostMapping
    public ResponseEntity<EnrollmentResponseDto> enroll(
            @PathVariable("sessionId") UUID sessionId,
            @Valid @RequestBody EnrollmentRequestDto request
    ) {
        EnrollmentResponseDto response = enrollmentMapper.toResponse(
                enrollmentService.enroll(sessionId, request.memberId())
        );
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path(MEMBER_ID_PATH)
                .buildAndExpand(request.memberId())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    public List<EnrollmentResponseDto> list(@PathVariable("sessionId") UUID sessionId) {
        return enrollmentService.list(sessionId).stream()
                .map(enrollmentMapper::toResponse)
                .toList();
    }

    @DeleteMapping(MEMBER_ID_PATH)
    public ResponseEntity<Void> unenroll(
            @PathVariable("sessionId") UUID sessionId,
            @PathVariable("memberId") UUID memberId
    ) {
        enrollmentService.unenroll(sessionId, memberId);
        return ResponseEntity.noContent().build();
    }
}
