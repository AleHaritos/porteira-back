package com.example.fazendalosardo.repository.financeiro;

import com.example.fazendalosardo.model.CustoFixo;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CustoFixoRepository extends JpaRepository<CustoFixo, Long> {

    Page<CustoFixo> findByFazendaId(Long fazendaId, Pageable pageable);

    Page<CustoFixo> findByFazendaIdAndAtivo(Long fazendaId, boolean ativo, Pageable pageable);

    List<CustoFixo> findByAtivoTrue();
}