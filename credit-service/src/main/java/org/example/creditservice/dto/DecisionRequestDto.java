package org.example.creditservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.example.creditservice.entity.CreditStatus;

public record DecisionRequestDto(
        @NotNull(message = "La décision est obligatoire (ACCEPTEE ou REFUSEE)")
        CreditStatus decision,

        @NotBlank(message = "Le motif est obligatoire")
        @Size(max = 1000, message = "Le motif ne doit pas dépasser 1000 caractères")
        String motif
) {}
