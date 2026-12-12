package com.example.fitnessclub.web.mapper;

import com.example.fitnessclub.domain.Member;
import com.example.fitnessclub.web.dto.MemberResponseDto;
import com.example.fitnessclub.web.dto.PageResponseDto;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

@Component
public class MemberMapper {

    public MemberResponseDto toResponse(Member member) {
        return new MemberResponseDto(
                member.getId(),
                member.getFullName(),
                member.getEmail(),
                member.getPhone(),
                member.getVersion()
        );
    }

    public PageResponseDto<MemberResponseDto> toPageResponse(Page<Member> page) {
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
