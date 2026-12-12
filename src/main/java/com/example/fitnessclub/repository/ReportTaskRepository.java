package com.example.fitnessclub.repository;

import java.util.UUID;

import com.example.fitnessclub.domain.ReportTask;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportTaskRepository extends JpaRepository<ReportTask, UUID> {
}
