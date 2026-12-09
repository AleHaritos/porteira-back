package com.example.fazendalosardo.model;

import com.example.fazendalosardo.model.safras.Safra;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "custo_fixo")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CustoFixo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nome", nullable = false, length = 150)
    private String nome;

    @Column(name = "valor_mensal", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorMensal;

    @Column(name = "dia_vencimento", nullable = false)
    private Integer diaVencimento;

    @Column(name = "ativo", nullable = false)
    private boolean ativo = true;

    @Column(name = "vigente_desde", nullable = false)
    private LocalDate vigenteDesde;

    @Column(name = "observacao", length = 500)
    private String observacao;

    @ManyToOne(optional = false)
    @JoinColumn(name = "fazenda_id", nullable = false)
    private Fazenda fazenda;

    @ManyToOne
    @JoinColumn(name = "negocio_id")
    private Negocio negocio;

    @ManyToOne
    @JoinColumn(name = "safra_id")
    private Safra safra;

    @ManyToOne
    @JoinColumn(name = "projeto_id")
    private Projeto projeto;
}