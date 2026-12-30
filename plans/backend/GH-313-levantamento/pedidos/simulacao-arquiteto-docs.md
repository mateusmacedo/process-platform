# Pedido ao arquiteto: documentação do pacote 2

Leia antes `regras-comuns.md`, os desenhos do pacote 2 nesta pasta e na de retornos (`simulacao-*`), as entradas 78 a 84 do relatório e o código que vai descrever: a documentação diz o que o código faz, e não o que o desenho previa.

1. **ADR 0032** e o ADR que rege o rascunho do processo (ache pelo índice): o que mudou com a chave nas gravações, a volta a uma revisão anterior e os conjuntos de exemplo (90 dias, limite de 20 vivos, o valor fora da listagem). Emenda datada no próprio ADR, no padrão dos que já têm emenda; ADR novo só se a decisão não couber em nenhum.
2. **Guias**: a API do painel (as rotas novas do `process` e os três avisos do navegador), a observabilidade de recurso novo (a seção "Lacunas da base" ainda diz que o painel não relata tempo de tela nem desistência) e o que mais citar `Idempotency-Key` como pendente em `run`, `task` ou `process`.
3. **README e `AGENTS.md`** do `process`, `run`, `task` e do BFF, nas partes que mudaram, inclusive o `ConcealedRequest` da conferência de campo, com o porquê em uma frase.
4. **Índices**: `docs/README.md` e `docs/adr/README.md`, se algo novo entrar.

Seus arquivos: só `docs/**` (menos `docs/guides/observabilidade-local.md`, já feito) e os `README.md` e `AGENTS.md` desses serviços. O README do painel é do frontend. Não escreva "já provado no Floci": a conferência é no fim. Rode os `node tools/ai/check-*.mjs` de texto. Retorno: `../retornos/simulacao-arquiteto-docs.md`.
