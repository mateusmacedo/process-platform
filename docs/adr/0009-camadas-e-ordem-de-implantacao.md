# ADR 0009: Camadas, fronteiras e ordem de implantação

- **Status**: Aceito. A regra entre serviços foi substituída em parte pelo [ADR 0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md): um serviço pode consultar outro, e operações entre eles passam só por mensagem.
- **Data**: 2026-11-14

## Contexto

A infraestrutura é dividida entre Terraform e Serverless Framework ([ADR 0004](./0004-serverless-e-terraform.md)) e o backend pode rodar em Lambda ou em container ([ADR 0008](./0008-adapters-de-runtime.md)). Sem camadas explícitas, a ordem de criação fica implícita, as dependências viram ciclos (o CloudFront precisa da URL da API, que precisa do domínio...) e um deploy de serviço pode acabar mexendo na plataforma.

Precisamos de camadas com dono, escopo e proibições claros, de uma regra de precedência e de uma ordem de implantação que seja a mesma do `local` (Floci) à produção.

## Decisão

### Camadas

| Camada             | Dono                                                                                               | Escopo                                                                                                                                                                  | Proibido                                                                      |
| ------------------ | -------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------- |
| **L0 bootstrap**   | Terraform `envs/<stage>/bootstrap`                                                                 | Bucket e KMS do state, role OIDC do GitHub, budgets. Roda uma vez por ambiente com credencial privilegiada.                                                             | Qualquer recurso de aplicação.                                                |
| **L1 platform**    | Terraform                                                                                          | VPC, subnets, SG base, VPC endpoints, KMS, Cognito, ACM, zona Route 53, ECR (um repositório por serviço de container), clusters ECS e EKS, ALB com listener padrão 404. | Recursos de serviço específico.                                               |
| **L2 data**        | Terraform                                                                                          | Tudo que é stateful ou compartilhado: DynamoDB, RDS, buckets, SQS, SNS, EventBridge, com `prevent_destroy`.                                                             | Compute e lógica.                                                             |
| **L3 artefatos**   | Build do Nx                                                                                        | Zip da Lambda e imagem OCI com a tag `sha-<commit>`, enviada ao ECR.                                                                                                    | Criar infraestrutura.                                                         |
| **L4 serviços**    | Serverless (Lambdas) ou Terraform `services` (EC2, ECS, EKS) e `temporal` (o servidor do Temporal) | Função, rotas, gatilhos, role do serviço, target group com a regra no ALB, e o serviço em si.                                                                           | Criar recurso de L1 ou L2; depender de outro serviço de L4 (exceções abaixo). |
| **L5 edge**        | Terraform                                                                                          | CloudFront, domínios, mapeamentos de API, WAF.                                                                                                                          | Recursos de serviço.                                                          |
| **L6 verificação** | Nx e CI                                                                                            | Smoke tests e `contract:check`.                                                                                                                                         | -                                                                             |

O **frontend Next** é um serviço de L4 (Lambda `webApps` ou container). O CloudFront fica em L5, e os assets estáticos ficam em um bucket de L2. No ambiente local, o painel em desenvolvimento (`next dev`) é uma tarefa ECS do Terraform `backoffice` (L4), com o repositório do host montado: um modo de desenvolvimento, e não um artefato de L3. O listener HTTPS do ALB na 3000, a origem do painel, é de L1, e a regra dele é do `backoffice` ([ADR 0050](./0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)).

**A borda no ambiente local** (acrescentada em 2026-12-28). O env `edge` (L5, `infra-local-edge`) põe uma distribuição do CloudFront na frente do painel compilado. Ele é opcional e o último a ser aplicado: lê tudo pelo SSM, não altera nenhuma outra camada, e o `destroy` dele devolve o endereço direto. Os arquivos de `/_next/static/*` e de `public` saem de um bucket de L2, com cache longo nos que têm hash no nome; as telas, `/auth/*`, `/access/*` e `/panel-api/*` vão ao balanceador, sempre sem cache. O balanceador só atende quem traz o cabeçalho que a distribuição põe, num listener que só ela usa, e o endereço direto responde 403. O nome público (`backoffice/edge/domain-name`) é de L1. O segredo do cabeçalho se troca sem recusar pedido: o listener aceita dois valores durante a troca (`origin_verify_versions`).

Na AWS, a borda só será a única entrada se o BFF em Lambda também não responder pelo endereço do API Gateway, que hoje atende quem tem sessão sem passar por ela. Isso se resolve quando o primeiro ambiente da AWS existir. No mesmo momento se confere o que o Floci não prova: a recusa da leitura direta do bucket (aqui só a política é testada), o cache na borda e a entrega global, o HTTPS até a origem, a compressão dos arquivos do bucket e a gravação do registro de acesso da distribuição.

**Exceção: o BFF** (acrescentada em 2026-11-29). Um BFF chama, em tempo de execução, as APIs de domínio do frontend que ele serve, com o `Bearer` da pessoa logada ([ADR 0021](./0021-identidade-com-cognito-e-servico-access.md), rule `services-bff`). O endereço da API chega pelo SSM, publicado pelo `serverless.yml` dela ([ADR 0004](./0004-serverless-e-terraform.md)), e por isso a API é implantada antes do BFF; o BFF em modo HTTP do ambiente local (Terraform `backoffice`, L4) lê o endereço de cada API do mesmo jeito e é aplicado depois dos deploys ([ADR 0050](./0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)). As APIs de domínio continuam sem chamar umas às outras: o que duas compartilham mora em L2.

**Ordem dentro de L4: o `access`** (acrescentada em 2026-12-29). O `access` roda em container, num env Terraform próprio (`infra-local-access`), aplicado depois do `data` e antes do `process`, que o consulta, e do `services`, cujo `run-worker` consulta os dois. O endereço dele no SSM é publicado por esse env, com o serviço já estável ([ADR 0066](./0066-access-no-ecs.md)).

**Exceção: endereço opcional** (acrescentada em 2026-12-23). Um serviço de L4 pode ler o endereço do Collector (`observability/otlp/endpoint`), publicado pelo env Terraform `observability`, também de L4 ([ADR 0051](./0051-pilha-local-de-observabilidade.md) e [ADR 0052](./0052-traces-http-com-opentelemetry-nos-servicos.md)). A leitura tem valor padrão vazio: nada falha sem a pilha, e o serviço só deixa de gerar trace.

**Exceção: leitura pelo CloudFront** (acrescentada em 2026-12-28). A leitura do bucket dos estáticos pela distribuição só existe em resource policy, porque quem lê é o serviço da AWS, sem role. A política libera `s3:GetObject` para `cloudfront.amazonaws.com`, com a condição de a distribuição ser da conta, e assim L2 não precisa conhecer L5.

### Precedência

```text
 ordem de implantação                       a dependência aponta para trás

 L0 bootstrap                               L6 verifica L5, L4...
   v                                        L5 edge     usa o que L4 publicou
 L1 platform                                L4 serviço  usa L1, L2 e L3
   v                                        L3 artefato usa o ECR de L1
 L2 data                                    L2 data     usa L1
   v                                        L1 platform usa L0
 L3 artefatos
   v                                        Toda referência passa pelo SSM
 L4 serviços (em paralelo entre si)         canônico, nunca pelo state.
   v
 L5 edge
   v
 L6 verificação
```

- A dependência só aponta **para baixo**, isto é, para as camadas de número menor (L5 usa L4, nunca o contrário), sempre pelo SSM canônico, sem `terraform_remote_state`, nem entre camadas do próprio Terraform.
- **Serviços não dependem de serviços.** O que é compartilhado mora em L2. Revisto no [ADR 0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md): consulta de leitura entre serviços é permitida, e operação, só por mensagem.

### Ciclos e como evitá-los

| Ciclo                                            | Como se evita                                                                                |
| ------------------------------------------------ | -------------------------------------------------------------------------------------------- |
| CloudFront precisa da URL da API                 | A API publica a URL no SSM e o edge (L5) roda **depois** dos serviços.                       |
| CORS precisa do domínio do CloudFront            | O CORS usa o **domínio customizado**, conhecido em L1, nunca o domínio gerado do CloudFront. |
| Permissão em recurso compartilhado de L2         | A permissão fica na **role do serviço** (identity-based), e não em resource policy de L2.    |
| O bucket dos estáticos precisa da distribuição   | A política de L2 libera o CloudFront da **própria conta**, e não uma distribuição pelo ARN.  |
| Prioridade de regra no ALB colide entre serviços | Cada serviço tem uma **faixa reservada** de prioridades, em um registro versionado.          |
| ECS e EKS precisam da imagem construída em L3    | Recebem o tag como variável: `image_tag=sha-<commit>`.                                       |

### Fases

| Camada | Quando roda                                     | Ordem de criação | Ordem de destruição |
| ------ | ----------------------------------------------- | ---------------- | ------------------- |
| L0     | Uma vez, manual                                 | 1ª               | Nunca               |
| L1     | Mudança de plataforma, rara                     | 2ª               | Penúltima           |
| L2     | Rara                                            | 3ª               | Manual e protegida  |
| L3     | Todo commit                                     | 4ª               | Não se aplica       |
| L4     | Todo release, por serviço                       | 5ª               | 2ª (depois do edge) |
| L5     | Mudança de domínio ou rota, e após o 1º serviço | 6ª               | 1ª                  |

### Promoção

- `local` (Floci) para `dev`: **automático** no merge na `main`.
- `dev` para `homolog`: por **tag de release candidate**.
- `homolog` para `prod`: por **tag de release**, com **aprovação** no environment do GitHub.
- O artefato promovido é o **mesmo** (a imagem com a tag `sha-<commit>`, ou o zip). Por ambiente rodam só o `plan` e o `apply`.
- No Floci a ordem é a mesma, com o target `local:provision`. Hoje ele encadeia `infra-local:up`, L1 (`infra-local-platform`, com o smoke do Cognito), L2 (`infra-local-data`), L4 (`infra-local-temporal`, o servidor do Temporal, e depois `infra-local-services`, os workers que dependem dele, a exceção do [ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)) e L6 (smoke do ALB). O `infra-local-backoffice` (L4) fica fora do `local:provision`, porque lê o endereço das APIs que o Serverless publica: roda depois dos deploys, com o próprio smoke. L3, o push das imagens dos workers e o espelho das imagens do Temporal, roda antes do `local:provision`, fora dele ([guia de ordem de implantação](../guides/ordem-de-implantacao.md)), e L5 entra quando existir.
- **Gate entre fases**: cada fase checa os parâmetros SSM de que precisa e falha cedo, listando o que falta.

### Nx

- Projetos `infra-<stage>-{bootstrap,platform,data,temporal,services,edge}`, com `plan` e `apply` **sem cache**, e o `infra-local-backoffice`, só do ambiente local.
- As `implicitDependencies` (L2 para L1, L4 para L2, o `services` para o `temporal`, o `backoffice` para o `platform`, L5 para L4) servem **só** para o grafo e o `affected`.
- O `nx deploy` local **nunca** aplica infraestrutura como dependência.
- A ordem de `apply` fica **explícita** no workflow de CI e no `local:provision`.

## Consequências

- **Ganhos**: a ordem de criação e de destruição é uma tabela, e não conhecimento tácito; dependência só para camadas de número menor impede ciclos; o `local` ensaia a mesma ordem da produção.
- **Hoje**: **parcialmente implementado.** Existe o Terraform local ([ADR 0011](./0011-estrutura-profissional-do-terraform.md)): `infra-local-platform` (L1), `infra-local-data` (L2, com as tabelas do `access` e do `board` e o bucket dos anexos do `board`), `infra-local-services` (L4) e `infra-local-backoffice` (L4, o BFF em modo HTTP e o painel em desenvolvimento), o `local:provision` e o gate do contrato SSM no plan do `services` e do `backoffice`. Continuam alvo: L0 e L5, os projetos `infra-<stage>-*` dos stages de nuvem e o `contract:check`. O bucket de uploads e a fila `sample-events` seguem no seed do `infra/local`.
- **Custos**: o registro de faixas de prioridade do ALB e o catálogo de parâmetros SSM precisam de manutenção e de um dono.
- **Gatilho de revisão**: um recurso que não caiba em nenhuma camada, ou uma dependência que exija apontar para uma camada de número maior.
