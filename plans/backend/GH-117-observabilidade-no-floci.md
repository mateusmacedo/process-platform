# GH-117. Provar o OpenTelemetry e a pilha Grafana no Floci

Estado: prova concluída; o tema segue nas issues da tabela | Issue: [#117](https://github.com/mateusmacedo/process-platform/issues/117) (transversal, milestone `Observabilidade`) | Relatório: [GH-117-relatorio-de-decisoes.md](./GH-117-relatorio-de-decisoes.md)

## Objetivo

Saber, com números, se o OpenTelemetry e a pilha que o mantenedor já usa (Collector, Tempo, Loki, Prometheus e Grafana) funcionam no Floci ao lado dos serviços. Nada é adotado aqui: a prova só mede, e o resultado confirma ou muda as decisões do tema.

Este plano também guarda a divisão do tema em issues pequenas.

## Estado atual (com evidência)

Conferido na `main` em `f837cd908`, em 22/12/2026:

- **Rastreamento**: não existe. O OpenTelemetry aparece só como dependência transitiva nos lockfiles. O gatilho da visão de arquitetura ("quando o primeiro serviço chamar outro", `docs/architecture/overview.md:207`) já disparou.
- **Métricas**: 13 medidas EMF (`packages/outbox`, `MetricLines.java`, e os `metrics.go` do BFF e do `activity-worker`). O Floci não as extrai: o namespace `ProcessPlatform` volta vazio no `list-metrics`, e elas ficam só no log.
- **Logs**: JSON no stdout, lidos no CloudWatch Logs do Floci. As falhas de correlação são da [#118](https://github.com/mateusmacedo/process-platform/issues/118).
- **Mensagens e Temporal**: a outbox leva `correlationId`, e nenhum dos dois leva contexto de trace.
- **Regras em vigor**: o [ADR 0011](../../docs/adr/0011-estrutura-profissional-do-terraform.md) e o `infra/terraform/AGENTS.md` adiam a observabilidade até haver serviço em produção; a P31 da entrega 08 escolheu EMF no lugar de OpenTelemetry para as métricas ([relatório](./08-relatorio-de-decisoes.md)).

## O tema em issues

Cada issue tem worktree, plano, relatório e PR próprios, e termina utilizável sozinha. As de 3 a 9 foram abertas em 23/12/2026, depois que a prova passou.

| Ordem | Issue                                                               | Trabalho                                                            | Pontos | Depende de |
| ----- | ------------------------------------------------------------------- | ------------------------------------------------------------------- | ------ | ---------- |
| 1     | [#117](https://github.com/mateusmacedo/process-platform/issues/117) | Provas no Floci                                                     | 5      | -          |
| 2     | [#118](https://github.com/mateusmacedo/process-platform/issues/118) | Correlação dos logs entre BFF, APIs e consumidores                  | 5      | -          |
| 3     | [#121](https://github.com/mateusmacedo/process-platform/issues/121) | Pilha local: Collector, Tempo e Grafana, com ADR novo               | 8      | 1          |
| 4     | [#122](https://github.com/mateusmacedo/process-platform/issues/122) | Traces HTTP no BFF e no `run`                                       | 5      | 3          |
| 5     | [#123](https://github.com/mateusmacedo/process-platform/issues/123) | Traces HTTP em `access`, `board`, `integration`, `process` e `task` | 5      | 4          |
| 6     | [#124](https://github.com/mateusmacedo/process-platform/issues/124) | Mensagens: contexto de trace na outbox e nos consumidores           | 8      | 4          |
| 7     | [#125](https://github.com/mateusmacedo/process-platform/issues/125) | Temporal: `run-worker` e `activity-worker`                          | 5      | 6          |
| 8     | [#126](https://github.com/mateusmacedo/process-platform/issues/126) | Logs no Loki, com navegação entre log e trace                       | 5      | 3          |
| 9     | [#127](https://github.com/mateusmacedo/process-platform/issues/127) | Prometheus, métricas calculadas dos spans e painéis                 | 5      | 4          |

## Alternativas comparadas

Versões, licenças e atividade conferidas nos repositórios em 22/12/2026; todos tiveram commit na véspera ou no dia. O tamanho é o da imagem comprimida para amd64, nas versões que os projetos de referência fixam.

**Instrumentação**

- **Java, extensão `quarkus-opentelemetry`** (recomendada): Apache-2.0, na versão do BOM do repositório. Traces estáveis; métricas e logs são prévia técnica e ficam desligados. O agente `-javaagent` não serve ao executável nativo.
- **Go, SDK oficial** (recomendado): `opentelemetry-go` 1.48.0, de 03/12/2026, Apache-2.0, com o `otelhttp` do `contrib`.
- **Temporal**: módulos oficiais do SDK Java e do SDK Go, cada um com o próprio ciclo de versão; a troca de contexto entre as duas linguagens precisa de prova.

**Destino e visualização**

| Opção                                   | Licença                    | Versão           | Imagem          | Ganha                                                                            | Perde                                                                     |
| --------------------------------------- | -------------------------- | ---------------- | --------------- | -------------------------------------------------------------------------------- | ------------------------------------------------------------------------- |
| Collector + Tempo + Grafana (escolhida) | Apache-2.0 e AGPL-3.0      | 0.167, 3.1, 13.4 | 111, 39, 474 MB | A pilha que o mantenedor já opera; cresce com Loki (48 MB) e Prometheus (109 MB) | AGPL a aceitar; três a cinco processos                                    |
| Jaeger v2                               | Apache-2.0                 | 2.23.0           | 54 MB           | Um processo só, com filtro e amostragem                                          | Só traces; fora do modelo dos outros projetos                             |
| Aspire Dashboard                        | MIT                        | 17.0.2           | não medida      | Os três sinais numa tela                                                         | Voltado a desenvolvimento; guarda em memória                              |
| `grafana/otel-lgtm`                     | Apache-2.0 (embute AGPL)   | 0.44.0           | 926 MB          | Tudo numa imagem                                                                 | Não dá para subir por partes nem limitar cada componente                  |
| VictoriaMetrics, Logs e Traces          | Apache-2.0                 | Traces 0.13.0    | não medida      | Leves                                                                            | Três servidores, e o de traces ainda não chegou à 1.0                     |
| SigNoz                                  | mista, com parte comercial | 0.157.0          | não medida      | Produto completo                                                                 | Licença mista e ClickHouse como dependência                               |
| OpenObserve                             | AGPL-3.0                   | 1.3.0-rc3        | não medida      | Um processo para os três sinais                                                  | A mesma ressalva de licença, sem a familiaridade                          |
| X-Ray do Floci                          | -                          | -                | -               | Nada a subir                                                                     | O Floci guarda segmentos, mas a Lambda e o API Gateway não geram os deles |

**Convivência com EMF e CloudWatch**: o EMF fica como fonte das medidas de negócio. Migrar exigiria escrever nos dois lados, comparar medida a medida e só então desligar; não entra neste tema.

## Como a prova é feita

Projeto descartável fora do repositório, como nas provas 00.8e a 00.8g1 da [fundação](./00-fundacao.md), com Terraform e state próprios e nomes que não colidem com os do ambiente. Tudo sobe no Floci (rule `floci-only`).

1. **Rede**, primeiro, porque muda todo o resto. Uma Lambda mínima envia OTLP a um Collector em tarefa ECS. Caminhos a testar, nesta ordem: `http://floci:<porta>`, o endereço da tarefa descoberto na implantação e o listener HTTPS do ALB. Se nenhum servir, só o que roda em container fica observado, e a divisão do tema muda.
2. **Envio.** O `quarkus.otel.simple` não espera o envio terminar; medir com e sem descarga forçada no fim da invocação, em Quarkus (JVM e nativo) e em Go. Conferir se a extensão da Lambda gera o span do servidor HTTP. O Floci não reproduz o congelamento da Lambda como a AWS: esse limite fica escrito.
3. **Configuração.** Collector, Tempo, Loki e Grafana em tarefa ECS, com processo sem root. As imagens do Tempo e do Loki não têm shell: testar imagem derivada, volume e, no Collector, configuração por variável. Grafana por uma rota do listener HTTPS que já existe, com senha no Secrets Manager e sem acesso anônimo.
4. **Recursos.** Memória de cada componente parado e com a carga de uma jornada de quadro, e memória e partida a frio da Lambda de 256 MB com e sem OpenTelemetry.

## Resultado das provas

Medido no Floci 2.6.0 em 22/12/2026, com recursos criados por chamadas `aws` (o Terraform deles não foi provado) e com o Collector 0.160.0, o Tempo 3.0.0, o Loki 3.7.7, o Prometheus 3.14.0 e o Grafana 13.2.1.

**1. Rede: passou, pelo Cloud Map.** Uma Lambda sem `VpcConfig`, como as dos serviços, enviou OTLP a um Collector em tarefa ECS:

| Caminho                                                          | Resultado                                                        |
| ---------------------------------------------------------------- | ---------------------------------------------------------------- |
| Nome no Cloud Map, `<nome>.local.process-platform.internal:4318` | 200 em 2 ms; depois de trocar a tarefa, o nome segue para a nova |
| ALB com listener HTTP próprio                                    | 200 em 2 a 3 ms; exige um listener novo                          |
| Listener 443 que já existe                                       | 200 em 4 ms, só com a CA do ACM e `ServerName=localhost`         |
| Endereço que o ECS informa                                       | tempo esgotado: é o da VPC, que essa Lambda não alcança          |

**2. Configuração: passou, com limites.** Todos rodam sem root. O Collector lê a configuração de uma variável; o Tempo e o Loki, sem shell, de um volume preenchido por outro container ou de uma imagem derivada; o Grafana lê a senha do Secrets Manager e responde 401 ao anônimo. O volume nomeado do ECS é ignorado, só com um aviso no log do Floci: os dados somem quando a tarefa reinicia. O EFS do Floci os mantém.

**3. Recursos: passou.** Memória em MiB, parado e no máximo com 5000 spans em 60 s, sem nenhuma falha de envio:

| Componente | Só traces | Com Loki  | Com Loki e Prometheus |
| ---------- | --------- | --------- | --------------------- |
| Collector  | 33 / 40   | 33 / 39   | 34 / 39               |
| Tempo      | 35 / 68   | 107 / 150 | 89 / 121              |
| Grafana    | 444 / 444 | 438 / 438 | 297 / 297             |
| Loki       | -         | 44 / 46   | 55 / 58               |
| Prometheus | -         | -         | 36 / 32               |
| Total      | 512 / 552 | 622 / 673 | 511 / 547             |

O Grafana chega a 87% do teto de 512 MB nos primeiros minutos e depois cai para cerca de 300 MB. O teto declarado na tarefa vira limite real do container.

**4. Log no Loki pelo CloudWatch: passou, com perda conhecida.** O atraso fica entre 7 e 9 s. As 30 linhas reais de uma Lambda chegaram, e o link do log abriu o trace no Grafana. O componente consulta janelas sem sobreposição: evento com hora 20 s no passado se perdeu nas 6 tentativas, e com 1 a 2 s de atraso se perderam 5 de 19. No Floci a hora do evento e a da gravação são a mesma; na AWS não são, e lá a perda é esperada (inferência, sem teste).

O Floci guarda cerca de 20 mil eventos de log somando todos os grupos (contados 19.898 em 22/12/2026, às 23:09). Nessa hora, 17.608 eram do próprio Collector em modo de depuração, e os grupos das APIs, com linhas de 20 minutos antes, estavam vazios. O Collector da pilha não pode logar em depuração, e o Loki passa a ser o lugar onde o log local dura.

**5. Instrumentação em Quarkus e em Go: passou, com envio em lote.** A extensão do Quarkus e o `otelhttp` geram na Lambda o span do servidor e o da chamada a outro serviço, com o contexto repassado e o `traceId` no log. O que muda é a entrega:

| Modo de envio                         | Chega antes da resposta            | Chega depois           | p50 a mais por pedido | Collector fora do ar       |
| ------------------------------------- | ---------------------------------- | ---------------------- | --------------------- | -------------------------- |
| Lote, Quarkus e Go                    | quase nenhum                       | 200 de 200, em até 5 s | cerca de 1 ms         | sem efeito                 |
| `quarkus.otel.simple`                 | 62 de 100                          | 100 de 100             | 2 a 3 ms              | sem efeito                 |
| Descarga no fim da invocação, Quarkus | 100 de 100, com um handler próprio | -                      | 8 a 9 ms              | não medido; espera até 2 s |
| Descarga por pedido, Go               | 100 de 100                         | -                      | 2 ms                  | 2 s em cada pedido         |
| `WithSyncer`, Go                      | 100 de 100                         | -                      | 3 a 4 ms              | 10 s em cada pedido        |

- **Partida a frio** do Quarkus: de 4,5 s para 4,7 a 5,1 s, com as faixas se sobrepondo. O pacote passa de 19,0 para 30,5 MB. Em Go, a diferença fica dentro do ruído.
- **Dado sensível**: corpo, token, cookie e cabeçalho próprio não aparecem. A query (`url.query`), o caminho com os ids (`url.path`) e a URL inteira da chamada (`url.full`) aparecem crus, em Quarkus e em Go.
- **Contexto de fora**: o `traceparent` recebido vira pai por padrão, nas duas linguagens.
- **`tracestate`**: com 100 mil caracteres ou 10 mil entradas, nada caiu e a memória não passou de 109 MiB. Um propagador próprio o descarta antes de chegar ao span.
- **Mensagem**: o span do consumidor, com link em vez de pai, aparece no Tempo, e o Grafana abre o trace de origem pelo link. O evento do SQS foi entregue direto à função, sem fila de verdade.

**Não demonstrável aqui**: o DNS do Cloud Map e o congelamento da Lambda na AWS real. O Floci não congela a função depois da resposta, e por isso o lote chega inteiro. **Não testado**: o executável nativo, o desligamento do container Go e o consumo de SQS, DynamoDB Streams e EventBridge de verdade. O retorno dos serviços depois de reiniciar o Floci não foi testado, porque o ambiente é compartilhado.

## O que a prova muda no tema

O caminho está provado, e as partes 3 a 9 seguem na ordem planejada, com estes ajustes:

1. **Envio em lote**, em Quarkus e em Go, com descarga só no desligamento do container. É o modo que não atrasa o pedido nem depende do Collector, e no Floci entrega tudo. Na AWS real a função congela, e a descarga por invocação, provada aqui com um handler próprio, volta à mesa junto com o resto do gatilho.
2. **Lista de atributos permitidos no Collector.** É um ponto só para todas as linguagens: o que não está na lista não chega ao Tempo. A parte 3 nasce com ela e com um teste que envia marcas falsas.
3. **Borda.** O BFF não aceita o `traceparent` do navegador como pai. As APIs aceitam o de outro serviço da plataforma, sem `tracestate`.
4. **Pilha desligada por padrão.** Ela ocupa cerca de 550 MB, e as validações do repositório precisam de 3,5 GB livres. Fica num env próprio, que sobe e desce sozinho; sem ela, os serviços funcionam igual.
5. **Depois de implantar, esquentar as funções** antes de medir ou demonstrar: a extensão soma até 0,6 s à partida a frio, que sob carga já passa do limite de 10 s do BFF ([#118](https://github.com/mateusmacedo/process-platform/issues/118)).

## O que já se sabe das referências

- **Java e pilha local**: o `marketplace-nx` traz o contexto de trace gravado na outbox, a mesma chave no span e no log, a recusa de negócio que não vira erro, o SDK desligado por padrão, os testes com spans em memória, as configurações da pilha e um script que as valida sem subir nada.
- **Go**: o `dmpf` (MIT), na tag `v1.0.0-rc.9`, traz o filtro de privacidade, o registro de erro sem mensagem e o desligamento com prazo. Copiar um recorte com os testes, sem importar o módulo, que sobe a versão mínima do Go e troca o gRPC por uma versão `-dev`.
- **Sem referência**: Lambda, EventBridge, DynamoDB Streams, Temporal, EMF e Next.js.
- **Fica fora**: o Alloy, que exige o socket do Docker (os logs já chegam ao CloudWatch do Floci); a leitura de `/q/metrics`, porque uma Lambda não se raspa; e identificador ou papel de pessoa em span.

## Decisões do tema

Em 22/12/2026, às 20:13, o mantenedor mandou seguir pelos caminhos recomendados até todas as issues entrarem na `main`. As recomendações abaixo passam a valer, e o resultado da prova pode mudá-las, com registro no relatório.

Antes da pilha local (3):

1. **Liberar a pilha local agora**, por ADR novo que ajusta o ADR 0011, a visão de arquitetura e o `AGENTS.md` do Terraform. Recomendado: sim, só a local; alarmes, retenção e AWS real seguem no gatilho.
2. **AGPL-3.0 de Grafana, Tempo e Loki.** A [pesquisa](./pesquisa-open-source.md) elimina "AGPL com reexposição". Recomendado: aceitar como ferramenta interna, com imagens sem modificação, sem painel embutido no backoffice e sem acesso de cliente.
3. **Manter o EMF (P31).** Recomendado: sim; OpenTelemetry só em traces e logs, e Prometheus só com latência e erro calculados dos spans. O EMF continua visível só no log.

Antes dos traces HTTP (4):

4. **Dependências**: `quarkus-opentelemetry`, na versão do BOM, e o SDK Go oficial. A `opentelemetry-api` 1.62.0, que o Quarkus 3.40 fixa, tem a falha média GHSA-ccrj-gw8r-854m, corrigida na 1.67.0. Recomendado: aprovar só com a mitigação testada.
5. **Id de negócio em span.** As referências divergem: o `marketplace-nx` grava, o `dmpf` proíbe. Recomendado: não gravar; a busca parte do log e segue pelo id do trace.

Antes das mensagens (6):

6. **Pai ou link no salto assíncrono.** O `marketplace-nx` continua o mesmo trace; o `dmpf` abre outro, ligado por link. Recomendado: link, porque as cadeias aqui são longas; perde-se o trace único por operação.
7. **`traceparent` opcional no envelope ([ADR 0032](../../docs/adr/0032-outbox-eventos-e-idempotencia.md)).** Recomendado: sim, menos no `integration.webhook-event.v1`, que vai para terceiros.

Antes dos logs no Loki (8):

8. **Caminho do log.** O Collector ler o CloudWatch do Floci (sem mudar os serviços; o componente é alpha) ou cada serviço enviar por OTLP (muda o contrato de log). Recomendado: o primeiro, se a prova passar.

## Limites do tema

- **Privacidade**: span só com atributos de uma lista permitida e a rota como modelo; nada de corpo, token, URL completa, id de negócio ou de pessoa.
- **Fronteira**: o contexto vindo de fora não vira pai, e nada sai para webhooks nem para o conector HTTP do `activity-worker`. Só `tracecontext`, sem `baggage`.
- **Ruído**: saúde, consultas do tempo real e varreduras por minuto ficam sem trace.
- **Fora**: instrumentação do navegador, AWS real, alarmes e retenção. O Grafana é ferramenta de operação da infraestrutura, sem página no painel.

## Validação

- Cada prova no relatório como passou, falhou ou não demonstrável, com o comando e os números.
- No fim, nenhum container, tarefa, imagem ou recurso da prova no Floci, conferido por listagem, e o repositório só com o plano, o relatório, o índice e a lista de milestones da rule `github-tracking`.
- `pnpm format:check` e `node tools/ai/check-instructions.mjs`.

## Riscos e como voltar atrás

- **Memória**: é o que mais pode mudar o plano. As validações do repositório precisam de 3,5 GB livres; a pilha da prova sobe por partes e sai do ar se atrapalhar.
- **Trabalho em paralelo**: a entrega 12 (#112 a #116) usa o mesmo Floci. Avisar antes de subir e de derrubar, e usar a trava comum de validação.
- **Voltar atrás**: destruir o Terraform da prova; nada do repositório depende dele.
