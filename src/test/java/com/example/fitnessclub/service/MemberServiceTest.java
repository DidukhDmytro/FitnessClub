package com.example.fitnessclub.service;

import java.util.Optional;
import java.util.UUID;

import com.example.fitnessclub.domain.Member;
import com.example.fitnessclub.exception.BusinessRuleViolationException;
import com.example.fitnessclub.exception.EntityAlreadyExistsException;
import com.example.fitnessclub.exception.EntityNotFoundException;
import com.example.fitnessclub.repository.EnrollmentRepository;
import com.example.fitnessclub.repository.MemberRepository;
import com.example.fitnessclub.testsupport.MockitoSaveHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemberServiceTest {

    private static final UUID MEMBER_ID = UUID.fromString("66666666-6666-6666-6666-666666666666");
    private static final String EMAIL = "member@example.com";
    private static final String OTHER_EMAIL = "other@example.com";

    @Mock
    private MemberRepository memberRepository;
    @Mock
    private EnrollmentRepository enrollmentRepository;

    private MemberService memberService;

    @BeforeEach
    void setUp() {
        memberService = new MemberService(memberRepository, enrollmentRepository);
    }

    @Test
    void createsMemberWhenEmailIsUnique() {
        // Given
        when(memberRepository.existsByEmail(EMAIL)).thenReturn(false);
        when(memberRepository.save(any(Member.class))).thenAnswer(MockitoSaveHelper.returnsArgument());

        // When
        Member result = memberService.create("Member One", EMAIL, "+123456789");

        // Then
        assertThat(result.getFullName()).isEqualTo("Member One");
        assertThat(result.getEmail()).isEqualTo(EMAIL);
        assertThat(result.getPhone()).isEqualTo("+123456789");
        verify(memberRepository).existsByEmail(EMAIL);
        verify(memberRepository).save(any(Member.class));
        verifyNoMoreInteractions(memberRepository, enrollmentRepository);
    }

    @Test
    void rejectsDuplicateMemberEmailWithoutSaving() {
        // Given
        when(memberRepository.existsByEmail(EMAIL)).thenReturn(true);

        // When
        // Then
        assertThatThrownBy(() -> memberService.create("Member One", EMAIL, null))
                .isInstanceOf(EntityAlreadyExistsException.class);

        verify(memberRepository).existsByEmail(EMAIL);
        verify(memberRepository, never()).save(any(Member.class));
        verifyNoMoreInteractions(memberRepository, enrollmentRepository);
    }

    @Test
    void updatesMemberWithoutEmailQueryWhenEmailIsUnchanged() {
        // Given
        Member existing = member(EMAIL);
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.of(existing));
        when(memberRepository.save(any(Member.class))).thenAnswer(MockitoSaveHelper.returnsArgument());

        // When
        Member result = memberService.update(MEMBER_ID, "Updated", EMAIL, "555-0100");

        // Then
        assertThat(result).isNotSameAs(existing);
        assertThat(result.getFullName()).isEqualTo("Updated");
        assertThat(result.getPhone()).isEqualTo("555-0100");
        assertThat(result.getId()).isEqualTo(MEMBER_ID);
        assertThat(result.getVersion()).isEqualTo(existing.getVersion());
        verify(memberRepository).findById(MEMBER_ID);
        verify(memberRepository).save(any(Member.class));
        verifyNoMoreInteractions(memberRepository, enrollmentRepository);
    }

    @Test
    void updatesMemberWhenNewEmailIsUnique() {
        // Given
        Member existing = member(EMAIL);
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.of(existing));
        when(memberRepository.existsByEmail(OTHER_EMAIL)).thenReturn(false);
        when(memberRepository.save(any(Member.class))).thenAnswer(MockitoSaveHelper.returnsArgument());

        // When
        Member result = memberService.update(MEMBER_ID, "Updated", OTHER_EMAIL, null);

        // Then
        assertThat(result.getEmail()).isEqualTo(OTHER_EMAIL);
        assertThat(result.getPhone()).isNull();
        verify(memberRepository).findById(MEMBER_ID);
        verify(memberRepository).existsByEmail(OTHER_EMAIL);
        verify(memberRepository).save(any(Member.class));
        verifyNoMoreInteractions(memberRepository, enrollmentRepository);
    }

    @Test
    void rejectsMemberEmailCollisionWithoutMutatingOrSaving() {
        // Given
        Member existing = member(EMAIL);
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.of(existing));
        when(memberRepository.existsByEmail(OTHER_EMAIL)).thenReturn(true);

        // When
        // Then
        assertThatThrownBy(() -> memberService.update(MEMBER_ID, "Updated", OTHER_EMAIL, null))
                .isInstanceOf(EntityAlreadyExistsException.class);

        assertThat(existing.getFullName()).isEqualTo("Original");
        assertThat(existing.getEmail()).isEqualTo(EMAIL);
        verify(memberRepository).findById(MEMBER_ID);
        verify(memberRepository).existsByEmail(OTHER_EMAIL);
        verify(memberRepository, never()).save(any(Member.class));
        verifyNoMoreInteractions(memberRepository, enrollmentRepository);
    }

    @Test
    void preventsMemberDeleteWhileEnrollmentsExist() {
        // Given
        Member existing = member(EMAIL);
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.of(existing));
        when(enrollmentRepository.existsByMemberId(MEMBER_ID)).thenReturn(true);

        // When
        // Then
        assertThatThrownBy(() -> memberService.delete(MEMBER_ID))
                .isInstanceOf(BusinessRuleViolationException.class);

        verify(memberRepository).findById(MEMBER_ID);
        verify(enrollmentRepository).existsByMemberId(MEMBER_ID);
        verify(memberRepository, never()).delete(any(Member.class));
        verifyNoMoreInteractions(memberRepository, enrollmentRepository);
    }

    @Test
    void deletesMemberWithoutEnrollments() {
        // Given
        Member existing = member(EMAIL);
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.of(existing));
        when(enrollmentRepository.existsByMemberId(MEMBER_ID)).thenReturn(false);

        // When
        memberService.delete(MEMBER_ID);

        // Then
        verify(memberRepository).findById(MEMBER_ID);
        verify(enrollmentRepository).existsByMemberId(MEMBER_ID);
        verify(memberRepository).delete(existing);
        verifyNoMoreInteractions(memberRepository, enrollmentRepository);
    }

    @Test
    void returnsNotFoundForUnknownMember() {
        // Given
        when(memberRepository.findById(MEMBER_ID)).thenReturn(Optional.empty());

        // When
        // Then
        assertThatThrownBy(() -> memberService.get(MEMBER_ID)).isInstanceOf(EntityNotFoundException.class);

        verify(memberRepository).findById(MEMBER_ID);
        verifyNoMoreInteractions(memberRepository, enrollmentRepository);
    }

    private Member member(String email) {
        return new Member(MEMBER_ID, "Original", email, "555-0000", 3L);
    }
}