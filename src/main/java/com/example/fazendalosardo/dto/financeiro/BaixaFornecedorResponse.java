package com.example.fazendalosardo.dto.financeiro;

import java.math.BigDecimal;

public record BaixaFornecedorResponse(
        Integer itensBaixados,
        BigDecimal valorTotal
) {
}