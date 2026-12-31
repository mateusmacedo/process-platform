# Retorno P7: e2e de "Descrever processo" (#278)

Nada foi executado no navegador: não rodei e2e, `tsc`, `nx` nem build. Rodei só o Biome (`heavy-run`) e o `check-instructions`.

## Não atendido

- **"axe sem violação": sem teste.** O repositório não tem biblioteca de axe (nada no catálogo nem no `node_modules`), e o catálogo está fora do meu escopo. Não escrevi verificador próprio. Mudança sugerida, com aval do mantenedor por ser dependência nova: `@axe-core/playwright` no `pnpm-workspace.yaml` e em `apps/frontend/backoffice-e2e/package.json` (versão e manutenção não conferidas). O `e2e-276.md`, item 9, registra que o e2e não usa axe.

## Desvio do produto que deve reprovar testes (fora do escopo)

- "Descartar" e "obsoleta" mandam `{"resolution":...,"validation":null}` (`processos/description/use-description-flow.ts:148` e `:224`; `shared/api/assistance-api.ts:141` repassa). `ResolutionBody.validation` (`apps/backend/assistance/openapi/openapi.yaml:264-270`) não aceita `null`.
- Falha esperada: "descartar a proposta deixa o rascunho como estava" e "editar o rascunho depois de pedir torna a resposta obsoleta", pelo `requireContract` no fim do teste.
- Correção sugerida: o painel omitir `validation` quando for `null`, ou o contrato declarar anulável. Se o serviço real aceita `null` não foi conferido.

## Arquivos (todos em `apps/frontend/backoffice-e2e/`)

- Alterados: `AGENTS.md`, `src/support/session-test.ts`, `src/support/realtime/stream-filter.ts`, `src/support/assistance-service/assistance-world.ts`, `src/support/assistance-service/fake-assistance-service.ts`.
- Novos: `src/support/assistance-service/suggestion-store.ts`, `suggestion-handlers.ts`; `src/support/process-description/d01-parts.ts`, `screen.ts`, `pending-assignees.ts`; `src/process-description.spec.ts`, `process-description-access.spec.ts`, `process-description-keyboard.spec.ts`.

## Cobertura pedida

| Pedido                                                                   | Teste                                                                          |
| ------------------------------------------------------------------------ | ------------------------------------------------------------------------------ |
| D-01, lacunas, proposta crescendo, aplicar, desfazer, publicação barrada | `process-description.spec.ts`, "D-01: ..."                                     |
| Parar e ficar com o que existe                                           | idem, "parar fica com o que já chegou..."                                      |
| Recusar (a pessoa)                                                       | idem, "descartar a proposta..."                                                |
| Recusar (o modelo)                                                       | idem, "a recusa do modelo aparece..."                                          |
| Obsoleta depois de editar                                                | idem, "editar o rascunho depois de pedir..."                                   |
| Sem permissão                                                            | `process-description-access.spec.ts` (chave desligada; sem `processes:create`) |
| Teclado                                                                  | `process-description-keyboard.spec.ts`                                         |

Sem `waitForTimeout`.

## Decisões

1. **Tempo real no fake.** Opções: canal simulado avisando `suggestion`; derrubar o canal para o painel consultar por tempo. Escolhida: avisar. Porquê: é o caminho real (`realtime_routes.go:169`, `changes.go:108-128`), e o `stream-filter.ts` ignorava `suggestions`.
2. **Partes entregues pelo teste, uma a uma** (`deliver`, `finish`, `fail`). Opções: fake entrega sozinho por tempo; teste comanda. Escolhida: teste, para provar o crescimento sem relógio.
3. **Roteiro do D-01** copiado de `DescribeProcessScripts.java`, com as respostas "acima de mil" e "O pedido é encerrado como recusado". Opções: caminho "mil" (três perguntas) ou "acima de mil" (duas). Escolhida: "acima de mil", que já passa pelas três rodadas.
4. **"Recusar"** é termo aberto: cobri os dois sentidos.
5. **Publicação barrada**: resposta de validação que acusa todo bloco com `candidates: []` (3: "Informar pedido", "Aprovação Diretoria", "Compras"), como o desenho 4.5. Não repete a regra do serviço.
6. **Aplicar antes de desfazer e refazer** para então salvar e conferir `"candidates":[]`.
7. **Processo novo**: o id vem de `base.processId` do pedido, sem depender do endereço.

## O que pode falhar na primeira execução (não conferido)

- Contagem de blocos e ligações por parte: supus que `materialize` não cria bloco nem ligação além de `addStep` e `connect`.
- Três erros na publicação: depende de os três blocos terem `data.candidates = []` (`materialize-assignees.ts`).
- Nomes acessíveis: "Desfazer", "Refazer", "Inserir Etapa", "Outra resposta", região "Proposta", região "Pergunta".
- Foco e `Enter` no diálogo de nome, e `ControlOrMeta+z` depois de o painel fechar.
- O `process` simulado aceitar a criação do rascunho vazio.

## Sem teste neste passo

- Retomar um pedido depois de recarregar (o P6 não testou), pausar e retomar, cancelar o pedido, "Manter?/Tirar" e a escolha de responsável.

## Quem orquestra roda

- `pnpm nx typecheck backoffice-e2e` e, na CI, o e2e (`process-description*.spec.ts` e `assistance-settings.spec.ts`, porque a fixture `assistance` passou a depender da `realtime`).
