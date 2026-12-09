package com.example.fazendalosardo.repository.financeiro;

import com.example.fazendalosardo.dto.financeiro.ItemFornecedorPendenteResponse;
import com.example.fazendalosardo.dto.financeiro.ParcelaContaPendenteResponse;
import com.example.fazendalosardo.model.enums.StatusParcela;
import com.example.fazendalosardo.model.enums.TipoTransacao;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class ContaPendenteListagemRepository {

    private final JdbcTemplate jdbcTemplate;

    /**
     * Vencimento de um débito lançado por data (manutenção à vista, conta lançada): próxima ocorrência
     * do dia de vencimento do fornecedor (hoje conta); sem dia cadastrado, a própria data do lançamento.
     * Depende do alias "f" (fornecedores) na consulta que o usa.
     */
    private static String vencimentoAPartirDe(String coluna) {
        return """
                CASE
                    WHEN f.dia_vencimento IS NULL THEN %1$s
                    WHEN EXTRACT(DAY FROM %1$s) <= f.dia_vencimento
                        THEN make_date(CAST(EXTRACT(YEAR FROM %1$s) AS int),
                                       CAST(EXTRACT(MONTH FROM %1$s) AS int),
                                       f.dia_vencimento)
                    ELSE make_date(CAST(EXTRACT(YEAR FROM %1$s + INTERVAL '1 month') AS int),
                                   CAST(EXTRACT(MONTH FROM %1$s + INTERVAL '1 month') AS int),
                                   f.dia_vencimento)
                END""".formatted(coluna);
    }

    /**
     * Tudo que se deve a fornecedores, item a item, nas mesmas quatro origens do detalhe do fornecedor
     * (manutenção de veículo, de equipamento, conta lançada e parcela de manutenção parcelada).
     * Parâmetros (12): fazenda, status, status, repetidos para cada origem.
     * Itens baixados só entram se já passaram por uma baixa (data_baixa preenchida).
     */
    private static final String ITENS_FORNECEDOR_SQL = """
            SELECT m.fornecedor_id AS fornecedor_id, f.nome AS fornecedor_nome, f.dia_vencimento AS dia_vencimento,
                   %s AS vencimento, m.valor AS valor, m.status_pagamento AS status, m.data_baixa AS data_baixa,
                   'VEICULO' AS origem_item, m.id AS item_id,
                   COALESCE(m.descricao, 'Manutenção') || ' - ' || v.nome AS descricao
            FROM manutencoes m
            JOIN veiculos v ON v.id = m.veiculo_id
            JOIN fornecedores f ON f.id = m.fornecedor_id
            WHERE f.fazenda_id = ? AND m.ativo = true
              AND (CAST(? AS varchar) IS NULL OR m.status_pagamento = ?)
              AND (m.status_pagamento = 'PENDENTE' OR m.data_baixa IS NOT NULL)

            UNION ALL

            SELECT me.fornecedor_id, f.nome, f.dia_vencimento,
                   %s, me.valor, me.status_pagamento, me.data_baixa,
                   'EQUIPAMENTO', me.id,
                   COALESCE(me.descricao, 'Manutenção') || ' - ' || e.nome
            FROM manutencoes_equipamento me
            JOIN equipamentos e ON e.id = me.equipamento_id
            JOIN fornecedores f ON f.id = me.fornecedor_id
            WHERE f.fazenda_id = ? AND me.ativo = true
              AND (CAST(? AS varchar) IS NULL OR me.status_pagamento = ?)
              AND (me.status_pagamento = 'PENDENTE' OR me.data_baixa IS NOT NULL)

            UNION ALL

            SELECT cf.fornecedor_id, f.nome, f.dia_vencimento,
                   %s, cf.valor, cf.status_pagamento, cf.data_baixa,
                   'CONTA_FORNECEDOR', cf.id, cf.descricao
            FROM contas_fornecedor cf
            JOIN fornecedores f ON f.id = cf.fornecedor_id
            WHERE f.fazenda_id = ?
              AND (CAST(? AS varchar) IS NULL OR cf.status_pagamento = ?)
              AND (cf.status_pagamento = 'PENDENTE' OR cf.data_baixa IS NOT NULL)

            UNION ALL

            SELECT mp.fornecedor_id, f.nome, f.dia_vencimento,
                   p.data_vencimento, p.valor, p.status, p.data_baixa,
                   'MANUTENCAO', p.id,
                   COALESCE(mp.descricao, 'Manutenção') || ' - ' || COALESCE(v.nome, e.nome)
                       || ' (' || CAST(p.numero_parcela AS varchar) || '/' || CAST(mp.numero_parcelas AS varchar) || ')'
            FROM parcelas_manutencao p
            JOIN manutencoes_parceladas mp ON mp.id = p.manutencao_parcelada_id
            JOIN fornecedores f ON f.id = mp.fornecedor_id
            LEFT JOIN veiculos v ON v.id = mp.veiculo_id
            LEFT JOIN equipamentos e ON e.id = mp.equipamento_id
            WHERE f.fazenda_id = ? AND mp.ativo = true
              AND (CAST(? AS varchar) IS NULL OR p.status = ?)
            """.formatted(
            vencimentoAPartirDe("m.data"),
            vencimentoAPartirDe("me.data"),
            vencimentoAPartirDe("cf.data"));

    private static final String UNION_SQL = """
            SELECT 'CONTA' AS origem, p.id AS id, p.numero_parcela AS numero_parcela,
                   c.numero_parcelas AS total_parcelas, p.valor AS valor,
                   p.data_vencimento AS data_vencimento, p.status AS status, p.data_baixa AS data_baixa,
                   c.tipo AS tipo, c.id AS conta_pendente_id, c.descricao AS descricao,
                   n.nome AS negocio_nome, s.nome AS safra_nome, pr.nome AS projeto_nome,
                   CAST(NULL AS varchar) AS competencia, CAST(1 AS bigint) AS quantidade_itens
            FROM parcela_conta_pendente p
            JOIN conta_pendente c ON c.id = p.conta_pendente_id
            LEFT JOIN negocio n ON n.id = c.negocio_id
            LEFT JOIN safras s ON s.id = c.safra_id
            LEFT JOIN projeto pr ON pr.id = c.projeto_id
            WHERE c.fazenda_id = ? AND c.ativo = true
              AND (CAST(? AS varchar) IS NULL OR p.status = ?)
              AND (CAST(? AS varchar) IS NULL OR c.tipo = ?)
              AND (CAST(? AS date) IS NULL OR p.data_vencimento >= ?)
              AND (CAST(? AS date) IS NULL OR p.data_vencimento <= ?)

            UNION ALL

            SELECT 'MANUTENCAO' AS origem, p.id AS id, p.numero_parcela AS numero_parcela,
                   mp.numero_parcelas AS total_parcelas, p.valor AS valor,
                   p.data_vencimento AS data_vencimento, p.status AS status, p.data_baixa AS data_baixa,
                   'GASTO' AS tipo, mp.id AS conta_pendente_id,
                   COALESCE(mp.descricao, 'Manutenção') || ' - ' || COALESCE(v.nome, e.nome) AS descricao,
                   n2.nome AS negocio_nome, s2.nome AS safra_nome, pr2.nome AS projeto_nome,
                   CAST(NULL AS varchar) AS competencia, CAST(1 AS bigint) AS quantidade_itens
            FROM parcelas_manutencao p
            JOIN manutencoes_parceladas mp ON mp.id = p.manutencao_parcelada_id
            LEFT JOIN veiculos v ON v.id = mp.veiculo_id
            LEFT JOIN equipamentos e ON e.id = mp.equipamento_id
            LEFT JOIN negocio n2 ON n2.id = mp.negocio_id
            LEFT JOIN safras s2 ON s2.id = mp.safra_id
            LEFT JOIN projeto pr2 ON pr2.id = mp.projeto_id
            WHERE mp.fazenda_id = ? AND mp.ativo = true
              AND mp.fornecedor_id IS NULL
              AND (CAST(? AS varchar) IS NULL OR p.status = ?)
              AND (CAST(? AS varchar) IS NULL OR 'GASTO' = ?)
              AND (CAST(? AS date) IS NULL OR p.data_vencimento >= ?)
              AND (CAST(? AS date) IS NULL OR p.data_vencimento <= ?)

            UNION ALL

            SELECT 'FORNECEDOR' AS origem, g.fornecedor_id AS id, 1 AS numero_parcela, 1 AS total_parcelas,
                   g.valor_total AS valor, g.data_vencimento AS data_vencimento, g.status AS status,
                   g.data_baixa AS data_baixa, 'GASTO' AS tipo, g.fornecedor_id AS conta_pendente_id,
                   g.fornecedor_nome AS descricao,
                   CAST(NULL AS varchar) AS negocio_nome, CAST(NULL AS varchar) AS safra_nome,
                   CAST(NULL AS varchar) AS projeto_nome,
                   g.competencia AS competencia, g.quantidade AS quantidade_itens
            FROM (
                SELECT i.fornecedor_id, i.fornecedor_nome, i.status,
                       to_char(i.vencimento, 'YYYY-MM') AS competencia,
                       SUM(i.valor) AS valor_total,
                       COUNT(*) AS quantidade,
                       MAX(i.data_baixa) AS data_baixa,
                       CASE
                           WHEN MAX(i.dia_vencimento) IS NULL THEN MIN(i.vencimento)
                           ELSE make_date(CAST(EXTRACT(YEAR FROM MIN(i.vencimento)) AS int),
                                          CAST(EXTRACT(MONTH FROM MIN(i.vencimento)) AS int),
                                          MAX(i.dia_vencimento))
                       END AS data_vencimento
                FROM (""" + ITENS_FORNECEDOR_SQL + """
                ) i
                GROUP BY i.fornecedor_id, i.fornecedor_nome, i.status, to_char(i.vencimento, 'YYYY-MM')
            ) g
            WHERE (CAST(? AS varchar) IS NULL OR 'GASTO' = ?)
              AND (CAST(? AS date) IS NULL OR g.data_vencimento >= ?)
              AND (CAST(? AS date) IS NULL OR g.data_vencimento <= ?)
            """;

    private static final RowMapper<ParcelaContaPendenteResponse> PARCELA_MAPPER = (rs, rowNum) ->
            new ParcelaContaPendenteResponse(
                    rs.getLong("id"),
                    rs.getInt("numero_parcela"),
                    rs.getInt("total_parcelas"),
                    rs.getBigDecimal("valor"),
                    rs.getObject("data_vencimento", LocalDate.class),
                    rs.getString("status"),
                    rs.getObject("data_baixa", LocalDate.class),
                    TipoTransacao.valueOf(rs.getString("tipo")),
                    rs.getLong("conta_pendente_id"),
                    rs.getString("descricao"),
                    rs.getString("negocio_nome"),
                    rs.getString("safra_nome"),
                    rs.getString("projeto_nome"),
                    rs.getString("origem"),
                    rs.getString("competencia"),
                    rs.getInt("quantidade_itens")
            );

    private static final RowMapper<ItemFornecedorPendenteResponse> ITEM_MAPPER = (rs, rowNum) ->
            new ItemFornecedorPendenteResponse(
                    rs.getString("origem_item"),
                    rs.getLong("item_id"),
                    rs.getString("descricao"),
                    rs.getObject("vencimento", LocalDate.class),
                    rs.getBigDecimal("valor"),
                    rs.getString("status"),
                    rs.getObject("data_baixa", LocalDate.class)
            );

    /** dataInicio e dataFim são opcionais (nulo = sem limite) e filtram pela data de vencimento. */
    public Page<ParcelaContaPendenteResponse> buscarPorFazenda(Long fazendaId, StatusParcela status, TipoTransacao tipo,
                                                               LocalDate dataInicio, LocalDate dataFim, Pageable pageable) {
        String statusParam = status != null ? status.name() : null;
        String tipoParam = tipo != null ? tipo.name() : null;

        Object[] filtros = new Object[]{
                // contas pendentes
                fazendaId, statusParam, statusParam, tipoParam, tipoParam,
                dataInicio, dataInicio, dataFim, dataFim,
                // manutenção parcelada sem fornecedor
                fazendaId, statusParam, statusParam, tipoParam, tipoParam,
                dataInicio, dataInicio, dataFim, dataFim,
                // fornecedor: manutenção de veículo, de equipamento, conta lançada e parcela parcelada
                fazendaId, statusParam, statusParam,
                fazendaId, statusParam, statusParam,
                fazendaId, statusParam, statusParam,
                fazendaId, statusParam, statusParam,
                // fornecedor: tipo e período (aplicado ao vencimento da linha agrupada)
                tipoParam, tipoParam,
                dataInicio, dataInicio, dataFim, dataFim
        };

        String sqlPaginado = UNION_SQL + " ORDER BY data_vencimento ASC, origem, id, competencia LIMIT ? OFFSET ?";

        List<Object> argsPaginado = new ArrayList<>(Arrays.asList(filtros));
        argsPaginado.add(pageable.getPageSize());
        argsPaginado.add(pageable.getOffset());

        List<ParcelaContaPendenteResponse> conteudo =
                jdbcTemplate.query(sqlPaginado, PARCELA_MAPPER, argsPaginado.toArray());

        String sqlContagem = "SELECT COUNT(*) FROM (" + UNION_SQL + ") AS total";
        Long total = jdbcTemplate.queryForObject(sqlContagem, Long.class, filtros);

        return new PageImpl<>(conteudo, pageable, total != null ? total : 0);
    }

    /** Itens que compõem a linha de um fornecedor em um mês (status nulo = todos). */
    public List<ItemFornecedorPendenteResponse> buscarItensFornecedor(Long fazendaId, Long fornecedorId,
                                                                      YearMonth competencia, StatusParcela status) {
        String statusParam = status != null ? status.name() : null;

        String sql = "SELECT i.* FROM (" + ITENS_FORNECEDOR_SQL + ") i "
                + "WHERE i.fornecedor_id = ? AND to_char(i.vencimento, 'YYYY-MM') = ? "
                + "ORDER BY i.vencimento, i.origem_item, i.item_id";

        return jdbcTemplate.query(sql, ITEM_MAPPER,
                fazendaId, statusParam, statusParam,
                fazendaId, statusParam, statusParam,
                fazendaId, statusParam, statusParam,
                fazendaId, statusParam, statusParam,
                fornecedorId, competencia.toString());
    }
}