package com.admission.program.service;

import com.admission.common.exception.BusinessConflictException;
import com.admission.common.lock.RedisDistributedLockService;
import com.admission.program.dto.ProgramResponse;
import com.admission.program.entity.Program;
import com.admission.program.repository.ProgramRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProgramServiceTest {

    @Mock
    private ProgramRepository programRepository;

    @Mock
    private ProgramQuotaTxService quotaTxService;

    @Mock
    private RedisDistributedLockService lockService;

    private ProgramService programService;

    @BeforeEach
    void setUp() {
        programService = new ProgramService(programRepository, quotaTxService, lockService);
    }

    @Test
    void listProgramsCapsPageSizeAt50() {
        Program program = new Program(UUID.randomUUID(), "CS101", "Computer Science", "Desc", 100);
        when(programRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(program)));

        Page<ProgramResponse> result = programService.listPrograms(0, 500);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(programRepository).findAll(captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(50);
        assertThat(result.getContent()).hasSize(1);
    }

    @Test
    void reserveQuotaAcquiresDelegatesAndReleasesLock() {
        UUID programId = UUID.randomUUID();
        String lockKey = "lock:program:quota:" + programId;
        String token = "lock-token-123";
        ProgramResponse expected = new ProgramResponse(
                programId, "SE201", "Software Eng", "Desc", 10, 1, 9, "OPEN", Instant.now()
        );

        when(lockService.tryLock(eq(lockKey), eq(Duration.ofSeconds(5))))
                .thenReturn(Optional.of(token));
        when(quotaTxService.reserveSeatTx(programId)).thenReturn(expected);

        ProgramResponse actual = programService.reserveQuota(programId);

        assertThat(actual).isEqualTo(expected);
        verify(quotaTxService).reserveSeatTx(programId);
        verify(lockService).unlock(lockKey, token);
    }

    @Test
    void reserveQuotaThrowsWhenLockIsContended() {
        UUID programId = UUID.randomUUID();
        String lockKey = "lock:program:quota:" + programId;

        when(lockService.tryLock(eq(lockKey), eq(Duration.ofSeconds(5))))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> programService.reserveQuota(programId))
                .isInstanceOf(BusinessConflictException.class);
        verifyNoInteractions(quotaTxService);
    }

    @Test
    void reserveQuotaReleasesLockEvenWhenTxServiceThrows() {
        UUID programId = UUID.randomUUID();
        String lockKey = "lock:program:quota:" + programId;
        String token = "lock-token-456";

        when(lockService.tryLock(eq(lockKey), eq(Duration.ofSeconds(5))))
                .thenReturn(Optional.of(token));
        when(quotaTxService.reserveSeatTx(programId))
                .thenThrow(new BusinessConflictException("Quota full"));

        assertThatThrownBy(() -> programService.reserveQuota(programId))
                .isInstanceOf(BusinessConflictException.class);
        verify(lockService).unlock(lockKey, token);
    }
}
