# ADR 0048: Serviço de integrações: webhooks de saída e entrada externa

- **Status**: Aceito
- **Data**: 2026-12-17

## Contexto

A plataforma não tem hoje um ponto de contato com sistemas de fora, nos dois sentidos.

- Os fatos do quadro e dos processos saem pelo barramento de domínio ([ADR 0040](./0040-topologia-de-mensagens-da-execucao.md)), mas só chegam às filas de entrada de `run`, `task` e `board`. O mapa de destinos do barramento em `infra/terraform/envs/local/data/main.tf` (`message_destinations`) não tem `card.created.v1` nem `card.moved.v1`, embora os dois tenham esquema em `packages/contracts`. Por isso o `card.moved.v1` não tem consumidor no barramento.
- Um sistema de fora que queira criar um cartão ou sinalizar uma etapa não tem rota nem credencial próprias. Os serviços atendem o painel pelo BFF ([ADR 0023](./0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)), e a consulta entre serviços é só leitura ([ADR 0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md)).
- O conector HTTP do [ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md) chama destinos de fora, mas só como etapa de um processo, com a conexão e o catálogo do `process`. Nenhum serviço entrega eventos da plataforma para fora.

Uma integração pede o que nenhum serviço atual tem: inscrições e tentativas gravadas, entrega repetida com assinatura, proteção contra destinos internos e uma credencial de entrada por integração.

Serviços candidatos que ficaram de fora: o `process`, porque não tem outbox, stream nem fila de entrada ([ADR 0045](./0045-tempo-real-do-painel-por-sse-no-bff.md)), e o mapa de filas de entrada só tem `run`, `task` e `board`; além disso, misturaria a modelagem dos processos com tráfego de eventos ([ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)). O `access`, porque é o dono das pessoas, dos workspaces e das permissões, consultado a cada pedido ([ADR 0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)); carregar a entrega de eventos nele colocaria esse tráfego no caminho de toda permissão.

O repositório ainda não tem o serviço: `apps/backend/integration` não existe. Esta decisão vale desde 17/12/2026, e a implementação chega ao código depois dela.

## Decisão

- **Dono**: serviço novo `integration`, Java com Quarkus, com o `integration-core`, gerado pelo `service-java` com o tipo `http`. O consumidor `integration-consumer` (`--type=dynamodb-stream --service=integration`) tem as funções `publisher`, `sweep`, `inbox` e `deliveries`. A tabela própria, com stream, e as filas `integration-inbox` e `integration-deliveries`, cada uma com DLQ, são do Terraform em L2, como as caixas de entrada atuais. Toda chave começa pelo workspace ([ADR 0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)).
- **Eventos assináveis**: `card.created.v1`, `card.moved.v1`, `task.decided.v1`, `run.closed.v1` e `message.sent.v1`, a mensagem que uma execução enviou, com os valores da carga; no barramento ela é o `run.message-sent.v1` ([ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md)). Cada um tem regra no barramento com alvo na `integration-inbox`, no mapa de destinos.
- **Inscrições de webhook**: cada workspace tem inscrições, com os eventos assinados, a URL e a situação (ligada ou desligada).
- **Segredo de assinatura**: o `integration` cria o segredo no Secrets Manager, em tempo de execução, dentro do prefixo `process-platform/<stage>/integration/webhooks/<workspaceId>/`. O ARN desse prefixo fica no SSM, como as conexões do [ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md).
- **Entrega**: o `deliveries` consome a `integration-deliveries`, e cada mensagem é uma tentativa, gravada na tabela. Quando uma tentativa falha, a seguinte tem intervalo crescente, com aleatoriedade e limite de tentativas. O `sweep`, a cada minuto, republica as tentativas vencidas. Esgotado o limite, a entrega fica "falhou". O reenvio manual usa o mesmo `webhook-id`, para que o destinatário reconheça a repetição.
- **Assinatura**: cada envio segue a especificação Standard Webhooks. Um HMAC-SHA256 sobre `msg_id.timestamp.payload` vai nos cabeçalhos `webhook-id`, `webhook-timestamp` e `webhook-signature`, calculado com `javax.crypto.Mac`.
- **Proteção de destino**: o destino é resolvido, e o IP é conferido no momento da conexão. Faixas privadas, de loopback, de link-local, reservadas e de metadados são recusadas. Redirecionamento não é seguido: a resposta 3xx volta como resposta. O critério é o do conector HTTP em Go (`apps/backend/activity-worker/internal/httpcall/guard.go`, [ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md)). A implementação em Java está em decisão aberta, abaixo.
- **Linguagem**: Java. O webhook de saída é notificação de eventos da plataforma, e não atividade de processo nem conector do catálogo do `process`. Por isso não entra na regra "Go só nos workers de atividades e nos conectores" ([ADR 0027](./0027-linguagens-do-backend-de-processos.md)).
- **Limite**: não há limite de chamadas por destino na primeira versão. O limite por conexão do [ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md) é do `process` e não se aplica a inscrições.
- **Entrada externa**: rota pública na API do `integration`, fora do BFF: `POST /v1/workspaces/{workspaceId}/inbound-integrations/{integrationId}/events`.
- **Tipos de entrada**: cada integração tem um tipo, escolhido na criação. `CREATE_CARD` cria um cartão no quadro e na coluna do cadastro, `SIGNAL_RUN` sinaliza uma etapa de uma execução, e `PUBLISH_SIGNAL` e `PUBLISH_MESSAGE` publicam no workspace um sinal ou uma mensagem do processo ([ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md)). Os três últimos não aceitam quadro nem coluna. A carga da publicação traz `signalName` ou `messageName` (obrigatório, até 500 caracteres) e `values` (opcional), em que cada valor é texto, número, verdadeiro ou falso, nulo, lista de textos e números ou lista de linhas. Referência de arquivo não entra, porque quem está de fora não a tem.
- **Credencial**: o `quarkus-oidc` valida o token de máquina (`client_credentials`), como no `process`. Lá, a lista de clients aceitos é fixa (`apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/TokenClients.java`). Aqui não é: cada integração tem um app client do Cognito, criado pelo `integration` em tempo de execução, atrás de uma porta do núcleo. A tabela liga o `client_id` à integração e ao workspace, e essa ligação é conferida a cada pedido, e não só na validação do token. O escopo do client é um escopo fixo novo no servidor de recursos `process-platform-services`, criado no Terraform em L1 (`infra/terraform/envs/local/platform/identity.tf`).
- **Revogação**: apagar o app client e desligar a integração. A checagem a cada pedido recusa um client que não está mais ligado a uma integração ativa.
- **Efeito só por mensagem** ([ADR 0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md)): o pedido recebe `202` com um recibo, e a chave do remetente é gravada na mesma transação ([ADR 0032](./0032-outbox-eventos-e-idempotencia.md)). Criar cartão é a mensagem nova `card.create-requested.v1`, para a `board-inbox`, com a chave `integrationId:idRemetente`; ela segue o formato de `card.milestone-requested.v1`. Sinalizar uma etapa é um comando com esquema próprio em `packages/contracts`, para a `run-inbox`; o worker do `run` confere o workspace e aplica o sinal com a chave dele. O nome desse comando fica para a implementação. Publicar um sinal é a mensagem `run.signal-publication-requested.v1`, também com esquema em `packages/contracts` e para a `run-inbox`: o worker a difunde a todas as execuções do workspace que escutam o sinal, com a chave `integrationId:idRemetente` como identificador da entrega, que cada execução aplica uma vez só. Sem ninguém à escuta, o sinal se perde. Publicar uma mensagem é a `run.message-publication-requested.v1`, com a mesma chave: o worker a entrega à única execução que a espera, e a ninguém quando não há espera ou há mais de uma. O `202` diz que o pedido foi aceito, e não que alguém recebeu.
- **Administração**: inscrições e integrações são operadas por pessoas. Criar, ver, ligar, desligar e revogar passam pelo painel, por rotas do BFF, com a tela na mesma entrega, como manda `.agents/rules/frontend-delivery.md`. Só a rota de eventos de entrada fica fora do BFF. A permissão do workspace que protege essa administração não está definida aqui.

Alternativas que ficaram de fora:

- Um client por workspace: um vazamento abriria todas as entradas do workspace, e uma integração não se revoga sozinha.
- Só HMAC com segredo compartilhado: fica fora do provedor de identidade. Vira gatilho de revisão para um remetente sem OAuth.
- Consumidor SQS em Go no `activity-worker`: o resultado teria de voltar ao dono por um caminho que não existe em Go, porque o publicador da outbox é uma aplicação Java ([ADR 0040](./0040-topologia-de-mensagens-da-execucao.md)).
- Workflow do Temporal: só o `run-worker` inicia e comanda workflows ([ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md), [ADR 0040](./0040-topologia-de-mensagens-da-execucao.md)).

## Decisões em aberto

1. **Decisão pendente: dependência de proteção de destino em Java.** Opções: uma biblioteca de terceiros do ecossistema Java, ou uma implementação própria no adaptador de entrega. Nenhuma está escolhida. Antes da escolha, a biblioteca é apresentada com quem a mantém, a versão e a data da última publicação, conferidos com ferramenta. Critério de aceite, qualquer que seja a opção: confere o IP no momento da conexão, depois da resolução; recusa faixas privadas, de loopback, de link-local, reservadas e de metadados; não segue redirecionamento; libera destino local só por configuração; e passa a mesma bateria de casos do `guard.go`. Enquanto a decisão estiver aberta, o entregador de webhook não sai.
2. **Prova do client em tempo de execução no Floci.** O Floci provou só o app client criado pelo Terraform, em `machine_clients` de `infra/terraform/modules/cognito/main.tf`. Critério de aceite: um teste no Floci cria o client pela API durante a execução, obtém um token `client_credentials`, é aceito na rota da integração certa, é recusado depois da revogação e é recusado para outro client. Até esse teste passar, nenhum texto afirma que a entrada externa funciona.

**Atualização de 17/12/2026, decisão 1 fechada.** A proteção de destino em Java não usa dependência nova: o adaptador de entrega usa o cliente do Vert.x core que o BOM do Quarkus já gerencia (4.5.35, no lock do `board/consumer`), resolve o nome por `vertx.createDnsClient()` (assíncrono, sem bloquear o event loop), confere cada IP resolvido contra as faixas reservadas da lista do `safeurl` do `activity-worker` (portada como dados, com testes espelhando os do Go) e abre a conexão no IP validado com `RequestOptions.setServer`, mantendo o nome original para o SNI e a verificação do certificado; porta e esquema são conferidos antes de resolver, o redirecionamento fica desligado (o padrão) e a lista de destinos liberados só vale com `STAGE=local`. Alternativa descartada: o `HttpClient` do JDK 21, que não aceita resolvedor por cliente; Apache `httpclient5` com `DnsResolver` fica como alternativa (segue redirecionamento por padrão). O que a conferência não cobriu: rebinding real contra um servidor DNS hostil (o teste TLS prova a fixação com o IP já resolvido, não a resolução em si) e se o `DnsClient` do Vert.x lê `/etc/hosts` (o `safeurl` usa o resolvedor do sistema).

**Atualização de 17/12/2026, fixação do IP com SNI provada.** O `VertxWebhookSenderTlsTest` do `integration-consumer` roda contra um servidor HTTPS real, com três casos que passaram (`./gradlew --no-daemon :integration-consumer:test --tests '*VertxWebhookSenderTlsTest'`): a conexão vai ao endereço validado e apresenta o nome do destino no SNI e no `Host`; o certificado é conferido contra o nome, e não contra o endereço; e um certificado emitido para o nome do destino é aceito. A lista local de destinos liberados (`WEBHOOK_LOCAL_ALLOWLIST`) não confere nem fixa o IP: o par `host:porta` dela passa sem a checagem de faixas reservadas, e a resolução fica com o cliente, sem conferência. A lista só vale com `STAGE=local`.

**Atualização de 17/12/2026, decisão 2 em andamento.** A parte do Cognito foi provada no Floci pelo `apps/backend/integration/scripts/prove-runtime-client.sh`, em duas execuções, uma com o escopo `process-platform-services/processes.read`, que já existia, e outra com o escopo novo `process-platform-services/integrations.ingest`. Cada uma teve 15 verificações ok e saída zero. Ficou provado:

- o escopo `integrations.ingest` foi criado em L1 no `identity.tf`: o `plan` mostrou só a mudança do servidor de recursos `process-platform-services` (0 a criar, 1 a alterar, 0 a destruir), o `apply` a aplicou, e o `plan` seguinte veio sem diferenças;
- um app client criado pela API durante a execução, com segredo e fluxo `client_credentials`, obtém token com `iss` do pool, `client_id` dele, `token_use=access`, o escopo e `exp` no futuro;
- dois clients criados na execução emitem tokens com `client_id` diferentes;
- depois de `delete-user-pool-client`, um pedido novo com as credenciais do client apagado é recusado (`400`), enquanto o outro client segue obtendo token;
- no Floci, o token emitido antes do delete segue com `exp` no futuro e com a chave que o assinou presente no JWKS; a assinatura desse token foi conferida à parte contra o JWKS.

O comportamento da AWS real não foi conferido, e este registro não o afirma. Continua aberto, nos passos seguintes: aceitar o token na rota certa da integração; recusar o token depois da revogação, pela checagem a cada pedido do vínculo entre `client_id`, integração e workspace na tabela; e recusar o token de outro client para a integração. Até esses três passarem, esta prova não sustenta que a entrada externa funciona.

A decisão 2 se fechou em 18/12/2026, no adendo abaixo.

## Adendo: decisão 2 fechada (18/12/2026)

A entrada externa está pronta de ponta a ponta no Floci: a rota `POST /v1/workspaces/{workspaceId}/inbound-integrations/{integrationId}/events` aceita o evento de uma integração com o token de máquina dela, e a publicação da outbox leva a mensagem ao barramento de domínio (`card.create-requested.v1` ao `board-inbox`, `run.external-signal-requested.v1` ao `run-inbox`).

- **Tenant OIDC próprio**: a rota de eventos tem um tenant do Quarkus, escolhido pelo caminho (`quarkus.oidc.ingest.tenant-paths`), com o mesmo emissor e o mesmo JWKS do padrão, `token_use=access` e o escopo `process-platform-services/integrations.ingest` conferido na própria rota, antes de qualquer processamento. Não há `client_id` fixo, porque cada integração tem o seu app client. As demais rotas seguem no tenant padrão, que exige o client do BFF: o token de uma integração não abre a administração, e o token do BFF não abre a rota de eventos.
- **Checagem por pedido**: o `client_id` do token leva à integração ativa (leitura forte da chave, pelo índice do client), e o workspace e o id da rota têm de bater. Integração desligada, em remoção, revogada ou de outro workspace recebe 403 sem revelar se existe.
- **Idempotência**: `Idempotency-Key` é o `senderKey`, obrigatório; a janela é de 7 dias, igual à da outbox e à das recepções.
- **Publicação**: o consumidor da integração ganha as funções `publisher` (gatilho no stream da tabela) e `sweep` (regra a cada minuto), da lib `outbox`, com o mesmo padrão do `board`.
- **Limite do corpo**: 64 KiB, aplicado a todo o serviço pela configuração do Quarkus, porque o limite não é separável por rota.

Provas: o `flociTest` `FlociInboundEventsTest` usa tokens reais do Cognito do Floci e cobre a aceitação com repetição, a recusa de outro client, a revogação e a recusa de credencial ausente ou forjada. O smoke do serviço cobre a ponta a ponta pela API implantada: a credencial inválida, o token do painel, a carga recusada (422 com a recepção `REJECTED`), o cartão criado no quadro, a repetição com um cartão só, o sinal para execução inexistente (o worker registra `run_not_found` e a mensagem não cai na DLQ), a integração desligada e a revogação.

A autoria do cartão foi conferida pela tela, no Floci: o histórico do cartão criado pela rota mostra o autor `system` (a tela o rotula como "Regra do quadro", o mesmo rótulo das automações). O nome da integração não chega ao histórico: o `CommandContext` do `board` não tem campo de nome, e só o identificador da integração viaja, dentro da chave `integrationId:senderKey` da causa. Levar o nome da integração à atividade do cartão exige um autor próprio no domínio do `board` e fica como evolução.

## Consequências

- **Ganhos**: quem recebe webhook recebe fatos da plataforma com assinatura verificável, e a entrega repete sem perder tentativa, porque cada uma fica gravada. A entrada externa tem credencial própria por integração: um vazamento atinge uma integração, e a revogação não afeta as outras. A mudança de estado no quadro continua por mensagem, com a idempotência de sempre.
- **Custos e riscos**:
  - O sistema ganha um serviço, uma tabela com stream e duas filas com DLQ. A varredura de um minuto faz a tentativa seguinte sair no primeiro ciclo depois do instante previsto, com precisão de um minuto.
  - Cada integração cria um app client. A cota de clients por user pool, o preço do fluxo `client_credentials` e os limites de taxa e de tamanho de corpo do API Gateway não foram conferidos.
  - A entrada externa é uma rota de escrita chamada por uma máquina de fora. A regra do [ADR 0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md) limita a credencial de máquina às rotas de leitura entre serviços. Aqui a checagem própria é o vínculo entre o client e a integração.
  - As integrações `PUBLISH_SIGNAL` e `PUBLISH_MESSAGE` podem publicar qualquer nome de sinal ou de mensagem do workspace delas: o cadastro não limita os nomes.
  - O app client criado em tempo de execução é dado de aplicação, o que o [ADR 0004](./0004-serverless-e-terraform.md) passa a registrar.
  - O entregador depende da decisão de proteção de destino, que está aberta.
- **Gatilho de revisão**:
  - Um remetente que não consegue usar OAuth: avalia-se HMAC para ele.
  - Volume de integrações que se aproxime da cota de clients do user pool, ou de tentativas que a varredura de um minuto não dê conta: particionar o índice da varredura, como no [ADR 0047](./0047-automacoes-configuraveis-no-quadro.md).
  - Entrega que precise de precisão abaixo de um minuto.
  - Um destino que peça limite de chamadas por destino.
