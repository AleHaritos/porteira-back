package com.example.fazendalosardo.dto.financeiro;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ItemFornecedorPendenteResponse(
        String origem,
        Long id,
        String descricao,
        LocalDate dataVencimento,
        BigDecimal valor,
        String status,
        LocalDate dataBaixa
) {
}