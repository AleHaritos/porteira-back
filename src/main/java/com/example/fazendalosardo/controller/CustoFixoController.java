package com.example.fazendalosardo.controller;

import com.example.fazendalosardo.dto.financeiro.CustoFixoRequest;
import com.example.fazendalosardo.dto.financeiro.CustoFixoResponse;
import com.example.fazendalosardo.service.CustoFixoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/custo-fixo")
@RequiredArgsConstructor
public class CustoFixoController {

    private final CustoFixoService custoFixoService;

    @PostMapping
    public ResponseEntity<CustoFixoResponse> salvar(@Valid @RequestBody CustoFixoRequest request,
                                                    Authentication authentication) {
        return ResponseEntity.ok(custoFixoService.salvar(request, authentication.getName()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CustoFixoResponse> atualizar(@PathVariable Long id,
                                                       @Valid @RequestBody CustoFixoRequest request,
                                                       Authentication authentication) {
        return ResponseEntity.ok(custoFixoService.atualizar(id, request, authentication.getName()));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<CustoFixoResponse> alterarStatus(@PathVariable Long id,
                                                           @RequestParam boolean ativo,
                                                           Authentication authentication) {
        return ResponseEntity.ok(custoFixoService.alterarStatus(id, ativo, authentication.getName()));
    }

    @GetMapping("/fazenda/{fazendaId}")
    public ResponseEntity<Page<CustoFixoResponse>> listar(@PathVariable Long fazendaId,
                                                          @RequestParam(required = false) Boolean ativo,
                                                          Pageable pageable,
                                                          Authentication authentication) {
        return ResponseEntity.ok(custoFixoService.listarPorFazenda(fazendaId, ativo, pageable, authentication.getName()));
    }
}