# 07. Atividades automáticas e conectores

Estado: concluída, PR [#37](https://github.com/mateusmacedo/process-platform/pull/37) aberto | Depende de: 03, 06 | Itens do levantamento: 5 | Issue: [#10](https://github.com/mateusmacedo/process-platform/issues/10) | Relatório: [decisões da 07](./07-relatorio-de-decisoes.md) | ADR: [0044](../../docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)

## Objetivo

Atividades automáticas passam a executar de verdade: um catálogo versionado de atividades (esquema de entrada e saída, prazo, política de tentativa, repetição segura), o worker Go `activity-worker` como worker de atividades do Temporal em container, conectores com credenciais do workspace no Secrets Manager, efeitos com chave estável, resultado incerto que vira incidente e limite de concorrência por conexão (proposta, seções 2, 4, 5 e 7; ADR 0044). Go entra só aqui (D1).

Reescrito no 07.1 (13/12/2026) para o Temporal (P48) e para os serviços reais (P01, P02): o plano original era para o serviço único `workflow` e para o Step Functions (`sqs:sendMessage.waitForTaskToken`, `SendTask*`, Lambda com `batchItemFailures`), que não existem. As escolhas e as opções de cada uma estão no [relatório de decisões](./07-relatorio-de-decisoes.md); os inventários de origem ficaram no scratchpad da sessão.

## Estado atual (com evidência: caminho de arquivo)

- `automated-task` e `send-message` abrem etapa para uma pessoa: o `dispatch` do workflow só desvia filha, temporizador e espera por sinal (`apps/backend/run/worker/.../InterpreterWorkflow.java`, `dispatch`); comentário em `apps/backend/run/core/.../domain/model/TaskForm.java` ("até existir a execução real deles").
- O interpretador puro já tem o caminho da atividade e o `run-worker` nunca o usa: `RunStep.Waiting.ACTIVITY`, `RunEvent.ActivityResult` e `RunSignals.activityResult` em `packages/process-graph`; só a simulação do `process` produz `ActivityResult`. `Waiting.ACTIVITY` também cobre o "para cada": o desvio decide por `NodeKind`.
- O `run-worker` tem uma fila (`run-worker`), atividades tipadas na mesma fila, Worker Versioning com `PINNED` e oito marcadores `Workflow.getVersion`; não há `newUntypedActivityStub` nem atividade em outra fila. O `InterpreterWorkflow` está no limite do Sonar S6539 (20 tipos do pacote; relatório da 06): código novo vai para colaboradores que ele já usa ou para outro pacote.
- Incidentes (ADR 0043): origens `task-expired`, `capacity-expired` e `child-failed`; resoluções `retry`, `skip`, `confirm` e `reassign`; `retry` e `skip` recusados para etapa que não é de pessoa nem filha (`RunActions.attendedRefusal`). Não existe origem de efeito incerto. O painel descarta valor desconhecido de ativação e de incidente (`run-contract.ts`, `run-incident-contract.ts`): o contrato do painel muda antes de o `run` emitir valores novos.
- Catálogo de nós na lib `packages/process-graph`, versão 4 (`NodeTypes.java`); os dois tipos têm só texto livre (`system`, `operation`, `inputs`, `outputs`, `recipient`, `channel`, `content`) e os campos do resultado (`fields`). Rota real do catálogo: `GET /v1/workspaces/{workspaceId}/node-types`. A conferência da publicação cabe em `PublishVersion` (o `GraphValidator` é puro); o grafo publicado mora no S3, então a conexão em uso pede índice gravado na publicação.
- `workspace:manage` existe no `access` (`Permission.java`), mas nenhum caso de uso o exige; cada serviço confere permissões pelo próprio enum (`ProcessPermission`).
- Go: só o `backoffice-bff` (`go 1.26.0`, do AWS SDK v2 só `secretsmanager`); `go.temporal.io/sdk` não aparece no repositório. O gerador `service-go` só tem `http`, `sqs` e `scheduled` (Lambda) e o plugin só infere alvos Go de `serverless.yml`; o Java tem `--type=worker`. Não existe o alvo de cópia de esquemas para o Go previsto no ADR 0031.
- Infra: nenhum Secrets Manager de conexões, role nem ARN de prefixo; segredos atuais seguem `playground/local/<domínio>/<nome>`. O `run-worker` roda em ECS no Floci pelo Terraform (`container_services` na plataforma e `services.auto.tfvars` em L4), com `task_permissions` por ARN vindo do SSM. Imagem Go distroless não tem `curl`: o health check é subcomando do binário.
- SES ligado por padrão no Floci 2.6.0; a caixa `GET /_aws/ses` responde com as mensagens do Cognito. Servidor Temporal local 1.32.2, namespace `playground-local`, SSM `temporal/frontend/address`.
- Painel: não há RJSF, JSON Forms nem Ajv (o Ajv do catálogo só serve ao e2e); o editor já mapeia dados por expressão CEL (`processos/properties/data-mappings-editor.tsx`, `ExpressionInput`). O grupo "Administração" do menu não tem item com `permission`; não há campo de senha no painel.

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

- **Catálogo** (ADR 0044): cada versão de atividade é uma entrada imutável em `packages/contracts` (nome, versão, categoria `request` ou `message`, tipo de conexão, esquemas de entrada e saída no recorte do ADR 0035, prazo, heartbeat, perfil, repetição segura). Entradas iniciais: `http.request.v1` e `email.send.v1`. O `process` serve `GET /v1/workspaces/{ws}/activity-types` (`processes:read`); um alvo do `contracts` copia as entradas para o módulo do worker (`go:embed`, ADR 0031).
- **Conexões no `process`**: agregado `Connection` (tipo, nome, destino, capacidade, cabeçalho de idempotência opcional, segredo configurado ou não), segredo por porta do núcleo e adaptador do Secrets Manager no prefixo `playground/<stage>/process/connections/<ws>/`, índice de uso gravado na transação da publicação.

| Rota                                                                    | Permissão                                                               | Erros                                                                          |
| ----------------------------------------------------------------------- | ----------------------------------------------------------------------- | ------------------------------------------------------------------------------ |
| `GET /v1/workspaces/{ws}/activity-types`                                | `processes:read`                                                        | -                                                                              |
| `GET`, `POST /v1/workspaces/{ws}/connections`                           | `workspace:manage` (P30)                                                | `400 invalid_input`, `422 invalid_destination`                                 |
| `GET`, `PATCH`, `DELETE /v1/workspaces/{ws}/connections/{connectionId}` | `workspace:manage`; `GET` também por leitura de máquina do `run-worker` | `404 connection_not_found`, `422 invalid_destination`, `409 connection_in_use` |

- **Modelagem**: catálogo de nós versão 5; `automated-task` e `send-message` guardam atividade, conexão e uma expressão CEL por campo da entrada; os campos do resultado vêm do esquema de saída; `send-message` só com atividade `message`. A publicação confere atividade existente, conexão do mesmo workspace e do tipo aceito e expressão em todo campo obrigatório, e grava a semântica 3.
- **Interpretador (`run-worker`)**: semântica 3 com o marcador o marcador `activities` do `Workflow.getVersion`; desvio por `NodeKind`; leitura da conexão no `process` por atividade do `run-worker` (pelo `ProcessClient`); agendamento por nome versionado na fila `activity-standard` com `ActivityOptions` do catálogo; resultado como `ActivityResult`; falha permanente abre `activity-failed` (`retry`, `skip`, `confirm`) e incerta abre `uncertain-effect` (`confirm` com valores, `retry`); o `process-graph` aceita `retry` e `skip` para os dois tipos de atividade. Histórico novo de replay.
- **Worker `activity-worker`** (Go, `apps/backend/activity-worker`, gerado pelo `service-go --type=worker` novo): núcleo em `internal/core` com a porta `ActivityHandler`, validação da entrada pelo esquema embutido, chave de efeito `workspaceId/runId/activationId/effectId`, registro de efeito (enviado e concluído), vagas por conexão (P28) e classificação da falha (transitória, permanente, incerta); entrypoint em `cmd/activity-worker` com o worker do Temporal (fila `activity-standard`, sem Worker Versioning), heartbeat, `context` com prazo, shutdown no `SIGTERM` e health por subcomando.
- **Conectores** (P29): requisição HTTP (destino fora de faixas privadas, loopback e link-local, conferido depois da resolução de nome; timeout; cabeçalho de idempotência quando a conexão declara) e e-mail pelo SES v2. A atividade age com a role do worker, com a pessoa ou o evento de origem registrado.

### BFF (rotas, allowlist, o que repassa)

- Allowlist de `/panel-api/v1/workspaces/{ws}/activity-types` e das rotas de conexões, com o `process` como dono. O segredo nunca volta ao painel: a API devolve só se ele está configurado.

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- Tela nova "Conexões" (rota `/administracao/conexoes`, pelo guia `docs/guides/backoffice-nova-pagina.md`), item de menu em "Administração" com `permission: 'workspace:manage'`. Estados: carregando, vazio ("Nenhuma conexão neste espaço"), erro, conexão em uso. O campo de segredo é só de escrita.
- Editor: atividade automática e envio de mensagem escolhem a atividade do catálogo e a conexão, com uma linha de expressão por campo da entrada (reaproveitando o `ExpressionInput`).
- Execução e cartão: atividade em curso como "executando", os incidentes novos com os textos e as resoluções na tela "Intervenções", e o efeito registrado na linha do tempo. As novas tentativas não aparecem à parte (relatório, "tentando de novo na tela").

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- L2: tabela do `activity-worker` (efeitos e vagas), SSM `activity-worker/table/name`; ARN do prefixo dos segredos de conexão no SSM (`process/connections-secret-prefix/arn`).
- Plataforma: repositório ECR do `activity-worker` (`container_services`).
- L4: serviço ECS do `activity-worker` no molde do `run-worker`, com leitura de segredos no prefixo, `ses:SendEmail` e leitura e gravação da tabela.
- `serverless.yml` do `process`: Secrets Manager (criar, trocar, apagar) no prefixo, pelo ARN do SSM.

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- Sai a conclusão manual de atividade automática e de envio de mensagem nas versões da semântica 3 (as versões antigas mantêm a semântica, como na P27). Não há outra regra a retirar.

## Fora de escopo

- Atividade em ECS Fargate para computação longa (proposta, seção 5): fica para quando houver uma atividade que precise.
- Atividade escrita em Java ou TypeScript com o mesmo contrato (a proposta permite; nenhuma pedida agora).
- Filas por perfil além da `activity-standard` e Worker Versioning do worker Go (ADR 0044).
- Número da tentativa na tela (as novas tentativas acontecem dentro do Temporal).
- Credencial de cliente para sistemas externos: vai com a entrada externa da 10 (P30).
- Botão na tela para remover só o segredo de uma conexão: na tela, troca-se o valor ou remove-se a conexão; a API aceita `secret: ""` (relatório, 07.4).

## Passos

- [x] 07.1 Resolver com o mantenedor P28, P29, P30, P51 e P53, realinhar o plano ao Temporal e aos serviços reais e registrar as decisões no ADR 0044. Pronto quando as escolhas estão no relatório e o ADR está aceito.
- [x] 07.2 Apresentar as dependências novas com evidência conferida: `go.temporal.io/sdk`, validador de JSON Schema em Go (`santhosh-tekuri/jsonschema/v6`), módulos do AWS SDK for Go v2 (`sesv2`, `dynamodb`, `secretsmanager`, `config`) e, no `process`, o Secrets Manager do Quarkus; dizer o que sai da pesquisa (Watermill, `errgroup`, disjuntor e retentativa, cobertos pelo Temporal). Pronto quando a escolha está no Registro.
- [x] 07.3 Catálogo: formato da entrada e as duas atividades iniciais em `packages/contracts`, alvo de cópia para o Go, `GET /v1/workspaces/{ws}/activity-types` no `process` (núcleo, rota, OpenAPI) e a allowlist no BFF. Pronto quando os testes cobrem versão nova como entrada nova e `pnpm nx test backoffice-bff` passa.
- [x] 07.4 Conexões de ponta a ponta: agregado, rotas e erros no `process`, segredo por porta e adaptador do Secrets Manager, índice de uso e `409 connection_in_use`; Terraform (ARN do prefixo no SSM, permissão no `serverless.yml` do `process`); allowlist no BFF; tela "Conexões" com menu, estados e e2e. Pronto quando os testes de cada camada passam e um teste confere que nenhuma resposta nem log contém o segredo.
- [x] 07.5 Modelagem: catálogo de nós versão 5 com atividade, conexão e entrada por expressão; conferência na publicação e semântica 3; editor com a escolha de atividade e conexão e as linhas de expressão; catálogos de teste e fixtures de paridade. Pronto quando os testes de unidade da lib do grafo, do `process` e do painel passam.
- [x] 07.6 Gerador e projeto: `--type=worker` no `service-go` (com testes do plugin), `pnpm nx g ./tools/serverless:service-go activity-worker --type=worker --dry-run`, conferir, gerar; `AGENTS.md` do serviço. Pronto quando `pnpm nx test activity-worker`, os testes do `nx-serverless` e `node tools/ai/check-instructions.mjs` passam.
- [x] 07.7 Núcleo do worker: porta `ActivityHandler`, validação da entrada pelo esquema embutido, chave e registro de efeito, vagas por conexão e classificação da falha, atrás de portas. Pronto quando os testes de tabela passam com `go test -race` e cobertura acima de 90%.
- [x] 07.8 Entrypoint: worker do Temporal na fila `activity-standard`, atividades por nome versionado, heartbeat, `context` com prazo, shutdown no `SIGTERM`, health por subcomando, adaptadores do DynamoDB e do Secrets Manager. Pronto quando os testes de entrypoint passam com o ambiente de teste do SDK (rule `services-go`).
- [x] 07.9 Conector HTTP com proteção de destino, timeout e cabeçalho de idempotência. Pronto quando os testes cobrem faixa privada recusada (inclusive por resolução de nome) e resposta perdida virando resultado incerto.
- [x] 07.10 Conector de e-mail pelo SES. Pronto quando o teste de integração encontra a mensagem na caixa local do Floci.
- [x] 07.11 Infra do worker: tabela em L2 com SSM, ECR na plataforma e serviço ECS em L4 com as permissões; `Dockerfile` e alvos de imagem. Pronto quando `plan` e `apply` passam e o worker aparece como consumidor da fila no Temporal.
- [x] 07.12 Limite por conexão (P28). Pronto quando o teste de integração com 3 workers e conexão de capacidade 2 nunca passa de 2 chamadas simultâneas.
- [x] 07.13 Interpretador: contrato do painel e falsos do e2e com os valores novos primeiro; depois semântica 3 e marcador `activities`, desvio por `NodeKind`, leitura da conexão, agendamento na fila do Go, `ActivityResult`, incidentes `activity-failed` e `uncertain-effect` com as resoluções, `retry` e `skip` para atividades no `process-graph`, OpenAPI do `run` e histórico de replay. Pronto quando os testes do workflow simulam a resposta perdida, resolvem o incidente e o replay passa.
- [x] 07.14 Painel na execução: atividade em curso, incidentes novos (textos e resoluções) e efeito na linha do tempo. Pronto quando os testes de unidade passam.
- [x] 07.15 Implantação no Floci (`process`, `run-worker`, `activity-worker`) e smoke de um processo com atividade HTTP e e-mail. Pronto quando o smoke passa no Floci.
- [x] 07.16 Documentação (READMEs do `process`, do `run`, do BFF, do painel e do worker; `docs/guides/backoffice-api.md`, `docs/guides/imagens-de-container.md`; `AGENTS.md` de `apps/backend`, do painel e do e2e) e revisão do conector HTTP pelo agente `security`. Pronto quando os achados da revisão estão corrigidos e `node tools/ai/check-instructions.mjs` passa.
- [x] 07.17 E2E (P05) e conferência pela tela, no navegador, com o Floci: configurar conexão, publicar processo com e-mail, ver a mensagem na caixa local, simular resposta perdida e resolver. Pronto quando anotado no Registro e a validação de fechamento passou.

## Validação (comandos exatos do repo, um por vez; smoke no Floci; e2e)

```bash
~/.claude/bin/heavy-run 'pnpm nx affected -t lint'
~/.claude/bin/heavy-run 'pnpm nx affected -t test'
~/.claude/bin/heavy-run 'pnpm nx affected -t typecheck'
~/.claude/bin/heavy-run 'pnpm nx affected -t build'
~/.claude/bin/heavy-run 'pnpm nx run-many -t spotlessCheck -p process process-core process-graph run run-core run-worker'
~/.claude/bin/heavy-run 'pnpm format:check'
~/.claude/bin/heavy-run 'pnpm nx sync:check'
node tools/ai/check-instructions.mjs
pnpm nx run infra-local:local:provision
pnpm nx deploy process
pnpm nx run run-worker:docker:push-floci
pnpm nx run activity-worker:docker:push-floci
pnpm nx smoke process
pnpm nx smoke run-worker
~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e'
```

O `go test -race` e a cobertura do Go rodam pelo `test` do projeto (rule `services-go`); o teste de integração com o Floci tem sufixo `_integration_test.go` e tag de build. Os comandos de imagem e de `apply` do worker seguem o `run-worker` (`docs/guides/imagens-de-container.md`) e são conferidos no 07.11.

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- Simular perda da resposta externa e conferir um único efeito confirmado ou uma pendência explícita de reconciliação (incidente `uncertain-effect`) (seção 9, entrega 3).
- O limite por conexão é respeitado com vários workers (proposta, seção 7, "Um conector fica lento").
- Nenhum segredo aparece em resposta, histórico do Temporal ou log.
- Versões publicadas antes da 07 continuam concluídas por pessoa.

## Riscos e como voltar atrás

- **Duas linguagens a manter** (D1 aceita): o catálogo em `packages/contracts`, embutido no Go e lido pelo Java, e os mesmos exemplos testados nos dois reduzem a divergência (proposta, seção 2).
- **SDK Go do Temporal com o servidor 1.32.2**: conferido no 07.2 e provado no 07.8 contra o servidor local.
- **S6539 no workflow sem margem**: o agendamento e a leitura da conexão entram em colaboradores que o workflow já usa (`RunActivityCalls`) ou em outro pacote, conferidos pelo emulador da regra da 06.
- **SSRF**: o conector HTTP é o ponto mais sensível; revisão pelo agente `security` antes de concluir.
- **Floci**: imagem Go distroless em ECS ainda não provada; escrita lenta do Floci (diário do PITR) já derrubou o smoke do `board` na 06 (pendência do mantenedor).
- Voltar atrás: parar o serviço do worker, `git revert`; versões publicadas com a semântica 3 ficariam com a atividade em espera até o worker voltar.

## Decisões pendentes (com recomendação)

Nenhuma bloqueia a 07. Resolvidas no 07.1 pela recomendação, com a delegação do mantenedor (relatório de decisões): P28 (semáforo por conexão no DynamoDB), P29 (HTTP e e-mail pelo SES), P30 (`workspace:manage`; credencial de cliente na 10), P51 (conectores próprios em Go) e P53 (entrada da atividade no recorte do ADR 0035, com uma expressão por campo).

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: pesquisa de projetos open source anotada: P51 (Camel Quarkus x conectores em Go, em tensão com a D1), candidatas do worker Go e o 07.2 sem o `xeipuuv/gojsonschema` (parado); nenhum passo novo.
- 13/12/2026: começo da entrega, seis dias antes do início previsto (19/12); branch `feat/GH-10-activities-and-connectors` a partir da `main` (`77b2168f`), levando o fechamento da 06 sem commit; #10 em `In Progress`. O mantenedor pediu a entrega até o fim pelo caminho recomendado; escolhas no [relatório de decisões](./07-relatorio-de-decisoes.md).
- 13/12/2026: 07.1 concluído. Três inventários somente leitura (execução, modelagem e infraestrutura, telas) mostraram o plano escrito para o `workflow` e o Step Functions, o interpretador puro já com `ActivityResult` sem uso, a resolução de efeito incerto ainda inexistente (a 06 a adiou), nenhum gerador de worker Go em container e o `workflow` sem dono para catálogo e conexões. P28, P29, P30, P51 e P53 decididas pela recomendação; ADR 0044 aceito, com os ADRs 0019, 0029, 0030 e 0043 ajustados; plano reescrito com 17 passos. Validação: só Markdown, conferido com `pnpm format:check` nos arquivos do passo.
- 13/12/2026: 07.2 concluído. Escolhidos, com versão, data, licença e mantenedor conferidos no `proxy.golang.org` e no GitHub: `go.temporal.io/sdk` v1.53.0, `santhosh-tekuri/jsonschema/v6` v6.0.3 e, da AWS, `sesv2`, `dynamodb`, `secretsmanager` e `config`; no `process`, o `quarkus-amazon-secretsmanager` que o BOM já traz. Saem Watermill, `errgroup`, disjuntor e retentativa (cobertos pelo Temporal); as vagas da P28 usam escrita condicional do `dynamodb`, sem o `dynamolock`. Validação: só Markdown.
- 13/12/2026: 07.6 e 07.7 concluídos (sem commit). `service-go --type=worker` no `tools/serverless` (molde só container, alvos de imagem compartilhados com o Java) e o `activity-worker` gerado com ele em `apps/backend/activity-worker`; núcleo com as portas do catálogo, do efeito, das vagas e do monitor, o `Runner` e os erros tipados; catálogo embutido com `jsonschema/v6`. Validação: `pnpm nx test activity-worker` (núcleo 100%, catálogo 92,9%, `cmd` 95,8%), `pnpm nx test nx-serverless` (302 testes) e `node tools/ai/check-instructions.mjs`.
- 13/12/2026: 07.8, 07.9, 07.10 e 07.12 concluídos (sem commit). Worker do Temporal na fila `activity-standard` com as falhas traduzidas para `ActivityTransient`, `ActivityFailed` e `UncertainEffect`; adaptadores do DynamoDB (efeito e vagas por escrita condicional) e do Secrets Manager; conector HTTP com a proteção de destino no `Dial`, sem proxy nem redirecionamento; conector de e-mail pelo SES v2. Validação: `pnpm nx test activity-worker` (núcleo 100%, demais pacotes de 92% a 100%) e `go test -race -tags integration ./...` contra o Floci: mensagem encontrada em `/_aws/ses` e, com 3 workers e capacidade 2, pico de 2 chamadas simultâneas e vaga devolvida depois do prazo.
- 13/12/2026: 07.11 concluído (sem commit). Plataforma: ECR `playground-activity-worker` e a chave `platform/ses-identities/arn`; `data`: tabela `playground-local-activity-worker` (TTL em `expiresAt`) e as chaves `activity-worker/table/{name,arn}` e o prefixo dos segredos; `services`: o `activity-worker` aplicado só com os alvos dele, porque o `apply` completo recriaria o `run-worker` com uma tag que não existe no ECR dele (fica para o 07.15). Validação: imagem `sha-77b2168-dirty-c00a2e008eab` publicada no ECR do Floci; serviço ECS `ACTIVE` com 1 de 1 task, health 0 e o poller na fila `activity-standard` no Temporal.
- 13/12/2026: 07.5, parte da lib (sem commit): catálogo de nós versão 5 com `activityType`, `connectionId` e `inputMappings`, `Semantics.CURRENT` = 3, porta `ActivityTypes`, `ActivityRules`, campos do resultado pela saída da atividade e `reopen`/`skip` para a etapa que executa atividade (07.13). Validação: `:process-graph:test` (303) e `:process-document:test` (34); `:process-core`, `:run-core` e `:run-worker` compilam. Falta a parte do `process` (validador, simulação, recursos de teste e fixtures).
- 13/12/2026: 07.14 concluído (sem commit): contrato do `run` no painel com a espera `activity` (`activityTitle`), as origens `activity-failed` e `uncertain-effect` com `detail { code, message }`, os fatos `run.activity-started.v1` e `run.activity-completed.v1`, "Executando: <título>" na execução e no cartão, as resoluções novas em "Intervenções" (o `retry` do efeito incerto com confirmação explícita) e o `run-step-states.ts` dividido em `run-wait-marks.ts`. Validação: 19 specs (285 testes) e, depois da divisão, 10 specs (63 testes) de `processos/execucao/`; Biome e `tsc` limpos. A conferência contra o OpenAPI do `run` e os falsos do `run` no e2e ficam para depois do 07.13.
- 13/12/2026: 07.3 e 07.4 concluídos (sem commit). Catálogo em `packages/contracts/activities` (meta-esquema, `http.request.v1`, `email.send.v1`, alvo `sync-go`), `GET /v1/workspaces/{ws}/activity-types` no `process`; conexões no `process` com segredo no Secrets Manager (prefixo `playground/local/process/connections/`, só na role do `process`), `If-Match`/`ETag`, índice de uso na publicação e `409 connection_in_use`; SSM do prefixo em L2 (aplicado no Floci no 07.11); BFF com as 6 rotas; tela "Conexões"; e2e escrito (roda no 07.17). Validação: `:process-core:test`, testes novos do `process` (inclusive `ConnectionSecretLeakTest`), `contracts:validate`, `contracts:test` (35), `quarkusBuild` (OpenAPI regravado), `pnpm nx test backoffice-bff` e os specs da tela (81 testes). As 3 falhas do `:process:test` que vêm da semântica 3 e do catálogo versão 5 ficam com a parte do `process` do 07.5.
- 13/12/2026: 07.13 concluído (sem commit). Semântica 3 com o marcador `activities`; desvio por `ActivityBlocks.runsActivity`; `ActivityBlocks.inputOf` na lib para as expressões da entrada; leitura síncrona da conexão (`loadConnection`, pelo `ProcessClient`); agendamento por nome versionado na fila `activity-standard` com a política do catálogo; resultado em `etapas.<bloco>.<campo>`; incidentes `activity-failed` e `uncertain-effect` com `detail`, `fields` e `initialValues`, `retry` como ativação nova com `n + 1`; fatos `run.activity-started.v1`, `run.activity-completed.v1` e `run.activity-withdrawn.v1`; pausa espera a atividade em curso; o `InterpreterWorkflow` segue com 20 tipos no emulador do S6539. Validação: `process-graph` 308, `run-core` 211, `run-persistence` 101, `run-worker` 251 (replay de 14 históricos, com o novo `activities.json`), `run` 77 e `run-consumer` 9 testes; `:run:quarkusBuild` regravou o OpenAPI do `run`.
- 13/12/2026: 07.5 concluído (sem commit): parte do `process`: o catálogo implementa a porta `ActivityTypes` (`ActivityShapes`, que recusa na partida campo fora do recorte), o `GraphValidator` aplica o `ActivityRules` e confere as expressões da entrada (`activity-input-expression`), as regras dos campos antigos ficam de fora no bloco de atividade, a validação e a publicação conferem a conexão (existência, workspace, tipo, também nos canvas internos) e a publicação grava o índice de uso; a simulação pede o resultado pela saída da atividade. Validação: `:process-core:test` (347) e `:process:test` (261) de primeira; testes que mudaram de expectativa pela semântica 3 e pelo catálogo versão 5 explicados no relatório. Com o editor e a lib já concluídos, o passo fecha; o golden `node-types.json` do e2e é copiado no 07.16.
- 13/12/2026: 07.16 concluído (sem commit). Documentação (`AGENTS.md` da raiz e índice de escopos, `apps/backend/AGENTS.md`, skills `skill-go`, `skill-code-standards` e `skill-architecture-patterns`, guias `backoffice-api`, `imagens-de-container` e `servico-serverless`, `docs/architecture/overview.md`, ADR 0008, READMEs da raiz, do painel, do `process-graph` e do worker, label `area:activity-worker` na rule `github-tracking`, no `labeler.yml` e no GitHub, `sonar.yml` com o `contracts:sync-go`, tag `scope:activity-worker`). Revisão do agente `security`: 1 alta, 2 médias e 10 baixas, todas corrigidas na causa (remetente fixo da plataforma com `ses:FromAddress`, endereço de resposta, segredo pedido ao trocar a origem, limite por minuto com atraso até a janela seguinte, domínios de destinatário, portas 80 e 443, faixas novas no guard, segredo só com `https://`, idempotência com SHA-256, log do SES só com o código, `DescribeSecret` fora, CR/LF recusado, concorrência limitada), com o painel, o e2e e o `run-worker` alinhados; o `CalledVersions` (anterior à entrega) foi para o Escoteiro. Validação: testes de cada agente (`process-core` 413, `process` 272, `run-worker` 255, `activity-worker` e integração contra o Floci, painel 133, `tsc` do painel e do e2e), `check-instructions` e `lint-actions.sh`.
- 13/12/2026: validação de lote verde, um alvo por vez pelo `heavy-run`: `pnpm nx affected -t lint` (12 projetos), `-t test` (246 tarefas), `-t typecheck` (3), `-t build` (26), `pnpm format:check` (1.894 arquivos, com a fixture de JSON quebrado excluída do Biome), `pnpm nx sync:check` e `spotlessCheck` dos 8 projetos Java.
- 13/12/2026: 07.15 concluído (sem commit). Imagens `sha-77b2168-dirty-b151965ff2c7` do `run-worker` e do `activity-worker` no ECR do Floci; `apply` completo do `services` (`run-worker:9`, `activity-worker:3`) e `promote` do `run-worker`; `deploy` do `process` e do `backoffice-bff` no Floci; `HTTP_PRIVATE_ALLOWLIST = "floci:4566"` no registro local do worker. Smoke novo `pnpm nx smoke:activities run-worker` verde: execução `completed` com a atividade HTTP (`status` 200 nos dados da etapa) e o e-mail (mensagem em `/_aws/ses` com o remetente da plataforma, `To` e `Reply-To` certos); `run-worker:smoke` e `process:smoke` verdes (este depois de a semântica esperada passar a 3 no `smoke-local.sh` e no `smoke-journey.sh`; a jornada não rodou de novo).
- 13/12/2026: e2e completo verde: `pnpm nx e2e backoffice-e2e` com 247 testes em 6,3 min (inclui os specs novos `connections`, `connection-security`, `process-activities`, `process-run-activity` e `process-run-activity-incidents`).
- 13/12/2026: 07.17 concluído (sem commit). Conferência pela tela no navegador contra o Floci (painel na 3000, BFF local na 4020, workspace "Conferência 07"): conexões, editor com `http.request.v1` e `email.send.v1`, execução com HTTP 200 e a mensagem no SES com o remetente da plataforma e o `ReplyTo`, efeito incerto resolvido por "confirmar" (sem chamar o destino de novo) e por "repetir" (só com a marca); faltava implantar o `run` e o `run-consumer` no 07.15, feito no meio da conferência; achados A3 e A7 corrigidos, os demais no Escoteiro. Validação de fechamento: `format:check`, `lint` (infra local, worker, `run-worker`, painel), `pnpm nx validate infra-local`, `check-instructions` e os 5 specs e2e afetados pelos ajustes finais (23 testes).
- 13/12/2026: entrega concluída na branch `feat/GH-10-activities-and-connectors`, sem commit; commit, push e PR esperam a autorização do mantenedor.
- 14/12/2026: com a autorização do mantenedor (commit, push e PR, sem merge), 18 commits por projeto na branch `feat/GH-10-activities-and-connectors` (`f0d91639` a `a06158e8`), push (o pre-push passou em `affected` na primeira rodada e a conexão caiu; a segunda enviou) e PR [#37](https://github.com/mateusmacedo/process-platform/pull/37) aberto pelo `tools/ai/github/pr-create.mjs`, com `Closes #10`, a milestone 07 e o Project em `In Progress`.
