package com.diskcerveja.manager.dto;

import com.diskcerveja.manager.domain.enums.CartaoBandeira;
import com.diskcerveja.manager.domain.enums.CartaoModalidade;
import com.diskcerveja.manager.domain.enums.FormaPagamento;
import com.diskcerveja.manager.domain.enums.TipoPedido;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

public record PedidoRequest(
        Long clienteId,
        String clienteNome,
        String telefone,
        /** CPF/CNPJ opcional para NFC-e. */
        String cpfNaNota,
        @NotNull TipoPedido tipo,
        @NotNull FormaPagamento formaPagamento,
        String enderecoEntrega,
        BigDecimal taxaEntrega,
        @DecimalMin(value = "0.00", message = "Desconto não pode ser negativo") BigDecimal desconto,
        @DecimalMin(value = "0.00", message = "Valor adicional não pode ser negativo") BigDecimal valorAdicional,
        /** Usado quando o pagamento único é cartão (sem lista dividida). */
        CartaoModalidade cartaoModalidade,
        CartaoBandeira cartaoBandeira,
        Boolean cartaoNitro,
        String entregadorNome,
        @NotEmpty @Valid List<PedidoItemRequest> itens,
        @Valid List<PedidoPagamentoRequest> pagamentos) {}
