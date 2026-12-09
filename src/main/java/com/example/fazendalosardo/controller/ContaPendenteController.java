package com.example.fazendalosardo.controller;

import com.example.fazendalosardo.dto.financeiro.BaixaFornecedorResponse;
import com.example.fazendalosardo.dto.financeiro.ContaPendenteRequest;
import com.example.fazendalosardo.dto.financeiro.ContaPendenteResponse;
import com.example.fazendalosardo.dto.financeiro.ItemFornecedorPendenteResponse;
import com.example.fazendalosardo.dto.financeiro.ParcelaContaPendenteResponse;
import com.example.fazendalosardo.model.enums.StatusParcela;
import com.example.fazendalosardo.model.enums.TipoTransacao;
import com.example.fazendalosardo.service.ContaPendenteService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/conta-pendente")
@RequiredArgsConstructor
public class ContaPendenteController {

    private final ContaPendenteService contaPendenteService;

    @PostMapping
    public ResponseEntity<ContaPendenteResponse> salvar(@RequestBody ContaPendenteRequest request,
                                                        Authentication authentication) {
        return ResponseEntity.ok(contaPendenteService.salvar(request, authentication.getName()));
    }

    @GetMapping("/fazenda/{fazendaId}/parcelas")
    public ResponseEntity<Page<ParcelaContaPendenteResponse>> buscarParcelas(
            @PathVariable Long fazendaId,
            @RequestParam(required = false) StatusParcela status,
            @RequestParam(required = false) TipoTransacao tipo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim,
            Pageable pageable,
            Authentication authentication) {
        return ResponseEntity.ok(contaPendenteService.buscarParcelasPorFazenda(
                fazendaId, status, tipo, dataInicio, dataFim, pageable, authentication.getName()));
    }


    @PatchMapping("/parcela/{parcelaId}/baixa")
    public ResponseEntity<ParcelaContaPendenteResponse> darBaixa(
            @PathVariable Long parcelaId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataBaixa,
            Authentication authentication) {
        return ResponseEntity.ok(contaPendenteService.darBaixa(parcelaId, dataBaixa, authentication.getName()));
    }

    @GetMapping("/fazenda/{fazendaId}/fornecedor/{fornecedorId}/itens")
    public ResponseEntity<List<ItemFornecedorPendenteResponse>> itensFornecedor(
            @PathVariable Long fazendaId,
            @PathVariable Long fornecedorId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth competencia,
            @RequestParam(required = false) StatusParcela status,
            Authentication authentication) {
        return ResponseEntity.ok(contaPendenteService.listarItensFornecedor(
                fazendaId, fornecedorId, competencia, status, authentication.getName()));
    }

    @PatchMapping("/fazenda/{fazendaId}/fornecedor/{fornecedorId}/baixa")
    public ResponseEntity<BaixaFornecedorResponse> darBaixaFornecedor(
            @PathVariable Long fazendaId,
            @PathVariable Long fornecedorId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth competencia,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataBaixa,
            Authentication authentication) {
        return ResponseEntity.ok(contaPendenteService.darBaixaFornecedor(
                fazendaId, fornecedorId, competencia, dataBaixa, authentication.getName()));
    }
}