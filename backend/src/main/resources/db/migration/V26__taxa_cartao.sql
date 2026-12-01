-- Taxa da maquininha no pagamento com cartão (snapshot no momento da venda).
ALTER TABLE pedido_pagamento
    ADD COLUMN IF NOT EXISTS cartao_modalidade VARCHAR(20),
    ADD COLUMN IF NOT EXISTS cartao_bandeira VARCHAR(20),
    ADD COLUMN IF NOT EXISTS cartao_nitro BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS taxa_percentual NUMERIC(6, 4) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS taxa_valor NUMERIC(14, 2) NOT NULL DEFAULT 0;

ALTER TABLE pedido
    ADD COLUMN IF NOT EXISTS taxa_cartao NUMERIC(14, 2) NOT NULL DEFAULT 0;

ALTER TABLE pedido_pagamento
    DROP CONSTRAINT IF EXISTS chk_pedido_pag_cartao_modalidade;
ALTER TABLE pedido_pagamento
    ADD CONSTRAINT chk_pedido_pag_cartao_modalidade
    CHECK (cartao_modalidade IS NULL OR cartao_modalidade IN ('DEBITO', 'CREDITO'));

ALTER TABLE pedido_pagamento
    DROP CONSTRAINT IF EXISTS chk_pedido_pag_cartao_bandeira;
ALTER TABLE pedido_pagamento
    ADD CONSTRAINT chk_pedido_pag_cartao_bandeira
    CHECK (cartao_bandeira IS NULL OR cartao_bandeira IN ('VISA_MASTER', 'ELO_AMEX'));
