package org.example.creditservice.ws;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.creditservice.dto.*;
import org.example.creditservice.entity.CreditStatus;
import org.example.creditservice.entity.SubmissionChannel;
import org.example.creditservice.event.CreditEvent;
import org.example.creditservice.service.CreditRequestService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/credits")
@RequiredArgsConstructor
public class CreditRestController {

    private final CreditRequestService creditRequestService;

    @PostMapping
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<CreditResponseDto> createCreditRequest(
            @Valid @RequestBody CreateCreditRequestDto dto,
            Authentication authentication
    ) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        String clientId = jwt.getClaimAsString("preferred_username");
        String clientEmail = jwt.getClaimAsString("email");
        CreditResponseDto created = creditRequestService.createRequest(
                clientId,
                clientEmail,
                dto.amount(),
                dto.durationMonths(),
                SubmissionChannel.ANGULAR
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('CLIENT')")
    public List<CreditResponseDto> getMyRequests(Authentication authentication) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        String clientId = jwt.getClaimAsString("preferred_username");
        return creditRequestService.findByClient(clientId);
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('CONSEILLER')")
    public DashboardResponseDto getDashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return creditRequestService.getDashboard(from, to);
    }

    @GetMapping
    @PreAuthorize("hasRole('CONSEILLER')")
    public List<CreditResponseDto> getAllRequests(
            @RequestParam(required = false) CreditStatus status,
            @RequestParam(required = false) SubmissionChannel channel,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return creditRequestService.findAllFiltered(status, channel, from, to);
    }

    @GetMapping("/{reference}")
    @PreAuthorize("hasAnyRole('CLIENT', 'CONSEILLER')")
    public CreditResponseDto getByReference(@PathVariable String reference, Authentication authentication) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        String username = jwt.getClaimAsString("preferred_username");
        boolean isAdvisor = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_CONSEILLER"));
        return creditRequestService.findByReferenceAuthorized(reference, username, isAdvisor);
    }

    @PostMapping("/{reference}/decision")
    @PreAuthorize("hasRole('CONSEILLER')")
    public CreditResponseDto decide(
            @PathVariable String reference,
            @Valid @RequestBody DecisionRequestDto dto,
            Authentication authentication
    ) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        String advisorId = jwt.getClaimAsString("preferred_username");
        return creditRequestService.decide(reference, dto.decision(), dto.motif(), advisorId);
    }

    /**
     * Re-publishes the exact last Kafka event (same eventId) for idempotency testing/demo.
     */
    @PostMapping("/{reference}/replay-event")
    @PreAuthorize("hasRole('CONSEILLER')")
    public CreditEvent replayEvent(@PathVariable String reference) {
        return creditRequestService.replayLastEvent(reference);
    }
}
