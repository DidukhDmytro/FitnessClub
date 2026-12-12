package com.example.fitnessclub.service;

import java.util.UUID;

import com.example.fitnessclub.domain.Member;
import com.example.fitnessclub.exception.BusinessRuleViolationException;
import com.example.fitnessclub.exception.DomainMessages;
import com.example.fitnessclub.exception.EntityAlreadyExistsException;
import com.example.fitnessclub.exception.EntityNotFoundException;
import com.example.fitnessclub.exception.ServiceMessages;
import com.example.fitnessclub.repository.EnrollmentRepository;
import com.example.fitnessclub.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class MemberService {

    private final MemberRepository memberRepository;
    private final EnrollmentRepository enrollmentRepository;

    public Member create(String fullName, String email, String phone) {
        requireUniqueEmail(email);

        Member member = new Member();
        member.setFullName(fullName);
        member.setEmail(email);
        member.setPhone(phone);
        return memberRepository.save(member);
    }

    public Member update(UUID id, String fullName, String email, String phone) {
        Member member = requireMember(id);
        if (!member.getEmail().equals(email)) {
            requireUniqueEmail(email);
        }

        member.setFullName(fullName);
        member.setEmail(email);
        member.setPhone(phone);
        return member;
    }

    @Transactional(readOnly = true)
    public Member get(UUID id) {
        return requireMember(id);
    }

    @Transactional(readOnly = true)
    public Page<Member> list(Pageable pageable) {
        return memberRepository.findAll(pageable);
    }

    public void delete(UUID id) {
        Member member = requireMember(id);
        if (enrollmentRepository.existsByMemberId(id)) {
            throw new BusinessRuleViolationException(ServiceMessages.MEMBER_HAS_ENROLLMENTS);
        }
        memberRepository.delete(member);
    }

    private Member requireMember(UUID id) {
        return memberRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(Member.class, id));
    }

    private void requireUniqueEmail(String email) {
        if (memberRepository.existsByEmail(email)) {
            throw new EntityAlreadyExistsException(Member.class, DomainMessages.EMAIL_PROPERTY, email);
        }
    }
}
