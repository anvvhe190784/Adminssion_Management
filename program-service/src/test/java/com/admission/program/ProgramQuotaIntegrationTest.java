package com.admission.program;

import com.admission.common.constants.HeaderConstants;
import com.admission.common.lock.RedisDistributedLockService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "spring.kafka.listener.auto-startup=false"
})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class ProgramQuotaIntegrationTest {

    private static final UUID CS_PROGRAM_ID = UUID.fromString("11111111-1111-1111-1111-111111111101");

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private RedisDistributedLockService lockService;

    @MockitoBean
    private RedisCacheManager cacheManager;

    @Test
    void seededProgramsReserveQuotaAndAdminRbacWorkAgainstPostgres() throws Exception {
        mockMvc.perform(get("/api/v1/programs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(3))
                .andExpect(jsonPath("$.content[0].code").value("CS-2026"))
                .andExpect(jsonPath("$.content[1].code").value("DS-2026"))
                .andExpect(jsonPath("$.content[2].code").value("SEC-2026"));

        when(lockService.tryLock(anyString(), any())).thenReturn(Optional.of("tok"));
        when(lockService.unlock(anyString(), anyString())).thenReturn(true);

        String applicantId = UUID.randomUUID().toString();

        mockMvc.perform(post("/api/v1/programs/{id}/reserve-quota", CS_PROGRAM_ID)
                        .header(HeaderConstants.USER_ID, applicantId)
                        .header(HeaderConstants.USER_EMAIL, "applicant@example.com")
                        .header(HeaderConstants.USER_ROLES, "APPLICANT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(CS_PROGRAM_ID.toString()))
                .andExpect(jsonPath("$.enrolledCount").value(1));

        mockMvc.perform(post("/api/v1/programs")
                        .header(HeaderConstants.USER_ID, applicantId)
                        .header(HeaderConstants.USER_EMAIL, "applicant@example.com")
                        .header(HeaderConstants.USER_ROLES, "APPLICANT")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "AI-2026",
                                "name", "Artificial Intelligence",
                                "description", "Unauthorized create attempt",
                                "quota", 50
                        ))))
                .andExpect(status().isForbidden());
    }
}
