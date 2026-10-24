-- Valor extra no pedido (ex.: gelo, sacola, taxa avulsa), somado ao total após desconto e frete.
ALTER TABLE pedido
    ADD COLUMN IF NOT EXISTS valor_adicional NUMERIC(14, 2) NOT NULL DEFAULT 0;
