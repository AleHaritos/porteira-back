package com.example.fazendalosardo.service.impl;

import com.example.fazendalosardo.dto.veiculos.ManutencaoParceladaRequest;
import com.example.fazendalosardo.dto.veiculos.ManutencaoParceladaResponse;
import com.example.fazendalosardo.dto.veiculos.ParcelaManutencaoResponse;
import com.example.fazendalosardo.exception.BusinessException;
import com.example.fazendalosardo.exception.NotFoundException;
import com.example.fazendalosardo.model.*;
import com.example.fazendalosardo.model.enums.StatusParcela;
import com.example.fazendalosardo.model.safras.Safra;
import com.example.fazendalosardo.repository.equipamento.EquipamentoRepository;
import com.example.fazendalosardo.repository.equipamento.FornecedorRepository;
import com.example.fazendalosardo.repository.veiculos.ManutencaoParceladaRepository;
import com.example.fazendalosardo.repository.veiculos.ParcelaManutencaoRepository;
import com.example.fazendalosardo.repository.veiculos.VeiculoRepository;
import com.example.fazendalosardo.service.ManutencaoParceladaService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ManutencaoParceladaServiceImpl implements ManutencaoParceladaService {

    private final ManutencaoParceladaRepository manutencaoParceladaRepository;
    private final ParcelaManutencaoRepository parcelaManutencaoRepository;
    private final VeiculoRepository veiculoRepository;
    private final EquipamentoRepository equipamentoRepository;
    private final FornecedorRepository fornecedorRepository;
    private final FazendaAcessoHelper fazendaAcessoHelper;
    private final VeiculoTransacaoHelper helper;

    @Override
    public ManutencaoParceladaResponse salvar(ManutencaoParceladaRequest request, String numeroUsuarioLogado) {
        Fazenda fazenda = fazendaAcessoHelper.buscarComAcesso(request.fazendaId(), numeroUsuarioLogado);

        boolean temVeiculo = request.veiculoId() != null;
        boolean temEquipamento = request.equipamentoId() != null;
        if (temVeiculo == temEquipamento) {
            throw new BusinessException("Informe exatamente um veículo ou um equipamento");
        }

        Veiculo veiculo = null;
        Equipamento equipamento = null;

        if (temVeiculo) {
            veiculo = veiculoRepository.findById(request.veiculoId())
                    .orElseThrow(() -> new NotFoundException("Veículo não encontrado"));
        } else {
            equipamento = equipamentoRepository.findById(request.equipamentoId())
                    .orElseThrow(() -> new NotFoundException("Equipamento não encontrado"));
        }

        // Fornecedor é opcional: parcelamento sem fornecedor usa a data da 1ª parcela informada
        Fornecedor fornecedor = request.fornecedorId() == null ? null
                : fornecedorRepository.findById(request.fornecedorId())
                .orElseThrow(() -> new NotFoundException("Fornecedor não encontrado"));

        helper.validarVinculoXor(request.negocioId(), request.safraId(), request.projetoId());
        Negocio negocio = helper.buscarNegocio(request.negocioId());
        Safra safra = helper.buscarSafra(request.safraId());
        Projeto projeto = helper.buscarProjeto(request.projetoId());

        if (request.valoresParcelas() == null || request.valoresParcelas().isEmpty()) {
            throw new BusinessException("Informe ao menos uma parcela");
        }

        BigDecimal valorTotal = request.valoresParcelas().stream().reduce(BigDecimal.ZERO, BigDecimal::add);

        ManutencaoParcelada manutencao = new ManutencaoParcelada();
        manutencao.setVeiculo(veiculo);
        manutencao.setEquipamento(equipamento);
        manutencao.setTipo(request.tipo());
        manutencao.setDescricao(request.descricao());
        manutencao.setValorTotal(valorTotal);
        manutencao.setNumeroParcelas(request.valoresParcelas().size());
        manutencao.setKmAtual(request.kmAtual());
        manutencao.setObservacao(request.observacao());
        manutencao.setFazenda(fazenda);
        manutencao.setFornecedor(fornecedor);
        manutencao.setNegocio(negocio);
        manutencao.setSafra(safra);
        manutencao.setProjeto(projeto);
        manutencao.setAtivo(true);
        manutencao.setParcelas(gerarParcelas(manutencao, request.valoresParcelas(),
                fornecedor != null ? fornecedor.getDiaVencimento() : null, request.primeiraDataVencimento()));

        return ManutencaoParceladaResponse.de(manutencaoParceladaRepository.save(manutencao));
    }

    /**
     * Fornecedor com dia de vencimento: todas as parcelas vencem nesse dia, mês a mês.
     * Sem fornecedor, ou fornecedor sem dia: primeira data informada + 1 mês por parcela.
     */
    private List<ParcelaManutencao> gerarParcelas(ManutencaoParcelada manutencao, List<BigDecimal> valoresParcelas,
                                                  Integer diaVencimento, LocalDate primeiraDataVencimento) {
        List<LocalDate> vencimentos = calcularVencimentos(valoresParcelas.size(), diaVencimento, primeiraDataVencimento);

        List<ParcelaManutencao> parcelas = new ArrayList<>();
        for (int i = 0; i < valoresParcelas.size(); i++) {
            ParcelaManutencao parcela = new ParcelaManutencao();
            parcela.setManutencaoParcelada(manutencao);
            parcela.setNumeroParcela(i + 1);
            parcela.setDataVencimento(vencimentos.get(i));
            parcela.setStatus(StatusParcela.PENDENTE);
            parcela.setValor(valoresParcelas.get(i));
            parcelas.add(parcela);
        }
        return parcelas;
    }

    private List<LocalDate> calcularVencimentos(int quantidade, Integer diaVencimento, LocalDate primeiraDataVencimento) {
        List<LocalDate> vencimentos = new ArrayList<>();

        if (diaVencimento == null) {
            if (primeiraDataVencimento == null) {
                throw new BusinessException("Informe a data de vencimento da primeira parcela");
            }
            for (int i = 0; i < quantidade; i++) {
                vencimentos.add(primeiraDataVencimento.plusMonths(i));
            }
            return vencimentos;
        }

        // Primeira parcela: próxima ocorrência do dia (hoje, se hoje for o dia)
        LocalDate hoje = LocalDate.now();
        YearMonth primeiroMes = hoje.getDayOfMonth() <= diaVencimento
                ? YearMonth.from(hoje)
                : YearMonth.from(hoje).plusMonths(1);

        for (int i = 0; i < quantidade; i++) {
            YearMonth mes = primeiroMes.plusMonths(i);
            // min(...) é só uma proteção: o cadastro já limita o dia a 1..28
            vencimentos.add(mes.atDay(Math.min(diaVencimento, mes.lengthOfMonth())));
        }
        return vencimentos;
    }

    @Override
    public Page<ParcelaManutencaoResponse> buscarParcelasPorFazenda(Long fazendaId, StatusParcela status, Pageable pageable, String numeroUsuarioLogado) {
        fazendaAcessoHelper.buscarComAcesso(fazendaId, numeroUsuarioLogado);
        return parcelaManutencaoRepository.buscarPorFazenda(fazendaId, status, pageable).map(ParcelaManutencaoResponse::de);
    }

    @Override
    public ParcelaManutencaoResponse darBaixa(Long parcelaId, LocalDate dataBaixa, String numeroUsuarioLogado) {
        ParcelaManutencao parcela = parcelaManutencaoRepository.findById(parcelaId)
                .orElseThrow(() -> new NotFoundException("Parcela não encontrada"));

        ManutencaoParcelada manutencao = parcela.getManutencaoParcelada();
        fazendaAcessoHelper.validarAcesso(manutencao.getFazenda(), numeroUsuarioLogado);

        if (parcela.getStatus() == StatusParcela.BAIXADO) {
            throw new BusinessException("Esta parcela já foi paga");
        }

        LocalDate dataEfetiva = dataBaixa != null ? dataBaixa : LocalDate.now();
        String ativoNome = manutencao.getVeiculo() != null ? manutencao.getVeiculo().getNome() : manutencao.getEquipamento().getNome();
        String descricaoBase = (manutencao.getDescricao() != null && !manutencao.getDescricao().isBlank())
                ? manutencao.getDescricao() : "Manutenção";
        String descricao = "%s - %s (Parcela %d/%d)".formatted(
                descricaoBase, ativoNome, parcela.getNumeroParcela(), manutencao.getNumeroParcelas());

        Transacao transacao = helper.gerarTransacaoGasto(
                manutencao.getFazenda(), manutencao.getNegocio(), manutencao.getSafra(), manutencao.getProjeto(),
                parcela.getValor(), dataEfetiva, descricao);

        parcela.setTransacao(transacao);
        parcela.setStatus(StatusParcela.BAIXADO);
        parcela.setDataBaixa(dataEfetiva);

        return ParcelaManutencaoResponse.de(parcelaManutencaoRepository.save(parcela));
    }
}