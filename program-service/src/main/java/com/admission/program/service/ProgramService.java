package com.admission.program.service;

import com.admission.common.exception.BusinessConflictException;
import com.admission.common.exception.ResourceNotFoundException;
import com.admission.common.lock.RedisDistributedLockService;
import com.admission.program.dto.CreateProgramRequest;
import com.admission.program.dto.ProgramResponse;
import com.admission.program.dto.UpdateProgramRequest;
import com.admission.program.entity.Program;
import com.admission.program.repository.ProgramRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.UUID;

@Service
public class ProgramService {

    private static final String QUOTA_LOCK_PREFIX = "lock:program:quota:";
    private static final Duration QUOTA_LOCK_TTL = Duration.ofSeconds(5);
    private static final int MAX_PAGE_SIZE = 50;

    private final ProgramRepository programRepository;
    private final ProgramQuotaTxService quotaTxService;
    private final RedisDistributedLockService lockService;

    public ProgramService(
            ProgramRepository programRepository,
            ProgramQuotaTxService quotaTxService,
            RedisDistributedLockService lockService
    ) {
        this.programRepository = programRepository;
        this.quotaTxService = quotaTxService;
        this.lockService = lockService;
    }

    @Transactional(readOnly = true)
    public Page<ProgramResponse> listPrograms(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.ASC, "code"));
        return programRepository.findAll(pageable).map(ProgramResponse::from);
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "programs", key = "#id")
    public ProgramResponse getProgram(UUID id) {
        Program program = programRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Program not found: " + id));
        return ProgramResponse.from(program);
    }

    @Transactional
    @CacheEvict(value = "programs", allEntries = true)
    public ProgramResponse createProgram(CreateProgramRequest req) {
        if (programRepository.existsByCodeIgnoreCase(req.code())) {
            throw new BusinessConflictException("Program code already exists: " + req.code());
        }
        Program created = new Program(
                UUID.randomUUID(),
                req.code().trim(),
                req.name().trim(),
                req.description(),
                req.quota()
        );
        return ProgramResponse.from(programRepository.save(created));
    }

    @Transactional
    @CacheEvict(value = "programs", allEntries = true)
    public ProgramResponse updateProgram(UUID id, UpdateProgramRequest req) {
        Program existing = programRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Program not found: " + id));
        existing.update(req.name().trim(), req.description(), req.quota(), req.status());
        return ProgramResponse.from(programRepository.save(existing));
    }

    public ProgramResponse reserveQuota(UUID id) {
        String lockKey = QUOTA_LOCK_PREFIX + id;
        String token = lockService.tryLock(lockKey, QUOTA_LOCK_TTL)
                .orElseThrow(() -> new BusinessConflictException("Quota update already in progress for program: " + id));
        try {
            return quotaTxService.reserveSeatTx(id);
        } finally {
            lockService.unlock(lockKey, token);
        }
    }

    public ProgramResponse releaseQuota(UUID id) {
        String lockKey = QUOTA_LOCK_PREFIX + id;
        String token = lockService.tryLock(lockKey, QUOTA_LOCK_TTL)
                .orElseThrow(() -> new BusinessConflictException("Quota update already in progress for program: " + id));
        try {
            return quotaTxService.releaseSeatTx(id);
        } finally {
            lockService.unlock(lockKey, token);
        }
    }
}
