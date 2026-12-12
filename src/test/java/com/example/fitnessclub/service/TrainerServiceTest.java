package com.example.fitnessclub.service;

import java.util.Optional;
import java.util.UUID;

import com.example.fitnessclub.domain.Trainer;
import com.example.fitnessclub.exception.BusinessRuleViolationException;
import com.example.fitnessclub.exception.EntityAlreadyExistsException;
import com.example.fitnessclub.exception.EntityNotFoundException;
import com.example.fitnessclub.repository.ClassSessionRepository;
import com.example.fitnessclub.repository.TrainerRepository;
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
class TrainerServiceTest {

    private static final UUID TRAINER_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");
    private static final String EMAIL = "trainer@example.com";
    private static final String OTHER_EMAIL = "other@example.com";

    @Mock
    private TrainerRepository trainerRepository;
    @Mock
    private ClassSessionRepository classSessionRepository;

    private TrainerService trainerService;

    @BeforeEach
    void setUp() {
        trainerService = new TrainerService(trainerRepository, classSessionRepository);
    }

    @Test
    void createsTrainerWhenEmailIsUnique() {
        when(trainerRepository.existsByEmail(EMAIL)).thenReturn(false);
        when(trainerRepository.save(any(Trainer.class))).thenAnswer(MockitoSaveHelper.returnsArgument());

        Trainer result = trainerService.create("Trainer One", EMAIL, "Strength");

        assertThat(result.getFullName()).isEqualTo("Trainer One");
        assertThat(result.getEmail()).isEqualTo(EMAIL);
        assertThat(result.getSpecialization()).isEqualTo("Strength");
        verify(trainerRepository).existsByEmail(EMAIL);
        verify(trainerRepository).save(any(Trainer.class));
        verifyNoMoreInteractions(trainerRepository, classSessionRepository);
    }

    @Test
    void rejectsDuplicateTrainerEmailWithoutSaving() {
        when(trainerRepository.existsByEmail(EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> trainerService.create("Trainer One", EMAIL, null))
                .isInstanceOf(EntityAlreadyExistsException.class);

        verify(trainerRepository).existsByEmail(EMAIL);
        verify(trainerRepository, never()).save(any(Trainer.class));
        verifyNoMoreInteractions(trainerRepository, classSessionRepository);
    }

    @Test
    void updatesTrainerWithoutUniquenessQueryWhenEmailIsUnchanged() {
        Trainer existing = trainer(EMAIL);
        when(trainerRepository.findById(TRAINER_ID)).thenReturn(Optional.of(existing));
        when(trainerRepository.save(any(Trainer.class))).thenAnswer(MockitoSaveHelper.returnsArgument());

        Trainer result = trainerService.update(TRAINER_ID, "Updated", EMAIL, "Yoga");

        assertThat(result).isNotSameAs(existing);
        assertThat(result.getFullName()).isEqualTo("Updated");
        assertThat(result.getSpecialization()).isEqualTo("Yoga");
        assertThat(result.getId()).isEqualTo(TRAINER_ID);
        assertThat(result.getVersion()).isEqualTo(existing.getVersion());
        verify(trainerRepository).findById(TRAINER_ID);
        verify(trainerRepository).save(any(Trainer.class));
        verifyNoMoreInteractions(trainerRepository, classSessionRepository);
    }

    @Test
    void updatesTrainerWhenNewEmailIsUnique() {
        Trainer existing = trainer(EMAIL);
        when(trainerRepository.findById(TRAINER_ID)).thenReturn(Optional.of(existing));
        when(trainerRepository.existsByEmail(OTHER_EMAIL)).thenReturn(false);
        when(trainerRepository.save(any(Trainer.class))).thenAnswer(MockitoSaveHelper.returnsArgument());

        Trainer result = trainerService.update(TRAINER_ID, "Updated", OTHER_EMAIL, null);

        assertThat(result.getEmail()).isEqualTo(OTHER_EMAIL);
        assertThat(result.getSpecialization()).isNull();
        verify(trainerRepository).findById(TRAINER_ID);
        verify(trainerRepository).existsByEmail(OTHER_EMAIL);
        verify(trainerRepository).save(any(Trainer.class));
        verifyNoMoreInteractions(trainerRepository, classSessionRepository);
    }

    @Test
    void rejectsUpdateWithAnotherTrainersEmailWithoutMutatingOrSaving() {
        Trainer existing = trainer(EMAIL);
        when(trainerRepository.findById(TRAINER_ID)).thenReturn(Optional.of(existing));
        when(trainerRepository.existsByEmail(OTHER_EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> trainerService.update(TRAINER_ID, "Updated", OTHER_EMAIL, "Yoga"))
                .isInstanceOf(EntityAlreadyExistsException.class);

        assertThat(existing.getFullName()).isEqualTo("Original");
        assertThat(existing.getEmail()).isEqualTo(EMAIL);
        verify(trainerRepository).findById(TRAINER_ID);
        verify(trainerRepository).existsByEmail(OTHER_EMAIL);
        verify(trainerRepository, never()).save(any(Trainer.class));
        verifyNoMoreInteractions(trainerRepository, classSessionRepository);
    }

    @Test
    void preventsTrainerDeleteWhileSessionsExist() {
        Trainer existing = trainer(EMAIL);
        when(trainerRepository.findById(TRAINER_ID)).thenReturn(Optional.of(existing));
        when(classSessionRepository.existsByTrainerId(TRAINER_ID)).thenReturn(true);

        assertThatThrownBy(() -> trainerService.delete(TRAINER_ID))
                .isInstanceOf(BusinessRuleViolationException.class);

        verify(trainerRepository).findById(TRAINER_ID);
        verify(classSessionRepository).existsByTrainerId(TRAINER_ID);
        verify(trainerRepository, never()).delete(any(Trainer.class));
        verifyNoMoreInteractions(trainerRepository, classSessionRepository);
    }

    @Test
    void deletesTrainerWithoutSessions() {
        Trainer existing = trainer(EMAIL);
        when(trainerRepository.findById(TRAINER_ID)).thenReturn(Optional.of(existing));
        when(classSessionRepository.existsByTrainerId(TRAINER_ID)).thenReturn(false);

        trainerService.delete(TRAINER_ID);

        verify(trainerRepository).findById(TRAINER_ID);
        verify(classSessionRepository).existsByTrainerId(TRAINER_ID);
        verify(trainerRepository).delete(existing);
        verifyNoMoreInteractions(trainerRepository, classSessionRepository);
    }

    @Test
    void returnsNotFoundForUnknownTrainer() {
        when(trainerRepository.findById(TRAINER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> trainerService.get(TRAINER_ID)).isInstanceOf(EntityNotFoundException.class);

        verify(trainerRepository).findById(TRAINER_ID);
        verifyNoMoreInteractions(trainerRepository, classSessionRepository);
    }

    private Trainer trainer(String email) {
        return new Trainer(TRAINER_ID, "Original", email, "Cardio", 3L);
    }
}
