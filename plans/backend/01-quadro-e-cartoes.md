# 01. Quadro e cartões

Estado: não iniciada | Depende de: 00 | Itens do levantamento: 3, 4 (parte manual), 10 (workspace e responsável), 1 (permissões `boards:*`)

## Objetivo

O quadro passa a viver no `workflow`: quadros, colunas, cartões, tipos de cartão, movimentos com revisão, WIP atômico com `409 column_wip_limit`, `Idempotency-Key`, histórico do cartão, relações entre cartões, tudo isolado por workspace e com `boards:*` conferido no backend. O painel deixa de guardar o quadro no navegador e de gravar o documento inteiro: cada ação vira um comando. É a primeira capacidade retirada do painel (D2).

## Estado atual (com evidência: caminho de arquivo)

- Regra do quadro no painel: `apps/frontend/backoffice/src/app/(painel)/quadro/model` (cerca de 8,5 mil linhas sem testes): cartões e movimentos (`cards.ts`, `card-moves.ts`, `board-change.ts`), colunas e WIP (`lanes.ts`, `lane-state.ts`, `board-settings.ts`, com `wipEnabled`, `wipLimit` e `wipStrict` em `board.ts`), tipos (`card-types.ts`), relações (`relations.ts`, `relation-mirror.ts`, ADR 0020), histórico (`history.ts`, `activity*.ts`), regras do quadro (`rules.ts`: `parentWaitsChildren`, `parentFollowsChildren`, `doneWaitsProcess`, `processEndMovesCard`, `doneWaitsBlockers`, `childInherits`), hierarquia, dependências, etiquetas, prazo, checklist, comentários, reações e anexos.
- O cartão carrega a execução do processo (`BoardCard.process` e `stepOf` em `board.ts`); as execuções em andamento são lidas dos documentos dos quadros (`apps/frontend/backoffice/src/shared/process/board-runs-http.ts` e `board-runs-source.ts`).
- Persistência: documento inteiro com `If-Match` (`quadro/store/http-board-store.ts`, `shared/api/boards-api.ts`, contrato `apps/frontend/backoffice-mock/openapi.yaml`, ADR 0018) ou `localStorage` (`quadro/store/browser-board-store.ts`, `quadro/model/storage.ts`, `quadro/browser-storage.ts`).
- WIP: só a opção que bloqueia movimento de pessoa (`wipStrict`); sem contador atômico nem `409` (item 4 do levantamento).
- Tipos de cartão: catálogo por quadro com nome e cor, sem campos por tipo (item 3).
- Responsável: nome livre da lista do quadro (`quadro/model/people.ts`), sem ligação com pessoas do `access` (item 10).
- Workspace: nem as chaves do `localStorage` nem o contrato têm workspace; o painel já sabe o workspace ativo (`apps/frontend/backoffice/src/core/session/active-workspace.ts`).
- Permissões: `boards:read`, `boards:create`, `boards:update`, `boards:delete` existem no catálogo do `access` (`access-core/.../domain/model/Permission.java`) e ninguém as confere; o menu não declara `permission` (`apps/frontend/backoffice/src/layout/nav.ts`).
- BFF: nove rotas do documento em `apps/backend/backoffice-bff/cmd/backoffice-bff/panel_api_routes.go` (ADR 0023).

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

Contexto `board` do `workflow-core` (`board/domain/model`, `board/domain/port/out`, `board/application/service`) e adaptadores no `workflow`.

- Modelo: `Board` (nome, prefixo do código, regras, etiquetas, tipos de cartão), `Column` (nome, ordem, WIP com limite e rigidez, ocupação), `Card` (`Card.moveTo(...)` encapsula a mudança; título, descrição, tipo e campos do tipo, etiquetas, prazo, checklist, responsável por ID interno, pai, bloqueios, posição, revisão), `CardActivity`.
- Portas: `Boards`, `Cards`, `CardActivities`, `Attachments`, `People` e `Grants` (consulta ao `access` ou projeção local, P03), `Clock`, `Ids`. A transação de movimento é uma porta de unidade de trabalho que o adaptador grava com `TransactWriteItems` (cartão, contadores de origem e destino com `ocupação < limite`, idempotência, atividade e outbox; proposta, seção 3).
- Rotas (todas exigem JWT; P04 define o prefixo de workspace):

| Rota                                                                                     | Permissão                                       | Erros de domínio                                                                                                       |
| ---------------------------------------------------------------------------------------- | ----------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------- |
| `GET /v1/workspaces/{ws}/boards`, `POST /v1/workspaces/{ws}/boards`                      | `boards:read`, `boards:create`                  | `forbidden`, `invalid_input`                                                                                           |
| `GET /v1/boards/{id}`, `PATCH /v1/boards/{id}`, `DELETE /v1/boards/{id}`                 | `boards:read`, `boards:update`, `boards:delete` | `precondition_failed`, `board_has_cards` (409)                                                                         |
| `POST /v1/boards/{id}/columns`, `PATCH /v1/boards/{id}/columns/{columnId}`, `DELETE ...` | `boards:update`                                 | `column_has_cards` (409), `column_wip_below_occupancy` (409)                                                           |
| `GET /v1/boards/{id}/cards?columnId=&cursor=&query=`, `POST /v1/boards/{id}/cards`       | `boards:read`, `boards:update`                  | `invalid_input`                                                                                                        |
| `GET /v1/cards/{id}`, `PATCH /v1/cards/{id}`                                             | `boards:read`, `boards:update`                  | `precondition_failed`, `invalid_card_fields` (422)                                                                     |
| `POST /v1/cards/{id}/moves`                                                              | `boards:update`                                 | `column_wip_limit` (409, com coluna, ocupação, limite e `allowedActions`), `precondition_failed`, `card_blocked` (409) |
| `POST /v1/cards/{id}/archive`, `POST /v1/cards/{id}/restore`                             | `boards:update`                                 | `conflict`                                                                                                             |
| `PUT` e `DELETE /v1/cards/{id}/relations/{otherCardId}`                                  | `boards:update` nos dois quadros                | `forbidden`                                                                                                            |
| `POST /v1/cards/{id}/comments`, `/checklist`, `/reactions`, `/attachments`               | `boards:update`                                 | `attachment_too_large` (413)                                                                                           |
| `GET /v1/cards/{id}/activity?cursor=`                                                    | `boards:read`                                   | -                                                                                                                      |

- Comandos de escrita aceitam `Idempotency-Key`; edições usam `If-Match` com a revisão do recurso.
- Eventos `board.*.v1` e `card.*.v1` (no mínimo `card.moved.v1`) gravados na outbox, publicados no barramento quando ele existir (P03 ou 03).
- Campos de transição (P06): `legacyProcess` e `legacyStepOf` no cartão e `legacyBindings` no quadro, guardados como JSON opaco com teto de tamanho, sem regra no backend, removidos na 03.

### BFF (rotas, allowlist, o que repassa)

- Segundo destino `WORKFLOW_API_BASE_URL` (SSM `workflow/api/base-url`), com o mesmo `internal/relay` do ADR 0023.
- Allowlist de `/panel-api/v1/*` com os métodos e caminhos da tabela acima, repassando `If-Match`, `If-None-Match`, `Idempotency-Key` na ida e `ETag` e `Location` na volta (o `Location` posto sob `/panel-api`).
- As rotas `/boards` e `/boards/{id}` saem da allowlist (P20).
- O BFF não confere permissão nem WIP (rule `services-bff`).

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- Tela existente `/quadro` (`app/(painel)/quadro`), agora sempre pela API, no workspace ativo.
- Item de menu "Quadro" com `permission: 'boards:read'`; criar mecanismo de `permission` nos itens de `layout/nav.ts` e a barreira por permissão na rota (quem não tem vai para `/sem-acesso`, que já existe em `app/(painel)/sem-acesso`). O mesmo mecanismo serve às entregas seguintes.
- Estados: carregando por coluna (paginação), vazio ("Nenhum quadro neste espaço" com ação de criar, se `boards:create`), erro com a mensagem do `code`; `409 column_wip_limit` como "Em andamento está com 3 de 3 cartões. Seu cartão continua em A fazer." (proposta, seção 6); `412` recarrega o cartão.
- Ações sem permissão somem ou ficam desabilitadas com o motivo; a decisão é do backend (rule `security`: o menu filtra só por conveniência, ADR 0021 decisão 9).

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- `infra/terraform/modules/dynamodb-table`: variáveis de stream (`stream_view_type`) e de TTL, com `terraform test`.
- L2 `infra-local-data`: tabela `playground-local-workflow` (`pk`, `sk`, `gsi1` para cartões por quadro e coluna ordenados por posição, `gsi2` para itens por workspace; desenho final no passo 01.3), stream `NEW_AND_OLD_IMAGES`, TTL em `expiresAt`. SSM `workflow/table/{name,arn,stream-arn}`.
- L2: bucket de documentos (anexos agora, grafos na 02), se a P22 for S3. SSM `workflow/documents-bucket/{name,arn}`. Não há módulo de S3: criar `modules/s3-bucket` (a criar) com `prevent_destroy` (rule `security`).
- L2 (só se P03 = B): barramento `playground-local-domain` e regra para a fila de projeção do `workflow`; fila e DLQ. SSM `events/domain-bus/{name,arn}`, `workflow/access-events-queue/{url,arn}`.
- `serverless.yml` do `workflow`: role com os ARNs lidos do SSM; gatilho do consumidor de eventos do `access` (P03 = A), forma conforme a P12. No `access`: publicador da outbox por Streams.

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

O passo 01.2 transforma esta lista em tabela arquivo por arquivo. Previsto:

- Sai: regra de quadro, colunas, WIP, movimentos, tipos, relações, histórico, hierarquia, dependências, etiquetas, prazo, checklist, comentários, reações, anexos e regras que não dependem de processo, em `quadro/model`; `quadro/store/browser-board-store.ts`, `browser-workspace-store.ts`, `http-board-store.ts`, `http-workspace-store.ts`; `quadro/model/storage.ts`, `quadro/browser-storage.ts`; o adaptador do navegador de `related-boards.ts`; `shared/api/boards-api.ts` e o `BoardDocument` de `shared/api/contract.ts`; `quadro/model/people.ts` (nome livre).
- Fica até a 03 (P06): `start-bindings.ts`, `milestone-moves.ts`, `lane-guard.ts`, `binding-guards.ts`, `stored-bindings.ts`, `process-*.ts`, `step-*.ts`, `pending-steps.ts`, `delegated-step.ts`, `completion.ts`, as regras `doneWaitsProcess` e `processEndMovesCard`, e o motor em `shared/process`, agora gravando nos campos de transição.
- Fica no painel (apresentação): componentes, arrastar e soltar, visões, filtros de tela e anúncios de acessibilidade (`announcements.ts`).
- Muda: `apps/frontend/backoffice/AGENTS.md`, seção "API do painel" (fim de "os dois modos" para o quadro); `docs/guides/backoffice-api.md`; status do ADR 0018 e do ADR 0020 (relação passa a ser uma transação no backend).

## Fora de escopo

- Vínculo quadro-processo, marcos, colunas protegidas e início de processo (03).
- "Aguardando vaga" e retentativa (05).
- Tempo real e projeções (08): a tela relê ao voltar para a aba, como hoje (ADR 0018).
- Excluir ou renomear workspace (09).

## Passos

- [ ] 01.1 Resolver com o mantenedor P03, P05, P06, P13, P19, P20 e P22. Pronto quando as escolhas estão no Registro e, as de arquitetura, nos ADRs da 00 ou num ADR novo.
- [ ] 01.2 Inventário: tabela de cada arquivo de `quadro/model`, `quadro/store` e dos testes e e2e do quadro (`apps/frontend/backoffice-e2e/src/*board*`, `kanban*`), com o destino (backend, painel, transição) e o teste que cobre o comportamento hoje. Pronto quando a seção "Retirada do TypeScript" deste plano foi trocada pela tabela e nenhum arquivo ficou sem destino.
- [ ] 01.3 Desenho da tabela: chaves e índices para quadro, coluna, cartão, atividade, idempotência e outbox, com as consultas da proposta (seção 5: `workspace + board + column`, ordenação por posição, `cardId` de desempate). Pronto quando o desenho está no `README.md` do `workflow` (seção "Dados", como no `access`).
- [ ] 01.4 Módulo `dynamodb-table` com stream e TTL, e a tabela do `workflow` em `infra-local-data` com o contrato SSM. Pronto quando `pnpm nx affected -t fmt`, `-t validate`, `-t lint`, `-t test` passam (um por vez), `pnpm nx run infra-local-data:plan` mostra só o esperado e `apply` cria a tabela no Floci.
- [ ] 01.5 (só se P03 = B) Barramento de domínio e fila de projeção em L2, com SSM. Pronto quando `apply` cria e um `PutEvents` de teste chega à fila.
- [ ] 01.6 (só se P03 = B) `access` publica `person.registered.v1`, `membership.changed.v1` e `role.changed.v1` por outbox na mesma transação dos casos de uso existentes, com publicador por Streams e um comando interno de republicação completa (para recuperar a projeção). Esquemas em `packages/contracts` (P11). Pronto quando os testes do `access` e do `access-core` passam com cobertura acima de 90% e, no Floci, criar um membro gera o evento na fila.
- [ ] 01.7 (só se P03 = B) `workflow` consome os eventos e mantém a projeção `People` e `Grants` (pessoa por emissor e `sub`, permissões por workspace), idempotente por `eventId` e por versão. Pronto quando o teste de integração com o Floci (arquivo separado, rule `testing-conventions`) mostra a permissão chegando e saindo.
- [ ] 01.8 Posição dos cartões: pesquisar biblioteca Java madura de índice fracionário (chave entre vizinhos); apresentar ao mantenedor; sem candidata madura, código próprio mínimo com rebalanceamento local. Pronto quando a escolha está no Registro e o value object `Position` tem testes de inserção no começo, no meio, no fim e de esgotamento.
- [ ] 01.9 Núcleo: `Board`, `Column`, `Card`, `CardType`, políticas de WIP e revisão, erros de domínio, portas. Pronto quando `pnpm nx test workflow-core` passa com cobertura acima de 90%.
- [ ] 01.10 Quadros: casos de uso `CreateBoard`, `ListBoards`, `ViewBoard`, `ConfigureBoard`, `DeleteBoard`, adaptadores e rotas. Pronto quando `@QuarkusTest` cobre sucesso, `403` sem `boards:*`, `404` e `412`.
- [ ] 01.11 Colunas: `AddColumn`, `ConfigureColumn` (nome, ordem, limite, rigidez), `RemoveColumn` (recusa com cartões). Pronto quando os testes cobrem os erros da tabela.
- [ ] 01.12 Cartões: `CreateCard`, `EditCard` (`PATCH` com `If-Match`), `ViewCard`, `ListCards` por coluna paginado e com busca. Pronto quando os testes cobrem paginação, busca e conflito de revisão.
- [ ] 01.13 Movimento: `MoveCard` com a transação completa (revisão, contadores condicionais, idempotência, atividade, outbox), reordenação na mesma coluna sem mexer na ocupação, WIP flexível (avisa) e rígido (`409 column_wip_limit` com `allowedActions`), regras `doneWaitsBlockers`, `parentWaitsChildren`, `parentFollowsChildren`. Pronto quando os testes unitários e de recurso passam.
- [ ] 01.14 Concorrência real: teste de integração contra o Floci com duas requisições simultâneas à última vaga e repetição da mesma `Idempotency-Key`. Pronto quando um ingresso só é gravado, o perdedor recebe `409`, e a repetição devolve o recibo original (proposta, seção 9, entrega 2, última frase).
- [ ] 01.15 Tipos de cartão e campos por tipo (P13): catálogo por quadro, esquema de campos, validação no backend (`422 invalid_card_fields`). Pronto quando os testes cobrem cada tipo de campo e a recusa.
- [ ] 01.16 Etiquetas, prazo, checklist, comentários e reações como comandos do cartão, com atividade. Pronto quando cada comando tem teste de recurso.
- [ ] 01.17 Anexos (P22): bucket em L2, envio e leitura pelo BFF com teto (o ADR 0023 tem 5 MiB por corpo), atividade. Pronto quando o teste de integração grava e lê um anexo no S3 do Floci.
- [ ] 01.18 Hierarquia (`childInherits`), dependências (`blockedBy`), arquivar e restaurar. Pronto quando os testes cobrem as regras.
- [ ] 01.19 Relações entre cartões (ADR 0020) numa transação que grava as duas pontas, com `boards:update` nos dois quadros; ADR novo substituindo a parte de gravação do ADR 0020. Pronto quando o teste mostra as duas pontas ou nenhuma.
- [ ] 01.20 Responsável por pessoa do workspace (ID interno, P03), com recusa de quem não é membro. Pronto quando o teste cobre membro, não membro e pessoa removida do workspace.
- [ ] 01.21 Histórico: `GET /v1/cards/{id}/activity` paginado, com autor, hora, movimento, motivo e correlação (proposta, seção 6). Pronto quando o teste cobre a paginação e a ordem.
- [ ] 01.22 Campos de transição (P06) com teto de tamanho e sem leitura no backend. Pronto quando o teste mostra que o campo volta como foi gravado e recusa acima do teto.
- [ ] 01.23 Contrato: `openapi/openapi.yaml` regenerado e versionado; esquemas `card.moved.v1` e demais em `packages/contracts`. Pronto quando o diff do OpenAPI lista só as rotas desta entrega e o `validate` do `contracts` passa.
- [ ] 01.24 Implantar: `pnpm nx deploy workflow`, `pnpm nx smoke workflow` ampliado (criar quadro, coluna, cartão e mover com token de teste, como o smoke do `access`). Pronto quando o smoke passa no Floci.
- [ ] 01.25 BFF: segundo destino, allowlist `/panel-api/v1/*`, retirada das rotas `/boards`, testes de tabela das rotas e do repasse de cabeçalhos. Pronto quando `pnpm nx test backoffice-bff` passa e `pnpm nx smoke backoffice-bff` continua passando.
- [ ] 01.26 Painel: cliente das rotas do quadro em `src/shared/api` (porta mantida, adaptador novo), mensagens dos `code` novos, comandos no lugar da gravação do documento, recarga no `412`. Pronto quando os testes de unidade do quadro passam com o cliente simulado na porta.
- [ ] 01.27 Painel: `permission` nos itens do menu e barreira por permissão na rota `/quadro`. Pronto quando os testes de `layout/nav` e da barreira cobrem quem tem e quem não tem `boards:read`.
- [ ] 01.28 Retirada (D2): apagar com `trash` o que o inventário marcou como "sai", tirar as chaves de `localStorage` do quadro, atualizar `apps/frontend/backoffice/AGENTS.md` (seção "API do painel"), `docs/guides/backoffice-api.md`, status dos ADRs 0018 e 0020. Pronto quando `rg` não acha referência aos arquivos retirados e `pnpm nx test backoffice` passa.
- [ ] 01.29 Mock e e2e (P05, P20): retirar `/boards` do `backoffice-mock` (contrato, dados, rotas, testes de conformidade) e trocar o apoio do e2e do quadro conforme a P05. Pronto quando `pnpm nx test backoffice-mock` e `pnpm nx e2e backoffice-e2e` passam.
- [ ] 01.30 Conferência pela tela, no navegador, com o Floci (`workflow` implantado, `pnpm nx serve backoffice-bff`, painel em modo de desenvolvimento): criar quadro, colunas e cartões, mover, bater no WIP rígido, editar com revisão velha, ver o histórico, entrar sem `boards:read`. Pronto quando cada caso foi visto na tela e anotado no Registro, e a validação de fechamento passou.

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
~/.claude/bin/heavy-run 'pnpm nx sync:check'
node tools/ai/check-instructions.mjs
pnpm nx run infra-local:local:provision
pnpm nx deploy access
pnpm nx deploy workflow
pnpm nx smoke workflow
pnpm nx smoke backoffice-bff
~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e'
```

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- Duas operações concorrentes sobre a última vaga respeitam o limite (seção 9, entrega 2, critério de concorrência).
- Dois editores que salvam a mesma revisão do cartão recebem um sucesso e um conflito recuperável (seção 9, entrega 3, parte de edição concorrente).
- Quem não tem `boards:read` no workspace não vê o quadro nem pela tela nem pela API (seção 9, entrega 4, parte de acesso).
- Nenhuma regra de quadro roda mais no navegador, salvo as de processo marcadas para a 03.
- O quadro é usado pela tela, de ponta a ponta, no Floci (rule `frontend-delivery`).

## Riscos e como voltar atrás

- **Entrega grande** (30 passos): o quadro tem muitas funções além de mover. Se passar do razoável, dividir em duas entregas com tela cada uma (núcleo do quadro; extras do cartão), mantendo as funções extras gravadas nos campos de transição até a segunda, com o aval do mantenedor.
- **P03 = B traz o barramento e um handler não HTTP já aqui** (P12 passa a bloquear esta entrega). Com P03 = A, a entrega depende da disponibilidade do `access` a cada comando.
- **Contador por coluna disputado**: medir com a concentração esperada (proposta, seção 3) no teste 01.14.
- **E2E**: a troca do apoio do e2e (P05) pode quebrar muitos testes de uma vez; fazer por arquivo de teste.
- Voltar atrás: a retirada é o último passo; até ele, o painel antigo segue intacto no git. Depois dele, voltar é `git revert` dos commits da entrega; dados locais podem ser recriados (beta).

## Decisões pendentes (com recomendação)

- **P03** pessoa e permissões no `workflow`: (A, recomendado) consultar o `access`, como o [ADR 0024](../../docs/adr/0024-consulta-entre-servicos-e-operacoes-por-mensagem.md) permite: a porta `Grants` lê pessoa e permissões do workspace a cada comando, com prazo e cache curto por requisição; nos pedidos que vêm do BFF, com o `Bearer` da pessoa (o `GET /me` já traz workspaces e permissões); no que roda sem pessoa (workers, reconciliadores), com uma credencial do próprio serviço, o que pede uma rota de leitura no `access` para esse cliente. Custo: o `workflow` depende da disponibilidade do `access` e soma a latência dele; nenhuma infraestrutura nova nesta entrega. (B) projeção local alimentada por eventos do `access` pelo barramento: sem dependência em tempo de execução, mas outbox e publicador no `access`, barramento e consumidor já nesta entrega, e revogação com atraso de segundos. (C) permissões num claim do token por gatilho do Cognito: revogação só na renovação, token cresce com os workspaces, suporte do Floci não conferido.
- **P05** e2e: (recomendado) o CI continua sem Floci (rule `login-required`, seção "Testes"); o e2e de tela simula `/panel-api/v1/*` no navegador com respostas validadas contra o `openapi.yaml` do `workflow`; uma suíte de integração ponta a ponta contra o Floci roda por entrega, localmente, e vira job de CI só se o mantenedor aprovar o Floci no CI. Alternativas: perfil do serviço com persistência em memória para o e2e (mais um adaptador para manter); levar o Floci ao CI já (muda a rule e o ADR 0018).
- **P06** execuções do navegador até a 03: (recomendado) campos de transição opacos (`legacyProcess`, `legacyStepOf`, `legacyBindings`), removidos na 03; o motor do navegador continua funcionando sem o backend entender nada. Alternativas: lacuna declarada (processos no quadro indisponíveis entre a 01 e a 03, com os e2e desses fluxos retirados e reescritos na 03); ou fundir 01 e 03 numa entrega só (muito grande).
- **P13** campos por tipo: (recomendado) subconjunto tipado alinhado aos tipos de dado do ADR 0019 (texto, número decimal, data `AAAA-MM-DD`, sim ou não) mais lista de opções, com obrigatório e valor inicial; validação no backend. Alternativa: JSON Schema livre por tipo (mais poder, mais tela para montar). **Candidatas da pesquisa** (`pesquisa-open-source.md`, nada adotado): escrever o subconjunto tipado como um subconjunto de JSON Schema 2020-12, para que o mesmo esquema seja o contrato no backend (validador da P10) e no painel, renderizado por RJSF 6.11.1 (Apache-2.0, `@rjsf/validator-ajv8` sobre o `ajv` 8.20.0 que o catálogo já tem), com JSON Forms 3.8.0 (MIT) como alternativa e expressões CEL como palavras-chave `x-` no esquema; antes de adotar, provar a paridade entre `ajv` e `networknt` com a suíte oficial do JSON Schema, mensagens em PT-BR, acessibilidade e widgets com CoreUI (P53). Versões levantadas em 01/12/2026 por pesquisa, não reconferidas.
- **P19**: ver 00.
- **P20** mock: (recomendado) `/boards` sai do mock nesta entrega e `/process-definitions` na 02; o projeto `backoffice-mock` e o `panel-api-relay` saem no fim da 02, quando nada mais os usa. A flag `NEXT_PUBLIC_PANEL_API` deixa de valer para o quadro aqui e sai na 02.
- **P22** anexos: (recomendado) S3 com envio e leitura pelo BFF dentro do teto de corpo; o navegador não fala com o S3 (rule `login-required`). Alternativa: URL pré-assinada (o navegador falaria direto com o armazenamento e o ADR 0023 precisaria de exceção).

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: P03 revista pelo ADR 0024; a projeção por eventos virou a opção B, e os passos 01.5 a 01.7 só valem com ela.
- 01/12/2026: candidatas da pesquisa de projetos open source anotadas na P13 (JSON Schema como contrato dos campos por tipo, RJSF ou JSON Forms no painel, P53); nenhum passo mudou.
