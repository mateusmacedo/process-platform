# infra/terraform

[![Quality gate](https://sonarcloud.io/api/project_badges/measure?project=mateusmacedo_process-platform&metric=alert_status)](https://sonarcloud.io/summary/overall?id=mateusmacedo_process-platform) [Métricas desta pasta no SonarQube Cloud](https://sonarcloud.io/code?id=mateusmacedo_process-platform&selected=mateusmacedo_process-platform%3Ainfra%2Fterraform)

Terraform do Process Platform. Hoje existe só o ambiente local, no [Floci](../local/README.md): a decisão e os gatilhos para crescer estão no [ADR 0011](../../docs/adr/0011-estrutura-profissional-do-terraform.md); o dono de cada recurso, no [ADR 0004](../../docs/adr/0004-serverless-e-terraform.md); as camadas, no [ADR 0009](../../docs/adr/0009-camadas-e-ordem-de-implantacao.md).

```text
infra/terraform/
  modules/                   network, ecr, alb, cognito, dynamodb-table, s3-bucket, service-route, service-ec2, service-ecs, service-eks, ssm-contract
  envs/local/platform/       L1 (infra-local-platform): rede, ECR, ALB, Cognito, cluster ECS e EKS opcional; publica o contrato no SSM
  envs/local/data/           L2 (infra-local-data): tabelas dos serviços (hoje, as do access, do board e do process), o bucket dos anexos do board e o dos rascunhos do process; publica o contrato no SSM
  envs/local/services/       L4 (infra-local-services): serviços de container em EC2, ECS ou EKS; lê a plataforma só pelo SSM
  scripts/cognito-smoke.sh   L1: smoke do Cognito (cadastro, confirmação, login, grupos, JWKS, renovação, revogação)
  scripts/cognito-code-login.sh  login de uma pessoa pelo fluxo de código com PKCE, usado pelos smokes
  scripts/alb-smoke.sh       L6: smoke dos serviços pelo ALB do Floci
```

Requisitos: Terraform 1.11 ou mais novo, tflint com o plugin aws (`tflint --init --config .tflint.hcl`, na raiz) e Docker.

## Comandos

Sempre pelo Nx, na raiz:

| Para                                                     | Comando                                                         |
| -------------------------------------------------------- | --------------------------------------------------------------- |
| Subir tudo: Floci, plataforma, imagens, serviços e smoke | `pnpm nx run infra-local:local:provision`                       |
| Destruir serviços e plataforma                           | `pnpm nx run infra-local:local:destroy`                         |
| Planejar ou aplicar uma camada                           | `pnpm nx run infra-local-platform:plan` (ou `apply`, `destroy`) |
| Gates do que mudou                                       | `pnpm nx affected -t fmt validate lint test`                    |
| Conferir o Cognito                                       | `pnpm nx run infra-local-platform:smoke`                        |
| Conferir o ALB                                           | `pnpm nx run infra-local-services:smoke`                        |
| Ligar o EKS (estágio 3; o k3s consome perto de 500 MB)   | `TF_VAR_enable_eks=true pnpm nx run infra-local-platform:apply` |

- `fmt`, `validate`, `lint` e `test` usam o cache do Nx; as entradas são os `.tf` do env e dos módulos que ele chama, o lock, a versão do Terraform e, no `lint`, o `.tflint.hcl` e a versão do tflint. `init`, `plan`, `apply`, `destroy` e `smoke` não usam cache.
- O `test` roda o `terraform test` (provider simulado, sem Floci) nos módulos que o env chama: `network`, `ecr`, `alb`, `ssm-contract` e `cognito` no `platform`; `dynamodb-table`, `ssm-contract` e `s3-bucket` no `data`; `service-route`, `service-ec2`, `service-ecs` e `service-eks` no `services`. Cada módulo tem o próprio `.terraform.lock.hcl` versionado, porque o `init` do teste usa `-lockfile=readonly` (o mesmo `TF_CLI_ARGS_init` do CI) e o Renovate atualiza os locks dos módulos e dos envs juntos. Módulo novo com teste entra na lista do `test` e nas entradas `terraformModuleTests` do `project.json` do env que o chama.
- Todo target roda o Terraform com `TF_DATA_DIR=tmp/terraform/<projeto>`, para não haver `.terraform/` no repositório; o `test` usa `<projeto>-<módulo>`. Com `-chdir`, o `TF_DATA_DIR` relativo vale a partir da pasta do módulo, e não da do env. À mão, exporte o mesmo valor (por exemplo `TF_DATA_DIR=$PWD/tmp/terraform/infra-local-platform`). O `.terraform.lock.hcl` fica na pasta do env.
- Hoje o env `services` não tem serviço (`services = {}` no `services.auto.tfvars` e `container_services = []` no `platform`). O serviço que for para container entra nos dois registros e no `dependsOn` do `apply` do `services` (`docker:push-floci` do projeto), para o `apply` publicar a imagem antes. A tag sai de `tools/container/image-tag.sh`, a mesma regra do push.
- O state é um `terraform.tfstate` em cada env, ignorado pelo git. O `infra-local:reset` apaga o emulador, mas não o state: depois dele, mande os `terraform.tfstate*` dos dois envs para a lixeira antes do próximo `local:provision`.
- O provider usa as credenciais `test`/`test` e só aceita endpoint em loopback: estes envs não alcançam uma conta real.

## Estágios e blue/green

O estágio de cada serviço fica em [`envs/local/services/services.auto.tfvars`](./envs/local/services/services.auto.tfvars), que também é o registro das faixas de prioridade do ALB e das NodePorts. Cada serviço é roteado por host (`<serviço>.playground.local`, qualquer path) e por path (`/<serviço>` e `/<serviço>/*`), no listener HTTP, publicado no host em `http://localhost:8088`. Uma migração é uma sequência de applies:

| Passo | `stages`                 | Efeito                                                                |
| ----- | ------------------------ | --------------------------------------------------------------------- |
| 1     | `{ ec2 = 100, ecs = 0 }` | Sobe o ECS fora do roteamento; dá para checar a saúde do target group |
| 2     | `{ ec2 = 50, ecs = 50 }` | Divide o tráfego                                                      |
| 3     | `{ ec2 = 0, ecs = 100 }` | Tira a EC2 da regra                                                   |
| 4     | `{ ecs = 100 }`          | Destrói a EC2                                                         |

Peso 0 tira o target group da regra, e só o passo seguinte o destrói; num apply só, o Terraform tentaria apagar o target group antes de atualizar a regra.

## Validação dos estágios

A PoC no Floci 2.4.0 (2026-11-14), ainda não refeita na 2.6.0, passou pelos três estágios com `example-go` e `example-quarkus`, os serviços de exemplo do template, removidos depois. Ela rodou com dois contornos que a 2.6.0 dispensa (a regra recriada quando um estágio saía dela e o alvo `ip` no EKS; veja a tabela abaixo):

| Estágio         | Requisição                                                   | Resultado                            | Apply               |
| --------------- | ------------------------------------------------------------ | ------------------------------------ | ------------------- |
| 1: EC2          | `Host: example-go.playground.local` `/health`; `/example-go` | 204 (o health do serviço é 204); 200 | 39 s                |
| 2: EC2 para ECS | 200 requisições em `/example-go` com 50/50                   | 200 ok; 41% EC2, 59% ECS             | 17 a 18 s por passo |
| Java no ECS     | `/health`; `/example-quarkus`                                | 200; 200                             | 21 s                |
| 3: ECS para EKS | 200 requisições com 50/50                                    | 200 ok; 45% ECS, 55% EKS             | 25 a 49 s por passo |
| 3: 100% EKS     | `/health`; `/example-go`                                     | 204; 200                             | 33 s                |

Memória: a instância EC2 (t3.micro) usou cerca de 93 MiB, a task do `example-go` 12 MiB, a do Quarkus 114 MiB e o k3s cerca de 490 MiB.

## O que o Floci suporta

Cada linha diz em que versão do Floci foi conferida por último. Na 2.6.0, a versão fixada, as linhas dos contornos foram reconferidas com sondas isoladas (AWS CLI e Terraform), e a do e-mail do Cognito pelo smoke da plataforma; as demais seguem como conferidas na 2.4.0.

| Recurso                                                                            | Suportado?      | Conferido                      | Observação                                                                                                                                                                                                            |
| ---------------------------------------------------------------------------------- | --------------- | ------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| VPC, subnets, IGW, rotas, SGs                                                      | Sim             | 2.4.0                          | Cada VPC vira uma rede Docker. SGs não filtram tráfego entre containers.                                                                                                                                              |
| Regra de SG que referencia outro SG                                                | Sim, com desvio | 2.6.0                          | Sem a conta no provider (`skip_requesting_account_id`), a referência volta como `000000000000/sg-...` e o plan nunca converge. Contorno: `sg_reference_account_id` do módulo `network` grava nesse formato.           |
| ECR (repositório, lifecycle, IMMUTABLE)                                            | Sim             | 2.4.0                          | `registry:2` atrás de `*.dkr.ecr.us-east-1.localhost:4566`, sem autenticação.                                                                                                                                         |
| ALB, listener com resposta fixa, regras por host e path                            | Sim             | 2.4.0                          | O listener abre dentro do container do Floci; do host, só com a porta publicada no compose.                                                                                                                           |
| ACM (certificado importado) e listener HTTPS                                       | Sim             | 2.4.0                          | TLS 1.3 real com o certificado importado; HTTP na porta do HTTPS é recusado.                                                                                                                                          |
| Redirecionamento HTTP para HTTPS (301)                                             | Sim, com desvio | 2.4.0                          | O `Location` duplica a barra do path (`https://localhost:443//<serviço>`) e leva a porta interna (443), não a publicada no host.                                                                                      |
| Access logs do ALB no S3                                                           | Parcial         | 2.4.0                          | O atributo e o bucket são aceitos, mas o Floci não entrega os arquivos de log.                                                                                                                                        |
| Bucket S3 versionado, cifrado, com bloqueio público, política e registro de acesso | Sim, com lacuna | 2.6.0                          | Aceita as configurações do módulo `s3-bucket`; grava, lê e apaga objetos, com versão e marcador de exclusão. A política que só aceita HTTPS não é aplicada: o serviço e o AWS CLI falam com o Floci por HTTP.         |
| Regra com target groups ponderados                                                 | Sim             | 2.4.0                          | A divisão segue os pesos (medida acima).                                                                                                                                                                              |
| Tirar um target group de uma regra                                                 | Sim             | 2.6.0                          | `ModifyRule` libera o target group retirado, e o `DeleteTargetGroup` seguinte funciona: a regra muda no lugar e o estágio é destruído no apply seguinte.                                                              |
| Launch template e ASG com target group                                             | Sim             | 2.4.0                          | O ASG cria a instância e registra no target group.                                                                                                                                                                    |
| EC2 rodando a imagem OCI                                                           | Sim, com ajuste | 2.4.0                          | A instância é um container privilegiado; o Docker aninhado precisa de `tmpfs` em `/var/lib/docker` e do alias `floci` para o ECR.                                                                                     |
| IAM (roles, instance profile, políticas)                                           | Sim             | 2.4.0                          | Aceita, mas não aplica as políticas.                                                                                                                                                                                  |
| ECS Fargate com ALB                                                                | Sim             | 2.4.0                          | Task é um container real; o Floci registra o IP do container no target group. `awslogs` chega ao CloudWatch Logs.                                                                                                     |
| EKS                                                                                | Sim             | 2.6.0 (o mirror do ECR: 2.4.0) | k3s real; pull do ECR do Floci pelo mirror automático.                                                                                                                                                                |
| Token do EKS com `test`/`test`                                                     | Não             | 2.6.0                          | O webhook recusa as credenciais públicas (401); a chave de um usuário IAM do Floci com access entry funciona. Contorno: usuário IAM local com a chave no Secrets Manager (`envs/local/platform/eks.tf`).              |
| Alvo `instance` apontando para o nó k3s                                            | Sim             | 2.6.0                          | O health check passa e o ALB entrega o tráfego na NodePort do nó.                                                                                                                                                     |
| Cognito: pool, app client com segredo, grupos                                      | Sim             | 2.4.0                          | Política de senha, cadastro, confirmação, login, grupos no token, JWKS (RS256), `/oauth2/token`, revogação e usuário desativado funcionam.                                                                            |
| Cognito: login por código com PKCE                                                 | Sim, com lacuna | 2.4.0                          | Página de entrar, código de uso único, `userInfo`, renovação, `/oauth2/revoke` e o sair funcionam. Não há página de criar conta nem de recuperar senha, e a descoberta não publica os endereços de sair e de revogar. |
| Cognito: e-mail com o código                                                       | Sim             | 2.6.0                          | O código não sai do Floci: fica na caixa local do SES, em `GET /_aws/ses`. O emissor dos tokens é `http://localhost:4566/<id do pool>`.                                                                               |
| Cognito: `SECRET_HASH` obrigatório                                                 | Não             | 2.4.0                          | O Floci aceita chamadas sem o `SECRET_HASH` de um client com segredo; a AWS recusa. O servidor que chama manda sempre.                                                                                                |
| Cognito: `prevent_user_existence_errors`                                           | Não             | 2.4.0                          | O Floci responde `UserNotFoundException` no login e no esqueci a senha. O servidor que chama mostra a mesma mensagem para os dois casos.                                                                              |
