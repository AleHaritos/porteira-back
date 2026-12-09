package com.example.fazendalosardo.service.impl;

import com.example.fazendalosardo.dto.financeiro.BaixaFornecedorResponse;
import com.example.fazendalosardo.dto.financeiro.ContaPendenteRequest;
import com.example.fazendalosardo.dto.financeiro.ContaPendenteResponse;
import com.example.fazendalosardo.dto.financeiro.ItemFornecedorPendenteResponse;
import com.example.fazendalosardo.dto.financeiro.ParcelaContaPendenteResponse;
import com.example.fazendalosardo.exception.BusinessException;
import com.example.fazendalosardo.model.*;
import com.example.fazendalosardo.model.enums.StatusParcela;
import com.example.fazendalosardo.model.enums.TipoTransacao;
import com.example.fazendalosardo.model.safras.Safra;
import com.example.fazendalosardo.repository.FazendaColaboradorRepository;
import com.example.fazendalosardo.repository.FazendaRepository;
import com.example.fazendalosardo.repository.NegocioRepository;
import com.example.fazendalosardo.repository.financeiro.ContaPendenteListagemRepository;
import com.example.fazendalosardo.repository.financeiro.ContaPendenteRepository;
import com.example.fazendalosardo.repository.financeiro.ParcelaContaPendenteRepository;
import com.example.fazendalosardo.repository.financeiro.TransacaoRepository;
import com.example.fazendalosardo.repository.safras.SafraRepository;
import com.example.fazendalosardo.service.ContaFornecedorService;
import com.example.fazendalosardo.service.ContaPendenteService;
import com.example.fazendalosardo.service.ManutencaoEquipamentoService;
import com.example.fazendalosardo.service.ManutencaoParceladaService;
import com.example.fazendalosardo.service.ManutencaoService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ContaPendenteServiceImpl implements ContaPendenteService {

    // Origens dos itens que compõem a linha de um fornecedor (iguais às do ContaPendenteListagemRepository)
    private static final String ORIGEM_ITEM_MANUTENCAO = "MANUTENCAO";
    private static final String ORIGEM_ITEM_CONTA_FORNECEDOR = "CONTA_FORNECEDOR";
    private static final String ORIGEM_ITEM_VEICULO = "VEICULO";
    private static final String ORIGEM_ITEM_EQUIPAMENTO = "EQUIPAMENTO";

    private final ContaPendenteRepository contaPendenteRepository;
    private final ParcelaContaPendenteRepository parcelaContaPendenteRepository;
    private final FazendaColaboradorRepository fazendaColaboradorRepository;
    private final TransacaoRepository transacaoRepository;
    private final FazendaRepository fazendaRepository;
    private final NegocioRepository negocioRepository;
    private final SafraRepository safraRepository;
    private final ContaPendenteListagemRepository contaPendenteListagemRepository;
    private final ManutencaoParceladaService manutencaoParceladaService;
    private final ManutencaoService manutencaoService;
    private final ManutencaoEquipamentoService manutencaoEquipamentoService;
    private final ContaFornecedorService contaFornecedorService;


    @Override
    public ContaPendenteResponse salvar(ContaPendenteRequest request, String numeroUsuarioLogado) {
        Fazenda fazenda = fazendaRepository.findById(request.fazendaId())
                .orElseThrow(() -> new EntityNotFoundException("Fazenda não encontrada"));

        validarAcesso(fazenda, numeroUsuarioLogado);

        boolean temNegocio = request.negocioId() != null;
        boolean temSafra = request.safraId() != null;
        if (temNegocio == temSafra) {
            throw new IllegalArgumentException("Informe exatamente um vínculo: negócio ou safra");
        }

        if (request.valoresParcelas() == null || request.valoresParcelas().isEmpty()) {
            throw new IllegalArgumentException("Informe ao menos uma parcela");
        }

        BigDecimal valorTotal = request.valoresParcelas().stream().reduce(BigDecimal.ZERO, BigDecimal::add);

        ContaPendente conta = new ContaPendente();
        conta.setDescricao(request.descricao());
        conta.setValorTotal(valorTotal);
        conta.setNumeroParcelas(request.valoresParcelas().size());
        conta.setTipo(request.tipo());
        conta.setFazenda(fazenda);
        conta.setObservacao(request.observacao());
        conta.setAtivo(true);

        if (temNegocio) {
            Negocio negocio = negocioRepository.findById(request.negocioId())
                    .orElseThrow(() -> new EntityNotFoundException("Negócio não encontrado"));
            conta.setNegocio(negocio);
        } else {
            Safra safra = safraRepository.findById(request.safraId())
                    .orElseThrow(() -> new EntityNotFoundException("Safra não encontrada"));
            conta.setSafra(safra);
        }

        conta.setParcelas(gerarParcelas(conta, request.valoresParcelas(), request.primeiraDataVencimento()));

        return toContaResponse(contaPendenteRepository.save(conta));
    }

    private List<ParcelaContaPendente> gerarParcelas(ContaPendente conta, List<BigDecimal> valoresParcelas,
                                                     LocalDate primeiraDataVencimento) {
        List<ParcelaContaPendente> parcelas = new ArrayList<>();

        for (int i = 0; i < valoresParcelas.size(); i++) {
            ParcelaContaPendente parcela = new ParcelaContaPendente();
            parcela.setContaPendente(conta);
            parcela.setNumeroParcela(i + 1);
            parcela.setDataVencimento(primeiraDataVencimento.plusMonths(i));
            parcela.setStatus(StatusParcela.PENDENTE);
            parcela.setValor(valoresParcelas.get(i));
            parcelas.add(parcela);
        }

        return parcelas;
    }

    @Override
    public Page<ParcelaContaPendenteResponse> buscarParcelasPorFazenda(Long fazendaId, StatusParcela status, TipoTransacao tipo,
                                                                       LocalDate dataInicio, LocalDate dataFim,
                                                                       Pageable pageable, String numeroUsuarioLogado) {
        Fazenda fazenda = fazendaRepository.findById(fazendaId)
                .orElseThrow(() -> new EntityNotFoundException("Fazenda não encontrada"));

        validarAcesso(fazenda, numeroUsuarioLogado);

        if (dataInicio != null && dataFim != null && dataInicio.isAfter(dataFim)) {
            throw new BusinessException("A data inicial não pode ser maior que a data final");
        }

        return contaPendenteListagemRepository.buscarPorFazenda(fazendaId, status, tipo, dataInicio, dataFim, pageable);
    }

    @Override
    public ParcelaContaPendenteResponse darBaixa(Long parcelaId, LocalDate dataBaixa, String numeroUsuarioLogado) {
        ParcelaContaPendente parcela = parcelaContaPendenteRepository.findById(parcelaId)
                .orElseThrow(() -> new EntityNotFoundException("Parcela não encontrada"));

        ContaPendente conta = parcela.getContaPendente();
        validarAcesso(conta.getFazenda(), numeroUsuarioLogado);

        if (parcela.getStatus() == StatusParcela.BAIXADO) {
            throw new IllegalStateException("Parcela já foi baixada");
        }

        LocalDate dataEfetiva = dataBaixa != null ? dataBaixa : LocalDate.now();

        Transacao transacao = new Transacao();
        transacao.setData(dataEfetiva);
        transacao.setValor(parcela.getValor());
        transacao.setTipo(conta.getTipo());
        transacao.setDescricao(formatarDescricaoTransacao(conta, parcela));
        transacao.setFazenda(conta.getFazenda());
        transacao.setNegocio(conta.getNegocio());
        transacao.setSafra(conta.getSafra());
        transacao.setProjeto(conta.getProjeto());
        transacao.setAtivo(true);

        transacaoRepository.save(transacao);

        parcela.setStatus(StatusParcela.BAIXADO);
        parcela.setDataBaixa(dataEfetiva);
        parcela.setTransacao(transacao);
        parcelaContaPendenteRepository.save(parcela);

        return toParcelaResponse(parcela);
    }

    @Override
    public List<ItemFornecedorPendenteResponse> listarItensFornecedor(Long fazendaId, Long fornecedorId, YearMonth competencia,
                                                                      StatusParcela status, String numeroUsuarioLogado) {
        Fazenda fazenda = fazendaRepository.findById(fazendaId)
                .orElseThrow(() -> new EntityNotFoundException("Fazenda não encontrada"));

        validarAcesso(fazenda, numeroUsuarioLogado);

        return contaPendenteListagemRepository.buscarItensFornecedor(fazendaId, fornecedorId, competencia, status);
    }

    /**
     * Baixa todos os itens pendentes do fornecedor no mês, delegando para a baixa de cada origem
     * (a mesma do botão "Pagar" da tela do fornecedor: uma transação de gasto por item).
     * Tudo ou nada: se um item falhar, nenhum é baixado.
     */
    @Override
    @Transactional
    public BaixaFornecedorResponse darBaixaFornecedor(Long fazendaId, Long fornecedorId, YearMonth competencia,
                                                      LocalDate dataBaixa, String numeroUsuarioLogado) {
        Fazenda fazenda = fazendaRepository.findById(fazendaId)
                .orElseThrow(() -> new EntityNotFoundException("Fazenda não encontrada"));

        validarAcesso(fazenda, numeroUsuarioLogado);

        List<ItemFornecedorPendenteResponse> itens = contaPendenteListagemRepository
                .buscarItensFornecedor(fazendaId, fornecedorId, competencia, StatusParcela.PENDENTE);

        if (itens.isEmpty()) {
            throw new BusinessException("Não há itens pendentes deste fornecedor no mês informado");
        }

        BigDecimal total = BigDecimal.ZERO;

        for (ItemFornecedorPendenteResponse item : itens) {
            switch (item.origem()) {
                case ORIGEM_ITEM_VEICULO ->
                        manutencaoService.darBaixa(item.id(), dataBaixa, numeroUsuarioLogado);
                case ORIGEM_ITEM_EQUIPAMENTO ->
                        manutencaoEquipamentoService.darBaixa(item.id(), dataBaixa, numeroUsuarioLogado);
                case ORIGEM_ITEM_CONTA_FORNECEDOR ->
                        contaFornecedorService.darBaixa(item.id(), dataBaixa, numeroUsuarioLogado);
                case ORIGEM_ITEM_MANUTENCAO ->
                        manutencaoParceladaService.darBaixa(item.id(), dataBaixa, numeroUsuarioLogado);
                default -> throw new IllegalStateException("Origem de item desconhecida: " + item.origem());
            }
            total = total.add(item.valor());
        }

        return new BaixaFornecedorResponse(itens.size(), total);
    }

    private String formatarDescricaoTransacao(ContaPendente conta, ParcelaContaPendente parcela) {
        String base = (conta.getDescricao() == null || conta.getDescricao().isBlank())
                ? "Conta pendente" : conta.getDescricao();

        return conta.getNumeroParcelas() > 1
                ? "%s (Parcela %d/%d)".formatted(base, parcela.getNumeroParcela(), conta.getNumeroParcelas())
                : base;
    }

    private ContaPendenteResponse toContaResponse(ContaPendente c) {
        return new ContaPendenteResponse(
                c.getId(), c.getDescricao(), c.getValorTotal(), c.getNumeroParcelas(), c.getTipo(),
                c.getFazenda().getId(),
                c.getNegocio() != null ? c.getNegocio().getId() : null,
                c.getNegocio() != null ? c.getNegocio().getNome() : null,
                c.getSafra() != null ? c.getSafra().getId() : null,
                c.getSafra() != null ? c.getSafra().getNome() : null,
                c.getObservacao());
    }

    private ParcelaContaPendenteResponse toParcelaResponse(ParcelaContaPendente p) {
        ContaPendente conta = p.getContaPendente();
        return new ParcelaContaPendenteResponse(
                p.getId(), p.getNumeroParcela(), conta.getNumeroParcelas(), p.getValor(), p.getDataVencimento(),
                p.getStatus().name(), p.getDataBaixa(), conta.getTipo(), conta.getId(), conta.getDescricao(),
                conta.getNegocio() != null ? conta.getNegocio().getNome() : null,
                conta.getSafra() != null ? conta.getSafra().getNome() : null,
                conta.getProjeto() != null ? conta.getProjeto().getNome() : null,
                "CONTA", null, 1);
    }

    private void validarAcesso(Fazenda fazenda, String numeroUsuarioLogado) {
        boolean ehDono = fazenda.getDono().getNumero().equals(numeroUsuarioLogado);
        boolean ehColaborador = fazendaColaboradorRepository
                .existsByFazendaIdAndColaboradorNumero(fazenda.getId(), numeroUsuarioLogado);
        if (!ehDono && !ehColaborador) {
            throw new BusinessException("Você não tem permissão para gerenciar transações dessa fazenda");
        }
    }
}