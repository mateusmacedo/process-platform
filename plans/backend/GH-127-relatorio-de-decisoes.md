# GH-127: relatório de decisões

## Decidido pelo mantenedor

Escopo da issue #127 e do plano do tema:

- Prometheus no env `infra-local-observability`; latência, volume e erro calculados dos spans pelo Collector; o EMF não muda.
- Rótulos: serviço, rota como modelo, método e classe de status; nenhum id.
- Três painéis versionados (serviços, um serviço, pilha) e exemplos ligando o ponto ao trace.
- Fora: substituir o EMF, alarmes, metas de serviço e AWS real.

Decisões de partida, do briefing da entrega: Prometheus v3.14.0 recebendo por OTLP (provado na #117); conector `span_metrics` do Collector contrib 0.160.0, com o recorte do modelo de observabilidade que o mantenedor indicou, sem scrape dos serviços, sem `service_graph` como painel e sem regras de SLO.

## Escolhidas pelo caminho recomendado

### Onde o conector entra

- **Opções**: 1) como segundo exportador do pipeline de traces atual, depois da amostragem; 2) dividir o pipeline com `forward`: limpeza, e daí um ramo para o Tempo (com amostragem) e outro para as medidas.
- **Escolhida**: 2.
- **Por quê**: as medidas vêm de todos os pedidos e só de dados já limpos. Custo: com amostragem abaixo de 100%, um exemplo pode apontar para trace não guardado.

### Ramo das medidas

- **Opções**: 1) todos os spans; 2) só spans de servidor, com método, rota e classe de status tratados antes do conector.
- **Escolhida**: 2, com a classe derivada por comparação numérica, método fora da lista virando `_OTHER` e UUID ou segmento numérico na rota virando `{id}`.
- **Por quê**: a chamada de saída contaria o pedido duas vezes; a lista fechada do `redaction` apagaria a classe se ela nascesse antes.

### Dimensões padrão do conector

- **Opções**: 1) manter `span.name`, `span.kind`, `status.code` e `collector.instance.id`; 2) excluir os quatro.
- **Escolhida**: 2.
- **Por quê**: o aceite pede só serviço, rota, método e classe. O `collector.instance.id` é um UUID por partida e o teste o acusou como rótulo fora da lista.

### Como testar as séries

- **Opções**: 1) conferir a saída `debug` do Collector; 2) Collector e Prometheus em containers descartáveis sem rede, lendo as séries.
- **Escolhida**: 2.
- **Por quê**: os nomes finais, `job`, `instance` e os rótulos promovidos só existem dentro do Prometheus.

### Contagem exata em período curto

- **Opções**: 1) `increase()` nas tabelas; 2) `max_over_time - min_over_time` no período; 3) flag `created-timestamp-zero-ingestion`.
- **Escolhida**: 2 nas contagens; `rate()` só nos gráficos.
- **Por quê**: no teste, `increase()` devolveu 5,25 para 4 pedidos (extrapolação), com ou sem a flag; a série do contador `calls_total` já nasce com uma amostra zero, então a diferença é exata. Isso vale só para o contador: o histograma `duration_seconds_*` nasce já em 1 (ver "Percentis e a primeira amostra do histograma"). O reinício do Collector dentro do período faz contar a menos.

### Medidas do próprio Collector e estado dos componentes

- **Opções**: 1) o Prometheus coletar a 8888 do Collector; 2) o Collector enviar por OTLP e o Prometheus coletar só Tempo, Loki e ele mesmo, em portas já abertas.
- **Escolhida**: 2, com `service.instance.id` fixo. O estado do Collector é a idade do último envio; o Grafana não é coletado, porque é por ele que se olha o painel.
- **Por quê**: só a porta 9090 é nova. O id de instância padrão é um UUID.

### Entrega e tipo da tarefa do Prometheus

- **Opções**: 1) container gravador, como Tempo e Loki; 2) o shell da própria imagem grava a configuração e parte o processo, em `FARGATE`.
- **Escolhida**: 2, teto de 256 MiB e retenção de 24 h.
- **Por quê**: a imagem tem `busybox`; a prova da #117 mediu 36 MiB, e o teto segue o do Loki.

### Detecção do congelamento

- **Opções**: 1) spans recebidos pelo Collector contra chamadas contadas; 2) spans que saem do `filter/server_only`, que é a entrada do conector, contra chamadas contadas.
- **Escolhida**: 2.
- **Por quê**: os spans de saúde e de dependência entram no Collector e não são contados; a primeira forma acusaria congelamento sem haver.

### Grafana anônimo em `/metrics`

- **Opções**: 1) desligar `GF_METRICS_ENABLED` nesta entrega; 2) só registrar para o mantenedor.
- **Escolhida**: 2.
- **Por quê**: fora do escopo da issue; o Grafana não é coletado.

### Remédio do congelamento no guia

- **Opções**: 1) derrubar e subir a pilha; 2) `ecs update-service --force-new-deployment` só no Collector; 3) reiniciar o container pelo Docker.
- **Escolhida**: 2.
- **Por quê**: recria só o componente parado, sem perder traces e logs. Não foi provado no Floci: a prova é de quem aplica.

### Painéis e nomes das séries

- **Opções**: 1) confiar nos nomes da documentação; 2) o teste das medidas conferir que todo nome usado nos painéis existe no Prometheus.
- **Escolhida**: 2, menos os de falha de envio e de linhas de log, que só existem depois do evento. O ramo do Tempo no teste usa o exportador `debug`, que conta os envios; com `nop` a série de spans enviados não existia e o teste reprovou.
- **Por quê**: nome errado deixa o painel vazio sem erro.

### Como validar

- **Opções**: 1) alvos do Nx; 2) `terraform fmt`, `validate`, `test` do módulo e `validate-config.sh` pela trava.
- **Escolhida**: 2. A rodada completa reprovou só no teste das medidas; depois da correção rodou de novo apenas ele.
- **Por quê**: é o que o briefing pede, e a regra de carga proíbe repetir o que já passou. O `test-span-metrics.sh` também rodou fora da trava durante a construção.

### Onde o Prometheus grava

- **Opções**: 1) `/prometheus`, o diretório padrão da imagem; 2) `/tmp/tsdb`.
- **Escolhida**: 2.
- **Por quê**: a imagem declara `/prometheus` como volume (`docker image inspect`), e o dado sobreviveria ao container. A imagem ainda pode criar um volume vazio por container, o que não foi conferido no Floci.

### Coleta do Tempo e do Loki

- **Opções**: 1) guardar todas as séries deles; 2) descartar tudo com `metric_relabel_configs` e ficar só com o `up`.
- **Escolhida**: 2.
- **Por quê**: o painel só usa o estado; as demais séries gastariam memória sem checagem de rótulo.

### Parâmetros do conector e do Prometheus

- **Opções**: 1) os do modelo, inclusive `metrics_expiration: 5m`; 2) sem expiração, envio a cada 15 s, buckets de 5 ms a 10 s, limite de 2000 combinações e janela fora de ordem de 10 min.
- **Escolhida**: 2.
- **Por quê**: o modelo expira para não reexportar contêiner morto, e aqui a série é chaveada só pelo serviço; sem expiração as contagens não somem com o serviço ocioso.

### Exemplo no erro

- **Opções**: 1) exemplo só no p95; 2) também no gráfico de erros por classe, com o teste exigindo o exemplo do trace enviado nas duas séries 5xx.
- **Escolhida**: 2.
- **Por quê**: o aceite pede que o erro provocado leve ao trace.

### Endereço dos links entre painéis

- **Opções**: 1) derivar da variável da raiz do Grafana; 2) prefixo `/grafana` fixo nos JSON.
- **Escolhida**: 2.
- **Por quê**: o módulo já fixa esse caminho na rota do ALB e na checagem de saúde.

### Endereços de loopback nos testes

- **Opções**: 1) montar o endereço em partes; 2) escrever `http://127.0.0.1` por extenso, como os scripts da base.
- **Escolhida**: 2.
- **Por quê**: partir a cadeia só esconderia o literal do analisador.

### Percentis e a primeira amostra do histograma

- **Contexto** (medido no Floci em 23/12/2026): o percentil das tabelas perdia o primeiro pedido de cada série, que na Lambda é a partida a frio; `run` mostrava 245 ms com um pedido de 3181 ms, `backoffice-bff` 449 ms em vez de 3,1 s, e uma série de um pedido mostrava `NaN`.
- **Opções**: 1) nas tabelas, `max_over_time(B) - (B offset $__range or max_over_time(B) * 0)` no lugar do `rate()`; 2) só ligar `created-timestamp-zero-ingestion`; 3) as duas; 4) só escrever o limite no guia.
- **Escolhida**: 3.
- **Por quê**: a forma da opção 1 acertou os três casos no Prometheus vivo e não depende de opção experimental; a flag faz o histograma recebido por OTLP nascer em zero (no ensaio, `min_over_time` da contagem passou de 1 para 0 e o `rate()` de 0 para um valor), o que corrige os gráficos sem outro custo, porque as séries coletadas por scrape são descartadas. O teste das medidas reprovava antes nas três consultas de percentil (`NaN`). Com a flag ligada, a consulta antiga por `rate()` também passa nesse teste: ele guarda o resultado das tabelas, e uma verificação à parte guarda a amostra zero do histograma. A flag é experimental no Prometheus. Os dois ensaios rodaram fora da trava de validação, por serem dois containers leves.

### Provas no Floci (23/12/2026)

Antes da correção dos percentis:

- `platform`: 6 acréscimos, nenhuma mudança. `observability`: 9 criados, 6 alterados, 2 task definitions trocadas. Smoke inteiro verde.
- Smoke do BFF: a contagem do Prometheus bateu com as linhas `request_completed` por serviço, rota, método e classe; só diferem `/auth/callback` (sem trace, de propósito) e a rota inexistente (o log diz `unmatched`, a medida não tem rota).
- Erro provocado (concorrência do `run` em zero, desfeita): 2 respostas 503 em `/panel-api/v1/workspaces/{workspaceId}/runs`; o exemplo trouxe os `traceId` do log e o trace abriu no Tempo com os 2 spans.
- Rótulos: só `http_request_method`, `http_response_status_class`, `http_route`, `job`, `le` e `service_name`, sem id. Os 3 painéis abrem no navegador sem passo manual.

Depois da correção dos percentis:

- `observability`: 2 task definitions trocadas (Grafana e Prometheus) e os 2 serviços atualizados. Smoke inteiro verde.
- Sobre os mesmos pedidos da primeira prova, a tabela mostra p95 de 4,75 s no `run` e de 3,1 s no `backoffice-bff`; antes, 245 ms e 449 ms. O log do pedido mais lento do `run` diz 3181 ms, dentro da faixa do histograma que vai de 2,5 s a 5 s.
- Em repouso, os cinco contêineres da pilha usam 318 MiB (`docker stats`), para um teto somado de 1.792 MiB.
- O Prometheus cria um volume Docker anônimo em `/prometheus`, e o Floci o remove quando troca o contêiner: as medidas não sobrevivem à troca.
- O reinício que o guia ensina (`ecs update-service --force-new-deployment` no `otel-collector`) troca o contêiner em menos de 45 s, e o smoke passa em seguida.
