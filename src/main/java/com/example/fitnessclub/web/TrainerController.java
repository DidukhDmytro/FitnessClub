package com.example.fitnessclub.web;

import java.net.URI;
import java.util.Set;
import java.util.UUID;

import com.example.fitnessclub.service.TrainerService;
import com.example.fitnessclub.web.dto.PageResponseDto;
import com.example.fitnessclub.web.dto.TrainerRequestDto;
import com.example.fitnessclub.web.dto.TrainerResponseDto;
import com.example.fitnessclub.web.mapper.PageableMapper;
import com.example.fitnessclub.web.mapper.TrainerMapper;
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
@RequestMapping(TrainerController.BASE_PATH)
@RequiredArgsConstructor
public class TrainerController {

    public static final String BASE_PATH = "/api/trainers";
    private static final String ID_PATH = "/{id}";
    private static final String SORT_QUERY_PARAMETER = "sort";
    private static final Set<String> SORTABLE_PROPERTIES = Set.of("id", "fullName", "email", "specialization");

    private final TrainerService trainerService;
    private final TrainerMapper trainerMapper;
    private final PageableMapper pageableMapper;

    @PostMapping
    public ResponseEntity<TrainerResponseDto> create(@Valid @RequestBody TrainerRequestDto request) {
        TrainerResponseDto response = trainerMapper.toResponse(
                trainerService.create(request.fullName(), request.email(), request.specialization())
        );
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path(ID_PATH)
                .buildAndExpand(response.id())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping(ID_PATH)
    public TrainerResponseDto get(@PathVariable("id") UUID id) {
        return trainerMapper.toResponse(trainerService.get(id));
    }

    @GetMapping
    public PageResponseDto<TrainerResponseDto> list(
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
        return trainerMapper.toPageResponse(trainerService.list(pageable));
    }

    @PutMapping(ID_PATH)
    public TrainerResponseDto update(
            @PathVariable("id") UUID id,
            @Valid @RequestBody TrainerRequestDto request
    ) {
        return trainerMapper.toResponse(
                trainerService.update(id, request.fullName(), request.email(), request.specialization())
        );
    }

    @DeleteMapping(ID_PATH)
    public ResponseEntity<Void> delete(@PathVariable("id") UUID id) {
        trainerService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
