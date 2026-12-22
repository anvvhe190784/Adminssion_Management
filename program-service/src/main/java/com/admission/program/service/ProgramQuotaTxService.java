package com.admission.program.service;

import com.admission.common.exception.BusinessConflictException;
import com.admission.common.exception.ResourceNotFoundException;
import com.admission.program.dto.ProgramResponse;
import com.admission.program.entity.Program;
import com.admission.program.repository.ProgramRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ProgramQuotaTxService {

    private final ProgramRepository programRepository;

    public ProgramQuotaTxService(ProgramRepository programRepository) {
        this.programRepository = programRepository;
    }

    @Transactional
    @CacheEvict(value = "programs", key = "#programId")
    public ProgramResponse reserveSeatTx(UUID programId) {
        int updated = programRepository.tryReserveSeat(programId);
        if (updated == 0) {
            throw new BusinessConflictException("Unable to reserve seat: program is closed, missing, or at capacity");
        }
        return fetchProgramResponse(programId);
    }

    @Transactional
    @CacheEvict(value = "programs", key = "#programId")
    public ProgramResponse releaseSeatTx(UUID programId) {
        int updated = programRepository.tryReleaseSeat(programId);
        if (updated == 0) {
            throw new BusinessConflictException("Unable to release seat: program is missing or has no reserved seats");
        }
        return fetchProgramResponse(programId);
    }

    private ProgramResponse fetchProgramResponse(UUID programId) {
        Program program = programRepository.findById(programId)
                .orElseThrow(() -> new ResourceNotFoundException("Program not found: " + programId));
        return ProgramResponse.from(program);
    }
}
