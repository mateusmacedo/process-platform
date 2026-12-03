# 07. Atividades automáticas e conectores

Estado: não iniciada | Depende de: 03, 06 | Itens do levantamento: 5

## Objetivo

Atividades automáticas passam a executar de verdade: um catálogo versionado de atividades (esquema de entrada e saída, prazo, política de tentativa, classificação dos efeitos), workers em Go que consomem filas por perfil de carga e confirmam a etapa no motor, conectores com credenciais do workspace no Secrets Manager, efeitos idempotentes com chave estável, resultado incerto que vira intervenção e limite de concorrência agregado por destino (proposta, seções 2, 4, 5 e 7). Go entra só aqui (D1).

## Estado atual (com evidência: caminho de arquivo)

- Paleta com 18 tipos fixa no código até a 02; a partir dela, `GET /v1/node-types`. Atividade automática e envio de mensagem declaram os campos do resultado e são concluídos por uma pessoa (ADR 0019, último parágrafo da decisão; paridade na 03).
- Não existem conectores, catálogo de atividades nem executor (item 5).
- Go no repositório: só `apps/backend/backoffice-bff` (o `example-go` do template foi removido); do AWS SDK for Go v2, ele usa só o Secrets Manager (`service/secretsmanager`, no `go.mod`); SQS e Step Functions ainda não.
- Gerador `service-go` com `--type=http|sqs|scheduled` e `--queue=external|owned` (`tools/serverless/src/generators/service-go/schema.json`); consumidor de fila com dois drivers sobre o mesmo caso de uso (`apps/backend/AGENTS.md`, ADR 0008).
- Intervenção "verificar efeito incerto" disponível depois da 06.

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

- `workflow`, contexto `process` (ou `activity`, se o passo 07.3 mostrar que o catálogo merece contexto próprio): `ActivityType` versionado (uma versão nova do handler é uma entrada nova; proposta seção 4), operações, esquemas, destinos habilitados, escopo de credenciais; `Connection` do workspace (tipo, destino, referência ao segredo). Validação da publicação confere permissão de conectores (proposta, seção 4, "Publicação").
- Compilador: atividade automática e envio de mensagem viram `sqs:sendMessage.waitForTaskToken` na fila do perfil, com `HeartbeatSeconds`, `TimeoutSeconds`, `Retry` com intervalo crescente e aleatoriedade só para atividade de repetição segura, e `Catch` do erro de resultado incerto para a intervenção da 06.
- Rotas do `workflow`:

| Rota                                                                                  | Permissão                | Erros                                              |
| ------------------------------------------------------------------------------------- | ------------------------ | -------------------------------------------------- |
| `GET /v1/activity-types`                                                              | autenticado              | -                                                  |
| `GET`, `POST /v1/workspaces/{ws}/connections`, `PATCH`, `DELETE /v1/connections/{id}` | `workspace:manage` (P30) | `422 invalid_destination`, `409 connection_in_use` |

- Worker `activity-worker` (Go, gerador `service-go --type=sqs --queue=external`): núcleo em `internal/core` com `ActivityHandler.Execute(ctx, input)` (prazo e cancelamento pelo `context`), validação da entrada pelo esquema, chave de efeito `workspaceId/runId/activationId/effectId`, consulta ao destino ou "resultado incerto" quando a idempotência não é garantida; entrypoint em `cmd/activity-worker` com o lote da Lambda (`batchItemFailures`) e o long-polling do container, concorrência local limitada e espera das goroutines antes de confirmar o lote; `SendTaskSuccess`, `SendTaskFailure` e `SendTaskHeartbeat`.
- Conectores iniciais (P29): requisição HTTP (com bloqueio de faixas privadas e de link-local e lista de destinos do workspace, rule `security`) e e-mail pelo SES (no Floci, caixa local `GET /_aws/ses`, ADR 0021).
- Atividades agem sob identidade própria (role do worker), com o usuário ou evento de origem registrado (proposta, seção 8).

### BFF (rotas, allowlist, o que repassa)

- Allowlist de `/panel-api/v1/activity-types` e das rotas de `connections`. O segredo nunca volta ao painel: a API devolve só se ele está configurado.

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- Tela nova "Conexões" (rota `/administracao/conexoes`, a criar pelo guia `docs/guides/backoffice-nova-pagina.md`), item de menu em "Administração" com `permission: 'workspace:manage'`. Estados: carregando, vazio ("Nenhuma conexão neste espaço"), erro, conexão em uso. O campo de segredo é só de escrita.
- Editor: atividade automática e envio de mensagem escolhem a atividade do catálogo e a conexão, com o formulário gerado do esquema de entrada.
- Execução e cartão: estado da atividade (executando, tentando de novo, resultado incerto) e o efeito registrado.

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- L2: filas de atividade por perfil (e por destino, se a P28 escolher) e DLQs. SSM `workflow/activity-<perfil>-queue/{url,arn}`.
- Segredos de conexão: criados pelo `workflow` em tempo de execução (P21), com prefixo `playground/local/workflow/connections/<workspace>/`; a role do worker lê só esse prefixo.
- `serverless.yml` do `activity-worker`: gatilho SQS com `maximumConcurrency` e `ReportBatchItemFailures`, role com `states:SendTask*`, Secrets Manager no prefixo e SES; ARNs pelo SSM.

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- Sai a conclusão manual de atividade automática e de envio de mensagem nas versões novas (as versões antigas mantêm a semântica, como na P27). Não há outra regra a retirar.

## Fora de escopo

- Atividade em ECS Fargate para computação longa (proposta, seção 5): fica para quando houver uma atividade que precise.
- Atividade escrita em Java ou TypeScript com o mesmo contrato (a proposta permite; nenhuma pedida agora).

## Passos

- [ ] 07.1 Resolver com o mantenedor P28, P29, P30 e P51 (esta depois da prova de Camel Quarkus em Lambda, fora do repositório). Pronto quando registradas.
- [ ] 07.2 Apresentar as dependências novas com evidência conferida: módulos do AWS SDK for Go v2 (SFN, Secrets Manager, SES v2, SQS para o driver de container), validador de JSON Schema em Go (candidata: `santhosh-tekuri/jsonschema`, com suporte ao 2020-12; o `xeipuuv/gojsonschema` saiu na pesquisa de 01/12/2026 por estar parado), `golang.org/x/sync/errgroup` (ou só a stdlib), e o que a P51 escolher (disjuntor e retentativa, Watermill). Pronto quando a escolha está no Registro.
- [ ] 07.3 Catálogo de atividades no `workflow` (modelo, versões, esquemas em `packages/contracts`, `GET /v1/activity-types`). Pronto quando os testes cobrem versão nova como entrada nova.
- [ ] 07.4 Compilador e validação: fila do perfil, heartbeat, prazo, tentativa só para repetição segura, `Catch` de resultado incerto; publicação recusa conector sem permissão. Pronto quando os testes de arquivo esperado cobrem os casos.
- [ ] 07.5 Infra L2: filas de atividade e DLQs, com SSM. Pronto quando `plan` e `apply` passam.
- [ ] 07.6 Gerar o worker: `pnpm nx g ./tools/serverless:service-go activity-worker --type=sqs --queue=external --dry-run`, conferir, gerar; `AGENTS.md` do serviço. Pronto quando `pnpm nx test activity-worker` passa e `node tools/ai/check-instructions.mjs` passa.
- [ ] 07.7 Núcleo do worker: porta `ActivityHandler`, validação da entrada, chave de efeito, classificação da falha (transitória, permanente, incerta). Pronto quando os testes de tabela passam com `go test -race` e cobertura acima de 90%.
- [ ] 07.8 Entrypoints: lote da Lambda com `batchItemFailures`, long-polling do container, concorrência local limitada, callbacks ao motor, `context` com prazo, shutdown no `SIGTERM`. Pronto quando os testes de entrypoint passam nos dois modos (rule `services-go`).
- [ ] 07.9 Conector HTTP com proteção de destino, timeout, cabeçalho de idempotência e consulta posterior. Pronto quando os testes cobrem faixa privada recusada e resposta perdida.
- [ ] 07.10 Conector de e-mail pelo SES. Pronto quando o teste de integração encontra a mensagem na caixa local do Floci.
- [ ] 07.11 Conexões do workspace no `workflow` com segredo no Secrets Manager (P21) e leitura por referência no worker; segredo fora de payload, histórico e log (proposta, seção 8). Pronto quando o teste confere que nenhuma resposta nem log contém o segredo.
- [ ] 07.12 Limite agregado por destino (P28). Pronto quando o teste de integração com 3 workers e destino de capacidade 2 nunca passa de 2 chamadas simultâneas.
- [ ] 07.13 Resultado incerto abre a intervenção "verificar efeito incerto" (06), com as resoluções confirmar e repetir. Pronto quando o teste de integração simula a resposta perdida e resolve a intervenção.
- [ ] 07.14 Contrato, implantação (`pnpm nx deploy activity-worker`, `pnpm nx deploy workflow`) e smoke de um processo com atividade HTTP e e-mail. Pronto quando o smoke passa no Floci.
- [ ] 07.15 BFF: allowlist. Pronto quando `pnpm nx test backoffice-bff` passa.
- [ ] 07.16 Painel: tela "Conexões", escolha de atividade e conexão no editor, estado da atividade na execução. Pronto quando os testes de unidade passam.
- [ ] 07.17 E2E (P05) e conferência pela tela, no navegador, com o Floci: configurar conexão, publicar processo com e-mail, ver a mensagem na caixa local, simular resposta perdida e resolver. Pronto quando anotado no Registro e a validação de fechamento passou.

## Validação (comandos exatos do repo, um por vez; smoke no Floci; e2e)

```bash
~/.claude/bin/heavy-run 'pnpm nx affected -t lint'
~/.claude/bin/heavy-run 'pnpm nx affected -t test'
~/.claude/bin/heavy-run 'pnpm nx affected -t typecheck'
~/.claude/bin/heavy-run 'pnpm nx affected -t build'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow-core:test :workflow-core:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow:test :workflow:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run 'pnpm nx run-many -t spotlessCheck -p workflow workflow-core'
~/.claude/bin/heavy-run 'pnpm format:check'
node tools/ai/check-instructions.mjs
pnpm nx run infra-local:local:provision
pnpm nx deploy workflow
pnpm nx deploy activity-worker
pnpm nx smoke workflow
~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e'
```

O `go test -race` e a cobertura do Go rodam pelo `test` do projeto (rule `services-go`); o teste de integração com o Floci tem sufixo `_integration_test.go` e tag de build.

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- Simular perda da resposta externa e conferir um único efeito confirmado ou uma pendência explícita de reconciliação (seção 9, entrega 3).
- O limite agregado por destino é respeitado com vários consumidores (proposta, seção 7, "Um conector fica lento").
- Nenhum segredo aparece em payload público, histórico ou log.

## Riscos e como voltar atrás

- **Duas linguagens a manter** (D1 aceita): o contrato da atividade em `packages/contracts` e os mesmos exemplos testados no Java e no Go reduzem a divergência (proposta, seção 2).
- **Lambda Go no Floci**: o binário usa a arquitetura da máquina no stage `floci` (`docs/guides/servico-serverless.md`).
- **SSRF**: o conector HTTP é o ponto mais sensível; revisão pelo agente `security` antes de concluir.
- Voltar atrás: `pnpm nx remove activity-worker` no Floci e `git revert`; as atividades voltam a ser concluídas por pessoa nas versões novas.

## Decisões pendentes (com recomendação)

- **P28** limite agregado por destino: (recomendado) uma fila por destino com `maximumConcurrency` no gatilho da Lambda multiplicado pela concorrência local do worker, configurado para não passar da capacidade do destino. Alternativa: contador distribuído no DynamoDB (balde de fichas), mais flexível e com uma escrita a mais por chamada.
- **P29** primeiros conectores: (recomendado) HTTP e e-mail (SES), porque o Floci tem SES com caixa local. Alternativa: só HTTP.
- **P30** identidade das integrações e permissão das conexões: (recomendado) conexões administradas com `workspace:manage`; sinais e chamadas de sistemas externos (06) com credencial de cliente do provedor (fluxo de credenciais de cliente) com escopo por workspace, a decidir num ADR. Alternativa: permissão nova `connections:manage` no catálogo do `access`.
- **P51** conectores: catálogo do Apache Camel Quarkus (Java) x conectores próprios em Go. **Tensão com a D1** (Go só nos workers de atividades e conectores): o Camel Quarkus 3.40.1 alinha com o Quarkus 3.40.1.2 do repositório e traz 271 extensões (`aws2-sqs`, `sns`, `eventbridge`, `ddb`, `ses` estáveis e nativas) e cerca de 245 Kamelets (HTTP, webhook, Slack, Jira, e-mail), mas é Java; os conectores em Go são poucos e escritos por nós. Recomendação a definir **por prova**, antes do 07.6: Camel Quarkus rodando bem em Lambda (sem evidência achada) e credenciais por workspace com endpoints dinâmicos. Se a prova falhar, conectores próprios em Go, como o plano já prevê. Camel fora de Lambda (container sempre ligado) seria exceção ao guardrail, a justificar pelos seis itens do [ADR 0025](../../docs/adr/0025-serverless-como-guardrail-e-excecoes-por-ganho-demonstrado.md). Candidatas para o worker Go, qualquer que seja a escolha (`pesquisa-open-source.md`, versões levantadas em 01/12/2026 por pesquisa, não reconferidas): Watermill v1.5.3 com `watermill-aws` v1.0.3 só para o laço de long-polling do worker em container (middlewares de retentativa, fila de veneno, deduplicação, disjuntor; sem gatilho Lambda nem `batchItemFailures`, então o handler da Lambda continua próprio, atrás da mesma porta; compatibilidade com o Floci não conferida); `sony/gobreaker` v2.4.0 com `cenkalti/backoff` v7.0.3, ou `failsafe-go` v0.9.8 no lugar dos dois. Powertools for AWS Lambda não existe em Go: compor `slog` em JSON, métricas EMF (P31) e idempotência por escrita condicional. Bloqueia 07 (e a 10, que reaproveita os conectores).

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: pesquisa de projetos open source anotada: P51 (Camel Quarkus x conectores em Go, em tensão com a D1), candidatas do worker Go e o 07.2 sem o `xeipuuv/gojsonschema` (parado); nenhum passo novo.
