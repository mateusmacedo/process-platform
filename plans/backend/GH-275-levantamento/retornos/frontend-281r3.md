# R3 (#281, frontend): rótulo da fonte e aviso de releitura barrada

## Arquivos

Em `apps/frontend/backoffice/`:

- `README.md` (seção "Operação assistida").
- `src/shared/api/client-event-types.ts` e `client-events.ts`: `recheck_blocked` é medida.
- `src/shared/process/use-task-recheck.ts`: emite o aviso, com `stage` e `reason`.
- `src/shared/process/field-source.ts` (novo): `fieldSourcesOf` e o texto das fontes.
- `src/shared/process/use-field-card.ts` (novo): lê o cartão da tarefa.
- `src/shared/process/field-sources.tsx` (novo): trecho usado com as fontes.
- `src/shared/process/field-help.tsx`, `use-field-help.ts` e `task-decision-dialog.tsx`: a ajuda recebe a tarefa inteira e guarda a instrução enviada.

## Conferido

- Vitest, um arquivo por vez, tudo verde: `field-source` (11), `task-field-source` (4), `task-recheck-events` (12), `client-events-recheck` (1), `task-field-help` (19), `task-decision-recheck` (14), `task-decision-dialog` (16), `client-events` (17), `client-events-measures` (3), `client-events-verification` (1).
- Biome nos 9 arquivos de código editados: saída 0.

## Decisões

| Questão                                   | Opções                                             | Escolhida e porquê                                                                                                                                              |
| ----------------------------------------- | -------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Trecho tirado da instrução                | "Fonte não localizada"; "Sua instrução"            | "Sua instrução": o servidor aceita trecho contido no texto do pedido (`SuggestedParts.quotesThePerson`). Vale o texto enviado, e não o que está na caixa depois |
| Rótulo do campo pedido como fonte         | fora, como na lista do QA; dentro de "Tarefa"      | dentro: o servidor o envia como fonte da tarefa (`FillSources.addTask`, "Campo a preencher")                                                                    |
| Texto comparado                           | o formatado na tela; o que o servidor envia        | o do servidor (`FillValues.textOf`): data crua, `sim`/`não`, lista com vírgula, grupo de fora                                                                   |
| Rótulo de campo personalizado do cartão   | chave; título do tipo, com outra leitura do quadro | chave, como o `FillCardsAdapter` faz; o título pede ler o tipo do cartão no quadro                                                                              |
| Quando ler o cartão                       | ao abrir a janela; só com trecho e `boards:read`   | só com trecho e `boards:read`                                                                                                                                   |
| Tarefa sem `processData` (vinda da lista) | sem fonte; ler o detalhe                           | ler pelo `useTaskProcessData`, que já existe; é um `viewTask` a mais por ajuda com trecho                                                                       |
| Antes de ler cartão e dados               | mostrar "não localizada"; não mostrar rótulo       | não mostrar: evita afirmar ausência antes da hora                                                                                                               |
| Sessão relida como `signed-out`           | motivo próprio; `session_unavailable`              | `session_unavailable`: a lista do BFF é fechada                                                                                                                 |

## Não conferido ou pendente

- `typecheck`, suíte inteira, e2e e a tela no navegador não rodaram.
- O OpenAPI do BFF precisa descrever `recheck_blocked`, `stage` e `reason` (papel do BFF; não conferi se já foi feito).
- A ordem dos campos do cartão no painel usa `localeCompare`; só afeta a ordem dos rótulos.
