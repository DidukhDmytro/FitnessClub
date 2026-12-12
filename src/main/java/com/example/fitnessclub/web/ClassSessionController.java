package com.example.fitnessclub.web;

import java.net.URI;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import com.example.fitnessclub.domain.enumerate.SessionStatus;
import com.example.fitnessclub.service.ClassSessionService;
import com.example.fitnessclub.web.dto.ClassSessionCreateRequestDto;
import com.example.fitnessclub.web.dto.ClassSessionResponseDto;
import com.example.fitnessclub.web.dto.ClassSessionUpdateRequestDto;
import com.example.fitnessclub.web.dto.PageResponseDto;
import com.example.fitnessclub.web.mapper.ClassSessionMapper;
import com.example.fitnessclub.web.mapper.PageableMapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ClassSessionController.BASE_PATH)
@RequiredArgsConstructor
public class ClassSessionController {

    public static final String BASE_PATH = "/api/sessions";
    private static final String ID_PATH = "/{id}";
    private static final String COMPLETE_PATH = "/{id}/complete";
    private static final String CANCEL_PATH = "/{id}/cancel";
    private static final String SORT_QUERY_PARAMETER = "sort";
    private static final Set<String> SORTABLE_PROPERTIES = Set.of(
            "id", "name", "trainer.fullName", "startTime", "endTime", "durationMinutes", "capacity", "status"
    );

    private final ClassSessionService classSessionService;
    private final ClassSessionMapper classSessionMapper;
    private final PageableMapper pageableMapper;

    @PostMapping
    public ResponseEntity<ClassSessionResponseDto> create(
            @Valid @RequestBody ClassSessionCreateRequestDto request
    ) {
        ClassSessionResponseDto response = classSessionMapper.toResponse(
                classSessionService.create(
                        request.name(),
                        request.trainerId(),
                        request.startTime(),
                        request.durationMinutes(),
                        request.capacity()
                )
        );
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path(ID_PATH)
                .buildAndExpand(response.id())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping(ID_PATH)
    public ClassSessionResponseDto get(@PathVariable("id") UUID id) {
        return classSessionMapper.toResponse(classSessionService.get(id));
    }

    @GetMapping
    public PageResponseDto<ClassSessionResponseDto> list(
            @RequestParam(name = "trainerId", required = false) UUID trainerId,
            @RequestParam(name = "date", required = false) LocalDate date,
            @RequestParam(name = "status", required = false) SessionStatus status,
            @RequestParam(name = "page", defaultValue = PageableMapper.DEFAULT_PAGE_PARAMETER) int page,
            @RequestParam(name = "size", defaultValue = PageableMapper.DEFAULT_SIZE_PARAMETER) int size,
            @RequestParam MultiValueMap<String, String> queryParameters
    ) {
        Pageable pageable = pageableMapper.toPageable(
                page,
                size,
                queryParameters.get(SORT_QUERY_PARAMETER),
                SORTABLE_PROPERTIES
        );
        return classSessionMapper.toPageResponse(classSessionService.list(trainerId, date, status, pageable));
    }

    @PutMapping(ID_PATH)
    public ClassSessionResponseDto update(
            @PathVariable("id") UUID id,
            @Valid @RequestBody ClassSessionUpdateRequestDto request
    ) {
        return classSessionMapper.toResponse(
                classSessionService.update(
                        id,
                        request.name(),
                        request.trainerId(),
                        request.startTime(),
                        request.durationMinutes(),
                        request.capacity()
                )
        );
    }

    @DeleteMapping(ID_PATH)
    public ResponseEntity<Void> delete(@PathVariable("id") UUID id) {
        classSessionService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(COMPLETE_PATH)
    public ClassSessionResponseDto complete(@PathVariable("id") UUID id) {
        return classSessionMapper.toResponse(classSessionService.complete(id));
    }

    @PostMapping(CANCEL_PATH)
    public ClassSessionResponseDto cancel(@PathVariable("id") UUID id) {
        return classSessionMapper.toResponse(classSessionService.cancel(id));
    }
}
