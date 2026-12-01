package com.diskcerveja.manager.domain.entity;

import com.diskcerveja.manager.domain.enums.CartaoBandeira;
import com.diskcerveja.manager.domain.enums.CartaoModalidade;
import com.diskcerveja.manager.domain.enums.FormaPagamento;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "pedido_pagamento")
public class PedidoPagamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id", nullable = false)
    private Pedido pedido;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_pagamento", nullable = false, length = 20)
    private FormaPagamento formaPagamento;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal valor;

    @Column(name = "valor_recebido", precision = 14, scale = 2)
    private BigDecimal valorRecebido;

    @Enumerated(EnumType.STRING)
    @Column(name = "cartao_modalidade", length = 20)
    private CartaoModalidade cartaoModalidade;

    @Enumerated(EnumType.STRING)
    @Column(name = "cartao_bandeira", length = 20)
    private CartaoBandeira cartaoBandeira;

    @Column(name = "cartao_nitro", nullable = false)
    private boolean cartaoNitro;

    @Column(name = "taxa_percentual", nullable = false, precision = 6, scale = 4)
    private BigDecimal taxaPercentual = BigDecimal.ZERO;

    @Column(name = "taxa_valor", nullable = false, precision = 14, scale = 2)
    private BigDecimal taxaValor = BigDecimal.ZERO;

    public Long getId() {
        return id;
    }

    public Pedido getPedido() {
        return pedido;
    }

    public void setPedido(Pedido pedido) {
        this.pedido = pedido;
    }

    public FormaPagamento getFormaPagamento() {
        return formaPagamento;
    }

    public void setFormaPagamento(FormaPagamento formaPagamento) {
        this.formaPagamento = formaPagamento;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public void setValor(BigDecimal valor) {
        this.valor = valor;
    }

    public BigDecimal getValorRecebido() {
        return valorRecebido;
    }

    public void setValorRecebido(BigDecimal valorRecebido) {
        this.valorRecebido = valorRecebido;
    }

    public CartaoModalidade getCartaoModalidade() {
        return cartaoModalidade;
    }

    public void setCartaoModalidade(CartaoModalidade cartaoModalidade) {
        this.cartaoModalidade = cartaoModalidade;
    }

    public CartaoBandeira getCartaoBandeira() {
        return cartaoBandeira;
    }

    public void setCartaoBandeira(CartaoBandeira cartaoBandeira) {
        this.cartaoBandeira = cartaoBandeira;
    }

    public boolean isCartaoNitro() {
        return cartaoNitro;
    }

    public void setCartaoNitro(boolean cartaoNitro) {
        this.cartaoNitro = cartaoNitro;
    }

    public BigDecimal getTaxaPercentual() {
        return taxaPercentual;
    }

    public void setTaxaPercentual(BigDecimal taxaPercentual) {
        this.taxaPercentual = taxaPercentual != null ? taxaPercentual : BigDecimal.ZERO;
    }

    public BigDecimal getTaxaValor() {
        return taxaValor;
    }

    public void setTaxaValor(BigDecimal taxaValor) {
        this.taxaValor = taxaValor != null ? taxaValor : BigDecimal.ZERO;
    }
}
