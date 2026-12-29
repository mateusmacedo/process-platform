# GH-303: levantamento do `access` no ECS

Fatos conferidos em 29/12/2026, com a fonte de cada um. "Lido" é leitura de código ou de documentação; nada aqui foi medido no Floci ainda.

## A entrada privada

| Fato                                                                                                                                                                                        | Fonte                                                                                |
| ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------ |
| O HTTP API chega a um listener de ALB ou NLB, ou a um serviço do Cloud Map, por VPC Link                                                                                                    | AWS, `http-api-develop-integrations-private.html`                                    |
| Por Cloud Map, o ECS precisa registrar com `SRV` ou usar o Service Connect; o módulo `service-ecs` registra com `A`                                                                         | mesma página, "Note"; `modules/service-ecs/main.tf`, `aws_service_discovery_service` |
| Na AWS, com `HealthCheckCustomConfig`, a task entra no Cloud Map como `UNHEALTHY` até o health check do container responder                                                                 | AWS, `service-discovery.html`, "Service discovery considerations"                    |
| No Floci 2.7.0, a task é registrada ao iniciar, e a instância já nasce `HEALTHY`: o health check não segura a entrada                                                                       | `EcsService.java:1854-1855`, `cloudmap/model/Instance.java:20`                       |
| No Floci, a espera antes de parar a task só existe com target group; sem ele, a task sai do Cloud Map e para em seguida                                                                     | `EcsService.java:2406-2415`                                                          |
| No Floci, o ALB só manda pedido a alvo saudável, enquanto houver um; o alvo novo espera o primeiro health check                                                                             | `docs/services/elb.md:245-250`                                                       |
| No Floci, o caminho pelo listener é chamado em `http://127.0.0.1:<porta>` e troca o `Host` pelo DNS do balanceador: um listener HTTPS não seria alcançado, e uma regra por host não casaria | `ApiGatewayExecuteController.java:3305-3318`                                         |
| O ALB da plataforma é público (`internal = false`)                                                                                                                                          | `modules/alb/main.tf:17`                                                             |
| O repositório já tem um listener com protocolo por variável, em HTTP só como contorno do Floci                                                                                              | `envs/local/edge/load-balancer.tf`, `aws_lb_listener.origin`                         |

A queda de pedidos na parada e o listener HTTPS inalcançável são leitura de código: a prova no Floci é a primeira parte do plano.

## A escala automática

- O Floci executa a escala do ECS (`ecs:service:DesiredCount`) a partir de alarmes, mas não gera CPU nem memória do ECS: a métrica tem de ser publicada à mão (`docs/services/applicationautoscaling.md:161-163`). A prova local mostra a ligação, e não o sinal real.
- `ignore_changes` não aceita condição, e o painel alterna a quantidade entre 2 e 0 pelo mesmo módulo (`envs/local/backoffice/panel.tf:67`).

## O endereço no SSM

`access/api/base-url` e `access/api/id` nascem no `serverless.yml` do `access` e são gravados no deploy de quem os lê: os `serverless.yml` do BFF, `board`, `process`, `run`, `task` e `integration`, o `run-worker` (`services.auto.tfvars:60`) e o ambiente `backoffice` (`main.tf:39`). Voltar só pelo SSM custa um novo deploy de cada um.

## A observabilidade

- O Collector lê os grupos de log por prefixo declarado (`modules/observability-stack/variables.tf:124-130`): `/ecs/access` precisa entrar na lista.
- O painel `grafana-dashboard-access.json` lê `service_name="access"`, e as medidas de negócio saem em EMF no stdout (`application.properties`, categoria `dev.processplatform.metrics`).

## Rotas

Cada rota é declarada no `serverless.yml`, e só as declaradas chegam ao serviço: `/me`, `/people`, `/permissions`, `/platform-admins` e `/workspaces`, com os caminhos abaixo delas. O `/health` do container não pode ficar exposto pela API nova.
