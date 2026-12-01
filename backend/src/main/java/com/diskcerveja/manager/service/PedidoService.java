package com.diskcerveja.manager.service;

import com.diskcerveja.manager.domain.entity.Cliente;
import com.diskcerveja.manager.domain.entity.Combo;
import com.diskcerveja.manager.domain.entity.Entrega;
import com.diskcerveja.manager.domain.entity.Pedido;
import com.diskcerveja.manager.domain.entity.PedidoItem;
import com.diskcerveja.manager.domain.entity.PedidoPagamento;
import com.diskcerveja.manager.domain.entity.Produto;
import com.diskcerveja.manager.domain.entity.Usuario;
import com.diskcerveja.manager.domain.enums.CartaoBandeira;
import com.diskcerveja.manager.domain.enums.CartaoModalidade;
import com.diskcerveja.manager.domain.enums.FormaPagamento;
import com.diskcerveja.manager.domain.enums.PerfilUsuario;
import com.diskcerveja.manager.domain.enums.StatusEntrega;
import com.diskcerveja.manager.domain.enums.StatusPedido;
import com.diskcerveja.manager.domain.enums.TipoPedido;
import com.diskcerveja.manager.dto.PedidoItemRequest;
import com.diskcerveja.manager.dto.PedidoPagamentoRequest;
import com.diskcerveja.manager.dto.PedidoRequest;
import com.diskcerveja.manager.dto.PedidoUpdateRequest;
import com.diskcerveja.manager.repository.ClienteRepository;
import com.diskcerveja.manager.repository.ComboRepository;
import com.diskcerveja.manager.repository.EntregaRepository;
import com.diskcerveja.manager.repository.PedidoRepository;
import com.diskcerveja.manager.repository.ProdutoRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PedidoService {

    private final PedidoRepository pedidoRepository;
    private final ProdutoRepository produtoRepository;
    private final ComboRepository comboRepository;
    private final EntregaRepository entregaRepository;
    private final ClienteRepository clienteRepository;
    private final ConfigSistemaService configSistemaService;
    private final CaixaSessaoService caixaSessaoService;
    private final EstoqueService estoqueService;
    private final NfcePedidoService nfcePedidoService;
    private final TaxaCartaoService taxaCartaoService;

    public PedidoService(
            PedidoRepository pedidoRepository,
            ProdutoRepository produtoRepository,
            ComboRepository comboRepository,
            EntregaRepository entregaRepository,
            ClienteRepository clienteRepository,
            ConfigSistemaService configSistemaService,
            CaixaSessaoService caixaSessaoService,
            EstoqueService estoqueService,
            NfcePedidoService nfcePedidoService,
            TaxaCartaoService taxaCartaoService) {
        this.pedidoRepository = pedidoRepository;
        this.produtoRepository = produtoRepository;
        this.comboRepository = comboRepository;
        this.entregaRepository = entregaRepository;
        this.clienteRepository = clienteRepository;
        this.configSistemaService = configSistemaService;
        this.caixaSessaoService = caixaSessaoService;
        this.estoqueService = estoqueService;
        this.nfcePedidoService = nfcePedidoService;
        this.taxaCartaoService = taxaCartaoService;
    }

    @Transactional(readOnly = true)
    public List<Pedido> listarRecentes() {
        return pedidoRepository.findTop200ByOrderByDataHoraDesc();
    }

    @Transactional(readOnly = true)
    public Pedido buscar(Long id) {
        return pedidoRepository
                .findByIdWithItens(id)
                .orElseThrow(() -> new IllegalArgumentException("Pedido não encontrado."));
    }

    @Transactional
    public Pedido criar(PedidoRequest dto, Usuario usuario) {
        return criar(dto, usuario, true);
    }

    /**
     * @param exigirCaixa quando false, permite criar pedido sem sessão de caixa
     *     (ex.: pedido do cardápio público).
     */
    @Transactional
    public Pedido criar(PedidoRequest dto, Usuario usuario, boolean exigirCaixa) {
        if (dto.tipo() == null || dto.formaPagamento() == null) {
            throw new IllegalArgumentException("Tipo e forma de pagamento são obrigatórios.");
        }
        if (exigirCaixa
                && configSistemaService.isCaixaObrigatorio()
                && caixaSessaoService.sessaoAbertaHoje() == null) {
            throw new IllegalStateException("Abra o caixa antes de registrar pedidos.");
        }
        validarItens(dto.itens());
        Pedido p = new Pedido();
        aplicarClienteNoPedido(p, dto);
        p.setCpfNaNota(normalizarCpfNaNota(dto.cpfNaNota()));
        p.setTipo(dto.tipo());
        p.setFormaPagamento(dto.formaPagamento());
        if (dto.enderecoEntrega() != null && !dto.enderecoEntrega().isBlank()) {
            p.setEnderecoEntrega(dto.enderecoEntrega().trim());
        } else if (p.getEnderecoEntrega() == null && p.getCliente() != null) {
            p.setEnderecoEntrega(p.getCliente().getEndereco());
        }
        p.setStatus(StatusPedido.ABERTO);
        p.setUsuario(usuario);
        aplicarItens(p, dto.itens());
        BigDecimal taxa = BigDecimal.ZERO;
        if (dto.tipo() == TipoPedido.ENTREGA) {
            taxa = dto.taxaEntrega() != null ? dto.taxaEntrega() : BigDecimal.ZERO;
            if (dto.enderecoEntrega() == null || dto.enderecoEntrega().isBlank()) {
                throw new IllegalArgumentException("Endereço de entrega é obrigatório para pedidos de entrega.");
            }
        }
        BigDecimal subtotal = calcularTotalItens(p);
        BigDecimal desconto = normalizarDesconto(dto.desconto(), subtotal);
        BigDecimal adicional = normalizarValorAdicional(dto.valorAdicional());
        p.setDesconto(desconto);
        p.setValorAdicional(adicional);
        p.setTotal(subtotal.subtract(desconto).add(taxa).add(adicional));
        aplicarPagamentos(
                p,
                dto.formaPagamento(),
                dto.pagamentos(),
                dto.cartaoModalidade(),
                dto.cartaoBandeira(),
                Boolean.TRUE.equals(dto.cartaoNitro()));
        Pedido salvo = pedidoRepository.save(p);
        if (dto.tipo() == TipoPedido.ENTREGA) {
            Entrega e = new Entrega();
            e.setPedido(salvo);
            e.setTaxaEntrega(taxa);
            e.setStatus(StatusEntrega.PENDENTE);
            if (dto.entregadorNome() != null) {
                e.setEntregadorNome(dto.entregadorNome());
            }
            entregaRepository.save(e);
        }
        return pedidoRepository.findByIdWithItens(salvo.getId()).orElse(salvo);
    }

    @Transactional
    public Pedido atualizar(Long id, PedidoUpdateRequest dto) {
        Pedido p = buscar(id);
        garantirEditavel(p);
        if (dto.clienteNome() != null) {
            p.setClienteNome(dto.clienteNome());
        }
        if (dto.telefone() != null) {
            p.setTelefone(dto.telefone());
        }
        if (dto.cpfNaNota() != null) {
            p.setCpfNaNota(normalizarCpfNaNota(dto.cpfNaNota()));
        }
        if (dto.tipo() != null) {
            p.setTipo(dto.tipo());
        }
        if (dto.formaPagamento() != null) {
            p.setFormaPagamento(dto.formaPagamento());
        }
        if (dto.enderecoEntrega() != null) {
            p.setEnderecoEntrega(dto.enderecoEntrega());
        }
        if (dto.itens() != null && !dto.itens().isEmpty()) {
            validarItens(dto.itens());
            p.getItens().clear();
            aplicarItens(p, dto.itens());
        }
        BigDecimal taxa = p.getTipo() == TipoPedido.ENTREGA
                ? (dto.taxaEntrega() != null ? dto.taxaEntrega() : BigDecimal.ZERO)
                : BigDecimal.ZERO;
        if (p.getTipo() == TipoPedido.ENTREGA) {
            Entrega e = entregaRepository.findByPedido_Id(p.getId()).orElseGet(() -> {
                Entrega n = new Entrega();
                n.setPedido(p);
                n.setStatus(StatusEntrega.PENDENTE);
                return n;
            });
            e.setTaxaEntrega(taxa);
            if (dto.entregadorNome() != null) {
                e.setEntregadorNome(dto.entregadorNome());
            }
            entregaRepository.save(e);
        }
        p.setTotal(calcularTotalItens(p).add(taxa));
        if (dto.pagamentos() != null && !dto.pagamentos().isEmpty()) {
            aplicarPagamentos(p, dto.formaPagamento(), dto.pagamentos(), null, null, false);
        } else if (dto.formaPagamento() != null) {
            aplicarPagamentos(p, dto.formaPagamento(), null, null, null, false);
        } else {
            validarSomaPagamentosExistentes(p);
        }
        return pedidoRepository.save(p);
    }

    @Transactional
    public Pedido mudarStatus(Long id, StatusPedido novo, Usuario usuario) {
        Pedido p = buscar(id);
        StatusPedido atual = p.getStatus();
        if (atual == novo) {
            return p;
        }
        if (atual == StatusPedido.CANCELADO) {
            throw new IllegalStateException("Pedido cancelado não pode ser alterado.");
        }
        if (atual == StatusPedido.ENTREGUE && novo != StatusPedido.CANCELADO) {
            throw new IllegalStateException("Pedido entregue só pode ser cancelado.");
        }
        if (novo == StatusPedido.CANCELADO) {
            if ("AUTORIZADA".equalsIgnoreCase(p.getNfceStatus())) {
                throw new IllegalStateException(
                        "Este pedido tem NFC-e autorizada. Cancele a nota no Histórico antes de cancelar o pedido.");
            }
            if (p.isEstoqueBaixado()) {
                estoqueService.estornarPorPedido(p, usuario);
                p.setEstoqueBaixado(false);
            }
            if (atual == StatusPedido.ENTREGUE) {
                caixaSessaoService.estornarVendaPedido(p);
            }
            p.setStatus(StatusPedido.CANCELADO);
        } else if (novo == StatusPedido.ENTREGUE) {
            if (!p.isEstoqueBaixado()) {
                estoqueService.baixarPorPedido(p, usuario);
                p.setEstoqueBaixado(true);
            }
            p.setStatus(StatusPedido.ENTREGUE);
            caixaSessaoService.registrarVendaPedido(p);
            Pedido salvoEntregue = pedidoRepository.save(p);
            if (p.getTipo() == TipoPedido.ENTREGA) {
                Entrega e = obterOuCriarEntrega(salvoEntregue);
                e.setStatus(StatusEntrega.CONCLUIDA);
                e.setHorarioEntrega(Instant.now());
                entregaRepository.save(e);
            }
            nfcePedidoService.agendarAposEntrega(salvoEntregue.getId());
            return pedidoRepository.findByIdWithItens(salvoEntregue.getId()).orElse(salvoEntregue);
        } else {
            p.setStatus(novo);
        }
        if (p.getTipo() == TipoPedido.ENTREGA) {
            Entrega e = obterOuCriarEntrega(p);
            if (novo == StatusPedido.SAIU_ENTREGA) {
                e.setStatus(StatusEntrega.EM_ROTA);
                e.setHorarioSaida(Instant.now());
                if (usuario != null && usuario.getPerfil() == PerfilUsuario.ENTREGADOR) {
                    e.setEntregador(usuario);
                    e.setEntregadorNome(usuario.getNome());
                } else if (usuario != null
                        && (e.getEntregadorNome() == null || e.getEntregadorNome().isBlank())) {
                    e.setEntregadorNome(usuario.getNome());
                }
            }
            if (novo == StatusPedido.CANCELADO) {
                e.setStatus(StatusEntrega.CANCELADA);
            }
            entregaRepository.save(e);
        }
        return pedidoRepository.save(p);
    }

    public Pedido reemitirNfce(Long id) {
        return nfcePedidoService.reemitir(id);
    }

    public Pedido cancelarNfce(Long id, String justificativa) {
        return nfcePedidoService.cancelar(id, justificativa);
    }

    private static String normalizarCpfNaNota(String cpf) {
        if (cpf == null || cpf.isBlank()) {
            return null;
        }
        String d = cpf.replaceAll("\\D", "");
        return d.isBlank() ? null : d;
    }

    private Entrega obterOuCriarEntrega(Pedido p) {
        return entregaRepository
                .findByPedido_Id(p.getId())
                .orElseGet(() -> {
                    Entrega n = new Entrega();
                    n.setPedido(p);
                    n.setStatus(StatusEntrega.PENDENTE);
                    BigDecimal subtotal = calcularTotalItens(p);
                    BigDecimal desc = p.getDesconto() != null ? p.getDesconto() : BigDecimal.ZERO;
                    BigDecimal adicional =
                            p.getValorAdicional() != null ? p.getValorAdicional() : BigDecimal.ZERO;
                    BigDecimal taxa = p.getTotal().subtract(subtotal.subtract(desc).add(adicional));
                    if (taxa.compareTo(BigDecimal.ZERO) < 0) {
                        taxa = BigDecimal.ZERO;
                    }
                    n.setTaxaEntrega(taxa);
                    return entregaRepository.save(n);
                });
    }

    private void garantirEditavel(Pedido p) {
        if (p.getStatus() == StatusPedido.ENTREGUE || p.getStatus() == StatusPedido.CANCELADO) {
            throw new IllegalStateException("Pedido não pode ser editado neste status.");
        }
    }

    private void validarItens(List<PedidoItemRequest> itens) {
        if (itens == null || itens.isEmpty()) {
            throw new IllegalArgumentException("Pedido precisa ter itens.");
        }
    }

    private void aplicarItens(Pedido p, List<PedidoItemRequest> itens) {
        for (PedidoItemRequest r : itens) {
            if (r.quantidade() <= 0) {
                throw new IllegalArgumentException("Quantidade inválida.");
            }
            boolean temProduto = r.produtoId() != null;
            boolean temCombo = r.comboId() != null;
            if (temProduto == temCombo) {
                throw new IllegalArgumentException("Cada item deve referenciar um produto OU um combo.");
            }
            if (temCombo) {
                p.getItens().add(montarItemCombo(p, r));
            } else {
                p.getItens().add(montarItemProduto(p, r));
            }
        }
    }

    private PedidoItem montarItemProduto(Pedido p, PedidoItemRequest r) {
        Produto prod = produtoRepository
                .findById(r.produtoId())
                .orElseThrow(() -> new IllegalArgumentException("Produto inválido."));
        if (!prod.isAtivo()) {
            throw new IllegalArgumentException("Produto inativo: " + prod.getNome());
        }
        boolean vendaUnidade = Boolean.TRUE.equals(r.vendaUnidade());
        if (vendaUnidade && !prod.permiteVendaUnidade()) {
            throw new IllegalArgumentException(
                    "Produto sem preço de unidade cadastrado: " + prod.getNome());
        }
        PedidoItem pi = new PedidoItem();
        pi.setPedido(p);
        pi.setProduto(prod);
        pi.setQuantidade(r.quantidade());
        pi.setVendaUnidade(vendaUnidade);
        if (vendaUnidade) {
            pi.setDescricao(prod.getNome() + " (unidade)");
            pi.setPrecoUnitario(prod.getPrecoUnidade());
            // custo cadastrado é por unidade
            pi.setCustoUnitario(custoOuZero(prod.getCusto()));
        } else {
            Integer upe = prod.getUnidadesPorEmbalagem();
            if (upe != null && upe > 1) {
                pi.setDescricao(prod.getNome() + " (caixa)");
            } else {
                pi.setDescricao(prod.getNome());
            }
            pi.setPrecoUnitario(prod.getPreco());
            // venda da caixa: custo = custo unitário × unidades na caixa
            pi.setCustoUnitario(custoDaEmbalagem(prod));
        }
        return pi;
    }

    private PedidoItem montarItemCombo(Pedido p, PedidoItemRequest r) {
        Combo combo = comboRepository
                .findByIdWithItens(r.comboId())
                .orElseThrow(() -> new IllegalArgumentException("Combo inválido."));
        if (!combo.isAtivo()) {
            throw new IllegalArgumentException("Combo inativo: " + combo.getNome());
        }
        if (combo.getItens().isEmpty()) {
            throw new IllegalArgumentException("Combo sem produtos: " + combo.getNome());
        }
        PedidoItem pi = new PedidoItem();
        pi.setPedido(p);
        pi.setCombo(combo);
        pi.setDescricao(combo.getNome());
        pi.setQuantidade(r.quantidade());
        pi.setPrecoUnitario(combo.getPrecoVenda());
        pi.setCustoUnitario(custoTotalCombo(combo));
        if (r.observacao() != null && !r.observacao().isBlank()) {
            String obs = r.observacao().trim();
            if (obs.length() > 500) {
                obs = obs.substring(0, 500);
            }
            pi.setObservacao(obs);
        }
        return pi;
    }

    private static BigDecimal custoTotalCombo(Combo combo) {
        return combo.getItens().stream()
                .map(ci -> custoOuZero(ci.getProduto() != null ? ci.getProduto().getCusto() : null)
                        .multiply(BigDecimal.valueOf(ci.getQuantidade())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal custoOuZero(BigDecimal custo) {
        return custo != null ? custo : BigDecimal.ZERO;
    }

    /** Custo de uma caixa/pacote: custo unitário × unidades na embalagem. */
    private static BigDecimal custoDaEmbalagem(Produto prod) {
        BigDecimal custoUn = custoOuZero(prod.getCusto());
        Integer upe = prod.getUnidadesPorEmbalagem();
        if (upe != null && upe > 1) {
            return custoUn.multiply(BigDecimal.valueOf(upe));
        }
        return custoUn;
    }

    private void aplicarClienteNoPedido(Pedido p, PedidoRequest dto) {
        String nome = dto.clienteNome() != null ? dto.clienteNome().trim() : null;
        String telefone = dto.telefone() != null ? dto.telefone().trim() : null;
        if (dto.clienteId() != null) {
            Cliente c = clienteRepository
                    .findById(dto.clienteId())
                    .orElseThrow(() -> new IllegalArgumentException("Cliente não encontrado."));
            if (!c.isAtivo()) {
                throw new IllegalArgumentException("Cliente inativo.");
            }
            p.setCliente(c);
            if (nome == null || nome.isBlank()) {
                nome = c.getNome();
            }
            if (telefone == null || telefone.isBlank()) {
                telefone = c.getTelefone();
            }
        }
        p.setClienteNome(nome != null && !nome.isBlank() ? nome : null);
        p.setTelefone(telefone != null && !telefone.isBlank() ? telefone : null);
    }

    private BigDecimal calcularTotalItens(Pedido p) {
        return p.getItens().stream()
                .map(i -> i.getPrecoUnitario().multiply(BigDecimal.valueOf(i.getQuantidade())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void aplicarPagamentos(
            Pedido pedido,
            FormaPagamento formaUnica,
            List<PedidoPagamentoRequest> solicitados,
            CartaoModalidade cartaoModalidadePadrao,
            CartaoBandeira cartaoBandeiraPadrao,
            boolean cartaoNitroPadrao) {
        pedido.getPagamentos().clear();
        if (dinheiro(pedido.getTotal()).compareTo(BigDecimal.ZERO) == 0) {
            pedido.setFormaPagamento(
                    formaUnica != null && formaUnica != FormaPagamento.MISTO
                            ? formaUnica
                            : FormaPagamento.PIX);
            pedido.setTaxaCartao(BigDecimal.ZERO);
            return;
        }
        if (solicitados == null || solicitados.isEmpty()) {
            if (formaUnica == null || formaUnica == FormaPagamento.MISTO) {
                throw new IllegalArgumentException(
                        "Informe os valores de cada forma no pagamento dividido.");
            }
            adicionarPagamento(
                    pedido,
                    formaUnica,
                    pedido.getTotal(),
                    null,
                    cartaoModalidadePadrao,
                    cartaoBandeiraPadrao,
                    cartaoNitroPadrao);
            pedido.setFormaPagamento(formaUnica);
            sincronizarTotalAposPagamentos(pedido);
            return;
        }
        if (solicitados.size() > 3) {
            throw new IllegalArgumentException("Use no máximo Pix, cartão e dinheiro.");
        }

        BigDecimal totalBase = dinheiro(pedido.getTotal());
        Set<FormaPagamento> formas = new HashSet<>();
        BigDecimal somaBase = BigDecimal.ZERO;
        for (PedidoPagamentoRequest req : solicitados) {
            if (req == null
                    || req.formaPagamento() == null
                    || req.formaPagamento() == FormaPagamento.MISTO
                    || req.valor() == null) {
                throw new IllegalArgumentException("Forma de pagamento inválida.");
            }
            if (!formas.add(req.formaPagamento())) {
                throw new IllegalArgumentException(
                        "Informe cada forma de pagamento apenas uma vez.");
            }
            BigDecimal valor = dinheiro(req.valor());
            if (valor.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Cada pagamento deve ser maior que zero.");
            }
            BigDecimal recebido = req.valorRecebido() != null
                    ? dinheiro(req.valorRecebido())
                    : null;
            if (req.formaPagamento() == FormaPagamento.DINHEIRO) {
                if (recebido != null && recebido.compareTo(valor) < 0) {
                    throw new IllegalArgumentException(
                            "O valor recebido em dinheiro não pode ser menor que a parte paga.");
                }
            } else if (recebido != null) {
                throw new IllegalArgumentException(
                        "Valor recebido só deve ser informado para dinheiro.");
            }
            adicionarPagamento(
                    pedido,
                    req.formaPagamento(),
                    valor,
                    recebido,
                    req.cartaoModalidade() != null ? req.cartaoModalidade() : cartaoModalidadePadrao,
                    req.cartaoBandeira() != null ? req.cartaoBandeira() : cartaoBandeiraPadrao,
                    req.cartaoNitro() != null
                            ? Boolean.TRUE.equals(req.cartaoNitro())
                            : cartaoNitroPadrao);
            somaBase = somaBase.add(valor);
        }
        if (somaBase.compareTo(totalBase) != 0) {
            throw new IllegalArgumentException(
                    "A soma dos pagamentos deve ser igual ao total do pedido.");
        }
        pedido.setFormaPagamento(
                solicitados.size() == 1
                        ? solicitados.get(0).formaPagamento()
                        : FormaPagamento.MISTO);
        sincronizarTotalAposPagamentos(pedido);
    }

    /**
     * No cartão, o valor enviado é o da venda; embute a taxa no preço cobrado
     * (gross-up) para o líquido permanecer o valor dos produtos.
     */
    private void adicionarPagamento(
            Pedido pedido,
            FormaPagamento forma,
            BigDecimal valor,
            BigDecimal valorRecebido,
            CartaoModalidade modalidade,
            CartaoBandeira bandeira,
            boolean nitro) {
        PedidoPagamento pagamento = new PedidoPagamento();
        pagamento.setPedido(pedido);
        pagamento.setFormaPagamento(forma);
        BigDecimal base = dinheiro(valor);
        pagamento.setValorRecebido(valorRecebido != null ? dinheiro(valorRecebido) : null);
        if (forma == FormaPagamento.CARTAO) {
            if (modalidade == null) {
                throw new IllegalArgumentException(
                        "No cartão, informe se foi débito ou crédito.");
            }
            CartaoBandeira b = bandeira != null ? bandeira : CartaoBandeira.VISA_MASTER;
            pagamento.setCartaoModalidade(modalidade);
            pagamento.setCartaoBandeira(b);
            pagamento.setCartaoNitro(nitro);
            BigDecimal pct = taxaCartaoService.percentual(forma, modalidade, b, nitro);
            BigDecimal cobrado = taxaCartaoService.valorCobradoComTaxaNoPreco(base, pct);
            BigDecimal taxa = taxaCartaoService.taxaEmbutida(base, cobrado);
            pagamento.setValor(cobrado);
            pagamento.setTaxaPercentual(pct);
            pagamento.setTaxaValor(taxa);
        } else {
            pagamento.setValor(base);
            pagamento.setCartaoModalidade(null);
            pagamento.setCartaoBandeira(null);
            pagamento.setCartaoNitro(false);
            pagamento.setTaxaPercentual(BigDecimal.ZERO);
            pagamento.setTaxaValor(BigDecimal.ZERO);
        }
        pedido.getPagamentos().add(pagamento);
    }

    private static void sincronizarTotalAposPagamentos(Pedido pedido) {
        BigDecimal soma = pedido.getPagamentos().stream()
                .map(PedidoPagamento::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        pedido.setTotal(soma);
        pedido.setTaxaCartao(somarTaxas(pedido));
    }

    private static BigDecimal somarTaxas(Pedido pedido) {
        return pedido.getPagamentos().stream()
                .map(pg -> pg.getTaxaValor() != null ? pg.getTaxaValor() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private static void validarSomaPagamentosExistentes(Pedido pedido) {
        BigDecimal soma = pedido.getPagamentos().stream()
                .map(PedidoPagamento::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (soma.compareTo(dinheiro(pedido.getTotal())) != 0) {
            throw new IllegalArgumentException(
                    "O total mudou. Informe novamente as formas e os valores do pagamento.");
        }
    }

    private static BigDecimal dinheiro(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal normalizarDesconto(BigDecimal desconto, BigDecimal subtotal) {
        BigDecimal d = desconto != null ? desconto : BigDecimal.ZERO;
        if (d.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Desconto não pode ser negativo.");
        }
        if (d.compareTo(subtotal) > 0) {
            throw new IllegalArgumentException("Desconto não pode ser maior que o subtotal dos itens.");
        }
        return d;
    }

    private static BigDecimal normalizarValorAdicional(BigDecimal valorAdicional) {
        BigDecimal v = valorAdicional != null ? valorAdicional : BigDecimal.ZERO;
        if (v.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Valor adicional não pode ser negativo.");
        }
        return dinheiro(v);
    }
}
