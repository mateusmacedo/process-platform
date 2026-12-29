# ADR 0011: Terraform enxuto e evolutivo

- **Status**: Aceito
- **Data**: 2026-11-14

## Contexto

A PoC do modelo evolutivo ([ADR 0008](./0008-adapters-de-runtime.md)) provou no Floci os três estágios no mesmo ALB (EC2, ECS e EKS), o blue/green por pesos na regra do ALB e o Quarkus no ECS. Depois dela, a estrutura cresceu para 34 módulos, uma camada de `stacks`, os ambientes `dev`, `homolog`, `prod` e `org` e as camadas `bootstrap`, `data` e `edge`, sem conta AWS, sem dado real e sem usuário externo.

Nada disso era exercitado: código que não roda contra nada apodrece. O custo era de leitura, de manutenção e de máquina (as pastas `.terraform/` espalhadas levaram o `terraform-ls` do editor a 3,7 GB). A base é jovem e cresce por incrementos: o nível certo é profissional, não enterprise.

## Decisão

**O que existe** é só o ambiente local, no Floci:

- 20 módulos: `network`, `ecr`, `alb`, `cognito`, `dynamodb-table`, `s3-bucket`, `sqs-queue`, `event-bus`, `rds-postgres`, `service-route`, `service-ec2`, `service-ecs`, `service-eks`, `temporal-server`, `dev-server-ecs` (só do ambiente local, [ADR 0050](./0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)), `panel-release` (a versão do painel no ar), `observability-stack` ([ADR 0051](./0051-pilha-local-de-observabilidade.md)), `edge-distribution` (a borda do painel), `private-http-api` (a entrada privada de um serviço de container, [ADR 0066](./0066-access-no-ecs.md)) e `ssm-contract`. A rede é a que a PoC validou (subnets públicas, sem NAT); o ALB tem listener HTTPS e access logs ([ADR 0014](./0014-meta-de-seguranca-a-antecipa-https-e-logs-do-alb.md)), e o Cognito veio com a identidade ([ADR 0021](./0021-identidade-com-cognito-e-servico-access.md)).
- 8 envs que chamam os módulos direto: `envs/local/platform` (L1, `infra-local-platform`), `envs/local/data` (L2, `infra-local-data`, com as tabelas dos serviços, os buckets do `board` e do `process`, o barramento de domínio, as filas de entrada e o banco do Temporal), `envs/local/temporal` (L4, `infra-local-temporal`, o servidor do Temporal, [ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)), `envs/local/access` (L4, `infra-local-access`, o `access` em container e a API privada dele, aplicado antes do `process` e do `services`, [ADR 0066](./0066-access-no-ecs.md)), `envs/local/services` (L4, `infra-local-services`, aplicado depois do `temporal`) e `envs/local/backoffice` (L4, `infra-local-backoffice`, o BFF em modo HTTP e o painel em desenvolvimento, aplicado depois dos deploys das APIs, [ADR 0050](./0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)). Os outros dois são opcionais e ficam fora do `local:provision`: `envs/local/observability` (L4, [ADR 0051](./0051-pilha-local-de-observabilidade.md)) e `envs/local/edge` (L5, [ADR 0009](./0009-camadas-e-ordem-de-implantacao.md)). O `services` lê a plataforma só pelo SSM canônico ([ADR 0004](./0004-serverless-e-terraform.md)).
- Backend local: o state é um arquivo ao lado do env, e o Floci é descartável.
- `project.json` explícito, com `fmt`, `validate`, `lint` (tflint) e `test` (`terraform test`) em cache e `plan`, `apply` e `destroy` sem cache. Todo comando roda com `TF_DATA_DIR=tmp/terraform/<projeto>`, fora da árvore versionada.
- O `infra-local:local:provision` encadeia Floci, plataforma (com o smoke do Cognito), dados, serviços e o smoke do ALB. O push das imagens entra pelo `dependsOn` do `apply` dos serviços quando um serviço for para container; hoje nenhum vai.

**Por que não há** `stacks`, ambientes nem organização:

- **`stacks`**: com um env por camada, a camada intermediária não tem a quem servir; o env chama o módulo, e a duplicação só aparece com o segundo ambiente.
- **`dev`, `homolog` e `prod`**: não existe conta AWS. Uma casca sem conta não é validada por nada, e o state remoto não tem onde morar.
- **Organização** (Organizations, SCPs, Identity Center, log archive, segurança centralizada): há zero contas para governar.

**Gatilhos de evolução**: cada passo entra quando o gatilho acontece, nunca antes.

| Gatilho               | Passo                                                   |
| --------------------- | ------------------------------------------------------- |
| Existir uma conta AWS | `envs/dev` e bootstrap do state (S3 com `use_lockfile`) |
| 2 ou mais ambientes   | `stacks` ou plugin Nx de inferência                     |
| Dado real             | Backup na camada L2                                     |
| Usuários externos     | WAF e domínio próprio                                   |
| Mais de uma conta     | Organizations e SCPs                                    |
| Serviço em produção   | Alarmes e observabilidade                               |

A borda local do painel (CloudFront no Floci, sem WAF nem domínio próprio) foi antecipada por decisão do mantenedor em 2026-12-28, depois de provada ([ADR 0009](./0009-camadas-e-ordem-de-implantacao.md)): ela é opcional e exercita, antes de haver conta AWS, o caminho que o painel terá em produção.

A pilha local de observabilidade (Collector, Tempo e Grafana no Floci) é a exceção ao último gatilho ([ADR 0051](./0051-pilha-local-de-observabilidade.md)): os alertas dela ficam no Grafana local, sem avisar ninguém, e os dados, em EFS do Floci por alguns dias. Os alarmes da CloudWatch, a retenção longa e a AWS real continuam nele.

O material enterprise removido (módulos, stacks, ambientes, políticas do checkov, plugin Nx e runbook de bootstrap de conta) não foi mantido no repositório: ao implementar um gatilho, refaça-o a partir da tabela acima, com a conta e os ambientes reais em mãos.

Alternativas descartadas:

- **Manter a estrutura completa sem aplicar**: o custo de manutenção continua, e nada prova que ela funciona.
- **Plugin Nx que infere os projetos**: para 3 projetos, `project.json` explícito é mais simples de ler e de depurar. Volta com o gatilho de 2 ou mais ambientes.

## Consequências

- **Ganhos**: 16 módulos e 5 envs que sobem de ponta a ponta no Floci com um comando; o que existe é exercitado a cada `local:provision`; quem chega lê o Terraform inteiro em minutos.
- **Custos e riscos**: o primeiro ambiente na AWS exige escrever o bootstrap do state, o env e o que a configuração local não cobre (subnets privadas e NAT, certificado do ACM com validação por DNS, deletion protection ligada). No Floci, IAM não é aplicado e security groups não filtram tráfego, então uma permissão ou regra faltando só aparece na AWS.
- **Gatilho de revisão**: qualquer linha da tabela de gatilhos.
