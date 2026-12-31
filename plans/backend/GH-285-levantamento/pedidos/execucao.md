# Pedido: eventos, executor e recuperação

Leia antes `comum.md`, nesta pasta. Retorno em `plans/backend/GH-285-levantamento/retornos/execucao.md`.

Partes: 5 (#290), 6 (#291), 7 (#292, menos o lado do `access`), 8 (#293) e 9 (#294). Correções da milestone 38: #329, #348 e #344.

As chaves dos fornecedores ficaram para depois (mantenedor, 31/12/2026, 11:04): diga o que das partes 8 e 9 pode ser feito sem elas, sem mudar o critério de aceite.

Confira em especial:

- os esquemas de `packages/contracts`, a leitura de autor no `run`, no `board` e no `integration`, os webhooks e as projeções; a ordem leitores antes de produtores;
- as libs `packages/inference` e `packages/inference-langchain4j` como nasceram (porta, determinístico, adaptadores, ferramentas, custo, limites) e se servem ao executor; o ADR 0065; e como o `assistance` foi montado (gerador, fila, consumidor, orçamento, Terraform, observabilidade), que é o vizinho mais próximo do `agent-worker`;
- o gerador `service-java` em `tools/serverless` e o que falta para um consumidor de fila sem API;
- regras do barramento e das filas em `infra/terraform`, a política de fila por role, e as filas de falha;
- na #329, na #348 e na #344: cada caso descrito, o ponto exato no código, o que já foi corrigido desde 29/12, e se o encaixe (#329 antes da parte 6, #348 antes da 7, #344 antes da 9) está certo.
