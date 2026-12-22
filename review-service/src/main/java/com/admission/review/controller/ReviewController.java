package com.admission.review.controller;

import com.admission.common.security.CurrentUser;
import com.admission.review.dto.ReviewDecisionRequest;
import com.admission.review.dto.ReviewResponse;
import com.admission.review.service.ReviewService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reviews")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','REVIEWER')")
    public ResponseEntity<Page<ReviewResponse>> listReviews(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(reviewService.listReviews(page, size));
    }

    @GetMapping("/application/{applicationId}")
    public ResponseEntity<ReviewResponse> getByApplicationId(
            @PathVariable UUID applicationId,
            @AuthenticationPrincipal CurrentUser user) {
        return ResponseEntity.ok(reviewService.getByApplicationId(applicationId, user));
    }

    @PostMapping("/application/{applicationId}/decision")
    @PreAuthorize("hasAnyRole('ADMIN','REVIEWER')")
    public ResponseEntity<ReviewResponse> submitDecision(
            @PathVariable UUID applicationId,
            @AuthenticationPrincipal CurrentUser reviewer,
            @Valid @RequestBody ReviewDecisionRequest request) {
        return ResponseEntity.ok(reviewService.submitDecision(applicationId, reviewer, request));
    }
}
