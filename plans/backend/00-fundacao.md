# 00. Fundação

Estado: não iniciada | Depende de: - | Itens do levantamento: nenhum diretamente (prepara todos)

## Objetivo

Provar que o Floci 2.4.0 executa o que a proposta usa (H1), registrar em ADR as decisões de arquitetura do programa, criar o serviço `workflow` vazio no formato da rule `services-java`, implantado no Floci com health e JWT, e fixar as convenções do contrato `/v1`. Ao fim, nenhuma capacidade mudou para quem usa o painel; o que muda é que as entregas seguintes têm onde morar.

## Estado atual (com evidência: caminho de arquivo)

- Floci fixado em `docker.io/floci/floci:2.4.0` (`infra/local/docker-compose.yml`). Registrado em 01/12/2026, antes deste plano: as APIs `list` e `validate` de Step Functions, DynamoDB, EventBridge, SQS e API Gateway respondem (não reconferido na escrita do plano). **Não** verificado: execução real de nenhum desses fluxos.
- Nenhum documento do repositório cita Step Functions, WebSocket, Scheduler ou DynamoDB Streams (`infra/terraform/README.md`, `docs/architecture/overview.md`).
- Serviço Java de referência: `apps/services/access` (contexto único `access`, pacotes da rule `services-java`, `quarkus-oidc`, DynamoDB enhanced assíncrono, OpenAPI gerado em `openapi/openapi.yaml`, smoke em `scripts/smoke-local.sh`).
- Gerador `service-java` só tem o tipo `http` e não segue a estrutura de pacotes nem cria `AGENTS.md` (`docs/guides/servico-serverless.md`, seção "Generator `service-java`"; `apps/services/.agents/rules/services-java.md`).
- Módulo `infra/terraform/modules/dynamodb-table` não tem variável de stream nem de TTL (`variables.tf`). Não há módulo de S3, SQS nem EventBridge em `infra/terraform/modules/`.
- `infra/terraform/AGENTS.md`: "Sem estrutura antecipada"; por isso a infraestrutura de cada capacidade nasce na entrega que a usa, e aqui fica só o desenho.
- Não existe `packages/` no repositório.
- BFF: roda em Lambda no Floci, com só `/auth/*` declaradas no API Gateway, e em modo HTTP local (`pnpm nx serve backoffice-bff`), alcançado pelo rewrite do Next; `/panel-api/*` só funciona no modo HTTP (ADR 0023, "Consequências"). Nenhum SSE no repositório.
- Corpo de erro dos serviços: `{"error":{"code","message","requestId"}}` (`apps/services/AGENTS.md`). O mock usa Problem Details (ADR 0018); o painel já lê os dois formatos (`apps/backoffice/src/shared/api/problem.ts`, que converte o corpo comum dos serviços).

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

- Serviço `workflow` (aplicação Quarkus) e `workflow-core` (Java puro), gerados por `pnpm nx g ./tools/serverless:service-java workflow`.
- Pacotes por contexto, conforme a rule `services-java` e o `access`: `board/`, `process/`, `run/`, `task/` no núcleo (`domain/model`, `domain/port/out`, `application/service`), `WorkflowError` na raiz do núcleo; na aplicação, `adapters/in/rest`, `adapters/out/persistence`, `config/`. Contextos nascem vazios (só a pasta e um `package-info.java` se o Spotless exigir).
- Validação do JWT com `quarkus-oidc`, configurada como no `access` (emissor, JWKS, caminho do claim de grupos e `client_id` por configuração; rule `services-bff`, seção "Provedor de identidade trocável").
- Convenções do `/v1` (registradas no ADR de contratos): prefixo `/v1`; coleções sob `/v1/workspaces/{workspaceId}` (P04); `ETag` e `If-Match` com a revisão (`412` com a revisão corrente, `428` sem `If-Match`); `Idempotency-Key` em comando repetível (mesma chave e mesmo corpo devolvem o recibo; corpo diferente `409 idempotency_key_reused`); erros no corpo comum dos serviços com `code` estável: `invalid_input` (400, com `fields`), `unauthenticated` (401), `forbidden` (403), `not_found` (404), `conflict` (409), `precondition_failed` (412), `precondition_required` (428), `invalid_graph` (422, com `issues` por nó), `internal` (500). Códigos de domínio específicos (`column_wip_limit`, `card_guarded_column` e outros) nascem nas entregas.

### BFF (rotas, allowlist, o que repassa)

- Nada muda nesta entrega. O desenho, registrado no ADR de fronteira: o BFF ganha um segundo destino, `WORKFLOW_API_BASE_URL` (lido do SSM `workflow/api/base-url`), e o prefixo `/panel-api/v1/*` vai para o `workflow`, enquanto as rotas antigas do ADR 0023 continuam indo ao mock até serem retiradas (01 e 02). Implementação na 01, no `apps/services/backoffice-bff/cmd/backoffice-bff/panel_api_routes.go`.

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- Nada muda nesta entrega. O cliente HTTP do painel já converte o corpo de erro comum dos serviços (`src/shared/api/problem.ts`); a 01 só acrescenta os `code` novos às mensagens da tela.

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

Desenho, a registrar nos ADRs; cada recurso é criado na entrega que o usa ("Sem estrutura antecipada", `infra/terraform/AGENTS.md`):

| Recurso                                                         | Dono e camada                       | Entrega           | SSM (`/playground/local/us-east-1/...`)                        |
| --------------------------------------------------------------- | ----------------------------------- | ----------------- | -------------------------------------------------------------- |
| Tabela `playground-local-workflow` (pk, sk, GSIs, stream, TTL)  | Terraform, L2 (`infra-local-data`)  | 01                | `workflow/table/{name,arn,stream-arn}`                         |
| Bucket de grafos e anexos                                       | Terraform, L2                       | 01 (anexos) ou 02 | `workflow/documents-bucket/{name,arn}`                         |
| Filas de comandos (`run-commands`, `milestone-commands`) e DLQs | Terraform, L2                       | 03                | `workflow/<fila>/{url,arn}`                                    |
| Barramento de eventos de domínio                                | Terraform, L2                       | 01 (P03) ou 03    | `events/domain-bus/{name,arn}`                                 |
| Role de execução das máquinas de estado                         | Terraform, L1 (IAM base)            | 02                | `workflow/state-machine-role/arn`                              |
| Máquinas de estado e versões por processo                       | Serviço, em tempo de execução (P21) | 02                | nenhum (identificadores ficam nos itens da tabela)             |
| Lambda HTTP do `workflow`, gatilhos de Streams, SQS e agenda    | Serverless, L4                      | 00 a 08           | `workflow/api/{base-url,id}` (publicado pelo `serverless.yml`) |
| API WebSocket e suas Lambdas (só se a P34 incluir WebSocket)    | Serverless, L4                      | 08                | `workflow/websocket/{url,id}`                                  |
| Tabela de conexões WebSocket (só se a P34 incluir WebSocket)    | Terraform, L2                       | 08                | `workflow/connections-table/{name,arn}`                        |

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- Nada sai. A fundação não assume capacidade nenhuma.

## Fora de escopo

- Qualquer rota de negócio, tabela ou fila (nascem nas entregas que as usam).
- Mudança no painel, no BFF ou no mock.
- Build nativo do `workflow` (o `floci` usa JVM; o nativo só é exercitado no fim da 03, um por vez).

## Passos

Prova do Floci (H1). Cada passo grava o resultado numa tabela "executa, só responde, falha" que vai para o ADR do motor (00.11).

- [ ] 00.1 Preparar a sonda (P23): script `infra/local/scripts/probe-orchestration.sh` (a criar) e target `probe` no `infra/local/project.json`, com recursos de prefixo `probe-` criados e apagados pela própria sonda, AWS CLI com `--endpoint-url http://localhost:4566` e credenciais `test`. Pronto quando `pnpm nx run infra-local:probe` roda do começo ao fim contra o Floci no ar e deixa zero recursos `probe-` (conferido com `list-state-machines`, `list-queues`, `list-tables`).
- [ ] 00.2 Step Functions Standard básico: criar máquina com `Pass`, `Choice` e `Wait` de 5 s, iniciar, ler `DescribeExecution` e `GetExecutionHistory`. Pronto quando a execução termina `SUCCEEDED` com a saída esperada, o `Wait` leva de fato cerca de 5 s e o histórico lista os estados na ordem.
- [ ] 00.3 Callback com `.waitForTaskToken` e SQS: estado `arn:aws:states:::sqs:sendMessage.waitForTaskToken`; ler a mensagem, `SendTaskSuccess` com saída; segunda execução com `SendTaskFailure`; terceira com `TimeoutSeconds` curto e sem resposta; quarta com `HeartbeatSeconds`. Pronto quando as quatro terminam como na AWS (sucesso com a saída enviada, falha com o erro enviado, `States.Timeout`, `States.HeartbeatTimeout`) e a execução fica `RUNNING` enquanto espera.
- [ ] 00.4 `Parallel` e `Map`: dois ramos com saídas distintas e junção; `Map` com 10 itens e `MaxConcurrency` 2, cada item esperando um token. Pronto quando a junção reúne as duas saídas na ordem dos ramos, e no `Map` nunca há mais de 2 tokens pendentes na fila ao mesmo tempo (contagem na fila durante a execução).
- [ ] 00.5 Nome idempotente, versões e integrações: `StartExecution` duas vezes com o mesmo nome e a mesma entrada (execução aberta), depois com a execução encerrada; `PublishStateMachineVersion` com `revisionId`; `StartExecution` pelo ARN da versão; `UpdateStateMachine` com outra definição enquanto uma execução da versão 1 espera token; acréscimos: `Task` que invoca uma Lambda Java e `arn:aws:states:::states:startExecution.sync:2`. Pronto quando: o segundo início aberto devolve a mesma execução; o encerrado devolve `ExecutionAlreadyExists`; a execução iniciada pela versão 1 termina com a definição da versão 1 depois do update; a Lambda é invocada; a filha `.sync:2` termina antes da mãe seguir.
- [ ] 00.6 DynamoDB: `TransactWriteItems` com um `ConditionCheck` que falha; DynamoDB Streams (`NEW_AND_OLD_IMAGES`) acionando uma Lambda por event source mapping; acréscimo: TTL. Pronto quando a transação falha inteira com `TransactionCanceledException` e o motivo por item, nenhum item é gravado, a Lambda recebe o registro do stream com as duas imagens em até alguns segundos, e o comportamento do TTL fica registrado (apaga, ou não apaga no Floci).
- [ ] 00.7 EventBridge e Scheduler: barramento próprio, regra por `detail-type` com alvo SQS, `PutEvents`; acréscimo: evento nativo "Step Functions Execution Status Change" no barramento padrão; EventBridge Scheduler com agenda `rate(1 minute)` para uma Lambda. Pronto quando a mensagem chega à fila só para o `detail-type` da regra, a agenda dispara a Lambda ao menos duas vezes, e o evento nativo fica registrado como presente ou ausente.
- [ ] 00.8 API Gateway WebSocket e Secrets Manager: API com `$connect`, `$disconnect` e `$default` em Lambda, authorizer `REQUEST` no `$connect`, `PostToConnection` pela API de gerenciamento; acréscimo: `CreateSecret` e `GetSecretValue`. Pronto quando um cliente WebSocket (por exemplo `websocat`, se instalado; senão um script Node com o `WebSocket` nativo do Node 24) conecta com o bilhete aceito, é recusado sem ele, recebe a mensagem enviada por `PostToConnection` e o `$disconnect` é chamado ao fechar.
- [ ] 00.8b SSE (Server-Sent Events, P34), em spike fora do repositório (pasta de rascunho da sessão), em dois caminhos: (a) um servidor HTTP em Go no papel do BFF em modo HTTP local, respondendo `text/event-stream` com `id:` por evento e comentário periódico, alcançado pelo navegador através do rewrite `/panel-api/:path*` do `next.config.js` (painel em modo de desenvolvimento) com um `EventSource`; (b) uma Lambda com streaming de resposta (URL de função com `InvokeMode: RESPONSE_STREAM`, ou o recurso equivalente do API Gateway, se a versão do Floci tiver), e a mesma resposta atrás do API Gateway HTTP, para observar o corte por tempo de integração. Restrições a confirmar, não afirmadas como certas: o teto de integração de cerca de 30 s do API Gateway HTTP, o suporte do Floci ao streaming de resposta e o suporte do runtime Go do BFF a ele. Pronto quando a tabela registra, por caminho: eventos chegando sem buffer, cookie de sessão presente no pedido, retomada com `Last-Event-ID` depois de derrubar a conexão, tempo até o corte (se houver) e se o streaming de resposta da Lambda funciona no Floci.
- [ ] 00.9 Critério de saída da prova: tabela completa por item. Pronto quando **todos** os itens de 00.2 a 00.8b executam (no 00.8b, com o resultado dos dois caminhos de SSE registrado e ao menos um deles funcionando, ou a lacuna levada à P34), ou quando cada lacuna tem uma alternativa escrita (contorno `WORKAROUND(floci-2.4.0)` desligável, mudança de desenho ou outro motor) **e** o mantenedor escolheu uma. Sem isso, a 00 para aqui.

ADRs (próximo número livre a partir de `0024`, no modelo `docs/adr/TEMPLATE.md`, com a linha no índice `docs/adr/README.md`).

- [ ] 00.10 ADR "Linguagens do backend de processos" (D1) e ADR "Retirada do motor e do `localStorage` do painel por etapas" (D2), este último dizendo que substitui, quando a 01 e a 02 forem concluídas, o trecho "os dois modos" do ADR 0018 e do ADR 0023. Pronto quando os dois estão `Aceito` com a data 01/12/2026 e o índice atualizado.
- [ ] 00.11 ADR "Motor de execução e compilação para ASL": Step Functions Standard com o resultado da prova; uma máquina por definição de processo e uma versão publicada por `ProcessVersion`, início sempre pelo ARN da versão; ASL gerado no backend em Java; cargas acima do orçamento vão para o S3 por referência (proposta, seção 5); token técnico só nos adaptadores; dono das máquinas criadas em tempo de execução (P21). Pronto quando o ADR está `Aceito` com a P21 resolvida, ou `Proposto` com a P21 explícita.
- [ ] 00.12 ADR "Fronteira do serviço de quadros e processos" (P01, P02): um serviço modular ou vários, contextos, como o BFF chega a ele (segundo destino no BFF) e como ele se relaciona com outros serviços: consulta de leitura sim, operação só por mensagem (ADR 0024). Pronto quando P01 e P02 estão resolvidas no ADR.
- [ ] 00.13 ADR "Contratos entre linguagens" (P10, P11, P18): OpenAPI do `/v1` gerado do código e versionado em `apps/services/workflow/openapi/openapi.yaml` (como no `access`); JSON Schema 2020-12 para comandos, eventos e atividades, com nome `<nome>.v<n>.json`, compatibilidade por acréscimo de campo opcional e versão nova para mudança incompatível (proposta, seção 6); onde os esquemas moram e como chegam ao Java, ao Go e ao painel. Pronto quando o ADR fixa as três pendências.
- [ ] 00.14 Spike de handlers Lambda não HTTP no Quarkus (P12), fora do repositório (pasta de rascunho da sessão): a mesma aplicação com `quarkus-amazon-lambda-http` e um handler de SQS e um de DynamoDB Streams, escolhidos por variável de ambiente por função. Pronto quando o resultado (funciona ou conflita, tamanho do artefato, tempo de partida a frio no Floci) está escrito e a P12 tem as opções medidas para o mantenedor: mesma aplicação, aplicação Quarkus separada por tipo de gatilho, ou estender o gerador `service-java` com `--type=sqs`.
- [ ] 00.15 ADR "Outbox, eventos e idempotência" (P19): outbox na mesma transação do DynamoDB, publicador por Streams, varredura periódica de pendências, envelope do evento (`eventId`, `workspaceId`, `aggregateId`, `aggregateVersion`, `correlationId`, `causationId`, `origin`, instante; proposta, seção 6), deduplicação por `eventId` nos consumidores, `Idempotency-Key` com hash do corpo e recibo gravados na mesma transação, com TTL. Pronto quando `Aceito`, com a P19 resolvida.
- [ ] 00.16 ADR "Isolamento por workspace e autorização no serviço" (P03, P04): workspace na rota; todo item carrega `workspaceId` e toda leitura e comando confere; como o serviço resolve a pessoa (ID interno) e as permissões dela: consultando o `access` (ADR 0024) ou por projeção local, e com que identidade a consulta é feita (o `Bearer` da pessoa nos pedidos que vêm do BFF; uma credencial do próprio serviço no que roda sem pessoa). Pronto quando `Aceito`, com P03 e P04 resolvidas.

Serviço e convenções.

- [ ] 00.17 Apresentar as dependências novas da fundação ao mantenedor, com evidência conferida (mantenedor, versão, data da última publicação): o validador de JSON Schema escolhido na P10 (se entrar já aqui) e nada mais. `quarkus-oidc`, `quarkus-amazon-dynamodb-enhanced`, `quarkus-smallrye-openapi`, `quarkus-hibernate-validator` e `quarkus-smallrye-health` já estão no `access` e no BOM. Pronto quando a escolha está registrada no Registro deste plano.
- [ ] 00.18 Gerar o serviço: `pnpm nx g ./tools/serverless:service-java workflow --dry-run`, conferir a lista, depois sem `--dry-run`. Pronto quando `pnpm nx show project workflow --json` e `pnpm nx show project workflow-core --json` listam os targets, e `settings.gradle` inclui `:workflow` e `:workflow-core`.
- [ ] 00.19 Reorganizar os pacotes para a rule `services-java` (contextos `board`, `process`, `run`, `task`; `WorkflowError` com `code` estável na raiz do núcleo; `adapters/in/rest`, `adapters/out/persistence`, `config/UseCases`), tirar o código de exemplo do gerador e criar `apps/services/workflow/AGENTS.md`, `CLAUDE.md` com `@AGENTS.md` e `README.md` (o gerador não cria). Pronto quando `node tools/ai/check-instructions.mjs` passa e a árvore bate com a da rule.
- [ ] 00.20 JWT e erros: configurar `quarkus-oidc` como no `access` (propriedades lidas do ambiente) e um `ErrorMapper` que escreve o corpo comum, com `code` e `requestId`. Uma rota mínima `GET /v1/workspaces/{workspaceId}/boards` que responde lista vazia, só para fixar autenticação, workspace na rota e o formato (removida ou substituída na 01). Pronto quando os testes `@QuarkusTest` provam `401` sem token, `200` com identidade simulada (`quarkus-test-security-oidc`) e o corpo de erro no formato comum, e a cobertura do `workflow` e do `workflow-core` passa de 90%.
- [ ] 00.21 `serverless.yml`: publicar `workflow/api/base-url` e `workflow/api/id` no SSM (como o `access`), variáveis do OIDC lidas do SSM `platform/cognito-user-pool/*`. Pronto quando `pnpm nx run workflow:pre-deploy` passa e `pnpm nx deploy workflow` implanta no Floci.
- [ ] 00.22 Smoke: `apps/services/workflow/scripts/smoke-local.sh` e target `smoke` no `project.json` (como o `access`), conferindo `/health` 200 e `/v1/...` 401 sem token. Pronto quando `pnpm nx smoke workflow` passa no Floci.
- [ ] 00.23 Documentação que descreve a estrutura: lista de serviços em `apps/services/AGENTS.md` e no `AGENTS.md` da raiz (uma linha, o arquivo está no teto de 200 linhas), `docs/README.md` e `docs/architecture/overview.md` (o serviço existe; o resto continua roadmap). Pronto quando `node tools/ai/check-instructions.mjs` e `pnpm format:check` passam.
- [ ] 00.24 Validação de fechamento da entrega (seção abaixo) e Registro atualizado. Pronto quando todos os comandos passam, um por vez.

## Validação (comandos exatos do repo, um por vez; smoke no Floci; e2e)

```bash
~/.claude/bin/heavy-run 'pnpm nx affected -t lint'
~/.claude/bin/heavy-run 'pnpm nx affected -t test'
~/.claude/bin/heavy-run 'pnpm nx affected -t build'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow-core:test :workflow-core:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow:test :workflow:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run 'pnpm nx run-many -t spotlessCheck -p workflow workflow-core'
~/.claude/bin/heavy-run 'pnpm format:check'
node tools/ai/check-instructions.mjs
pnpm nx run infra-local:probe
pnpm nx deploy workflow
pnpm nx smoke workflow
```

Sem e2e nesta entrega (nada muda no painel).

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- A tabela da prova do Floci está completa e no ADR do motor, e nenhuma lacuna ficou sem decisão do mantenedor.
- Os ADRs de 00.10 a 00.16 estão no índice, com as pendências P01, P02, P03, P04, P10, P11, P18, P19 e P21 resolvidas ou explicitamente adiadas para a entrega que bloqueiam.
- `workflow` implantado no Floci responde `/health` e recusa `/v1` sem token.
- Nenhuma entrega da seção 9 é aceita aqui; a fundação habilita a entrega 1.

## Riscos e como voltar atrás

- **Step Functions do Floci só responde, sem executar** (risco alto, ninguém conferiu): a 00.9 para o programa e leva ao mantenedor as alternativas: contorno desligável, outro motor atrás da mesma porta do núcleo (a proposta, seção 5, já diz que ASL e ARN ficam nos adaptadores) ou adiar a execução.
- **Partida a frio do Quarkus JVM no Floci** (3 a 4 s, `docs/guides/servico-serverless.md`, "Medidas no Floci"): aceitável no local; registrar a medida do `workflow`.
- **Handlers não HTTP no Quarkus** (00.14): se nenhuma opção servir, o publicador da outbox e os consumidores podem ser outro projeto Quarkus; a decisão vai para a P12.
- Voltar atrás: o serviço vazio sai com `pnpm nx remove workflow` (Floci) e `trash` da pasta; os ADRs viram `Rejeitado` com o motivo, nunca apagados.

## Decisões pendentes (com recomendação)

- **P01** fronteira: recomendado **um serviço Quarkus modular** com quatro contextos. Prós: transações do DynamoDB cruzam quadro e execução (início transacional, proposta seção 3), o BFF tem um destino só, quadro e execução não precisam operar um ao outro por mensagem entre serviços (ADR 0024), é o "começar com uma aplicação Quarkus modular" da proposta (seção 2). Contras: um artefato maior e um deploy para tudo; dividir depois exige separar a tabela. Alternativa: `board` e `process` em serviços separados, com eventos entre eles e sem transação comum.
- **P02** nomes: recomendado `workflow`; alternativas `work` e `kanban`. Worker Go `activity-worker`.
- **P03**: ver 01 (bloqueia lá), mas o ADR 00.16 precisa dela.
- **P04** workspace na rota: recomendado `/v1/workspaces/{workspaceId}/boards` e afins nas coleções e criações, e recursos por ID global (`/v1/cards/{id}`) com o workspace conferido no item. A proposta (seção 6) diz "o servidor deriva o workspace da sessão", mas uma pessoa participa de vários workspaces e o painel já tem o workspace ativo (`apps/backoffice/src/core/session/active-workspace.ts`).
- **P10** validador JSON Schema em Java: apresentar `com.networknt:json-schema-validator` e `com.github.erosb:json-sKema`, com versão e data conferidas; recomendação depois da conferência (suporte ao 2020-12 e manutenção ativa são o critério).
- **P11** esquemas: recomendado projeto Nx `contracts` em `packages/contracts` (JSON), validado por Ajv (já no catálogo do pnpm), lido pelo Java como recurso e copiado para o módulo Go por um target (o `go:embed` não lê fora do módulo). Alternativa: esquemas dentro do `workflow` e o worker Go com cópia manual.
- **P18** OpenAPI: recomendado gerado do código e versionado, como no `access` (`apps/services/access/README.md`, "Contrato"). Contra: o contrato do painel deixa de ser escrito antes (ADR 0018). A favor: uma fonte só e o diff mostra a mudança.
- **P19** idempotência: recomendado implementação própria, porque o registro da chave precisa entrar na mesma `TransactWriteItems` da mudança (proposta, seção 3). Apresentar o módulo de idempotência do Powertools for AWS Lambda (Java) como alternativa, com o motivo de não servir (grava fora da transação e é por anotação no handler).
- **P21** máquinas e segredos criados em tempo de execução: recomendado tratá-los como dado de aplicação do serviço (como um item), com prefixo `playground-<stage>-workflow-`, role de execução e política de limpeza vindas do Terraform. O ADR 0004 não cobre recurso criado pela aplicação.
- **P23** sonda versionada: recomendado versionar (o Renovate atualiza o Floci e a sonda precisa ser repetida). Alternativa: sonda só na sessão, com o resultado no ADR.

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: 00.12 e 00.16 ajustados ao ADR 0024.
- 01/12/2026: a pedido do mantenedor, acrescentado o passo 00.8b (prova de SSE pelo BFF em modo HTTP e por Lambda com streaming de resposta, para a P34) e o critério de saída 00.9 passa a incluí-lo; as linhas de WebSocket da tabela de infra ficam condicionadas à P34; nenhum passo renumerado.
