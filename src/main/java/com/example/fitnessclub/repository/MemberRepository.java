package com.example.fitnessclub.repository;

import java.util.UUID;

import com.example.fitnessclub.domain.Member;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberRepository extends JpaRepository<Member, UUID> {

    boolean existsByEmail(String email);
}
