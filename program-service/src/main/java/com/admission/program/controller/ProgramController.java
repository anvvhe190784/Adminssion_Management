package com.admission.program.controller;

import com.admission.program.dto.CreateProgramRequest;
import com.admission.program.dto.ProgramResponse;
import com.admission.program.dto.UpdateProgramRequest;
import com.admission.program.service.ProgramService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/programs")
public class ProgramController {

    private final ProgramService programService;

    public ProgramController(ProgramService programService) {
        this.programService = programService;
    }

    @GetMapping
    public Page<ProgramResponse> listPrograms(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return programService.listPrograms(page, size);
    }

    @GetMapping("/{id}")
    public ProgramResponse getProgram(@PathVariable UUID id) {
        return programService.getProgram(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ProgramResponse createProgram(@Valid @RequestBody CreateProgramRequest request) {
        return programService.createProgram(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ProgramResponse updateProgram(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateProgramRequest request
    ) {
        return programService.updateProgram(id, request);
    }

    @PostMapping("/{id}/reserve-quota")
    @PreAuthorize("hasAnyRole('ADMIN','REVIEWER','APPLICANT')")
    public ProgramResponse reserveQuota(@PathVariable UUID id) {
        return programService.reserveQuota(id);
    }

    @PostMapping("/{id}/release-quota")
    @PreAuthorize("hasAnyRole('ADMIN','REVIEWER')")
    public ProgramResponse releaseQuota(@PathVariable UUID id) {
        return programService.releaseQuota(id);
    }
}
