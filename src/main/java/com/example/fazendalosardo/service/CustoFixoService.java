package com.example.fazendalosardo.service;

import com.example.fazendalosardo.dto.financeiro.CustoFixoRequest;
import com.example.fazendalosardo.dto.financeiro.CustoFixoResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.YearMonth;

public interface CustoFixoService {

    CustoFixoResponse salvar(CustoFixoRequest request, String numeroUsuarioLogado);

    CustoFixoResponse atualizar(Long id, CustoFixoRequest request, String numeroUsuarioLogado);

    CustoFixoResponse alterarStatus(Long id, boolean ativo, String numeroUsuarioLogado);

    Page<CustoFixoResponse> listarPorFazenda(Long fazendaId, Boolean ativo, Pageable pageable, String numeroUsuarioLogado);

    /** Gera a conta pendente da competência para todos os custos ativos. Idempotente. Retorna quantas criou. */
    int gerarContasDoMes(YearMonth competencia);
}