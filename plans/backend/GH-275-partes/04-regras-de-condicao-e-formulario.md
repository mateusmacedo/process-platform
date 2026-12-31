# Operação assistida, parte 4 (#279): regras de condição e de formulário (OA-02)

Issue: [#279](https://github.com/mateusmacedo/process-platform/issues/279) | Mãe: [#275](https://github.com/mateusmacedo/process-platform/issues/275) | Pontos: 13 | Prioridade: P1 | Depende de: parte 3 | Libera: parte 5 | Plano geral: [GH-275-operacao-assistida.md](../GH-275-operacao-assistida.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026)

Os caminhos do painel partem de `apps/frontend/backoffice/src/app/(painel)/processos/`.

- A condição simples é escrita por `model/condition-builder.ts`, e a regra de campo, por `model/field-visibility-rule.ts`. O ramo é editado em `properties/branch-editor.tsx`.
- O catálogo de dados está em `model/data-catalog.ts`, e as chaves fixadas, em `model/pinned-keys.ts`.
- A biblioteca de CEL que outro serviço pode usar é a `packages/process-cel`. O validador do desenho fica no núcleo do `process` e não é importável.
- Na decisão exclusiva, segue a primeira saída atendida, na ordem; sem nenhuma, a padrão; sem padrão ou com erro de cálculo, a escolha fica com uma pessoa (`RunRules`, em `packages/process-graph`).
- O dialeto e o contexto das expressões estão no ADR 0019.

## Passos

**Registro (31/12/2026)**: passos 4.1 a 4.6 com teste verde (serviço, conformidade da `process-cel` e tela). O e2e (4.7) está escrito e roda na esteira do PR.

- [x] 4.1 Levantar o que o construtor de condições cobre e o que é expressão avançada, e como o catálogo resolve um dado por identificador, tipo e escopo. Pronto quando o levantamento está em `GH-275-levantamento/` e a lista de operações de regra está fechada.
- [x] 4.2 Serviço: as intenções de regra de ramo, regra de campo e ajuste localizado, com a expressão conferida pela `process-cel`. Pronto quando os testes do núcleo cobrem as duas regras do exemplo, a troca do operador as recusas de dado inexistente e de expressão fora do dialeto, e o aviso do dado cuja etapa de origem pode não ter rodado.
- [x] 4.3 Painel: a ação nas propriedades do elemento selecionado e "Ver expressão", com os parâmetros editáveis pelo construtor. Pronto quando os estados têm teste de unidade.
- [x] 4.4 Valor em dinheiro: interpretar a escrita brasileira e mostrar o número normalizado antes de aplicar. Pronto quando "1.000,00", "mil" e "R$ 1.000" têm teste.
- [x] 4.5 Expressão avançada existente: preservar o original e mostrar a limitação. Pronto quando o teste prova que ela não é reescrita.
- [x] 4.6 Alteração localizada: o teste compara o documento antes e depois e aceita só a diferença do operador; desfazer e refazer. Pronto quando o teste passa.
- [x] 4.7 E2E das duas regras e do ajuste, com as medidas de recusa. Pronto quando o e2e passa contra o OpenAPI. **Registro (31/12/2026)**: `process-assisted-rules.spec.ts` verde no PR #371, inclusive as recusas e o ajuste.
- [x] 4.8 Checagens locais, PR em rascunho, esteira verde e merge. Pronto quando a #279 fecha com a prova de cada critério. **Registro (31/12/2026)**: #279 fechada pelo PR #371, com `Checks`, `E2E` e `Análise` verdes. Regra de condição e de campo e prazo conferidos pela tela.

## Riscos e o que conferir

- **Duas conferências de CEL**: a do serviço (`process-cel`) e a validação do `process` precisam concordar. O teste roda as mesmas expressões nas duas.
- **Dado renomeado**: a referência por identificador precisa sobreviver à troca do nome do campo.
- **Ordem dos ramos**: mudar um ramo não pode mudar a ordem, porque ela decide o caminho.
