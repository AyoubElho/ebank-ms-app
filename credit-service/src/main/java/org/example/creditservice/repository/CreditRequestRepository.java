package org.example.creditservice.repository;

import org.example.creditservice.entity.CreditRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CreditRequestRepository extends JpaRepository<CreditRequest, Long> {
    Optional<CreditRequest> findByReference(String reference);
    List<CreditRequest> findByClientIdOrderByCreatedAtDesc(String clientId);
    List<CreditRequest> findAllByOrderByCreatedAtDesc();
}
