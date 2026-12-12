package com.example.fitnessclub.service;

import java.util.UUID;

import com.example.fitnessclub.domain.Trainer;
import com.example.fitnessclub.exception.BusinessRuleViolationException;
import com.example.fitnessclub.exception.DomainMessages;
import com.example.fitnessclub.exception.EntityAlreadyExistsException;
import com.example.fitnessclub.exception.EntityNotFoundException;
import com.example.fitnessclub.exception.ServiceMessages;
import com.example.fitnessclub.repository.ClassSessionRepository;
import com.example.fitnessclub.repository.TrainerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class TrainerService {

    private final TrainerRepository trainerRepository;
    private final ClassSessionRepository classSessionRepository;

    public Trainer create(String fullName, String email, String specialization) {
        requireUniqueEmail(email);

        Trainer trainer = new Trainer(fullName, email, specialization);
        return trainerRepository.save(trainer);
    }

    public Trainer update(UUID id, String fullName, String email, String specialization) {
        Trainer trainer = requireTrainer(id);
        if (!trainer.getEmail().equals(email)) {
            requireUniqueEmail(email);
        }

        Trainer updated = new Trainer(
                trainer.getId(),
                fullName,
                email,
                specialization,
                trainer.getVersion()
        );
        return trainerRepository.save(updated);
    }

    @Transactional(readOnly = true)
    public Trainer get(UUID id) {
        return requireTrainer(id);
    }

    @Transactional(readOnly = true)
    public Page<Trainer> list(Pageable pageable) {
        return trainerRepository.findAll(pageable);
    }

    public void delete(UUID id) {
        Trainer trainer = requireTrainer(id);
        if (classSessionRepository.existsByTrainerId(id)) {
            throw new BusinessRuleViolationException(ServiceMessages.TRAINER_HAS_SESSIONS);
        }
        trainerRepository.delete(trainer);
    }

    private Trainer requireTrainer(UUID id) {
        return trainerRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(Trainer.class, id));
    }

    private void requireUniqueEmail(String email) {
        if (trainerRepository.existsByEmail(email)) {
            throw new EntityAlreadyExistsException(Trainer.class, DomainMessages.EMAIL_PROPERTY, email);
        }
    }
}
