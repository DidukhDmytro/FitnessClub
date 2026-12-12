package com.example.fitnessclub.web.mapper;

import com.example.fitnessclub.domain.ClassSession;
import com.example.fitnessclub.web.dto.ClassSessionResponseDto;
import com.example.fitnessclub.web.dto.PageResponseDto;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

@Component
public class ClassSessionMapper {

    public ClassSessionResponseDto toResponse(ClassSession session) {
        return new ClassSessionResponseDto(
                session.getId(),
                session.getName(),
                session.getTrainer().getId(),
                session.getStartTime(),
                session.getDurationMinutes(),
                session.getEndTime(),
                session.getCapacity(),
                session.getStatus(),
                session.getVersion()
        );
    }

    public PageResponseDto<ClassSessionResponseDto> toPageResponse(Page<ClassSession> page) {
        return new PageResponseDto<>(
                page.getContent().stream().map(this::toResponse).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast()
        );
    }
}
