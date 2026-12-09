package com.example.fazendalosardo.repository.financeiro;

import com.example.fazendalosardo.model.ContaPendente;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;

public interface ContaPendenteRepository extends JpaRepository<ContaPendente, Long> {

    boolean existsByCustoFixoIdAndCompetencia(Long custoFixoId, LocalDate competencia);
}