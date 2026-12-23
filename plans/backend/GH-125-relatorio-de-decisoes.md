# GH-125: relatório de decisões

Relatório da issue [#125](https://github.com/mateusmacedo/process-platform/issues/125), "Traces no Temporal", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-125-traces-no-temporal.md](./GH-125-traces-no-temporal.md).

## Decididas pelo mantenedor

O mantenedor mandou levar o tema Observabilidade à `main` pelos caminhos recomendados, sem parar para aprovação (22/12/2026).

## Escolhidas pelo caminho recomendado

### Ponto de partida, fechado no desenho da entrega

A fonte é o desenho e o briefing da entrega; as alternativas que ela não registra ficam como "opções não registradas na fonte".

#### 1. Dependência Java

- **Opções**: a) `temporal-opentelemetry` com `configureTracing`: menos código, mas repete spans no replay e grava ids; b) `temporal-opentracing` 1.42.0 com `opentelemetry-opentracing-shim` 1.62.0 e provedor próprio: cumpre o aceite e mantém o formato oficial do cabeçalho, com uma ponte depreciada no OpenTelemetry 1.63.0; c) interceptor próprio na API do OpenTelemetry: sem a ponte, com mais código e o formato do cabeçalho por conta do repositório.
- **Escolhida**: b.
- **Por quê**: a única que cumpre o aceite sem código próprio para o protocolo.

#### 2. Dependência Go

- **Opções**: opções não registradas na fonte.
- **Escolhida**: contrib `opentelemetry` 0.9.0 e `otel` 1.48.0 (a do BFF), com `propagation.TraceContext{}` e `DisableBaggage`.
- **Por quê**: o módulo oficial; o propagador padrão dele inclui `baggage`, que o ADR 0052 não propaga.

#### 3. Span do workflow

- **Opções**: a) com span: mostra a duração, mas repete no replay ou fica sem pai em execução de dias; b) sem span, só o repasse do contexto.
- **Escolhida**: b. A duração continua no Temporal e nos registros do `run`.

#### 4. Raiz de trace

- **Opções**: a) filtro no Collector: deixa filhos órfãos; b) amostrador por raiz.
- **Escolhida**: b. Raiz só para o consumo de mensagem (Java); o Go nunca abre raiz. HTTP e sinal nascidos das agendas ficam sem trace.

#### 5. Ids e mensagem de erro

- **Opções**: opções não registradas na fonte.
- **Escolhida**: nenhum id de workflow, execução, atividade ou negócio em atributo, evento ou status de span.

#### 6. Número do ADR

- **Opções**: opções não registradas na fonte.
- **Escolhida**: 0056.

#### 7. Código comum de tracing em Go

- **Opções**: a) primeira lib Go em `packages/`, como pede a rule `file-organization` com dois usos; b) repetir a parte comum no `activity-worker`.
- **Escolhida**: b.
- **Por quê**: a rule só descreve a promoção em pnpm e Gradle, e o amostrador e o uso diferem.

### Passo 1: `activity-worker`

#### 8. Como tirar os dados dos spans

- **Opções**: a) `SpanStarter` que envolve o span e descarta atributos, eventos e descrição do status: os dados não chegam a sair do interceptor; b) processador que limpa o span na saída: o SDK não deixa alterar o span terminado; c) só o filtro do Collector: os ids saem do processo.
- **Escolhida**: a. **Fonte**: `tracing_interceptor.go` do contrib 0.9.0 (`StartSpan` e `Finish`).

#### 9. Onde registrar o interceptor

- **Opções**: a) no cliente e no worker: o SDK já aplica o do cliente ao worker, e registrar nos dois duplica; b) só no worker: o cliente deste processo não inicia nem sinaliza workflow.
- **Escolhida**: b.

#### 10. Momento da descarga

- **Opções**: a) depois de o worker parar e antes de fechar o health, com prazo de 3 s e contexto sem o cancelamento do `SIGTERM`; b) depois do health.
- **Escolhida**: a. Falha na descarga vira aviso, e não código de saída 1.
- **Por quê**: perde traces, e não trabalho. O container tem 30 s (`infra/terraform/modules/service-ecs/main.tf`): até 20 s do worker (`workerStopTimeout`) e 3 s da descarga; o health não tem pedido longo, apesar de o teto dele (`drainTimeout`) ser de 25 s.

#### 11. `traceId` no log

- **Opções**: a) com contexto de span válido, como no BFF: a atividade sem cabeçalho ganharia um id que não existe no Tempo; b) só com o span amostrado.
- **Escolhida**: b. Entram `traceId`, `spanId`, `TraceID` e `SpanID` (os do logger do SDK) na lista de chaves seguras.

#### 12. Parâmetros de `newEngine`

- **Opções**: a) um quinto parâmetro; b) agrupar logger, métricas e traces em `engineObservers`.
- **Escolhida**: b, para não passar de quatro parâmetros.

#### 13. Cabeçalho no teste entre as linguagens

- **Opções**: a) montar com o conversor do Go: não prova o formato do outro lado; b) bytes literais (`json/plain`), que o teste Java confere.
- **Escolhida**: b.

#### 14. `go.temporal.io/api` como dependência direta

- **Opções**: a) direta, na mesma versão já indireta (1.64.4), só para o teste montar o cabeçalho; b) não testar o cabeçalho.
- **Escolhida**: a, avisada a quem orquestra.

#### 15. Versões indiretas que subiram

- **Opções**: a) aceitar o que o `go mod tidy` resolveu; b) fixar as anteriores.
- **Escolhida**: a. `grpc` 1.85.0, `golang.org/x/net` 0.63.0 e `genproto` são as mesmas do `backoffice-bff/go.mod`, que usa o mesmo `otel` 1.48.0.

### Passo 2: `run-worker`

#### 16. Spans sem dado no Java

- **Opções**: a) deixar o evento de erro para o Collector limpar, como no desenho: a mensagem e a pilha saem do processo; b) um `TracerProvider` próprio entre a ponte e o SDK, que descarta atributo, evento, link e descrição do status.
- **Escolhida**: b, igual ao Go. O link que a ponte cria só repete o pai.
- **Por quê**: o ponto de partida proíbe id em atributo, evento ou status. **Fonte**: `SpanFactory.logFail` do `temporal-opentracing` e `SpanShim` da ponte.

#### 17. Spans que o replay repetiria

- **Opções**: a) provedor que devolve, para `RUN_WORKFLOW` e `HANDLE_SIGNAL`, `HANDLE_UPDATE` e `HANDLE_QUERY`, o span de um tracer sem efeito; b) interceptor próprio no lugar do oficial.
- **Escolhida**: a. O span sem efeito passa o contexto do pai adiante.

#### 18. Propagador da ponte

- **Opções**: a) o configurado no SDK; b) `W3CTraceContextPropagator` fixo.
- **Escolhida**: b, para o cabeçalho ser o mesmo dos dois lados sem depender de configuração.

#### 19. Onde ficam o amostrador e a descarga

- **Opções**: a) na lib `packages/tracing`; b) no `run-worker`.
- **Escolhida**: b, porque só este serviço começa trace no consumo e precisa da descarga própria.

#### 20. Mecanismo da descarga

- **Opções**: a) um observador próprio que chama `forceFlush` nos beans `SpanProcessor`; b) o mesmo pelo `OpenTelemetrySdk`; c) a descarga que o Quarkus já faz no desligamento.
- **Escolhida**: c, sem código próprio. A opção a foi escrita primeiro e o `TracingTest` mostrou que ela não enviava nada, porque o processador em lote não é um bean.
- **Por quê**: o `OpenTelemetryDestroyer` do Quarkus 3.40.1 chama `forceFlush` e `shutdown`, com um quarto de `quarkus.otel.experimental.shutdown-wait-time` (2 s) em cada etapa, depois dos observadores de desligamento. Somados, 5 s do servidor, 12 s da fila, 10 s do motor e 2 s da descarga dão 29 dos 30 s do container. **Fonte**: bytecode do `OpenTelemetryDestroyer`.

#### 21. Endereço opcional no Terraform

- **Opções**: a) um mapa fixo no `main.tf`, como no `backoffice`; b) campo `optional_environment_parameters` por serviço.
- **Escolhida**: b, porque o env `services` monta o ambiente por serviço, a partir do `tfvars`.

#### 22. Como validar o Terraform

- **Opções**: a) `apply` no Floci, que a entrega não permite a este passo; b) `terraform fmt` e `validate` com `TF_DATA_DIR` fora do repositório.
- **Escolhida**: b.

#### 23. Teste do Collector fora do ar no Java

- **Opções**: a) Collector que aceita e não responde, no mesmo teste da aplicação; b) um segundo perfil com porta fechada, que sobe a aplicação outra vez.
- **Escolhida**: a. A porta fechada falha na hora e não segura o desligamento.

#### 24. Passo 3 (span de consumo na fila)

- **Opções**: a) copiar o `MessageSpan` da #124; b) esperar ele entrar na base.
- **Escolhida**: b. O amostrador já aceita o span `CONSUMER` sem pai que ele abre.

#### 25. Chamada ao `process` sem token guardado

- **Opções**: a) buscar o token antes, fora do span; b) fazer a chamada num contexto duplicado do Vert.x que leva o contexto do trace; c) aceitar a lacuna na chamada que busca token.
- **Escolhida**: b, na classe `CallerTrace`, só quando há span válido.
- **Por quê**: o teste do ponto 1 falhou: sem token guardado, o filtro OIDC retoma a cadeia em outra thread e o span do cliente saiu num trace novo, descartado pelo amostrador. O desenho já mandava corrigir no worker.

#### 26. Flags do `traceparent` nos testes

- **Opções**: a) exigir `01`; b) exigir `03`; c) no Java, conferir o trace e o span do cabeçalho e ignorar as flags.
- **Escolhida**: c (indicação de quem orquestra). O literal do teste Go passou a `03`, o que o SDK 1.62 grava; o propagador Go 1.48.0 aceita flags até `3`.
- **Por quê**: o bit de id aleatório é decisão do SDK. **Fonte**: `propagation/trace_context.go` e a falha do `WorkflowTracingReplayTest`.

#### 27. Onde estava a falha do ponto 1

- **Opções**: a) o `TraceSampling`; b) a montagem do `TracingTest`; c) a perda do contexto na chamada.
- **Escolhida**: c. O `traceparent` saiu com outro trace id, então o span do cliente era uma raiz nova, e o amostrador a descartou como deve. O teste só passava quando outro já tinha buscado o token.
- **Por quê**: que a causa seja a retomada do filtro OIDC em outra thread é leitura do desenho e do resultado, sem prova direta; a correção (`CallerTrace`) ainda não rodou.

#### 28. O que o `CallerTrace` recebe

- **Opções**: a) o `Uni` já criado; b) um `Supplier`, chamado já no contexto duplicado.
- **Escolhida**: b, para a chamada não depender de o cliente só capturar o contexto na assinatura.

#### 29. Validação

- **Opções**: a) novas rodadas na trava; b) parar de rodar e validar tudo uma vez, no fim.
- **Escolhida**: b, por definição do mantenedor de 23/12, 13:38, repassada por quem orquestra.

### Passo 3: consumo da run-inbox

#### 30. Como o span cobre uma entrega assíncrona

- **Opções**: a) esperar a entrega na thread de trabalho, dentro do `MessageSpan`, como nos consumidores em lote; b) abrir o span e fechá-lo no fim do `Uni`, o que pede uma API nova na lib `outbox`.
- **Escolhida**: a. Perde uma thread de trabalho ocupada por mensagem (até 10 por lote); ganha o mesmo ciclo dos consumidores da #124, sem mexer na lib.
- **Por quê**: o `MessageSpan` fecha o escopo e o span juntos, na mesma thread. **Fonte**: `MessageSpan.java`. O prazo por mensagem passa a valer também dentro da espera, para cancelar a entrega e fechar o span.

#### 31. De onde vem o `traceparent`

- **Opções**: a) campo novo no `InboxMessage`; b) ler do `detail` no `InboxPoller`, como o instante do fato.
- **Escolhida**: b, sem mudar o registro. O resumo de idempotência continua estável, porque o `traceparent` sai do item da outbox e se repete na republicação.
- **Fonte**: ADR 0055, gravação.

#### 32. Onde entra o `MessageSpan.none()`

- **Opções**: a) só na mensagem sem rota; b) no tratamento de toda mensagem, em volta do que não é entrega.
- **Escolhida**: b: cobre a malformada e a sem rota com uma linha. A entrega abre o próprio span, sem pai.
- **Por quê**: as agendas do processo só registram o `Schedule` na partida, e não são operação recorrente sem span. **Fonte**: `ReconcilerSchedule`.

#### 33. Teste do consumo

- **Opções**: a) `@QuarkusTest`; b) teste simples do `InboxPoller`, com o SDK registrado no `GlobalOpenTelemetry`.
- **Escolhida**: b. O salto para o `StartWorkflow` na thread de trabalho do Quarkus já é do `TracingTest`.

### Conferência no Floci (23/12/2026, das 16:15 às 16:46)

Com o código da `main` (`a02ddeb1d`), imagens `sha-c3a6acf`, pelo `smoke:activities`:

- **Trace único**: o `process run.start-requested.v1`, o início do workflow, as atividades Java e as duas do `activity-worker` (`http.request.v1` e `email.send.v1`) estão no mesmo trace, com link para o do cartão movido.
- **Descarga ao parar**: provada em três ciclos, na entrada das 17:42.
- **Token real**: o único `POST` do `run-worker` é o pedido de token ao Cognito do Floci, logo depois da partida, com resposta 200; as leituras no `process` passam com ele.
- **`promote`**: o Temporal mostra `sha-c3a6acf` como a versão corrente do `run-worker`.
- **Reinício com execução aberta**: com o `activity-worker` desligado, a execução ficou à espera e o `run-worker` foi trocado. Os spans já gravados não se repetiram no replay.
- **`StartActivity:LoadConnection` três vezes, e não uma**: a tarefa de workflow falhou antes de gravar o comando e foi refeita. A atividade rodou uma vez. O limite está no ADR 0056.

### A falha da tarefa de workflow na partida (23/12/2026, 16:46)

- **Achado**: a tarefa falhou com `PotentialDeadlockException`. A thread do workflow passou de 1 s carregando as classes do `CelExpressionEngine` na primeira execução depois da partida, com a máquina carregada. O interceptor de traces não aparece como causa.
- **Opções**: 1) carregar essas classes na partida do worker, neste PR: some com a falha; perde: muda o `run-worker` fora do escopo dos traces, com a outra frente alterando o mesmo módulo; 2) registrar e levar ao mantenedor: o Temporal refaz a tarefa e a execução termina certa.
- **Escolhida**: 2.

### Como provar a descarga ao parar os workers (23/12/2026, 17:30)

- **Questão**: na primeira medição, às 16:26, o `run-worker` recebeu o SIGTERM 2,7 s depois do último span, e o lote sai sozinho a cada 5 s. O envio podia ser o periódico, e a medição não provava a descarga.
- **Opções**: 1) ficar só com os testes de cada worker (`TestDesligamentoEnviaAoCollectorOsSpansPendentes` no `activity-worker` e `shutsDownInTimeWhileTheCollectorHoldsTheExport` no `run-worker`): nada a fazer; perde: o plano pede a prova no Floci, e o segundo mede o prazo com o Collector preso, e não a entrega; 2) parar os dois workers no instante em que o e-mail termina, em três ciclos: a chance de o lote explicar todos cai a cada ciclo; perde: cerca de dez minutos de Floci.
- **Escolhida**: 2.

Resultado, das 17:33 às 17:42, com o `smoke:activities` verde nos três:

| Ciclo | Worker            | Do último span à morte do contêiner | Spans terminados depois do SIGTERM |
| ----- | ----------------- | ----------------------------------- | ---------------------------------- |
| 1     | `activity-worker` | 0,37 s                              | 0                                  |
| 1     | `run-worker`      | 1,56 s                              | 2                                  |
| 2     | `activity-worker` | 0,23 s                              | 0                                  |
| 2     | `run-worker`      | 1,10 s                              | 3                                  |
| 3     | `activity-worker` | 0,16 s                              | 0                                  |
| 3     | `run-worker`      | 0,87 s                              | 3                                  |

Todos esses spans estão no Tempo. A chance de o lote periódico explicar os três ciclos é de cerca de 1% no `run-worker` e menor que 0,1% no `activity-worker`.
