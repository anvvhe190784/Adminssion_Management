package com.admission.application;

import com.admission.application.client.ProgramServiceClient;
import com.admission.application.entity.OutboxEvent;
import com.admission.application.repository.OutboxEventRepository;
import com.admission.common.constants.HeaderConstants;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "spring.kafka.listener.auto-startup=false",
        "spring.task.scheduling.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class ApplicationFlowIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @MockitoBean
    private ProgramServiceClient programServiceClient;

    @MockitoBean
    private KafkaTemplate<String, String> kafkaTemplate;

    @Test
    void idempotentCreateAtomicSubmitOutboxAndBolaProtectionWorkAgainstPostgres() throws Exception {
        UUID applicantId = UUID.randomUUID();
        UUID otherApplicantId = UUID.randomUUID();
        UUID programId = UUID.fromString("11111111-1111-1111-1111-111111111101");
        String idempotencyKey = "idem-" + UUID.randomUUID();

        when(programServiceClient.verifyProgramOpen(programId))
                .thenReturn(new ProgramServiceClient.ProgramSummary(
                        programId, "CS-2026", "Computer Science", "OPEN", 100));

        String payload = objectMapper.writeValueAsString(Map.of(
                "programId", programId.toString(),
                "note", "First application"
        ));

        MvcResult firstCreate = mockMvc.perform(post("/api/v1/applications")
                        .header(HeaderConstants.USER_ID, applicantId.toString())
                        .header(HeaderConstants.USER_EMAIL, "owner@example.com")
                        .header(HeaderConstants.USER_ROLES, "APPLICANT")
                        .header(HeaderConstants.IDEMPOTENCY_KEY, idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();

        MvcResult secondCreate = mockMvc.perform(post("/api/v1/applications")
                        .header(HeaderConstants.USER_ID, applicantId.toString())
                        .header(HeaderConstants.USER_EMAIL, "owner@example.com")
                        .header(HeaderConstants.USER_ROLES, "APPLICANT")
                        .header(HeaderConstants.IDEMPOTENCY_KEY, idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode firstJson = objectMapper.readTree(firstCreate.getResponse().getContentAsString());
        JsonNode secondJson = objectMapper.readTree(secondCreate.getResponse().getContentAsString());
        String applicationId = firstJson.path("id").asText();
        assertThat(secondJson.path("id").asText()).isEqualTo(applicationId);

        mockMvc.perform(post("/api/v1/applications/{id}/submit", applicationId)
                        .header(HeaderConstants.USER_ID, applicantId.toString())
                        .header(HeaderConstants.USER_EMAIL, "owner@example.com")
                        .header(HeaderConstants.USER_ROLES, "APPLICANT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));

        List<OutboxEvent> pendingOutbox = outboxEventRepository.findTop50ByPublishedFalseOrderByCreatedAtAsc();
        assertThat(pendingOutbox)
                .filteredOn(event -> event.getAggregateId().equals(UUID.fromString(applicationId)))
                .hasSize(1);

        mockMvc.perform(get("/api/v1/applications/{id}", applicationId)
                        .header(HeaderConstants.USER_ID, otherApplicantId.toString())
                        .header(HeaderConstants.USER_EMAIL, "other@example.com")
                        .header(HeaderConstants.USER_ROLES, "APPLICANT"))
                .andExpect(status().isForbidden());
    }
}
