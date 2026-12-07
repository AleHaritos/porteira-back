package com.example.fazendalosardo.dto.equipamento;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record FornecedorRequest(
        @NotBlank String nome,
        String especialidade,
        @Min(value = 1, message = "O dia de vencimento deve ser entre 1 e 28")
        @Max(value = 28, message = "O dia de vencimento deve ser entre 1 e 28")
        Integer diaVencimento,
        String observacao,
        @NotNull Long fazendaId
) {
}