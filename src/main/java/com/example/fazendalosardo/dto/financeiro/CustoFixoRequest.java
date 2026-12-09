package com.example.fazendalosardo.dto.financeiro;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record CustoFixoRequest(
        @NotBlank @Size(max = 150) String nome,
        @NotNull @DecimalMin(value = "0.01") BigDecimal valorMensal,
        @NotNull @Min(1) @Max(28) Integer diaVencimento,
        @Size(max = 500) String observacao,
        @NotNull Long fazendaId,
        Long negocioId,
        Long safraId,
        Long projetoId
) {
}