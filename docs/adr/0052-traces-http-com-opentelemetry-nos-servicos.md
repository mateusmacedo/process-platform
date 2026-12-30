# ADR 0052: Traces HTTP com OpenTelemetry nos serviços

- **Status**: Aceito
- **Data**: 2026-12-23

## Contexto

A pilha local de observabilidade ([ADR 0051](./0051-pilha-local-de-observabilidade.md)) recebe traces por OTLP, mas nenhum serviço os gera. O trace começa no `backoffice-bff` (Go) e segue pelas APIs Java: primeiro o `run`, que com o BFF cobre as duas linguagens e a chamada entre elas (issue #122), e depois `access`, `board`, `integration`, `process` e `task` (issue #123). As provas da issue #117 mostraram que o envio em lote não atrasa o pedido nem depende do Collector.

A `opentelemetry-api` 1.62.0, fixada pelo Quarkus 3.40, tem a falha GHSA-ccrj-gw8r-854m no parse do `tracestate`.

## Decisão

- **Bibliotecas**: o SDK oficial de Go no BFF e na API da conferência de campo do `activity-worker` ([ADR 0054](./0054-conferencia-de-campo-por-api-externa.md)), e a extensão `quarkus-opentelemetry`, na versão do BOM, nas APIs Java. Só entrypoints e adaptadores a conhecem; os núcleos não a importam.
- **Java em lib**: `packages/tracing` guarda a configuração comum. Uma API entra no tracing quando a acrescenta ao `build.gradle`.
- **Só `tracecontext`**, sem `baggage`. O `tracestate` é descartado.
- **Borda**: o BFF não aceita contexto do navegador. As APIs continuam o trace de quem as chama, menos nas rotas chamadas de fora da plataforma (`processplatform.tracing.untrusted-paths`, hoje a entrada de eventos do `integration`), que abrem um trace novo.
- **Saída para terceiro**: o cliente do webhook não propaga contexto (`TracingPolicy.IGNORE`), nem o conector HTTP do `activity-worker`, que usa um cliente sem instrumentação.
- **Envio em lote** por OTLP sobre HTTP, com a fila descarregada no desligamento do container.
- **Desligado por padrão**: o endereço vem de `observability/otlp/endpoint` no SSM, opcional. Sem ele, o BFF não monta nada e o SDK do Quarkus nasce desligado.
- **Amostragem**: no BFF, só o pedido atendido começa um trace; a chamada fora dele sai não amostrada, e o serviço chamado segue a decisão.
- **Sem span**: `/health`, o canal de tempo real e a leitura que o BFF faz das chaves públicas do provedor de identidade.
- **Log**: a linha leva o id do trace e o do span junto do `requestId` (`traceId` e `spanId` no Go; `mdc.traceId` e `mdc.spanId` no Quarkus). A linha do pedido recusado leva também o código do erro: em `mdc.code` nas APIs Java e em `code` no BFF, que registra o do serviço quando a recusa vem dele.
- **SDK da AWS em Java**: cada chamada vira um span, como `DynamoDb.Query`, pela instrumentação que as extensões `quarkus-amazon-services` já trazem. Quem a liga é cada aplicação, por serviço da AWS, com `quarkus.<serviço>.telemetry.enabled`, lida no build; hoje, o `run`, o `integration` e as outras aplicações dos dois. O `run-worker` deixa o SQS de fora, porque recebe e apaga mensagens fora do span da entrega.
- **SDK da AWS em Go**: no `activity-worker`, cada chamada feita dentro de uma atividade ou de uma conferência de campo e, no `backoffice-bff`, cada chamada ao provedor de identidade para entrar, trocar ou recuperar a senha, renovar e encerrar a sessão viram um span, como `DynamoDB.GetItem` e `Cognito Identity Provider.AdminInitiateAuth`, pela biblioteca `otelaws` do OpenTelemetry. O span sai sem o id do pedido à AWS e sem a mensagem do erro, que pode citar um segredo, uma tabela ou a conta digitada, e nenhum contexto de trace vai à AWS.
- **Privacidade**: o span é limpo **no serviço**, antes do exportador, e de novo no Collector (defesa em profundidade). A lista de atributos permitidos tem fonte única, `packages/contracts/telemetry/span-attributes.json`: a lib `tracing` (Java), a lib `go-tracing` (Go) e a configuração do Collector a leem. Fora da lista nada sai do processo: nem query, IP de quem chama, `User-Agent`, corpo, cabeçalho, nem a mensagem e a pilha de uma exceção, da qual fica só o tipo; identificador no nome do span vira modelo. Span cuja limpeza falha é descartado, com aviso no log, e lista ausente ou vazia impede a partida. Os casos de `packages/contracts/conformance/span-cleaning-cases.json` valem para as duas linguagens.

## Consequências

- Ligar ou desligar pede novo deploy das funções e `apply` do `backoffice`, porque o endereço é resolvido no deploy.
- Na Lambda, o envio em lote depende de o processo continuar rodando depois da resposta. No Floci isso entrega; numa conta real a função congela, e a descarga por invocação precisa ser decidida antes do primeiro deploy.
- A extensão fica no pacote das APIs que usam a lib mesmo desligada, e aumenta o pacote e a partida a frio.
- Nas APIs com rota de fora, o caminho que chega ainda codificado (com `%` ou `;` depois de normalizado) também abre trace novo, porque o roteador pode levá-lo à rota de fora.
- Nas demais rotas, quem chama a API direto, sem passar pelo BFF, escolhe o trace pai e a amostragem mesmo quando a autenticação recusa o pedido: o span nasce antes dela. O efeito fica na telemetria, e a linha do pedido no log não depende da amostragem.
- O cliente OIDC do Quarkus passa pela instrumentação HTTP e pode levar ids de trace ao provedor de identidade.
- A lista de `serverless.yml` e do Terraform repete o mesmo parâmetro opcional em cada serviço instrumentado.

## Alternativas descartadas

- **Envio por pedido** (`WithSyncer`, `quarkus.otel.simple`): com o Collector fora do ar, o pedido passa a esperar a retentativa.
- **Extensão na `rest-errors`**: ligaria o tracing em todas as APIs de uma vez.
- **Aceitar o `traceparent` do navegador**: quem chama de fora escolheria o trace e o pai.
- **Limpar atributos também nos serviços**: a mesma lista mantida em Java, em Go e no Collector.
