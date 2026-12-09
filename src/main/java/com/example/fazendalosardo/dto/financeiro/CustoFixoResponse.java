package com.example.fazendalosardo.dto.financeiro;

import java.math.BigDecimal;

public record CustoFixoResponse(
        Long id,
        String nome,
        BigDecimal valorMensal,
        Integer diaVencimento,
        boolean ativo,
        String observacao,
        Long fazendaId,
        Long negocioId,
        String negocioNome,
        Long safraId,
        String safraNome,
        Long projetoId,
        String projetoNome
) {
}