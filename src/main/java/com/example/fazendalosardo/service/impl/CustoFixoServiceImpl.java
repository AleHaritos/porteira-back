package com.example.fazendalosardo.service.impl;

import com.example.fazendalosardo.dto.financeiro.CustoFixoRequest;
import com.example.fazendalosardo.dto.financeiro.CustoFixoResponse;
import com.example.fazendalosardo.exception.BusinessException;
import com.example.fazendalosardo.exception.NotFoundException;
import com.example.fazendalosardo.model.ContaPendente;
import com.example.fazendalosardo.model.CustoFixo;
import com.example.fazendalosardo.model.Fazenda;
import com.example.fazendalosardo.model.ParcelaContaPendente;
import com.example.fazendalosardo.model.enums.StatusParcela;
import com.example.fazendalosardo.model.enums.TipoTransacao;
import com.example.fazendalosardo.repository.NegocioRepository;
import com.example.fazendalosardo.repository.ProjetoRepository;
import com.example.fazendalosardo.repository.financeiro.ContaPendenteRepository;
import com.example.fazendalosardo.repository.financeiro.CustoFixoRepository;
import com.example.fazendalosardo.repository.safras.SafraRepository;
import com.example.fazendalosardo.service.CustoFixoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class CustoFixoServiceImpl implements CustoFixoService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final int DIA_VENCIMENTO_MAX = 28;

    private final CustoFixoRepository custoFixoRepository;
    private final ContaPendenteRepository contaPendenteRepository;
    private final NegocioRepository negocioRepository;
    private final SafraRepository safraRepository;
    private final ProjetoRepository projetoRepository;
    private final FazendaAcessoHelper fazendaAcessoHelper;

    @Override
    @Transactional
    public CustoFixoResponse salvar(CustoFixoRequest request, String numeroUsuarioLogado) {
        Fazenda fazenda = fazendaAcessoHelper.buscarComAcesso(request.fazendaId(), numeroUsuarioLogado);

        CustoFixo custo = new CustoFixo();
        custo.setFazenda(fazenda);
        custo.setAtivo(true);
        custo.setVigenteDesde(LocalDate.now(FUSO));
        aplicarDados(custo, request);

        custoFixoRepository.save(custo);
        gerarContaDoMes(custo, YearMonth.now(FUSO));

        return toResponse(custo);
    }

    @Override
    @Transactional
    public CustoFixoResponse atualizar(Long id, CustoFixoRequest request, String numeroUsuarioLogado) {
        CustoFixo custo = buscarComAcesso(id, numeroUsuarioLogado);

        aplicarDados(custo, request);
        custoFixoRepository.save(custo);

        // Contas já geradas não mudam; só cobre o caso de a edição "destravar" o mês atual
        if (custo.isAtivo()) {
            gerarContaDoMes(custo, YearMonth.now(FUSO));
        }

        return toResponse(custo);
    }

    @Override
    @Transactional
    public CustoFixoResponse alterarStatus(Long id, boolean ativo, String numeroUsuarioLogado) {
        CustoFixo custo = buscarComAcesso(id, numeroUsuarioLogado);

        if (custo.isAtivo() == ativo) {
            return toResponse(custo);
        }

        custo.setAtivo(ativo);
        if (ativo) {
            // meses em que ficou inativo não são recuperados
            custo.setVigenteDesde(LocalDate.now(FUSO));
        }
        custoFixoRepository.save(custo);

        if (ativo) {
            gerarContaDoMes(custo, YearMonth.now(FUSO));
        }

        return toResponse(custo);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CustoFixoResponse> listarPorFazenda(Long fazendaId, Boolean ativo, Pageable pageable,
                                                    String numeroUsuarioLogado) {
        fazendaAcessoHelper.buscarComAcesso(fazendaId, numeroUsuarioLogado);

        Pageable ordenado = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by("nome"));

        Page<CustoFixo> pagina = ativo == null
                ? custoFixoRepository.findByFazendaId(fazendaId, ordenado)
                : custoFixoRepository.findByFazendaIdAndAtivo(fazendaId, ativo, ordenado);

        return pagina.map(this::toResponse);
    }


    @Override
    public int gerarContasDoMes(YearMonth competencia) {
        int geradas = 0;

        for (CustoFixo custo : custoFixoRepository.findByAtivoTrue()) {
            try {
                if (gerarContaDoMes(custo, competencia)) {
                    geradas++;
                }
            } catch (Exception e) {
                log.error("Falha ao gerar a conta do custo fixo {} para {}", custo.getId(), competencia, e);
            }
        }

        return geradas;
    }

    private boolean gerarContaDoMes(CustoFixo custo, YearMonth competencia) {
        // dia <= 28, então existe em todos os meses
        LocalDate vencimento = competencia.atDay(custo.getDiaVencimento());

        if (vencimento.isBefore(custo.getVigenteDesde())) {
            return false;
        }

        LocalDate primeiroDia = competencia.atDay(1);
        if (contaPendenteRepository.existsByCustoFixoIdAndCompetencia(custo.getId(), primeiroDia)) {
            return false;
        }

        ContaPendente conta = new ContaPendente();
        conta.setDescricao("Custo fixo - " + custo.getNome());
        conta.setValorTotal(custo.getValorMensal());
        conta.setNumeroParcelas(1);
        conta.setTipo(TipoTransacao.GASTO);
        conta.setFazenda(custo.getFazenda());
        conta.setNegocio(custo.getNegocio());
        conta.setSafra(custo.getSafra());
        conta.setProjeto(custo.getProjeto());
        conta.setObservacao(custo.getObservacao());
        conta.setAtivo(true);
        conta.setCustoFixo(custo);
        conta.setCompetencia(primeiroDia);

        ParcelaContaPendente parcela = new ParcelaContaPendente();
        parcela.setContaPendente(conta);
        parcela.setNumeroParcela(1);
        parcela.setValor(custo.getValorMensal());
        parcela.setDataVencimento(vencimento);
        parcela.setStatus(StatusParcela.PENDENTE);

        conta.setParcelas(new ArrayList<>(List.of(parcela)));

        contaPendenteRepository.save(conta);
        return true;
    }

    private CustoFixo buscarComAcesso(Long id, String numeroUsuarioLogado) {
        CustoFixo custo = custoFixoRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Custo fixo não encontrado"));
        fazendaAcessoHelper.validarAcesso(custo.getFazenda(), numeroUsuarioLogado);
        return custo;
    }

    private void aplicarDados(CustoFixo custo, CustoFixoRequest request) {
        if (request.nome() == null || request.nome().isBlank()) {
            throw new BusinessException("Informe o nome do custo fixo");
        }
        if (request.valorMensal() == null || request.valorMensal().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("O valor mensal deve ser maior que zero");
        }
        if (request.diaVencimento() == null
                || request.diaVencimento() < 1 || request.diaVencimento() > DIA_VENCIMENTO_MAX) {
            throw new BusinessException("O dia de vencimento deve estar entre 1 e " + DIA_VENCIMENTO_MAX);
        }

        int vinculos = (request.negocioId() != null ? 1 : 0)
                + (request.safraId() != null ? 1 : 0)
                + (request.projetoId() != null ? 1 : 0);
        if (vinculos > 1) {
            throw new BusinessException("Informe no máximo um vínculo: negócio, safra ou projeto");
        }

        custo.setNome(request.nome().trim());
        custo.setValorMensal(request.valorMensal());
        custo.setDiaVencimento(request.diaVencimento());
        custo.setObservacao(request.observacao());

        custo.setNegocio(request.negocioId() == null ? null
                : negocioRepository.findById(request.negocioId())
                .orElseThrow(() -> new NotFoundException("Negócio não encontrado")));

        custo.setSafra(request.safraId() == null ? null
                : safraRepository.findById(request.safraId())
                .orElseThrow(() -> new NotFoundException("Safra não encontrada")));

        custo.setProjeto(request.projetoId() == null ? null
                : projetoRepository.findById(request.projetoId())
                .orElseThrow(() -> new NotFoundException("Projeto não encontrado")));
    }

    private CustoFixoResponse toResponse(CustoFixo c) {
        return new CustoFixoResponse(
                c.getId(), c.getNome(), c.getValorMensal(), c.getDiaVencimento(), c.isAtivo(), c.getObservacao(),
                c.getFazenda().getId(),
                c.getNegocio() != null ? c.getNegocio().getId() : null,
                c.getNegocio() != null ? c.getNegocio().getNome() : null,
                c.getSafra() != null ? c.getSafra().getId() : null,
                c.getSafra() != null ? c.getSafra().getNome() : null,
                c.getProjeto() != null ? c.getProjeto().getId() : null,
                c.getProjeto() != null ? c.getProjeto().getNome() : null);
    }
}