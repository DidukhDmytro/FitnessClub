package com.example.fitnessclub.web.mapper;

import com.example.fitnessclub.domain.Enrollment;
import com.example.fitnessclub.web.dto.EnrollmentResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class EnrollmentMapper {

    public EnrollmentResponseDto toResponse(Enrollment enrollment) {
        return new EnrollmentResponseDto(
                enrollment.getId(),
                enrollment.getSession().getId(),
                enrollment.getMember().getId(),
                enrollment.getStatus(),
                enrollment.getEnrolledAt()
        );
    }
}
