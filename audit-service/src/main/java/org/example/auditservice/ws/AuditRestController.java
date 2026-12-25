package org.example.auditservice.ws;

import lombok.RequiredArgsConstructor;
import org.example.auditservice.entity.AuditEntry;
import org.example.auditservice.repository.AuditEntryRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/audit")
@RequiredArgsConstructor
public class AuditRestController {

    private final AuditEntryRepository auditEntryRepository;

    @GetMapping
    @PreAuthorize("hasRole('CONSEILLER')")
    public List<AuditEntry> getAll(@RequestParam(required = false) String reference) {
        if (reference != null && !reference.isBlank()) {
            return auditEntryRepository.findByReferenceOrderByOccurredAtAsc(reference.trim().toUpperCase());
        }
        return auditEntryRepository.findAllByOrderByOccurredAtDesc();
    }

    @GetMapping("/reference/{reference}")
    @PreAuthorize("hasRole('CONSEILLER')")
    public List<AuditEntry> getByReference(@PathVariable String reference) {
        return auditEntryRepository.findByReferenceOrderByOccurredAtAsc(reference.trim().toUpperCase());
    }
}
