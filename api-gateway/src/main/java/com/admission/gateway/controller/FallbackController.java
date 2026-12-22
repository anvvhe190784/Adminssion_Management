package com.admission.gateway.controller;

import com.admission.common.constants.HeaderConstants;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/fallback")
public class FallbackController {

    @RequestMapping("/{service}")
    public Mono<ResponseEntity<Map<String, Object>>> serviceFallback(
            @PathVariable String service,
            @RequestHeader(value = HeaderConstants.CORRELATION_ID, required = false) String correlationId) {

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", "Service Temporarily Unavailable");
        body.put("status", HttpStatus.SERVICE_UNAVAILABLE.value());
        body.put("detail", "Downstream service '" + service + "' is currently unavailable. Please retry later.");
        body.put("service", service);
        body.put("correlationId", correlationId != null ? correlationId : "");
        body.put("timestamp", Instant.now().toString());

        return Mono.just(ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(body));
    }
}
