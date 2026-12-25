# ADR 0051 - Pilha local de observabilidade

- **Status**: Aceito
- **Data**: 2026-12-23

## Contexto

O repositório não tinha onde guardar nem ver um trace: o [ADR 0011](./0011-estrutura-profissional-do-terraform.md) adia alarmes e observabilidade até haver serviço em produção. Instrumentar os serviços exige um destino no ambiente local, e a prova no Floci 2.6.0 mostrou que Collector, Tempo e Grafana rodam sem root, recebem traces de uma Lambda pelo nome do Cloud Map e ocupam cerca de 550 MiB.

## Decisão

- **Só a pilha local** é liberada: env `infra/terraform/envs/local/observability` (`infra-local-observability`, L4), módulo `observability-stack`. As regras de alerta do Grafana local e a retenção de dias também são decisão deste ADR, e valem só aqui. Os alarmes da CloudWatch, a retenção longa e a AWS real continuam no gatilho do ADR 0011. No Prometheus, só as métricas derivadas dos spans entram (latência, volume e erro por rota); o EMF continua sendo a fonte das medidas de negócio, lido do log.
- **Fora do provisionamento padrão**: sobe por `apply` e desce por `destroy`, depois do `platform`. Nenhum serviço depende dela para subir; o endereço publicado em `observability/otlp/endpoint` é opcional para quem o lê.
- **Um serviço ECS por componente** (OpenTelemetry Collector contrib, Tempo, Loki, Prometheus e Grafana), com as imagens oficiais sem modificação, fixadas por tag e digest e espelhadas no ECR do Floci, e um nome no Cloud Map para cada um. A configuração chega por variável de ambiente; como as imagens do Tempo e do Loki não têm shell, um container com a imagem do Grafana grava o arquivo num volume efêmero.
- **Logs**: os serviços não mudam. O Collector lê os grupos de log do CloudWatch (receiver `aws_cloudwatch`) e envia ao Loki por OTLP. Os grupos são escolhidos por uma lista de prefixos, um receiver para cada um, e nunca os da própria pilha. A role do Collector só lista grupos e lê os dos prefixos.
- **Rótulos**: só serviço (tirado do nome do grupo) e nível. `requestId` e `traceId` ficam no corpo e são buscados por filtro de linha.
- **Navegação**: o datasource do Loki liga o `traceId` da linha ao trace no Tempo, o do Tempo leva o trace às linhas, e um dashboard provisionado traz as buscas por `requestId` e de erros de um serviço.
- **Medidas por rota**: o conector `span_metrics` conta os spans de servidor depois da limpeza e antes da amostragem, e o Collector envia ao Prometheus por OTLP, com exemplos que levam ao trace. Rótulos: só serviço, rota como modelo, método de uma lista fechada e classe de status. As medidas do próprio Collector vão pelo mesmo caminho; o Prometheus coleta o Tempo, o Loki e a si mesmo.
- **Painéis**: serviços, um serviço em detalhe, a pilha, os logs e um por domínio para as medidas de negócio, contadas das linhas de medida no Loki (execução, quadro, tarefas, integrações, autorização, tempo real e BFF, e mensagens), em JSON no módulo, provisionados na partida do Grafana.
- **Alertas**: regras do Grafana, provisionadas por arquivo e sem destino externo, para mensagem em fila de falha, outbox parada e incidente aberto. As duas últimas leem o Loki; a profundidade da fila vem do CloudWatch do Floci, pelo datasource embutido do Grafana, uma regra por fila. A falta de dado não é alerta, porque a pilha sobe sem depender dos serviços.
- **Dados pelo prazo de retenção**: o Tempo, o Loki e o Prometheus guardam os dados em EFS, um access point por componente, com o dono da imagem dele. Eles sobrevivem à tarefa recriada e saem pelo prazo da variável `data_retention_days`, 7 dias por padrão, para uma execução longa caber na pilha. Depois de um `destroy`, a pilha começa vazia.
- **Guarda de disco para os três**: os dados dos serviços só entram na pilha pelo Collector. Um vigia na tarefa dele a para quando o disco da máquina chega a 93% e só a deixa partir abaixo disso; a consulta e a limpeza pelo prazo continuam. O Loki mantém o limite próprio, no mesmo valor. O que o Prometheus coleta sozinho (as medidas dele e se o Tempo e o Loki respondem) continua, e ele apaga os blocos mais velhos se passar de 1 GB.
- **Privacidade no Collector**, um ponto só para todas as linguagens: lista fechada de atributos de recurso, escopo, span e evento (`redaction`); mensagem de status e `trace_state` apagados; evento que não é `exception` renomeado; nome do span HTTP refeito com método e rota, menos o do SDK da AWS, que fica com o nome da operação. Um erro nessa limpeza recusa o lote. No log, o corpo é texto livre: o Collector apaga `Bearer`, JWT, claims do validador de token, cookies e os valores das chaves de credencial, de `code` e de `state`, antes de enviar ao Loki.
- **Ruído**: saúde e a leitura de mudanças que o BFF repete no tempo real ([ADR 0045](./0045-tempo-real-do-painel-por-sse-no-bff.md)) são descartadas; a amostragem é por variável, com 100% por padrão.
- **Acesso**: o Grafana fica em `/grafana` no listener HTTPS do ALB que já existe, sem acesso anônimo nem cadastro, com a senha do admin no Secrets Manager.

## Consequências

- A pilha consome memória só quando alguém a sobe: tetos de 256 MiB (Collector), 512 MiB (Tempo), 256 MiB (Loki), 256 MiB (Prometheus) e 512 MiB (Grafana).
- **O Floci não apaga o volume Docker com o EFS**: cada `destroy` deixa três volumes sem uso. O [guia](../guides/observabilidade-local.md#volumes-que-o-destroy-deixa) mostra como listá-los, e nenhum script da pilha os remove. O `infra-local:reset`, que recria o Floci inteiro, apaga todos os volumes dele, também os que estão em uso.
- **Trocar a tarefa no ar põe duas no mesmo volume**: o Floci parte a nova antes de parar a velha, mesmo com o mínimo em 0% e o máximo em 100% ([README do Terraform](../../infra/terraform/README.md)). O Prometheus trava o diretório de dados, e o segundo não parte; o Tempo e o Loki não foram provados assim. Mudar a definição de um dos três (o prazo, a memória ou a imagem) pede parar as tarefas antes ([guia](../guides/observabilidade-local.md#mudar-o-prazo-com-a-pilha-no-ar)). A tarefa que cai é recriada sem esse risco, porque o processo antigo já saiu.
- **O Tempo e o Loki não têm teto em bytes**: só o prazo e a guarda de disco os seguram. Uma carga de teste longa pode levar o disco ao limite, e então a pilha inteira para de receber.
- **EFS serve ao Floci, e não a uma conta real**: nele o volume é Docker, no disco da máquina. O Prometheus não aceita EFS nem outro NFS, e a tarefa precisaria de um mount target por subnet. O armazenamento na AWS se decide com o ambiente AWS.
- **O alerta de incidente é do momento, e não do estado**: ele dispara quando um incidente abre e volta ao normal em 15 minutos, mesmo com o incidente aberto. Quem lista os abertos é a tela de intervenções.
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
- **Volume nomeado do ECS**: o Floci o ignora, e o dado some com a tarefa.
- **S3 do Floci para os traces e os logs**: o `destroy` apagaria os dados, mas não foi provado, põe carga no container do Floci e não serve ao Prometheus.
- **Guarda de disco em cada componente**: só o Loki tem uma, e parar o Tempo ou o Prometheus tiraria também a consulta.
- **Listener próprio para o Grafana**: o listener HTTPS existente já atende por caminho.
