package com.example.fitnessclub.web;

import java.net.URI;
import java.util.Set;
import java.util.UUID;

import com.example.fitnessclub.service.MemberService;
import com.example.fitnessclub.web.dto.MemberRequestDto;
import com.example.fitnessclub.web.dto.MemberResponseDto;
import com.example.fitnessclub.web.dto.PageResponseDto;
import com.example.fitnessclub.web.mapper.MemberMapper;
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
@RequestMapping(MemberController.BASE_PATH)
@RequiredArgsConstructor
public class MemberController {

    public static final String BASE_PATH = "/api/members";
    private static final String ID_PATH = "/{id}";
    private static final String SORT_QUERY_PARAMETER = "sort";
    private static final Set<String> SORTABLE_PROPERTIES = Set.of("id", "fullName", "email", "phone");

    private final MemberService memberService;
    private final MemberMapper memberMapper;
    private final PageableMapper pageableMapper;

    @PostMapping
    public ResponseEntity<MemberResponseDto> create(@Valid @RequestBody MemberRequestDto request) {
        MemberResponseDto response = memberMapper.toResponse(
                memberService.create(request.fullName(), request.email(), request.phone())
        );
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path(ID_PATH)
                .buildAndExpand(response.id())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping(ID_PATH)
    public MemberResponseDto get(@PathVariable("id") UUID id) {
        return memberMapper.toResponse(memberService.get(id));
    }

    @GetMapping
    public PageResponseDto<MemberResponseDto> list(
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
        return memberMapper.toPageResponse(memberService.list(pageable));
    }

    @PutMapping(ID_PATH)
    public MemberResponseDto update(
            @PathVariable("id") UUID id,
            @Valid @RequestBody MemberRequestDto request
    ) {
        return memberMapper.toResponse(
                memberService.update(id, request.fullName(), request.email(), request.phone())
        );
    }

    @DeleteMapping(ID_PATH)
    public ResponseEntity<Void> delete(@PathVariable("id") UUID id) {
        memberService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
