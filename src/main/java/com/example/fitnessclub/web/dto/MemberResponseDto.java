package com.example.fitnessclub.web.dto;

import java.util.UUID;

public record MemberResponseDto(
        UUID id,
        String fullName,
        String email,
        String phone,
        long version
) {
}
