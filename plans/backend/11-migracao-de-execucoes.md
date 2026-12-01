# 11. Migração de execuções entre versões

Estado: não iniciada | Depende de: 03, 05, 06 | Itens do levantamento: nenhum diretamente (pedido do mantenedor em 01/12/2026)

## Objetivo

Permitir que quem opera leve execuções em curso de uma versão publicada de um processo para outra, sempre por ação **explícita e autorizada**, nunca automática: análise prévia (por execução e em lote) com relatório de incompatibilidades, mapa de nós editável, execução em lote limitada, idempotente e auditada, tarefas humanas abertas levadas para a versão nova, permissão própria e tela para escolher as versões, ler o relatório, confirmar e acompanhar. A regra geral da proposta continua: o cartão termina na versão em que começou, a menos que alguém o migre.

## Estado atual (com evidência: caminho de arquivo)

- Proposta, seção 1 ("Para quem modela"): o cartão que começou na versão 3 termina pelas regras da versão 3; seção 4 ("Artefato executável"): versão imutável da máquina por processo e início sempre pelo ARN da versão.
- 03 (plano): início pelo ARN da versão com nome igual ao `runId` (03.10); reserva do `runId` ativo no cartão e liberação só se o `runId` ainda corresponder (03.8 e 03.17); critério de aceite "a execução em curso continua na versão dela" (03.32).
- 00.5 (plano): prova no Floci que uma execução iniciada pela versão 1 termina com a definição da versão 1 depois de um `UpdateStateMachine`.
- Fato técnico a registrar no ADR: o Step Functions não migra uma execução em curso para outra versão da máquina; uma execução termina na definição com que começou. Migrar é: pausar em ponto seguro, analisar a compatibilidade, encerrar a execução antiga com desfecho "migrada" e iniciar a versão nova na posição equivalente, com os dados levados.
- 02 (plano): IDs de nó estáveis no grafo (proposta, seção 4), comparação de revisões (02.12) e compilador para ASL que sempre começa no nó de início (02.13): não existe entrada de retomada.
- 05 e 06 (planos): espera por vaga, coleções (`Map`), laço declarado, pausa em ponto seguro, `run.lifecycle` de duas dimensões, intervenções e execuções filhas.
- 04 (plano): tarefa decidida tarde devolve `409 task_superseded`.
- O painel nunca migrou execuções; o motor do navegador sai na 03.

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

Contexto `run` (migração) e contexto `process` (compilador).

- Modelo: `MigrationPlan` (processo, versão de origem, versão de destino, mapa de nós de origem para destino, iniciado com os IDs iguais e editável quando o ID não bate, revisão), `MigrationAnalysis` (por execução: migrável ou não, com os motivos: nó atual sem correspondente, nó de destino que não é ponto de retomada (P45), ramo paralelo, coleção ou execução filha em curso (P42), dado que não valida no esquema da versão de destino (P47), marco exigido pela versão nova sem destino na versão do vínculo fixada, tarefas humanas abertas e o que acontece com elas (P43)), `MigrationBatch` (lote com limite de tamanho e de concorrência, estado por item, idempotente por `(batchId, runId)`) e a ligação entre a execução antiga e a nova (P46).
- Compilador (02): as versões publicadas a partir desta entrega ganham uma **entrada de retomada**: um estado inicial que, quando a entrada traz o nó de destino e os dados levados, despacha direto para o estado correspondente; sem esses campos, começa no início, como hoje. A versão guarda se é retomável; versões publicadas antes não são destino válido (mesma lógica da P27). O simulador da 02 aceita a mesma entrada, e o teste de equivalência cobre a retomada.
- Migração de uma execução, em passos idempotentes e reconciliados: pedir a pausa (06) e esperar "pausada" em ponto seguro; refazer a análise sobre o estado atual (`409 migration_analysis_stale` se mudou); numa transação, passar a reserva do cartão do `runId` antigo para o novo, marcar a antiga como "migrando" e gravar o comando na outbox; `StopExecution` da antiga com a causa "migrada" (o **ponto sem volta**); `StartExecution` da versão de destino com o nome do novo `runId` e a entrada de retomada; tarefas humanas conforme a P43; evento `run.migrated.v1` e atividade no cartão. Antes do ponto sem volta, desistir retoma a execução antiga; depois dele, o reconciliador só conclui para a frente. Nunca há duas execuções ativas por cartão.
- Auditoria: quem pediu, quando, plano, versões, mapa usado e resultado por execução; a execução antiga aponta para a nova e a nova para a antiga.
- Rotas:

| Rota                                                                                           | Permissão                                     | Retorno e erros                                                                                             |
| ---------------------------------------------------------------------------------------------- | --------------------------------------------- | ----------------------------------------------------------------------------------------------------------- |
| `POST /v1/processes/{id}/migration-plans`; `GET`, `PATCH /v1/migration-plans/{id}`             | `executions:migrate` (P44) e `processes:read` | `422 migration_target_not_resumable`, `422 migration_plan_invalid` (nó inexistente ou não retomável); `412` |
| `POST /v1/migration-plans/{id}/analyses`; `GET /v1/migration-plans/{id}/analyses/{analysisId}` | `executions:migrate`                          | `202` com `Location`; relatório por execução, com os motivos                                                |
| `POST /v1/migration-plans/{id}/batches`                                                        | `executions:migrate`                          | `202` com `Location`; `Idempotency-Key`; `409 run_not_migratable`, `409 migration_in_progress`              |
| `GET /v1/migration-batches/{id}`, `POST /v1/migration-batches/{id}/cancellations`              | `executions:migrate`                          | estado por item; cancelar só para itens ainda não iniciados                                                 |
| `GET /v1/runs/{id}` (já existe)                                                                | `executions:read`                             | passa a trazer a execução de origem e a de destino da migração                                              |

- Esquemas em `packages/contracts`: `MigrateRun.v1` (comando) e `run.migrated.v1` (fato).

### BFF (rotas, allowlist, o que repassa)

- Allowlist das rotas novas sob `/panel-api/v1/*`, com `Idempotency-Key`, `If-Match`, `ETag` e `Location`. Nada de regra.

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- Tela "Migração de execuções" (rota a criar pelo guia `docs/guides/backoffice-nova-pagina.md`; sugestão `/processos/migracoes`, filha de "Processos" no menu), item de menu com `permission: 'executions:migrate'`. Fluxo: escolher o processo, a versão de origem e a de destino (só as retomáveis), ver a comparação (02.12) e o mapa de nós, editar o mapa onde o ID não bate, rodar a análise, ler o relatório (migráveis, não migráveis com o motivo, tarefas afetadas), escolher as execuções, confirmar num diálogo que diz que a migração não volta atrás e acompanhar o lote. Estados: carregando, vazio ("Nenhuma execução em curso nesta versão"), erro, análise vencida (reanalisar).
- Cartão e tela de execução: "migrada da versão N" e "migrada para a versão M", com ligação entre as duas execuções; o diagrama (ADR 0017) navega entre elas.
- Se a 08 já estiver concluída, o acompanhamento do lote usa o tempo real dela; senão, relê periodicamente pela tela.

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- L2: fila `run-migrations` e DLQ, consumida com concorrência limitada. SSM `workflow/run-migrations-queue/{url,arn}`.
- `serverless.yml` do `workflow`: Lambda do consumidor de migrações (forma conforme a P12); as permissões `states:StopExecution` e `StartExecution` restritas ao prefixo já existem desde a 03.

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- Nada a retirar: é capacidade nova, e o painel nunca migrou. Muda o texto que diz que a execução continua na versão em que começou, que passa a citar a exceção da migração explícita.

## Fora de escopo

- Migração automática, por regra ou na publicação: sempre ação de uma pessoa autorizada.
- Execuções com ramo paralelo, coleção ou execução filha em curso, se a P42 ficar com a recomendação: aparecem como não migráveis, com o motivo.
- Migrar entre processos diferentes (só entre versões do mesmo processo).
- Mudar a versão do vínculo do quadro: a análise só confere se os marcos da versão nova têm destino na versão do vínculo fixada no início.
- Desfazer uma migração concluída: uma execução migrada não volta.

## Passos

- [ ] 11.1 Resolver com o mantenedor P42 a P47. Pronto quando as escolhas estão no Registro.
- [ ] 11.2 ADR "Migração de execuções entre versões" (obrigatório): ação explícita e autorizada, nunca automática; o Step Functions não migra execução em curso; a sequência pausar, analisar, encerrar a antiga como "migrada" e iniciar a nova na posição equivalente; a entrada de retomada; o ponto sem volta; a identidade da execução migrada (P46); o escopo da primeira versão (P42). Pronto quando `Aceito`, no índice `docs/adr/README.md`, com o ADR do motor (00.11) apontando para ele.
- [ ] 11.3 `access`: `executions:migrate` no catálogo (P44), com o papel `Administrador` recebendo a permissão e o rótulo na tela de papéis. Pronto quando os testes do `access` e do `access-core` passam com cobertura acima de 90%.
- [ ] 11.4 Núcleo: `MigrationPlan`, mapa padrão por ID estável e validação do mapa (nó inexistente, nó que não é ponto de retomada, P45). Pronto quando `pnpm nx test workflow-core` passa com cobertura acima de 90%.
- [ ] 11.5 Análise de compatibilidade por execução: posição atual pelas ativações abertas, mapa, ponto de retomada, blocos em curso (P42), dados contra o esquema da versão de destino (validador da P10, P47), marcos no vínculo fixado e tarefas abertas (P43). Pronto quando o teste de tabela cobre cada motivo de recusa e o caso migrável.
- [ ] 11.6 Compilador e simulador com entrada de retomada nas versões publicadas a partir daqui, e a marca de versão retomável. Pronto quando os testes de arquivo esperado passam e, no Floci, uma execução iniciada com o nó de destino começa nele com os dados levados (teste de equivalência da 02 ampliado).
- [ ] 11.7 Rotas de plano e análise, com a análise em lote assíncrona e limitada. Pronto quando `@QuarkusTest` cobre sucesso, `403` sem `executions:migrate`, `412`, `422` por motivo e o relatório.
- [ ] 11.8 Infra L2: fila `run-migrations` e DLQ, com SSM. Pronto quando `plan` e `apply` de `infra-local-data` passam e a fila aparece no Floci.
- [ ] 11.9 Migração de uma execução: pausa, reanálise, transação com a troca da reserva, `StopExecution`, `StartExecution` com a entrada de retomada, `run.migrated.v1` e atividade no cartão. Pronto quando o teste de integração com o Floci migra uma execução parada numa tarefa humana, ela termina na versão nova, e a reentrega do comando não cria segunda execução.
- [ ] 11.10 Falha no meio: falha injetada em cada passo; antes do ponto sem volta a antiga é retomada, depois dele o reconciliador conclui o início da nova. Pronto quando os testes mostram, em cada caso, uma única execução ativa por cartão e a reserva coerente.
- [ ] 11.11 Tarefas humanas abertas (P43): levadas para a execução nova com o mesmo responsável e o prazo original; a antiga fecha como superada, e uma decisão nela devolve `409 task_superseded`. Pronto quando os testes cobrem tarefa assumida, tarefa por papel e decisão tardia.
- [ ] 11.12 Lote: limite de tamanho e de concorrência, estado por item, idempotência por `(batchId, runId)`, cancelamento dos itens não iniciados e relatório final. Pronto quando o teste de integração migra 20 execuções com uma falha provocada e o relatório mostra 19 migradas e 1 com o motivo.
- [ ] 11.13 Consultas e auditoria: execução com origem e destino da migração, timeline com a migração, registro de quem pediu e do plano usado. Pronto quando os testes cobrem as duas pontas e a timeline.
- [ ] 11.14 Auditoria de permissões das rotas novas: matriz rota por permissão, no mesmo formato da auditoria da 08. Pronto quando a matriz cobre todas as rotas novas do OpenAPI.
- [ ] 11.15 Contrato, implantação e smoke: publicar a versão 1, iniciar, parar numa tarefa, publicar a versão 2, analisar, migrar, decidir e conferir o término na versão 2. Pronto quando `pnpm nx smoke workflow` passa no Floci.
- [ ] 11.16 BFF: allowlist das rotas novas. Pronto quando `pnpm nx test backoffice-bff` passa.
- [ ] 11.17 Painel: tela "Migração de execuções" com menu, permissão, estados, mapa editável, relatório, confirmação do que não volta atrás e acompanhamento do lote. Pronto quando os testes de unidade cobrem cada estado e quem não tem `executions:migrate`.
- [ ] 11.18 Painel: cartão, tela de execução e diagrama com a origem e o destino da migração. Pronto quando os testes de unidade passam.
- [ ] 11.19 E2E (P05): análise com execução não migrável, migração de uma execução e decisão na versão nova. Pronto quando `pnpm nx e2e backoffice-e2e` passa.
- [ ] 11.20 Documentação: ADR 0017 (diagrama com execuções ligadas por migração) e os textos que dizem que a execução termina na versão em que começou. Pronto quando `pnpm format:check` passa.
- [ ] 11.21 Conferência pela tela, no navegador, com o Floci: analisar, ver o motivo de uma execução não migrável, editar o mapa, migrar um lote pequeno, decidir a tarefa na versão nova e ver as duas execuções ligadas. Pronto quando anotado no Registro e a validação de fechamento passou.

## Validação (comandos exatos do repo, um por vez; smoke no Floci; e2e)

```bash
~/.claude/bin/heavy-run 'pnpm nx affected -t lint'
~/.claude/bin/heavy-run 'pnpm nx affected -t test'
~/.claude/bin/heavy-run 'pnpm nx affected -t typecheck'
~/.claude/bin/heavy-run 'pnpm nx affected -t build'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow-core:test :workflow-core:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow:test :workflow:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run './gradlew -Pcoverage :access-core:test :access-core:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run './gradlew -Pcoverage :access:test :access:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run 'pnpm nx run-many -t spotlessCheck -p workflow workflow-core access access-core'
~/.claude/bin/heavy-run 'pnpm format:check'
node tools/ai/check-instructions.mjs
pnpm nx run infra-local:local:provision
pnpm nx deploy access
pnpm nx deploy workflow
pnpm nx smoke workflow
pnpm nx smoke backoffice-bff
~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e'
```

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- Sem ação explícita, toda execução termina na versão em que começou (seção 9, entrega 1, continua valendo).
- A análise aponta, por execução, por que ela não pode ser migrada, e nada é migrado sem confirmação de quem tem `executions:migrate`.
- Uma execução migrada termina na versão de destino, sem repetir etapa já concluída, com uma única execução ativa por cartão em qualquer falha no meio.
- O histórico da execução antiga e o da nova ficam consultáveis e ligados (parte da entrega 4 da seção 9: histórico consultável).
- A migração é feita e acompanhada pela tela, de ponta a ponta, no Floci (rule `frontend-delivery`).

## Riscos e como voltar atrás

- **Irreversível por natureza**: uma execução migrada não volta para a versão antiga, porque a execução antiga foi encerrada no motor. O ADR e a tela dizem isso; até o `StopExecution` (ponto sem volta), desistir retoma a execução antiga.
- **Dado que muda de sentido entre versões**: o esquema valida o formato, não o significado; a comparação de revisões na tela e o mapa editável ajudam quem decide, e a P47 recusa o que não valida.
- **Efeito externo repetido**: retomar num nó de atividade repetiria o efeito; a P45 limita a retomada a nós de espera.
- **Custo**: cada migração soma pausa, encerramento e início (transições na AWS, proposta seção 8); o lote tem limite e a medição entra na da 08.
- **Floci**: `StopExecution` e o início por versão dependem da prova 00.5.
- Voltar atrás da capacidade: retirar `executions:migrate` de todos os papéis bloqueia o uso sem deploy; `git revert` dos commits da entrega remove a capacidade, e as execuções já migradas continuam na versão de destino.

## Decisões pendentes (com recomendação)

- **P42** escopo da primeira versão: (recomendado) só execuções cujas ativações abertas estão fora de ramo paralelo, coleção (`Map`) e execução filha em curso; as demais aparecem como não migráveis, com o motivo. Alternativa: migrar também blocos em curso, com retomada por ramo e por item (compilador e análise bem mais complexos, maior risco de semântica errada).
- **P43** tarefas humanas abertas: (recomendado) reemitir na execução nova como tarefa nova ligada à antiga, com o mesmo responsável (ou papel), a assunção e o prazo original; a antiga fecha como superada. Alternativa: manter o mesmo identificador de tarefa e trocar só o token técnico (preserva endereços e notificações, mas mistura a tarefa entre duas execuções no histórico).
- **P44** permissão: (recomendado) `executions:migrate`, nova no catálogo do `access`, separada de `executions:manage`, porque a ação é rara e não volta atrás. Alternativa: reaproveitar `executions:manage` (menos permissões, mas quem pausa e cancela passa a poder migrar).
- **P45** pontos de retomada: (recomendado) só nós de espera (tarefa humana, aprovação, espera por sinal, temporizador e espera por vaga), onde nada é reexecutado. Alternativa: qualquer nó, inclusive atividade automática, o que reexecuta a atividade e exige a classificação de efeito da 07 para não repetir efeito externo.
- **P46** identidade da execução migrada: (recomendado) um `runId` novo, com a execução antiga apontando para a nova e a reserva do cartão passada na mesma transação; o nome idempotente no Step Functions continua igual ao `runId` (03.10). Alternativa: um `runId` lógico com várias execuções técnicas (a proposta, seção 5, prevê encadear execuções técnicas sob um `runId` lógico): o cartão vê uma execução só, mas o nome no motor passa a ser `runId` mais um sufixo, mudando a regra de idempotência da 03.
- **P47** dados incompatíveis com o esquema da versão de destino: (recomendado) recusar na análise, sem transformação, na primeira versão. Alternativa: transformação por expressões CEL no plano de migração (campo de destino calculado dos dados da execução antiga), validada pelo esquema da versão nova antes do ponto sem volta.
- **P48** motor de execução (decidido na 00): esta entrega foi escrita para o Step Functions, que não migra execução em curso (encerrar a antiga e iniciar a nova com entrada de retomada). Se a P48 escolher o Operaton, a entrega **encolhe**: o motor tem API de migração de instância entre versões e de modificação de instância, e o trabalho passa a ser gerar o `MigrationPlan` do motor a partir do diff do grafo (02.12), com a análise, o lote, a permissão e a tela que já estão aqui; a P46 muda, porque a migração nativa mantém a mesma instância (sem `runId` novo), e a P45 e a P42 são revistas pelo que o motor aceita. Com o Temporal, a versão fica fixa por worker (Pinned) ou é trocada por Auto-Upgrade, e a migração continua sendo trabalho do domínio sobre o workflow interpretador. Nada é reescrito agora; se a P48 não for o Step Functions, o primeiro passo da entrega é revisá-la conforme o ADR do motor (00.11). Fontes: `pesquisa-open-source.md`.

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: dependência da P48 anotada (com o Operaton a entrega encolhe e a P46 muda); nenhum passo mudou.
