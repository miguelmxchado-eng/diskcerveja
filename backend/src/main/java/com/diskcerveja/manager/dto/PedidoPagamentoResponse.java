package com.diskcerveja.manager.dto;

import com.diskcerveja.manager.domain.enums.CartaoBandeira;
import com.diskcerveja.manager.domain.enums.CartaoModalidade;
import com.diskcerveja.manager.domain.enums.FormaPagamento;
import java.math.BigDecimal;

public record PedidoPagamentoResponse(
        FormaPagamento formaPagamento,
        BigDecimal valor,
        BigDecimal valorRecebido,
        BigDecimal troco,
        CartaoModalidade cartaoModalidade,
        CartaoBandeira cartaoBandeira,
        boolean cartaoNitro,
        BigDecimal taxaPercentual,
        BigDecimal taxaValor) {}
