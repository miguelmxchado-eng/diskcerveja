package com.diskcerveja.manager.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Compara o faturamento de hoje com o mesmo dia da semana passada, até o horário atual.
 * Ex.: sábado 17h — hoje R$ 400 · sábado passado até 17h R$ 500.
 */
public record ComparacaoSemanaPassadaDto(
        String diaSemana,
        String dataHoje,
        String dataSemanaPassada,
        String horarioCorte,
        int horaAtual,
        BigDecimal vendasHojeAteAgora,
        BigDecimal vendasSemanaPassadaAteAgora,
        BigDecimal vendasSemanaPassadaDiaTodo,
        List<PontoHoraComparacaoDto> porHora) {

    public record PontoHoraComparacaoDto(
            String rotulo, int hora, BigDecimal hojeAcumulado, BigDecimal semanaPassadaAcumulado) {}
}
