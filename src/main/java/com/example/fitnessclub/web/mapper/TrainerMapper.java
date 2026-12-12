package com.example.fitnessclub.web.mapper;

import com.example.fitnessclub.domain.Trainer;
import com.example.fitnessclub.web.dto.PageResponseDto;
import com.example.fitnessclub.web.dto.TrainerResponseDto;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

@Component
public class TrainerMapper {

    public TrainerResponseDto toResponse(Trainer trainer) {
        return new TrainerResponseDto(
                trainer.getId(),
                trainer.getFullName(),
                trainer.getEmail(),
                trainer.getSpecialization(),
                trainer.getVersion()
        );
    }

    public PageResponseDto<TrainerResponseDto> toPageResponse(Page<Trainer> page) {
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
