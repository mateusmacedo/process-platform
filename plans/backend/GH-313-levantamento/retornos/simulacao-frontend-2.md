# Retorno do frontend: pacote 2, fecho do painel

Os seis itens foram feitos e conferidos no Vitest. `typecheck`, `lint`, build, e2e e navegador **não** foram rodados.

## O que foi entregue

1. **Chave nas quatro gravações**: criar plano (`use-plan-creation.ts`), trocar o mapa (`migration-node-map.tsx`), cancelar lote (`batch-use-batch.ts`) e conferir campo (`shared/process/use-field-checks.ts`), com o campo `idempotencyKey` obrigatório em `migration-api.ts` e `task-api.ts`. No `409 conflict` da conferência, o painel espera 1, 2, 4 e 8 s e repete com a mesma chave; esgotadas as tentativas, o campo fica como "A API não respondeu", com "Conferir de novo". Valor novo interrompe as tentativas.
2. **Tela pronta**: `/` (`shared/ui/screen-ready.tsx`) e diagrama da execução (`run-diagram.tsx`).
3. **Limite de 600000**: já estava no código nos quatro caminhos (`client-events.ts`, `use-screen-ready.ts`, `use-abandon-report.ts`, `web-vitals-reporter.tsx`); o BFF usa o mesmo número (`client_event_report.go:27`). Nada mudou.
4. **Arquivos grandes**, sem mudar comportamento:
   - `process-editor.tsx` para `editor-layout.tsx`;
   - `process-workspace.tsx` para `ready-editor.tsx`;
   - `process-api.ts` para `process-lifecycle-requests.ts`;
   - `client-events.ts` para `client-event-types.ts`;
   - `useSampleSets` para `sample-set-actions.ts` e `useSampleListing`;
   - `SamplesBlock` para `useLoadedSample`;
   - `DraftHistoryDialog` para `use-revision-restore.ts` e `draft-history-notes.tsx`.
5. **"Recomeçar"**: a simulação conta os recomeços (`round`), e o conjunto carregado antes deixa de ser a origem das recusas.
6. **README**: histórico do rascunho, conjuntos de exemplo, nova tentativa sem repetir o efeito e medidas do navegador.

### Fora dos seis itens

- **`412` nos conjuntos** (`use-sample-sets.ts`): a lista passa a ser relida, sem o "Carregando". Quem mostrou o defeito foi o teste novo do qa "relê a lista depois do 412 e a nova atualização grava".
- **Hook condicional** em `migration-choice-step.tsx`, do passo anterior: `useScreenReady` estava depois de um `return`. O Biome acusou, e a chamada subiu.

## Testes novos e vermelho

| Spec                                                   | Vermelho antes do código                                   |
| ------------------------------------------------------ | ---------------------------------------------------------- |
| `shared/api/write-keys-migration-task.spec.ts`         | 4 de 4                                                     |
| `processos/migracoes/write-intent-keys.spec.tsx`       | 2 de 2                                                     |
| `shared/process/use-field-checks-keys.spec.tsx`        | 3 de 4 (o de parar ao mudar o valor já passava)            |
| `processos/simulation-samples-restart.spec.tsx`        | 1 de 1                                                     |
| `app/(painel)/home-screen-ready.spec.tsx`              | 1 de 1 (rodado então em `shared/ui/screen-ready.spec.tsx`) |
| `processos/execucao/run-diagram-screen-ready.spec.tsx` | 1 de 1                                                     |

Sem vermelho próprio: o `412` (o teste é do qa) e a divisão de arquivos.

## Para o qa

- **Falham na última rodada**, por comparar o pedido inteiro sem a chave. São do passo anterior, não deste:
  - `conexoes/connection-form-create.spec.tsx`: 2 testes;
  - `conexoes/connection-form-edit.spec.tsx`: 1 teste.
- **Falhas pela chave deste passo no Vitest**: nenhuma nos specs que rodei.
- **Devem falhar no `typecheck`** (não rodado), por não passar `idempotencyKey`: `shared/api/migration-api.spec.ts` e `shared/api/task-api.spec.ts`. A busca foi por chamada direta com objeto literal, e pode haver outra.
- **e2e**: os simulados precisam aceitar a chave nas quatro gravações (já está no `simulacao-qa-5`, item 3).

## Decisões

| Questão                               | Opções                                                                               | Escolhida         | Porquê                                                            |
| ------------------------------------- | ------------------------------------------------------------------------------------ | ----------------- | ----------------------------------------------------------------- |
| Chave nos parâmetros                  | obrigatória; opcional                                                                | obrigatória       | convenção do passo anterior; o compilador cobra quem esquecer     |
| Chaves da conferência                 | uma por hook; uma por campo                                                          | por campo         | conferir outro campo não troca a chave do primeiro                |
| Quando renovar a chave da conferência | a cada resposta; só com veredito (`accepted` ou `refused`)                           | só com veredito   | `unavailable` e falha são a mesma intenção                        |
| Como reconhecer "em andamento"        | pelo status 409; pelo código `conflict`                                              | código `conflict` | `run_paused` e tarefa encerrada também são 409 (`TaskError.java`) |
| Esperas                               | 1, 2, 4, 8 s; intervalo fixo curto; 30 s                                             | 1, 2, 4, 8 s      | 4 tentativas, 15 s; a reserva do servidor é de 30 s               |
| Esgotadas as tentativas               | erro com a mensagem; estado `unavailable`                                            | `unavailable`     | é o que o pedido manda                                            |
| Origem depois de "Recomeçar"          | remontar o bloco; contador de recomeços                                              | contador          | remontar releria a lista e perderia a escolha                     |
| Tela pronta em `/`                    | tornar a página cliente; folha cliente                                               | folha cliente     | Server Component por padrão (`AGENTS.md` do painel)               |
| Tipos de `client-events.ts`           | mover o que os specs importam, com reexport; mover só os tipos que eles não importam | só os tipos       | sem barrel e sem tocar nos specs                                  |
| `412` nos conjuntos                   | deixar o teste vermelho; reler a lista                                               | reler             | o frontend escreve até o teste passar (`regras-comuns.md`)        |

## Recusas e o que não foi conferido

- **Biome**: o último `biome check` (dos meus arquivos, num comando composto) foi **recusado por permissão**, e não tentei de novo. O Biome passou em 98 arquivos antes das três últimas mudanças, que ficaram **sem Biome**:
  - `shared/process/use-field-checks.ts` (extração de `sendCheck` e `useIntentKeysByField`);
  - `processos/use-sample-sets.ts` (extração de `useSampleListing`);
  - `app/(painel)/home-screen-ready.spec.tsx` (só mudou de pasta).
- `typecheck`, `lint` com as fronteiras do Nx, `nx`, build e e2e. O `TaskField` e os dublês dos specs novos não passaram pelo compilador.
- A suíte: rodei, um arquivo por vez, 156 specs que alcançam o que mudou (até dois níveis de import) e, depois das últimas mudanças, 39. Os demais specs do painel não rodaram.
- Navegador real e o BFF de verdade.
- Na trava do `heavy-run`, o laço dos testes pegou uma vaga por arquivo.

## Limites conhecidos

- Seguem acima de ~80 linhas, fora da lista do pedido: `EditorLayout` (150), `useSimulation` (105), `SampleWriter` (95). `useFieldChecks` ficou em 84.
- A conferência em andamento que termina depois de 15 s aparece como sem resposta até a pessoa pedir de novo.
