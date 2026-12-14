# 06. Sinais, pausa, intervenções e subprocessos

Estado: concluída e integrada (PR #36) | Depende de: 03 | Itens do levantamento: 8, 9 | Issue: [#9](https://github.com/mateusmacedo/process-platform/issues/9) | Relatório: [decisões da 06](./06-relatorio-de-decisoes.md) | ADR: [0043](../../docs/adr/0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)

## Objetivo

Dar à execução as capacidades de controle que ela ainda não tem: semântica por versão publicada (P27), temporizador real, sinais deduplicados, pausa em ponto seguro, incidentes com resoluções (a tela "Intervenções"), políticas de vencimento da tarefa, execução filha de uma versão publicada, propagação de cancelamento e compensação registrada na execução original (proposta v1.1, seções 4 e 7; ADR 0043). Cada capacidade operada por pessoas chega com a tela.

## Estado atual (com evidência: caminho de arquivo)

Revisto em 13/12/2026 (06.1), depois das entregas 03 a 05. Os inventários completos estão no relatório de decisões da 06.

- Motor: Temporal (P48, ADR 0029). A API do `run` (Lambda) grava a projeção e manda comandos internos por fila; só o `run-worker` fala com o Temporal (ADR 0040). O workflow é `InterpreterWorkflow` (`apps/backend/run/worker/.../adapters/in/engine/`), sobre o interpretador puro de `packages/process-graph`.
- Pausar, retomar e cancelar já existem de ponta a ponta: `POST /v1/workspaces/{ws}/runs/{runId}/pauses|resumptions|cancellations` (`RunInterventionsResource`, `run_routes.go`, `run-controls.tsx`). A pausa é imediata e só barra decisões e vencimentos (`InterpreterWorkflow`, notas de pausa); "pausa solicitada" já existe como `lifecycle` `active` com `pending.kind` `pause` (`ProcessRun.java`), mas a tela não a mostra.
- Temporizador, espera por evento, tarefa automatizada e envio de mensagem abrem como tarefa de pessoa (`TaskForm` com `TIMER` e `WAIT_EVENT` no `run` e no `task`; `task.dispatched.v1`, campo `nodeKind`). O interpretador já conclui o temporizador por `DeadlineReached` e a espera por `MessageReceived` (`RunSignals.java`), mas o workflow só emite o vencimento do `dueIn` de tarefa e aprovação (marcador `deadline-timers`).
- Subprocesso: o nó guarda a versão chamada (`called`) e a cópia do desenho (`process`), feita pelo painel (`subprocess-call.ts`); roda dentro do mesmo workflow, como nível aninhado (`RunCompiler`, `RunSettle`), até 5 níveis. Não existe execução filha. O e2e cobre o subprocesso desenhado no bloco (`process-subprocess.spec.ts`), e não o que chama versão publicada.
- Não existem: marca de semântica na versão publicada (`ProcessVersion`, `VersionItems`; `NodeTypes.VERSION` só é lida por teste), sinal, incidente, política de vencimento além do caminho `expired`, execução filha, propagação de cancelamento nem compensação. `Intervention` no `run` já é o pedido de controle (o ADR 0043 escolhe `Incident` para o conceito novo).
- O `board` vence a espera por vaga e grava `card.capacity-wait-expired.v1`, sem esquema, destino nem consumidor (ADR 0042: "a intervenção aberta pelo vencimento fica para depois").
- Replay: 7 históricos gravados no `RecordedHistoriesReplayTest`; toda mudança de comandos do workflow pede `Workflow.getVersion` e um histórico novo.
- Painel: o leitor do `run` recusa a página com valor desconhecido de `lifecycle`, `waiting` ou `pending.kind` (`run-contract.ts`); nada relê sozinho (`use-reload-on-focus.ts`); o falso do `run` no e2e segue um roteiro de paradas (`support/execution/run-scripts.ts`) e confere pedido e resposta contra o OpenAPI do `run`.
- A infra do Step Functions do plano original não existe (nenhum `states:*` no Terraform nem nos `serverless.yml`) e sai do plano.

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

- `process`: atributo `semantics` na versão publicada (ausente = 1; publicações novas gravam 2), no resumo e no OpenAPI; campos novos no catálogo e no `process-document`: `cancelPropagation` (subprocesso), `onExpiry` e o responsável da reatribuição (tarefa humana e aprovação), `compensation` (etapas de atividade e de pessoa), `until` com deslocamento (aviso sem ele); simulação com a semântica da versão.
- `process-graph`: semântica no interpretador (temporizador e espera por evento como esperas, subprocesso com `called` como espera de filha), reabertura de etapa (ativação nova), resoluções de incidente, vencimento com política, registro das etapas com compensação.
- `run` e `run-worker`: ativações `time`, `signal`, `incident` e `child`; update `signal`; pausa em duas fases com portões; incidentes, resoluções e `allowedResolutions`; workflow filho com `parentRunId` e propagação de cancelamento; compensação no cancelamento; cada mudança atrás de `getVersion` com histórico de replay. Rotas:

| Rota                                                                                         | Permissão           | Retorno e erros                                                                |
| -------------------------------------------------------------------------------------------- | ------------------- | ------------------------------------------------------------------------------ |
| `POST /v1/workspaces/{ws}/runs/{runId}/signals` (`Idempotency-Key` = identificador do sinal) | `executions:manage` | `202` com recibo; a mesma chave devolve o recibo; `409 activation_not_waiting` |
| `POST /v1/workspaces/{ws}/runs/{runId}/pauses` e `resumptions` (existem)                     | `executions:manage` | `202`; "pausa solicitada" até o ponto seguro; `409 run_is_child` numa filha    |
| `GET /v1/workspaces/{ws}/incidents?state=open`                                               | `executions:read`   | incidentes abertos do espaço, paginados                                        |
| `POST /v1/workspaces/{ws}/runs/{runId}/incidents/{incidentId}/resolutions`                   | `executions:manage` | `202`; `409 incident_resolved`; `422 resolution_not_allowed`                   |
| `GET /v1/workspaces/{ws}/runs/{runId}/children`                                              | `executions:read`   | execuções filhas                                                               |

- `board`: o fato `card.capacity-wait-expired.v1` passa a ser publicado no barramento para o `run` (esquema em `packages/contracts`).
- `task`: nada de regra nova (a etapa reaberta chega como `task.dispatched.v1`); conferir que a tarefa de temporizador e de espera deixa de nascer na semântica 2.

### BFF (rotas, allowlist, o que repassa)

- `runRoutePatterns` com `signals`, `incidents` (lista do espaço), `incidents/{incidentId}/resolutions` e `children`, conferidos contra o OpenAPI do `run` (`run_routes_test.go`); o relay já repassa `Idempotency-Key`.

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- Leitores e falso do `run` com os valores novos antes de qualquer tela (`run-contract.ts`, `run-api-fake.ts`).
- Tela nova "Intervenções" (`/processos/intervencoes`, guia `docs/guides/backoffice-nova-pagina.md`), item de menu com `permission: 'executions:read'`, resoluções com `executions:manage` a partir de `allowedResolutions`. Estados: carregando, vazio ("Nenhuma intervenção aberta"), erro.
- Cartão e tela da execução: estado de cada ativação (pessoa, marco, temporizador com "Vence em", sinal, intervenção, filha); "pausa solicitada" separada de "pausada"; ação "Registrar sinal" na espera por evento.
- Diagrama (ADR 0017): o bloco de subprocesso da mãe leva à execução filha, e a filha mostra a mãe; a lista mostra "filha de".
- Editor: data do temporizador com deslocamento; propagação de cancelamento no subprocesso; política de vencimento na tarefa humana e na aprovação; compensação.

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- L2 (`infra/terraform/envs/local/data`): índice novo na tabela do `run` para os incidentes abertos do espaço; destinos de `card.capacity-wait-expired.v1` (`board` -> `run-inbox`) e do comando interno `run.signal-requested.v1` em `message_destinations`.
- `serverless.yml` do `run`: só as permissões IAM que as rotas novas pedirem no índice novo.
- L4: imagem nova do `run-worker`, `apply` do `infra-local-services` e `promote` (Worker Versioning).

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- O limite de 5 níveis do subprocesso no editor (`MAX_CALL_DEPTH`, `subprocess-call.ts`), que a validação do `process` já faz (`call-too-deep`).
- A nota de que temporizador e espera por evento são resolvidos por pessoa (`task-kind-text.ts`), para as versões da semântica 2.

## Fora de escopo

- Sinal enviado por sistema externo com credencial própria e correlação por chave de negócio (07).
- Política de falha da tarefa automatizada e a resolução "verificar efeito incerto" (07, com as atividades reais).
- Notificação e tela ao vivo (08).

## Passos

- [x] 06.1 Resolver a P27 e a propagação padrão do cancelamento, realinhar o plano aos quatro serviços e ao Temporal e registrar as decisões no ADR 0043. Pronto quando as escolhas estão no relatório e o ADR está aceito.
- [x] 06.2 Semântica por versão (P27) de ponta a ponta no serviço: `semantics` na versão publicada (`process-core`, `process`, item, OpenAPI), lida pelo worker na carga da versão e passada ao interpretador e à simulação; o painel não muda (campo opcional). Pronto quando os testes de `process-core`, `process`, `process-graph` e `run-worker` passam com cobertura acima de 90% e o replay dos 7 históricos passa.
- [x] 06.3 Temporizador real de ponta a ponta (semântica 2): interpretador, `until` com deslocamento e o aviso sem ele, workflow (`real-timers`), ativação `time` com `dueAt` na projeção e no OpenAPI do `run`, estado no cartão e na execução ("Vence em"), data com deslocamento no editor, falso do e2e. Pronto quando os testes de unidade e do workflow (tempo saltado) passam; o temporizador de 1 minuto no Floci entra no 06.9.
- [x] 06.4 Sinais de ponta a ponta: ativação `signal`, rota, comando interno, update com validador, fatos de entrega e recusa, BFF, ação "Registrar sinal" no cartão e no painel do bloco, falso do e2e. Pronto quando os testes cobrem sinal duplicado, atrasado e para a ativação errada.
- [x] 06.5 Pausa em ponto seguro: duas fases, portões antes de novo despacho, prazos vencendo na pausa com o efeito retido, `run.paused.v1` no ponto seguro, "pausa solicitada" no cartão e na execução, falso do e2e com o passo manual do ponto seguro. Pronto quando o teste do workflow pausa uma execução com dois ramos em curso e ela só fica pausada no ponto seguro.
- [x] 06.6 Incidentes e vencimentos de ponta a ponta: modelo e resoluções, `onExpiry` (caminho de vencimento, abrir intervenção, reatribuir) no catálogo e no editor, espera por vaga vencida abrindo incidente (esquema e destino), índice e rotas, BFF, tela "Intervenções" com menu, permissão e estados, falso do e2e. Pronto quando os testes cobrem cada resolução de cada origem, a resolução repetida e a resolução não permitida.
- [x] 06.7 Execução filha e propagação de cancelamento de ponta a ponta: workflow filho da versão chamada, registro pai-filho, `children`, `cancelPropagation`, pausa da mãe nas filhas, filha que falha ou é cancelada abrindo incidente na mãe, limite de 5 níveis na execução, navegação mãe e filha no diagrama e na lista, campo no editor, retirada do `MAX_CALL_DEPTH` do painel, falso do e2e. Pronto quando os testes cobrem as duas políticas e a mãe lê a saída mapeada (CEL) da filha.
- [x] 06.8 Compensação de ponta a ponta: campo no catálogo e no editor, registro das etapas concluídas, tarefas de compensação em ordem inversa no cancelamento, linha do tempo e tela. Pronto quando os testes cobrem a compensação depois do cancelamento, com mãe e filha.
- [x] 06.9 Implantação e smokes no Floci: Terraform (índice e destinos), imagem do `run-worker` e `promote`, `process`, `run`, `run-consumer`, `task`, `board`; `run:smoke:journey` com sinal, temporizador, pausa, intervenção, mãe e filha. Pronto quando os smokes e os testes de integração passam.
- [x] 06.10 Retirada (D2): conferir que nada da regra resta no painel (`MAX_CALL_DEPTH`, nota de `task-kind-text.ts`) e que a tarefa de temporizador e de espera não nasce na semântica 2. Pronto quando o `rg` não acha a regra no painel.
- [x] 06.11 E2E (P05): pausa solicitada, sinal, temporizador, intervenção, subprocesso por versão publicada com mãe e filha (a lacuna de e2e do item 9) e o acesso sem `executions:manage`; validação de fechamento, um alvo por vez. Pronto quando `pnpm nx e2e backoffice-e2e` e a validação passam.
- [x] 06.12 Documentação: ADRs 0017 (diagrama com filhas), 0040 (mensagens novas) e 0042 (incidente do vencimento); `docs/guides/backoffice-api.md`, READMEs do `run`, do `process` e do painel, `AGENTS.md` do backoffice e do e2e, `packages/contracts/README.md`. Pronto quando `pnpm format:check` e `node tools/ai/check-instructions.mjs` passam.
- [x] 06.13 Conferência pela tela, no navegador, com o Floci: temporizador, sinal, pausa com ramos, intervenção de cada origem, mãe e filha com cancelamento e compensação. Pronto quando anotado no Registro.

## Validação (comandos exatos do repo, um por vez; smoke no Floci; e2e)

```bash
~/.claude/bin/heavy-run 'pnpm nx affected -t lint'
~/.claude/bin/heavy-run 'pnpm nx affected -t test'
~/.claude/bin/heavy-run 'pnpm nx affected -t typecheck'
~/.claude/bin/heavy-run 'pnpm nx affected -t build'
~/.claude/bin/heavy-run './gradlew --no-daemon -Pcoverage :process-graph:test :process-graph:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run './gradlew --no-daemon -Pcoverage :run-core:test :run-core:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run './gradlew --no-daemon -Pcoverage :run-worker:test :run-worker:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run 'pnpm nx run-many -t spotlessCheck -p board board-core board-consumer board-persistence process process-core process-graph process-document run run-core run-worker run-persistence task task-core'
~/.claude/bin/heavy-run 'pnpm nx validate contracts'
~/.claude/bin/heavy-run 'pnpm nx sync:check'
~/.claude/bin/heavy-run 'pnpm format:check'
pnpm nx run infra-local:local:provision
pnpm nx deploy run
pnpm nx run run:smoke:journey
pnpm nx smoke process
pnpm nx smoke task
pnpm nx smoke board
~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e'
```

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- Consulta do histórico após cancelamento, com mãe, filha e compensação (parte da entrega 4 da seção 9).
- Pausa com ramos em curso chega a "pausada" só no ponto seguro; a retomada preserva as etapas concluídas (proposta, seção 7).
- Sinal repetido não gera segunda entrega.
- Versão publicada antes desta entrega roda com a semântica da época.

## Riscos e como voltar atrás

- **Replay**: cada mudança de comandos do workflow fica atrás de `Workflow.getVersion` com histórico gravado; o worker `PINNED` mantém dois builds na transição.
- **Duas semânticas**: o ramo da semântica 1 fica até não haver versão antiga a executar (gatilho de revisão do ADR 0043).
- **Portões de pausa** acrescentam transições por etapa (proposta, seção 8); medir na 08.
- Voltar atrás: `git revert`; versões publicadas antes continuam com a semântica 1.

## Decisões pendentes (com recomendação)

- **P27**: decidida em 13/12/2026 pela recomendação: vale só para versões publicadas depois, pelo atributo `semantics` da versão publicada (ADR 0043).
- Propagação de cancelamento padrão: decidida em 13/12/2026 pela recomendação: cancelar a filha junto, e o autor pode escolher "deixar terminar" (ADR 0043).
- **P48** (motor, decidida na 00): o plano foi realinhado ao Temporal no 06.1.

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: dependência da P48 (motor) anotada; nenhum passo mudou.
- 12/12/2026: começo da entrega, cinco dias antes do início previsto (17/12); branch `feat/GH-9-signals-pause-interventions-subprocesses` a partir da `main` (`20ed51ef`), levando o fechamento da 05 sem commit; #9 em `In Progress`. O mantenedor pediu a entrega até o fim pelo caminho recomendado; escolhas no [relatório de decisões](./06-relatorio-de-decisoes.md).
- 13/12/2026: 06.1 concluído. Três inventários somente leitura (execução, modelagem, telas) mostraram o plano escrito para o `workflow` e o Step Functions, pausar e retomar já existentes, temporizador e espera por evento abertos como tarefa de pessoa, o subprocesso embutido com a cópia do desenho, nenhuma marca de semântica na versão publicada e a colisão do nome `Intervention`. P27 e a propagação padrão decididas pela recomendação; ADR 0043 aceito; plano reescrito com 13 passos, um recurso por vez. Validação: só Markdown, conferido com `pnpm format:check` nos arquivos do passo.
- 13/12/2026: 06.2 concluído por agente: `Semantics` no `process-graph` (1 ausente, 2 corrente), gravada pelo `ProcessVersion.publish`, no item da versão e no OpenAPI do `process` (`semantics`, opcional); o `RunLevel` a carrega (o subprocesso embutido herda a da mãe); o worker a lê na carga da versão (histórico antigo lido como 1); simulação do rascunho na corrente; o painel não muda. Validação no fim do 06.3 (registro abaixo). Decisões D1 a D5 no relatório.
- 13/12/2026: 06.3 concluído por dois agentes. Serviço: temporizador da semântica 2 como ativação `time` com `dueAt`, sem tarefa, vencendo pelo mecanismo do prazo (`getVersion("real-timers")`, histórico `real-timers.json`), `until` com deslocamento (`CalendarText.momentOf`) e o aviso `until-without-offset`, fatos `run.timer-started.v1` e `run.timer-withdrawn.v1`, OpenAPI do `run` com `time` e `dueAt`; validação do agente com 7 projetos acima de 90% de cobertura (ramos de 94,00% a 99,31%) e replay de 8 históricos. Tela: leitores com os seis estados da ativação, "Aguardando o temporizador" com "Vence em" no cartão, temporizadores no painel do bloco, `until` gravado com o deslocamento do navegador, textos da linha do tempo; Vitest de 21 arquivos (308 testes), `tsc` e Biome. A rodada do lote (`nx affected`) vem depois do serviço do 06.4. Decisões D6 a D13 e T1 a T18 no relatório.
- 13/12/2026: 06.4 concluído por dois agentes. Serviço: espera por evento da semântica 2 como ativação `signal` (com `eventName` e o prazo do nó), `POST .../runs/{runId}/signals` (`Idempotency-Key` = identificador, recibo `202`, `409 activation_not_waiting`), comando interno `run.signal-requested.v1` (destino no Terraform), update `signal` com `updateId` e validador, fatos de espera, entrega e recusa, `activationId` em toda ativação, BFF; validação do agente com 7 projetos acima de 90% (ramos de 93,79% a 99,37%), replay de 9 históricos e `nx test backoffice-bff`. Tela: "Aguardando um sinal" no cartão, "Registrar sinal" no cartão e no painel do bloco (`executions:manage`, ativa ou pausada), textos da linha do tempo; Vitest de 25 arquivos (280 testes), `tsc` e Biome. Decisões D1 a D12 e U1 a U12 no relatório.
- 13/12/2026: 06.5 concluído por dois agentes. Serviço: pausa em duas fases no workflow (`getVersion("pause-gates")`, histórico `pause-gates.json`): decisões recusadas no pedido, resposta de marco, vencimentos e sinais aplicados na pausa com o que abririam retido no portão, `run.paused.v1` só no ponto seguro (nenhum marco esperando resposta), retomada soltando o portão na ordem; o comportamento antigo segue provado pelos 5 testes de antes; REST sem mudança; `run-worker` com 181 testes e 93,67% de ramos, replay de 10 históricos. Tela: "Pausa solicitada" e "Retomada solicitada" no cartão e no status da execução, decisões travadas com pedido pendente, aviso novo da pausa, `card-run-situation.ts` e o falso do `run` divididos; Vitest de 24 arquivos (240 testes), `tsc` e Biome. Decisões D1 a D14 e Q1 a Q9 no relatório.
- 13/12/2026: validação do primeiro lote (06.2 a 06.5), sem ninguém editando, pelo `heavy-run`: `pnpm nx affected -t lint` (4 projetos) e `pnpm nx affected -t test --parallel=1` (12 projetos, 119 tarefas, 6 min 9 s), os dois passando. `typecheck`, `build`, `spotlessCheck`, `format:check` e `sync:check` ficam para a validação de fechamento.
- 13/12/2026: 06.6 concluído por dois agentes. Serviço: incidentes no `run` (no agregado e em item próprio com o índice esparso `gsi4` no Terraform), abertos pela tarefa ou aprovação vencida com `onExpiry` `open-incident` e pela espera por vaga vencida (esquema `card.capacity-wait-expired.v1`, publicado pelo `board`, destino no Terraform), resoluções `retry`, `skip`, `confirm` e `reassign` com `allowedResolutions`, política `reassign` sem incidente, `GET .../incidents?state=open` e `POST .../incidents/{incidentId}/resolutions`, comando interno e update com validador (`getVersion("incidents")`, histórico `incidents.json`), catálogo na versão 4, BFF; 11 projetos Java acima de 90% (ramos de 92,40% a 100%), replay de 11 históricos, BFF e contratos. Tela: "Intervenções" em `/processos/intervencoes` (menu `executions:read`, resolver com `executions:manage`, estados carregando, vazio e erro), "Precisa de intervenção" no cartão e na execução, `onExpiry` no editor, docs do painel; Vitest de 156 arquivos (1.642 testes), `tsc` e Biome. A conferência pelo navegador fica para o 06.13. Decisões S1 a S24 e I0 a I11 no relatório.
- 13/12/2026: 06.7 concluído por dois agentes (a tela antes do serviço, contra o contrato fixado no relatório). Serviço: subprocesso com versão chamada na semântica 2 como workflow filho (`getVersion("child-runs")`, histórico `child-runs.json`), filha gravada com `parentRunId` e id `<mãe>.<ativação>`, herdando cartão e vínculo sem reservar o cartão, saídas mapeadas (CEL) com os dados da filha, `cancelPropagation` (`cancel` e `let-finish`), pausa da mãe nas filhas com o ponto seguro esperando as filhas, `409 run_is_child`, filha que falha ou é cancelada abrindo o incidente `child-failed`, limite de 5 níveis na execução e na validação do próprio desenho, `GET .../children`; 8 projetos Java acima de 90% e BFF. Tela: "Aguardando a execução filha" com o link para a filha, "Execução mãe" no cabeçalho, "Filha da execução mãe" na lista, controles da filha sem pausar e retomar, campo no editor e a retirada do `MAX_CALL_DEPTH` do painel; Vitest de 161 arquivos (1.692 testes), `tsc` e Biome. Decisões R1 a R25 e F1 a F10 no relatório.
- 13/12/2026: 06.8 concluído por dois agentes (a tela antes do serviço, contra o contrato fixado no relatório). Serviço: `compensation` e `compensationAssignee` em tarefa humana, aprovação, tarefa automatizada e envio de mensagem; no cancelamento, uma compensação de cada vez, da última etapa concluída para a primeira, como tarefa de pessoa (`nodeKind` `compensation`, com `description`), na execução original, que fica `cancelling` até a última; a filha cancelada junto compensa na própria execução; `getVersion("compensation")`, histórico `compensation.json`; também as rotas do sinal e dos incidentes no `serverless.yml` do `run` e o esquema de `values` corrigido; 14 projetos Java acima de 90%, replay de 13 históricos, BFF e contratos. Tela: campos no editor, "Desfazendo etapas" no cartão e na execução, decisão da compensação liberada em `cancelling`, rótulo "Compensação" e a descrição na caixa de tarefas; Vitest de 165 arquivos (1.747 testes), `tsc` e Biome. Também: correção do `board` (o `retry` da espera por vaga vencida recoloca o cartão na fila; `board-core` com 901 testes). Decisões Z1 a Z18, K1 a K8 e B1 a B4 no relatório.
- 13/12/2026: validação do segundo lote (06.6 a 06.8 e a correção do `board`), sem ninguém editando, pelo `heavy-run`: `pnpm nx affected -t lint` (6 projetos) e `pnpm nx affected -t test --parallel=1` (212 tarefas, 8 min 38 s), os dois passando.
- 13/12/2026: 06.10 concluído: `rg 'MAX_CALL_DEPTH|nestingDepth'` não acha nada no painel (retirado no 06.7, com a validação `call-too-deep` do `process` cobrindo o próprio desenho); a nota de `task-kind-text.ts` passou a dizer que temporizador e espera por evento só viram tarefa nas versões da semântica 1; no `run`, o despacho usa `Semantics.timerWaitsByItself()` e `eventWaitsForSignal()`, com os testes da semântica 1 intacta. Validação do arquivo no fechamento.
- 13/12/2026: 06.9 concluído por agente, com uma limitação de ambiente. Implantados `infra-local-data` (`gsi4` e as regras do barramento), `process`, `run`, `run-consumer`, `run-worker` (imagem `sha-20ed51e-dirty-7724a8657ecf`, aplicada e promovida), `task`, `task-consumer`, `board`, `board-consumer` e `backoffice-bff`. Passaram `smoke run` (24), `run:smoke:journey` (49 conferências em 22 min, com temporizador de 1 minuto, sinal, pausa com ramos, incidente, mãe e filha com cancelamento e compensação), `smoke process` (117), `smoke task` (18) e `smoke backoffice-bff` (65); a espera por vaga vencida com `retry` passou numa execução isolada. O `smoke board` falhou nas duas tentativas por escrita lenta no Floci (diário do PITR de 54 MB, `ApiCallTimeoutException` de 5 s), limitação de ambiente registrada no relatório e levada ao mantenedor (zerar o Floci é destrutivo). Achados D2 (movimento repetido depois de estouro de tempo, código anterior à entrega) e D4 (chave do incidente na tela, corrigida em seguida) no relatório.
- 13/12/2026: 06.11 concluído. E2E adiantado por agente em quatro lotes (falso do `run` com ativações `time`, `signal`, `incident`, `child` e de compensação, pausa em duas fases, incidentes numerados por execução, filhas, compensação; specs novos `process-run-timer`, `process-run-signals`, `process-incidents`, `process-subprocess-run` e `process-compensation`, e os ajustes em `process-run-pause`, `process-run-access` e `board-process`). Validação de fechamento, um alvo por vez, com ninguém editando: `nx affected -t lint`, `-t test` (22 projetos), `-t typecheck`, `-t build` (22 projetos), `-t spotlessCheck` (14 projetos), `nx validate contracts` (14 esquemas, 175 exemplos), `nx sync:check`, `pnpm format:check` (6 históricos formatados e o replay de novo, 2 testes) e `check-instructions`; `pnpm nx e2e backoffice-e2e` com 215 de 218 e três falhas corrigidas (falso, teste e um defeito anterior da tela: o painel do cartão fechava ao voltar para a aba, porque o `refresh` esvaziava as colunas); depois da correção, `lint`, `build` e `format:check` de novo passando, `test` com 1 falha por tempo sob carga (`TemporalExecutionEngineTest`, que passou sozinho em 31 s) e o e2e com 218 de 218.
- 13/12/2026: 06.12 concluído por agente em quatro rodadas: ADRs 0017, 0031, 0040, 0041, 0042 e 0043, READMEs de `run`, `process`, `task`, `board`, `backoffice-bff` e do painel, `docs/guides/backoffice-api.md` e `docs/guides/backoffice-nova-pagina.md`, `AGENTS.md` do backoffice e do e2e e o README do `contracts`; `pnpm format:check` e `check-instructions` passando na validação de fechamento.
- 13/12/2026 10:42: 06.13 concluído por agente, com o painel na 3000 e o BFF local na 4020 contra o Floci (workspace "Conferência 06"; capturas em `/tmp/claude-1000/s/939275079655/scratchpad/06/tela/`): temporizador, sinal, pausa com ramos (pausa solicitada até o ponto seguro, etapa retida e aberta na retomada), intervenções (prazo vencido com "Repetir a etapa" e "Reatribuir a tarefa", filha cancelada, vazio), mãe e filha (cancelamento propagado, filha sem pausar, "Execução mãe") e compensação, tudo pela tela e pelo editor. Achados registrados no relatório: espera por vaga sem item da fila numa rodada (provável efeito do Floci lento), `500` de 5 s do Floci, dois textos das telas da 04 sob falha de leitura e uma melhoria de texto no cancelamento da mãe; nenhum defeito do código desta entrega. Entrega concluída; commit, push e PR aguardam o pedido do mantenedor, e a #9 segue `In Progress` até o merge.
- 13/12/2026 13:45: fechamento, a pedido do mantenedor (commit, push, PR e merge na `main`). 22 commits por projeto em Conventional Commits; PR [#36](https://github.com/mateusmacedo/process-platform/pull/36) pelo `pr-create.mjs`. A CI falhou no `run-worker` por duas corridas no falso das atividades dos testes, expostas pela disputa de CPU (a projeção entregue ao teste antes de a atividade concluir no servidor de teste, e o registro das chamadas depois da publicação), corrigidas na causa e provadas sob carga; os 33 achados do SonarCloud foram corrigidos (com a divisão do `InterpreterWorkflow` em `RunActivityCalls` e `Incidents` para o `S6539`, e a renomeação que ela pediu para o `S1845`), sem mudar os comandos do workflow; o job do SonarCloud falhou uma vez por download do Maven Central e passou ao rodar de novo. Com as 12 verificações verdes, o gate `OK` e nenhum achado aberto, merge por rebase em `77b2168f` (29 commits); #9 fechada, milestone 06 fechada, #33 na milestone 07, status update publicado. Escolhas no relatório.
