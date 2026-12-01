package com.diskcerveja.manager.service;

import com.diskcerveja.manager.domain.enums.CartaoBandeira;
import com.diskcerveja.manager.domain.enums.CartaoModalidade;
import com.diskcerveja.manager.domain.enums.FormaPagamento;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Taxas da maquininha (InfinitePay / Nitro). PIX e dinheiro não têm taxa.
 *
 * <p>No PDV a taxa é embutida no preço do cartão (gross-up), para o líquido da venda
 * permanecer o valor dos produtos.
 *
 * <pre>
 * Visa/Master · débito 1,37% · crédito 3,15%
 * Elo/Amex    · débito 2,58% · crédito 4,91%
 * Nitro       · débito 2,79% · crédito 5,99%
 * </pre>
 */
@Service
public class TaxaCartaoService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    public BigDecimal percentual(
            FormaPagamento forma, CartaoModalidade modalidade, CartaoBandeira bandeira, boolean nitro) {
        if (forma != FormaPagamento.CARTAO || modalidade == null) {
            return ZERO;
        }
        if (nitro) {
            return modalidade == CartaoModalidade.DEBITO
                    ? bd("2.79")
                    : bd("5.99");
        }
        CartaoBandeira b = bandeira != null ? bandeira : CartaoBandeira.VISA_MASTER;
        if (b == CartaoBandeira.ELO_AMEX) {
            return modalidade == CartaoModalidade.DEBITO ? bd("2.58") : bd("4.91");
        }
        return modalidade == CartaoModalidade.DEBITO ? bd("1.37") : bd("3.15");
    }

    /**
     * Valor a cobrar na maquininha para, após a taxa %, sobrar aproximadamente {@code base}.
     * Fórmula: cobrado = base / (1 − taxa/100).
     */
    public BigDecimal valorCobradoComTaxaNoPreco(BigDecimal base, BigDecimal percentual) {
        BigDecimal b = dinheiro(base);
        if (b.signum() <= 0 || percentual == null || percentual.signum() <= 0) {
            return b;
        }
        BigDecimal fator = BigDecimal.ONE.subtract(
                percentual.divide(BigDecimal.valueOf(100), 8, RoundingMode.HALF_UP));
        if (fator.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Percentual de taxa inválido.");
        }
        return b.divide(fator, 2, RoundingMode.HALF_UP);
    }

    /** Diferença embutida no preço (cobrado − base). */
    public BigDecimal taxaEmbutida(BigDecimal base, BigDecimal cobrado) {
        BigDecimal b = dinheiro(base);
        BigDecimal c = dinheiro(cobrado);
        BigDecimal taxa = c.subtract(b);
        return taxa.signum() > 0 ? taxa : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal valorTaxa(BigDecimal valorPago, BigDecimal percentual) {
        if (valorPago == null || percentual == null || percentual.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return valorPago
                .multiply(percentual)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal dinheiro(BigDecimal valor) {
        if (valor == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return valor.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v).setScale(4, RoundingMode.HALF_UP);
    }
}
