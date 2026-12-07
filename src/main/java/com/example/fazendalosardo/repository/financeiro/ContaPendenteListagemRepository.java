package com.example.fazendalosardo.repository.financeiro;

import com.example.fazendalosardo.dto.financeiro.ParcelaContaPendenteResponse;
import com.example.fazendalosardo.model.enums.StatusParcela;
import com.example.fazendalosardo.model.enums.TipoTransacao;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class ContaPendenteListagemRepository {

    private final JdbcTemplate jdbcTemplate;

    private static final String UNION_SQL = """
            SELECT 'CONTA' AS origem, p.id AS id, p.numero_parcela AS numero_parcela,
                   c.numero_parcelas AS total_parcelas, p.valor AS valor,
                   p.data_vencimento AS data_vencimento, p.status AS status, p.data_baixa AS data_baixa,
                   c.tipo AS tipo, c.id AS conta_pendente_id, c.descricao AS descricao,
                   n.nome AS negocio_nome, s.nome AS safra_nome, CAST(NULL AS varchar) AS projeto_nome
            FROM parcela_conta_pendente p
            JOIN conta_pendente c ON c.id = p.conta_pendente_id
            LEFT JOIN negocio n ON n.id = c.negocio_id
            LEFT JOIN safras s ON s.id = c.safra_id
            WHERE c.fazenda_id = ? AND c.ativo = true
              AND (CAST(? AS varchar) IS NULL OR p.status = ?)
              AND (CAST(? AS varchar) IS NULL OR c.tipo = ?)

            UNION ALL

            SELECT 'MANUTENCAO' AS origem, p.id AS id, p.numero_parcela AS numero_parcela,
                   mp.numero_parcelas AS total_parcelas, p.valor AS valor,
                   p.data_vencimento AS data_vencimento, p.status AS status, p.data_baixa AS data_baixa,
                   'GASTO' AS tipo, mp.id AS conta_pendente_id,
                   COALESCE(mp.descricao, 'Manutenção') || ' - ' || COALESCE(v.nome, e.nome) AS descricao,
                   n2.nome AS negocio_nome, s2.nome AS safra_nome, pr2.nome AS projeto_nome
            FROM parcelas_manutencao p
            JOIN manutencoes_parceladas mp ON mp.id = p.manutencao_parcelada_id
            LEFT JOIN veiculos v ON v.id = mp.veiculo_id
            LEFT JOIN equipamentos e ON e.id = mp.equipamento_id
            LEFT JOIN negocio n2 ON n2.id = mp.negocio_id
            LEFT JOIN safras s2 ON s2.id = mp.safra_id
            LEFT JOIN projeto pr2 ON pr2.id = mp.projeto_id
            WHERE mp.fazenda_id = ? AND mp.ativo = true
              AND (CAST(? AS varchar) IS NULL OR p.status = ?)
              AND (CAST(? AS varchar) IS NULL OR 'GASTO' = ?)
            """;

    public Page<ParcelaContaPendenteResponse> buscarPorFazenda(Long fazendaId, StatusParcela status, TipoTransacao tipo, Pageable pageable) {
        String statusParam = status != null ? status.name() : null;
        String tipoParam = tipo != null ? tipo.name() : null;

        String sqlPaginado = UNION_SQL + " ORDER BY data_vencimento ASC, origem, id LIMIT ? OFFSET ?";

        List<ParcelaContaPendenteResponse> conteudo = jdbcTemplate.query(
                sqlPaginado,
                (rs, rowNum) -> new ParcelaContaPendenteResponse(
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
                        rs.getString("origem")
                ),
                fazendaId, statusParam, statusParam, tipoParam, tipoParam,
                fazendaId, statusParam, statusParam, tipoParam, tipoParam,
                pageable.getPageSize(), pageable.getOffset()
        );

        String sqlContagem = "SELECT COUNT(*) FROM (" + UNION_SQL + ") AS total";
        Long total = jdbcTemplate.queryForObject(
                sqlContagem, Long.class,
                fazendaId, statusParam, statusParam, tipoParam, tipoParam,
                fazendaId, statusParam, statusParam, tipoParam, tipoParam
        );

        return new PageImpl<>(conteudo, pageable, total != null ? total : 0);
    }
}