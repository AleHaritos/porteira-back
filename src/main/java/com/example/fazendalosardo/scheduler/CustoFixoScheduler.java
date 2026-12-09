package com.example.fazendalosardo.scheduler;

import com.example.fazendalosardo.service.CustoFixoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.YearMonth;
import java.time.ZoneId;

@Slf4j
@Component
@RequiredArgsConstructor
public class CustoFixoScheduler {

    private static final String FUSO = "America/Sao_Paulo";

    private final CustoFixoService custoFixoService;

    /** Dia 1 de cada mês, 00:10 (horário de Brasília). */
    @Scheduled(cron = "0 10 0 1 * *", zone = FUSO)
    public void gerarContasDoMes() {
        executar("agendada");
    }

    /** Recupera o mês atual se o servidor estava fora do ar no dia 1. É idempotente. */
    @EventListener(ApplicationReadyEvent.class)
    public void gerarNaInicializacao() {
        executar("inicialização");
    }

    private void executar(String origem) {
        YearMonth competencia = YearMonth.now(ZoneId.of(FUSO));
        int geradas = custoFixoService.gerarContasDoMes(competencia);
        log.info("Custos fixos ({}): {} conta(s) gerada(s) para {}", origem, geradas, competencia);
    }
}