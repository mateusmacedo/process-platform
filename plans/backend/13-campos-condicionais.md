# 13. Campos condicionais

Estado: não iniciada | Issue: [#113](https://github.com/mateusmacedo/process-platform/issues/113) (milestone `13 Campos condicionais`) | Depende de: [12](./12-construtor-visual-de-formularios.md)

## Objetivo

O administrador diz quando um campo aparece, conforme o que a pessoa já respondeu no mesmo formulário. Exemplo: o CNPJ só aparece quando o tipo é pessoa jurídica.

## O que já está decidido

Decisões do mantenedor de 22/12/2026, no [relatório da entrega 12](./12-relatorio-de-decisoes.md):

- O formulário mora na etapa do processo e é versionado com ele.
- A regra é escrita em CEL, montada por menus, e avaliada no painel e no backend. O ADR 0019 é revisto antes do código, porque hoje ele deixa o CEL só no backend.
- Campo oculto não é cobrado nem gravado.

## O que já foi levantado (22/12/2026, conferir de novo no 13.1)

- O painel não tem biblioteca de CEL: `@bufbuild/cel` não está no `package.json` do painel nem no catálogo do pnpm. A [pesquisa de open source](./pesquisa-open-source.md) diz "já em uso no painel", e isso deixou de valer quando o ADR 0019 foi revisto.
- `@bufbuild/cel` está na 0.6.2 (04/11/2026, Apache-2.0) e pede `@bufbuild/protobuf` `^2.6.2`.
- O montador de condições já existe: `processos/model/condition-builder.ts` escreve e lê `etapas.<bloco>.<dado> <operador> <valor>`. Ele não conhece os campos do próprio formulário, que ainda não têm valor gravado.
- O dialeto trata todo número escrito como decimal (ADR 0019); a avaliação no painel precisa da mesma regra. Os casos comuns ficam em `packages/contracts/conformance/expression-cases.json`.
- O `run` usa a lib `process-cel`; o `task` ainda não avalia expressão. É o `task` que confere a decisão da pessoa, e o interpretador confere os tipos de novo.
- O campo está repetido em `StepField` (`packages/process-graph`), no `TaskForm` do `run` e no do `task`, em `task.dispatched.v1`, nos OpenAPI do `task` e do `run` e em `shared/process/fields.ts` do painel.
- O catálogo de nós está na versão 5 e a semântica, na 3 (`packages/process-graph/README.md`).

## Passos

- [ ] 13.1 Refazer o levantamento contra a `main` e escrever aqui os passos definitivos. Pronto quando cada passo tem arquivo, teste e critério.
- [ ] 13.2 Revisão do ADR 0019: CEL no painel só para a exibição de campos, o nome pelo qual a regra lê os campos do formulário e o que acontece quando a regra falha. Pronto quando o ADR está aceito e o índice, atualizado.
- [ ] 13.3 Contratos e núcleo: `visibleWhen` no campo, validação do rascunho e casos de conformidade.
- [ ] 13.4 `task` e `run`: conferência na decisão, com o campo oculto fora dos valores.
- [ ] 13.5 Painel: regra no construtor, tarefa e simulação.
- [ ] 13.6 E2E, documentação, conferência no navegador e esteira completa.

## Perguntas em aberto para o 13.1

- A regra pode ler dados de etapas anteriores além dos campos do formulário?
- Regra que lê um campo oculto: o valor conta como ausente?
- O obrigatório que depende de outra resposta entra aqui ou fica fora?

## Registro

- 22/12/2026: plano aberto na sessão da entrega 12, com as decisões e o levantamento acima.
