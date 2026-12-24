# ADR 0051 - Pilha local de observabilidade

- **Status**: Aceito
- **Data**: 2026-12-23

## Contexto

O repositório não tinha onde guardar nem ver um trace: o [ADR 0011](./0011-estrutura-profissional-do-terraform.md) adia alarmes e observabilidade até haver serviço em produção. Instrumentar os serviços exige um destino no ambiente local, e a prova no Floci 2.6.0 mostrou que Collector, Tempo e Grafana rodam sem root, recebem traces de uma Lambda pelo nome do Cloud Map e ocupam cerca de 550 MiB.

## Decisão

- **Só a pilha local** é liberada: env `infra/terraform/envs/local/observability` (`infra-local-observability`, L4), módulo `observability-stack`. Alarmes, retenção longa e AWS real seguem no gatilho do ADR 0011. Das métricas, só as derivadas dos spans entram (latência, volume e erro por rota); o EMF continua sendo a fonte das medidas de negócio.
- **Fora do provisionamento padrão**: sobe por `apply` e desce por `destroy`, depois do `platform`. Nenhum serviço depende dela para subir; o endereço publicado em `observability/otlp/endpoint` é opcional para quem o lê.
- **Um serviço ECS por componente** (OpenTelemetry Collector contrib, Tempo, Loki, Prometheus e Grafana), com as imagens oficiais sem modificação, fixadas por tag e digest e espelhadas no ECR do Floci, e um nome no Cloud Map para cada um. A configuração chega por variável de ambiente; como as imagens do Tempo e do Loki não têm shell, um container com a imagem do Grafana grava o arquivo num volume efêmero.
- **Logs**: os serviços não mudam. O Collector lê os grupos de log do CloudWatch (receiver `aws_cloudwatch`) e envia ao Loki por OTLP. Os grupos são escolhidos por uma lista de prefixos, um receiver para cada um, e nunca os da própria pilha. A role do Collector só lista grupos e lê os dos prefixos.
- **Rótulos**: só serviço (tirado do nome do grupo) e nível. `requestId` e `traceId` ficam no corpo e são buscados por filtro de linha.
- **Navegação**: o datasource do Loki liga o `traceId` da linha ao trace no Tempo, o do Tempo leva o trace às linhas, e um dashboard provisionado traz as buscas por `requestId` e de erros de um serviço.
- **Medidas por rota**: o conector `span_metrics` conta os spans de servidor depois da limpeza e antes da amostragem, e o Collector envia ao Prometheus por OTLP, com exemplos que levam ao trace. Rótulos: só serviço, rota como modelo, método de uma lista fechada e classe de status. As medidas do próprio Collector vão pelo mesmo caminho; o Prometheus coleta o Tempo, o Loki e a si mesmo.
- **Painéis**: serviços, um serviço em detalhe, a pilha e a execução (as medidas de negócio do `run-worker`, contadas das linhas de medida no Loki), em JSON no módulo, provisionados na partida do Grafana.
- **Dados efêmeros**: traces, logs e medidas somem com a tarefa do componente; o Loki e o Prometheus apagam o que tem mais de 24 h.
- **Privacidade no Collector**, um ponto só para todas as linguagens: lista fechada de atributos de recurso, escopo, span e evento (`redaction`); mensagem de status e `trace_state` apagados; evento que não é `exception` renomeado; nome do span HTTP refeito com método e rota. Um erro nessa limpeza recusa o lote. No log, o corpo é texto livre: o Collector apaga `Bearer`, JWT, claims do validador de token, cookies e os valores das chaves de credencial, de `code` e de `state`, antes de enviar ao Loki.
- **Ruído**: saúde e a leitura de mudanças que o BFF repete no tempo real ([ADR 0045](./0045-tempo-real-do-painel-por-sse-no-bff.md)) são descartadas; a amostragem é por variável, com 100% por padrão.
- **Acesso**: o Grafana fica em `/grafana` no listener HTTPS do ALB que já existe, sem acesso anônimo nem cadastro, com a senha do admin no Secrets Manager.

## Consequências

- A pilha consome memória só quando alguém a sobe: tetos de 256 MiB (Collector), 512 MiB (Tempo), 256 MiB (Loki), 256 MiB (Prometheus) e 512 MiB (Grafana).
- **As medidas não substituem o log**: as contagens recomeçam quando o Collector reinicia, e com amostragem abaixo de 100% um exemplo pode apontar para um trace que não foi guardado.
- **O conector pode parar de agregar sem erro no log** (visto em outro ambiente, na mesma ferramenta): o painel da pilha compara os pedidos que entram nele com os contados, e o remédio é recriar a tarefa do Collector.
- **A limpeza do log é por padrão de texto**: credencial num formato que nenhuma expressão reconhece passa. Formato novo entra na lista e no teste.
- **A leitura do CloudWatch perde evento atrasado**: o receiver consulta janelas que não se sobrepõem, e o evento gravado depois da consulta, com horário de dentro da janela já lida, não é buscado ([guia](../guides/observabilidade-local.md)).
- Atributo novo num span só chega ao Tempo depois de entrar na lista do Collector.
- **Os atributos de link de span passam sem filtro**: o `redaction` não os trata e o OTTL não alcança links. A instrumentação não pode criar link com atributo.
- Entre os containers, o OTLP e as consultas do Grafana vão em HTTP, sem TLS, na rede interna do Floci; quem entra de fora passa pelo ALB em HTTPS. TLS interno se decide com o ambiente AWS.
- O nome de um span que não é HTTP só perde a query, os UUIDs e os segmentos numéricos; outro formato de id no nome passaria.
- O endereço pelo Cloud Map foi provado no Floci; numa conta real uma Lambda precisaria de `VpcConfig` para resolver o nome (não testado).

## Alternativas descartadas

- **Jaeger, Aspire Dashboard ou outra ferramenta só de traces**: fora do modelo de logs e métricas que o tema prevê.
- **Imagem derivada do Tempo ou do Loki com a configuração**: modifica a imagem oficial.
- **Os serviços enviarem o log por OTLP**: muda o contrato de log de cada serviço.
- **`traceId` ou `requestId` como rótulo do Loki**: cria um fluxo por pedido.
- **Medidas coletadas de cada serviço**: muda os serviços, e os que rodam na Lambda não são coletáveis.
- **Volume EFS para os traces**: persiste, mas o dado local não precisa sobreviver.
- **Listener próprio para o Grafana**: o listener HTTPS existente já atende por caminho.
