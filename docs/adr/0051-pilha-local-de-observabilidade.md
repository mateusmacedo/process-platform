# ADR 0051 - Pilha local de observabilidade

- **Status**: Aceito
- **Data**: 2026-12-23

## Contexto

O repositório não tinha onde guardar nem ver um trace: o [ADR 0011](./0011-estrutura-profissional-do-terraform.md) adia alarmes e observabilidade até haver serviço em produção. Instrumentar os serviços exige um destino no ambiente local, e a prova no Floci 2.6.0 mostrou que Collector, Tempo e Grafana rodam sem root, recebem traces de uma Lambda pelo nome do Cloud Map e ocupam cerca de 550 MiB.

## Decisão

- **Só a pilha local** é liberada: env `infra/terraform/envs/local/observability` (`infra-local-observability`, L4), módulo `observability-stack`. Alarmes, retenção longa e AWS real seguem no gatilho do ADR 0011. Loki e Prometheus ficam fora desta decisão.
- **Fora do provisionamento padrão**: sobe por `apply` e desce por `destroy`, depois do `platform`. Nenhum serviço depende dela para subir; o endereço publicado em `observability/otlp/endpoint` é opcional para quem o lê.
- **Um serviço ECS por componente** (OpenTelemetry Collector contrib, Tempo e Grafana), com as imagens oficiais sem modificação, fixadas por tag e digest e espelhadas no ECR do Floci, e um nome no Cloud Map para cada um. A configuração chega por variável de ambiente; como a imagem do Tempo não tem shell, um container com a imagem do Grafana grava o arquivo num volume efêmero.
- **Dados efêmeros**: os traces somem com a tarefa do Tempo.
- **Privacidade no Collector**, um ponto só para todas as linguagens: lista fechada de atributos de recurso, escopo, span e evento (`redaction`); mensagem de status e `trace_state` apagados; evento que não é `exception` renomeado; nome do span HTTP refeito com método e rota. Um erro nessa limpeza recusa o lote.
- **Ruído**: saúde e a leitura de mudanças que o BFF repete no tempo real ([ADR 0045](./0045-tempo-real-do-painel-por-sse-no-bff.md)) são descartadas; a amostragem é por variável, com 100% por padrão.
- **Acesso**: o Grafana fica em `/grafana` no listener HTTPS do ALB que já existe, sem acesso anônimo nem cadastro, com a senha do admin no Secrets Manager.

## Consequências

- A pilha consome memória só quando alguém a sobe: tetos de 256 MiB (Collector), 512 MiB (Tempo) e 512 MiB (Grafana).
- Atributo novo num span só chega ao Tempo depois de entrar na lista do Collector.
- **Os atributos de link de span passam sem filtro**: o `redaction` não os trata e o OTTL não alcança links. A instrumentação não pode criar link com atributo.
- Entre os containers, o OTLP e as consultas do Grafana vão em HTTP, sem TLS, na rede interna do Floci; quem entra de fora passa pelo ALB em HTTPS. TLS interno se decide com o ambiente AWS.
- O nome de um span que não é HTTP só perde a query, os UUIDs e os segmentos numéricos; outro formato de id no nome passaria.
- O endereço pelo Cloud Map foi provado no Floci; numa conta real uma Lambda precisaria de `VpcConfig` para resolver o nome (não testado).

## Alternativas descartadas

- **Jaeger, Aspire Dashboard ou outra ferramenta só de traces**: fora do modelo de logs e métricas que o tema prevê.
- **Imagem derivada do Tempo com a configuração**: modifica a imagem oficial.
- **Volume EFS para os traces**: persiste, mas o dado local não precisa sobreviver.
- **Listener próprio para o Grafana**: o listener HTTPS existente já atende por caminho.
