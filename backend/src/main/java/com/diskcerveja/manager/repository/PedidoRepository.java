package com.diskcerveja.manager.repository;

import com.diskcerveja.manager.domain.entity.Pedido;
import com.diskcerveja.manager.domain.enums.FormaPagamento;
import com.diskcerveja.manager.domain.enums.StatusPedido;
import com.diskcerveja.manager.domain.enums.TipoPedido;
import com.diskcerveja.manager.dto.FormaPagamentoAgg;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PedidoRepository extends JpaRepository<Pedido, Long> {

    @Query(
            "select distinct p from Pedido p left join fetch p.itens i left join fetch i.produto left join fetch i.combo left join fetch p.entrega where p.id = :id")
    Optional<Pedido> findByIdWithItens(@Param("id") Long id);

    @Query(
            """
            select distinct p from Pedido p
            left join fetch p.itens i
            left join fetch i.produto
            left join fetch i.combo
            where p.id in :ids
            """)
    List<Pedido> findByIdInWithItens(@Param("ids") Collection<Long> ids);

    List<Pedido> findTop200ByOrderByDataHoraDesc();

    List<Pedido> findByStatusInAndDataHoraBefore(List<StatusPedido> statuses, Instant before);

    @Query(
            "select coalesce(sum(p.total),0) from Pedido p where p.status = 'ENTREGUE' and p.dataHora >= :inicio and p.dataHora < :fim")
    BigDecimal sumTotalEntreguesNoPeriodo(@Param("inicio") Instant inicio, @Param("fim") Instant fim);

    @Query("select coalesce(sum(p.total),0) from Pedido p where p.dataHora >= :inicio and p.dataHora < :fim")
    BigDecimal sumTotalPedidosNoPeriodo(@Param("inicio") Instant inicio, @Param("fim") Instant fim);

    @Query(
            """
            select coalesce(sum(i.custoUnitario * i.quantidade), 0)
            from PedidoItem i join i.pedido p
            where p.status = com.diskcerveja.manager.domain.enums.StatusPedido.ENTREGUE
              and p.dataHora >= :inicio and p.dataHora < :fim
            """)
    BigDecimal sumCustoEntreguesNoPeriodo(@Param("inicio") Instant inicio, @Param("fim") Instant fim);

    @Query(
            """
            select coalesce(sum(p.taxaCartao), 0)
            from Pedido p
            where p.status = com.diskcerveja.manager.domain.enums.StatusPedido.ENTREGUE
              and p.dataHora >= :inicio and p.dataHora < :fim
            """)
    BigDecimal sumTaxaCartaoEntreguesNoPeriodo(@Param("inicio") Instant inicio, @Param("fim") Instant fim);

    @Query(
            """
            select count(p) from Pedido p
            where p.status = com.diskcerveja.manager.domain.enums.StatusPedido.ENTREGUE
              and p.dataHora >= :inicio and p.dataHora < :fim
              and not exists (
                select 1 from MovimentoCaixa m
                where m.pedido = p
                  and m.tipo = com.diskcerveja.manager.domain.enums.TipoMovimentoCaixa.ENTRADA_VENDA
              )
            """)
    long countEntreguesSemCaixa(@Param("inicio") Instant inicio, @Param("fim") Instant fim);

    @Query("select count(p) from Pedido p where p.dataHora >= :inicio and p.dataHora < :fim")
    long countPedidosNoPeriodo(@Param("inicio") Instant inicio, @Param("fim") Instant fim);

    @Query(
            """
            select new com.diskcerveja.manager.dto.FormaPagamentoAgg(pg.formaPagamento, coalesce(sum(pg.valor),0))
            from PedidoPagamento pg join pg.pedido p
            where p.status = 'ENTREGUE'
              and p.dataHora >= :inicio and p.dataHora < :fim
            group by pg.formaPagamento
            """)
    List<FormaPagamentoAgg> sumByFormaPagamento(@Param("inicio") Instant inicio, @Param("fim") Instant fim);

    long countByStatusIn(List<StatusPedido> statuses);

    @Query("select count(p) from Pedido p where p.status in :statuses and p.dataHora < :limite")
    long countAtrasados(@Param("statuses") List<StatusPedido> statuses, @Param("limite") Instant limite);

    @Query("select p from Pedido p where p.dataHora >= :ini and p.dataHora < :fim order by p.dataHora desc")
    List<Pedido> findByDataHoraBetween(@Param("ini") Instant ini, @Param("fim") Instant fim);

    @Query(
            "select distinct p from Pedido p left join fetch p.itens i left join fetch i.produto left join fetch i.combo where p.dataHora >= :ini and p.dataHora < :fim")
    List<Pedido> findByDataHoraBetweenWithItens(@Param("ini") Instant ini, @Param("fim") Instant fim);

    @Query(
            value =
                    """
            select p from Pedido p
            where p.dataHora >= :ini and p.dataHora < :fim
              and (:status is null or p.status = :status)
              and (:tipo is null or p.tipo = :tipo)
              and (
                :pagamento is null
                or p.formaPagamento = :pagamento
                or exists (
                    select 1 from PedidoPagamento pg
                    where pg.pedido = p and pg.formaPagamento = :pagamento
                )
              )
              and (
                :q is null or :q = ''
                or (:qId is not null and p.id = :qId)
                or lower(coalesce(p.clienteNome, '')) like lower(concat('%', :q, '%'))
                or coalesce(p.telefone, '') like concat('%', :q, '%')
                or exists (
                  select 1 from PedidoItem i left join i.produto prod
                  where i.pedido = p and (
                    lower(coalesce(i.descricao, '')) like lower(concat('%', :q, '%'))
                    or lower(coalesce(prod.nome, '')) like lower(concat('%', :q, '%'))
                  )
                )
              )
            """,
            countQuery =
                    """
            select count(p) from Pedido p
            where p.dataHora >= :ini and p.dataHora < :fim
              and (:status is null or p.status = :status)
              and (:tipo is null or p.tipo = :tipo)
              and (
                :pagamento is null
                or p.formaPagamento = :pagamento
                or exists (
                    select 1 from PedidoPagamento pg
                    where pg.pedido = p and pg.formaPagamento = :pagamento
                )
              )
              and (
                :q is null or :q = ''
                or (:qId is not null and p.id = :qId)
                or lower(coalesce(p.clienteNome, '')) like lower(concat('%', :q, '%'))
                or coalesce(p.telefone, '') like concat('%', :q, '%')
                or exists (
                  select 1 from PedidoItem i left join i.produto prod
                  where i.pedido = p and (
                    lower(coalesce(i.descricao, '')) like lower(concat('%', :q, '%'))
                    or lower(coalesce(prod.nome, '')) like lower(concat('%', :q, '%'))
                  )
                )
              )
            """)
    Page<Pedido> searchHistorico(
            @Param("ini") Instant ini,
            @Param("fim") Instant fim,
            @Param("status") StatusPedido status,
            @Param("tipo") TipoPedido tipo,
            @Param("pagamento") FormaPagamento pagamento,
            @Param("q") String q,
            @Param("qId") Long qId,
            Pageable pageable);

    @Query(
            value =
                    """
            SELECT COALESCE(NULLIF(TRIM(i.descricao), ''), pr.nome, c.nome, 'Item') AS nome,
                   CAST(SUM(i.quantidade) AS bigint) AS unidades,
                   COALESCE(SUM(i.preco_unitario * i.quantidade), 0) AS valor
            FROM pedido_item i
            JOIN pedido p ON p.id = i.pedido_id
            LEFT JOIN produto pr ON pr.id = i.produto_id
            LEFT JOIN combo c ON c.id = i.combo_id
            WHERE p.status = 'ENTREGUE'
              AND p.data_hora >= :ini AND p.data_hora < :fim
            GROUP BY 1
            ORDER BY valor DESC
            LIMIT 8
            """,
            nativeQuery = true)
    List<Object[]> topProdutosEntregues(
            @Param("ini") java.sql.Timestamp ini, @Param("fim") java.sql.Timestamp fim);

    /**
     * Ranking completo de itens vendidos (pedidos entregues), agrupado por produto + forma de venda
     * (unidade/embalagem), combo ou descrição avulsa.
     */
    @Query(
            value =
                    """
            SELECT i.produto_id,
                   i.combo_id,
                   i.venda_unidade,
                   CASE WHEN i.produto_id IS NULL AND i.combo_id IS NULL
                        THEN COALESCE(NULLIF(TRIM(i.descricao), ''), 'Item') END AS descricao_avulsa,
                   COALESCE(MAX(NULLIF(TRIM(i.descricao), '')), MAX(pr.nome), MAX(c.nome), 'Item') AS nome,
                   COALESCE(MAX(pr.categoria), MAX(c.categoria), 'OUTROS') AS categoria,
                   CAST(SUM(i.quantidade) AS bigint) AS unidades,
                   COALESCE(SUM(i.preco_unitario * i.quantidade), 0) AS valor,
                   COALESCE(SUM(i.custo_unitario * i.quantidade), 0) AS custo,
                   CAST(COUNT(DISTINCT p.id) AS bigint) AS pedidos
            FROM pedido_item i
            JOIN pedido p ON p.id = i.pedido_id
            LEFT JOIN produto pr ON pr.id = i.produto_id
            LEFT JOIN combo c ON c.id = i.combo_id
            WHERE p.status = 'ENTREGUE'
              AND p.data_hora >= :ini AND p.data_hora < :fim
            GROUP BY 1, 2, 3, 4
            """,
            nativeQuery = true)
    List<Object[]> rankingItensEntregues(
            @Param("ini") java.sql.Timestamp ini, @Param("fim") java.sql.Timestamp fim);

    @Query(
            value =
                    """
            SELECT CAST((p.data_hora AT TIME ZONE 'America/Sao_Paulo') AS DATE) AS dia,
                   CAST(SUM(i.quantidade) AS bigint) AS unidades,
                   COALESCE(SUM(i.preco_unitario * i.quantidade), 0) AS valor
            FROM pedido_item i
            JOIN pedido p ON p.id = i.pedido_id
            WHERE p.status = 'ENTREGUE'
              AND p.data_hora >= :ini AND p.data_hora < :fim
            GROUP BY 1
            ORDER BY 1
            """,
            nativeQuery = true)
    List<Object[]> itensEntreguesPorDia(
            @Param("ini") java.sql.Timestamp ini, @Param("fim") java.sql.Timestamp fim);

    @Query(
            value =
                    """
            SELECT CAST((p.data_hora AT TIME ZONE 'America/Sao_Paulo') AS DATE) AS dia,
                   CAST(SUM(i.quantidade) AS bigint) AS unidades,
                   COALESCE(SUM(i.preco_unitario * i.quantidade), 0) AS valor
            FROM pedido_item i
            JOIN pedido p ON p.id = i.pedido_id
            WHERE p.status = 'ENTREGUE'
              AND p.data_hora >= :ini AND p.data_hora < :fim
              AND i.produto_id = :produtoId AND i.venda_unidade = :vendaUnidade
            GROUP BY 1
            ORDER BY 1
            """,
            nativeQuery = true)
    List<Object[]> produtoEntreguePorDia(
            @Param("ini") java.sql.Timestamp ini,
            @Param("fim") java.sql.Timestamp fim,
            @Param("produtoId") long produtoId,
            @Param("vendaUnidade") boolean vendaUnidade);

    @Query(
            value =
                    """
            SELECT CAST((p.data_hora AT TIME ZONE 'America/Sao_Paulo') AS DATE) AS dia,
                   CAST(SUM(i.quantidade) AS bigint) AS unidades,
                   COALESCE(SUM(i.preco_unitario * i.quantidade), 0) AS valor
            FROM pedido_item i
            JOIN pedido p ON p.id = i.pedido_id
            WHERE p.status = 'ENTREGUE'
              AND p.data_hora >= :ini AND p.data_hora < :fim
              AND i.combo_id = :comboId
            GROUP BY 1
            ORDER BY 1
            """,
            nativeQuery = true)
    List<Object[]> comboEntreguePorDia(
            @Param("ini") java.sql.Timestamp ini,
            @Param("fim") java.sql.Timestamp fim,
            @Param("comboId") long comboId);

    @Query(
            value =
                    """
            SELECT CAST((p.data_hora AT TIME ZONE 'America/Sao_Paulo') AS DATE) AS dia,
                   CAST(SUM(i.quantidade) AS bigint) AS unidades,
                   COALESCE(SUM(i.preco_unitario * i.quantidade), 0) AS valor
            FROM pedido_item i
            JOIN pedido p ON p.id = i.pedido_id
            WHERE p.status = 'ENTREGUE'
              AND p.data_hora >= :ini AND p.data_hora < :fim
              AND i.produto_id IS NULL AND i.combo_id IS NULL
              AND COALESCE(NULLIF(TRIM(i.descricao), ''), 'Item') = :descricao
            GROUP BY 1
            ORDER BY 1
            """,
            nativeQuery = true)
    List<Object[]> avulsoEntreguePorDia(
            @Param("ini") java.sql.Timestamp ini,
            @Param("fim") java.sql.Timestamp fim,
            @Param("descricao") String descricao);

    @Query(
            "select distinct p from Pedido p left join fetch p.entrega left join fetch p.usuario where p.tipo = :tipo and p.status in (:s1, :s2, :s3) order by p.dataHora desc")
    List<Pedido> findEntregaPainel(
            @Param("tipo") TipoPedido tipo,
            @Param("s1") StatusPedido s1,
            @Param("s2") StatusPedido s2,
            @Param("s3") StatusPedido s3);

    @Query(
            "select p from Pedido p where p.status = 'ENTREGUE' and p.dataHora >= :ini and p.dataHora < :fim order by p.dataHora desc")
    List<Pedido> findEntreguesNoPeriodo(@Param("ini") Instant ini, @Param("fim") Instant fim);

    @Query("select count(p) from Pedido p where p.status = :st and p.dataHora >= :i0 and p.dataHora < :i1")
    long countStatusNoPeriodo(
            @Param("st") StatusPedido st, @Param("i0") Instant i0, @Param("i1") Instant i1);

    @Query(
            value =
                    """
            SELECT
                CAST((p.data_hora AT TIME ZONE 'America/Sao_Paulo') AS DATE) AS dia,
                COALESCE(SUM(CASE WHEN p.status = 'ENTREGUE' THEN p.total ELSE 0 END), 0) AS vendas,
                COUNT(CASE WHEN p.status = 'CANCELADO' THEN 1 END) AS cancelamentos
            FROM pedido p
            WHERE p.data_hora >= :ini AND p.data_hora < :fim
            GROUP BY 1
            ORDER BY 1
            """,
            nativeQuery = true)
    List<Object[]> aggregateVendasCancelamentosPorDiaOperacao(
            @Param("ini") java.sql.Timestamp ini, @Param("fim") java.sql.Timestamp fim);

    @Query(
            value =
                    """
            SELECT CAST(date_trunc('month', p.data_hora AT TIME ZONE 'America/Sao_Paulo') AS date) AS mes,
                   COALESCE(SUM(CASE WHEN p.status = 'ENTREGUE' THEN p.total END), 0) AS vendas,
                   CAST(COALESCE(COUNT(*) FILTER (WHERE p.status = 'CANCELADO'), 0) AS bigint) AS cancelamentos
            FROM pedido p
            WHERE p.data_hora >= :ini AND p.data_hora < :fim
            GROUP BY 1
            ORDER BY 1
            """,
            nativeQuery = true)
    List<Object[]> aggregateVendasCancelamentosPorMesOperacao(
            @Param("ini") java.sql.Timestamp ini, @Param("fim") java.sql.Timestamp fim);

    @Query(
            value =
                    """
            SELECT CAST(date_trunc('week', p.data_hora AT TIME ZONE 'America/Sao_Paulo') AS date) AS semana,
                   COALESCE(SUM(CASE WHEN p.status = 'ENTREGUE' THEN p.total END), 0) AS vendas,
                   CAST(COALESCE(COUNT(*) FILTER (WHERE p.status = 'CANCELADO'), 0) AS bigint) AS cancelamentos
            FROM pedido p
            WHERE p.data_hora >= :ini AND p.data_hora < :fim
            GROUP BY 1
            ORDER BY 1
            """,
            nativeQuery = true)
    List<Object[]> aggregateVendasCancelamentosPorSemanaOperacao(
            @Param("ini") java.sql.Timestamp ini, @Param("fim") java.sql.Timestamp fim);

    @Query(
            value =
                    """
            SELECT i.produto_id AS produto_id,
                   COALESCE(NULLIF(TRIM(i.descricao), ''), pr.nome, 'Produto') AS nome,
                   CAST(SUM(i.quantidade) AS bigint) AS unidades,
                   COALESCE(SUM(i.preco_unitario * i.quantidade), 0) AS valor,
                   pr.estoque_atual AS estoque_atual,
                   pr.estoque_minimo AS estoque_minimo
            FROM pedido_item i
            JOIN pedido p ON p.id = i.pedido_id
            JOIN produto pr ON pr.id = i.produto_id
            WHERE p.status = 'ENTREGUE'
              AND p.data_hora >= :ini AND p.data_hora < :fim
              AND i.produto_id IS NOT NULL
              AND pr.ativo = TRUE
            GROUP BY i.produto_id, 2, pr.estoque_atual, pr.estoque_minimo
            ORDER BY unidades DESC, valor DESC
            LIMIT :limite
            """,
            nativeQuery = true)
    List<Object[]> topProdutosComEstoque(
            @Param("ini") java.sql.Timestamp ini,
            @Param("fim") java.sql.Timestamp fim,
            @Param("limite") int limite);

    @Query(
            value =
                    """
            SELECT i2.produto_id AS produto_id,
                   pr.nome AS nome,
                   pr.preco AS preco,
                   CAST(COUNT(DISTINCT i1.pedido_id) AS bigint) AS vezes,
                   pr.estoque_atual AS estoque_atual
            FROM pedido_item i1
            JOIN pedido_item i2
              ON i2.pedido_id = i1.pedido_id
             AND i2.produto_id IS NOT NULL
             AND i2.produto_id <> i1.produto_id
            JOIN pedido p ON p.id = i1.pedido_id
            JOIN produto pr ON pr.id = i2.produto_id AND pr.ativo = TRUE
            WHERE p.status = 'ENTREGUE'
              AND p.data_hora >= :ini AND p.data_hora < :fim
              AND i1.produto_id IN (:ids)
              AND i2.produto_id NOT IN (:ids)
              AND pr.estoque_atual > 0
            GROUP BY i2.produto_id, pr.nome, pr.preco, pr.estoque_atual
            ORDER BY vezes DESC, pr.nome ASC
            LIMIT :limite
            """,
            nativeQuery = true)
    List<Object[]> sugestoesLevaJunto(
            @Param("ini") java.sql.Timestamp ini,
            @Param("fim") java.sql.Timestamp fim,
            @Param("ids") Collection<Long> ids,
            @Param("limite") int limite);

    @Query(
            value =
                    """
            SELECT CAST(EXTRACT(HOUR FROM p.data_hora AT TIME ZONE 'America/Sao_Paulo') AS int) AS hora,
                   CAST(COUNT(*) AS bigint) AS quantidade
            FROM pedido p
            WHERE p.data_hora >= :ini AND p.data_hora < :fim
            GROUP BY 1
            ORDER BY 1
            """,
            nativeQuery = true)
    List<Object[]> countPedidosPorHoraOperacao(
            @Param("ini") java.sql.Timestamp ini, @Param("fim") java.sql.Timestamp fim);

    /** Faturamento entregue por hora (America/Sao_Paulo) no intervalo [ini, fim). */
    @Query(
            value =
                    """
            SELECT CAST(EXTRACT(HOUR FROM p.data_hora AT TIME ZONE 'America/Sao_Paulo') AS int) AS hora,
                   COALESCE(SUM(p.total), 0) AS valor
            FROM pedido p
            WHERE p.status = 'ENTREGUE'
              AND p.data_hora >= :ini AND p.data_hora < :fim
            GROUP BY 1
            ORDER BY 1
            """,
            nativeQuery = true)
    List<Object[]> sumTotalEntreguesPorHoraOperacao(
            @Param("ini") java.sql.Timestamp ini, @Param("fim") java.sql.Timestamp fim);

    @Query(
            value =
                    """
            SELECT CAST(COUNT(DISTINCT date_trunc(
                'hour', p.data_hora AT TIME ZONE 'America/Sao_Paulo'
            )) AS bigint)
            FROM pedido p
            WHERE p.data_hora >= :ini AND p.data_hora < :fim
            """,
            nativeQuery = true)
    Long countHorasComPedido(
            @Param("ini") java.sql.Timestamp ini, @Param("fim") java.sql.Timestamp fim);

    /**
     * Pedido pago (ou entregue) do WhatsApp — prova para reivindicar conta sem OTP.
     * Normaliza DDI 55 nos dois lados da comparação.
     */
    @Query(
            value =
                    """
                    SELECT * FROM pedido p
                    WHERE p.id = :pedidoId
                      AND p.status <> 'CANCELADO'
                      AND (p.pagamento_confirmado = true OR p.status = 'ENTREGUE')
                      AND (
                        CASE
                          WHEN length(regexp_replace(COALESCE(p.telefone, ''), '[^0-9]', '', 'g')) >= 12
                           AND regexp_replace(COALESCE(p.telefone, ''), '[^0-9]', '', 'g') LIKE '55%'
                          THEN substring(regexp_replace(COALESCE(p.telefone, ''), '[^0-9]', '', 'g') from 3)
                          ELSE regexp_replace(COALESCE(p.telefone, ''), '[^0-9]', '', 'g')
                        END
                      ) = :digits
                    LIMIT 1
                    """,
            nativeQuery = true)
    Optional<Pedido> findPedidoPagoPorIdETelefone(
            @Param("pedidoId") Long pedidoId, @Param("digits") String digits);
}
