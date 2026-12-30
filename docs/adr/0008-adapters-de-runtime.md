# ADR 0008: Adapters de runtime para portabilidade Lambda, ECS, EKS e EC2

- **Status**: Aceito
- **Data**: 2026-11-14

## Contexto

O backend é **serverless por preferência**, mas o mesmo código-fonte precisa rodar em **Lambda, ECS, EKS ou EC2**, por **opção de deploy**, sem reescrever o serviço. O modelo é **evolutivo e incremental**: começa com poucos backends em EC2 e Lambdas, cresce para ECS e escala para EKS. Para migrar de um destino a outro sem tocar no código, o serviço não pode depender do ambiente em que roda.

Todos esses destinos rodam localmente no Floci ([ADR 0002](./0002-floci-ambiente-aws-local.md)).

## Decisão

**Entrypoints nativos, com detecção automática do runtime.**

- **Domínio e casos de uso puros**: nenhum import de framework de runtime (Lambda, servidor HTTP) neles.
- **Entrypoints finos por serviço**: `main-http` (container) e `main-lambda` (Lambda). O binário ou a imagem escolhe o modo pela presença da variável `AWS_LAMBDA_RUNTIME_API`. No Quarkus, a escolha é pela extensão no build.
- **Pontes por stack**:

| Stack   | Ponte                                                   |
| ------- | ------------------------------------------------------- |
| Quarkus | `quarkus-amazon-lambda-http`, com o mesmo código JAX-RS |
| Go      | `aws-lambda-go-api-proxy`                               |

- **Consumidores de fila** têm dois drivers: o handler de lote na Lambda e o worker de long-polling no container. O consumidor do DynamoDB Streams tem por ora só o handler de lote; o caso de uso fica no núcleo, e o driver de container (leitura dos shards pela API do DynamoDB Streams) entra quando o serviço sair da Lambda.
- **No Quarkus, o handler de lote fica numa aplicação separada** do serviço (gatilhos de SQS e DynamoDB Streams), só com `quarkus-amazon-lambda` e sobre o mesmo `-core`, com o handler de cada função escolhido por `QUARKUS_LAMBDA_HANDLER`. Motivo: a `quarkus-amazon-lambda-http` recusa no build qualquer outra classe de handler no mesmo artefato ("Multiple handler classes"), sem propriedade que desligue a checagem (conferido no Quarkus 3.40.1.2, com execução no Floci 2.6.0, em 2026-12-03). O tipo `dynamodb-stream` do gerador `service-java` cria essa aplicação, na pasta do serviço e sem núcleo próprio (referência viva: `board-consumer`, que consome o stream da tabela do `board` e aplica as políticas do quadro).

### Alternativas rejeitadas

| Alternativa            | Motivo                                                                                                                                       |
| ---------------------- | -------------------------------------------------------------------------------------------------------------------------------------------- |
| **Lambda Web Adapter** | Só funciona com imagem de container, tem cold start maior e depende de suporte do Floci a extensões de Lambda, que ainda não foi verificado. |
| **Híbrido**            | Dois modelos convivendo no mesmo repositório.                                                                                                |

### Invariantes que permitem migrar sem mudar o código

- **Artefato único por serviço**: uma imagem OCI construída **uma vez** e que recebe a tag imutável **`sha-<commit>`**, usada para promover entre ambientes e em EC2, ECS e EKS. O zip continua sendo o artefato da Lambda. No release, o **mesmo digest** ganha também a tag semântica `<versão>` como alias, **sem rebuild** ([ADR 0010](./0010-versionamento-e-publicacao-no-github.md)): as duas tags apontam para a mesma imagem.
- **Configuração** por variável de ambiente e pelo SSM canônico ([ADR 0004](./0004-serverless-e-terraform.md)); **segredos** no Secrets Manager.
- Contrato de execução: `PORT`, health em `/health`, logs JSON no stdout, shutdown gracioso no `SIGTERM` e serviço **stateless**.

### Estágios de evolução

| Estágio | Quando      | Backends                                                                                                                                             | Lambdas               |
| ------- | ----------- | ---------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------- |
| **1**   | Início      | 2 a 3 backends, cada um em uma EC2 micro própria (ASG de 1 instância por serviço), atrás de **um ALB compartilhado** com roteamento por path ou host | 1 a 2, via Serverless |
| **2**   | Crescimento | Os backends migram de EC2 para **tasks ECS** no mesmo ALB (target groups novos)                                                                      | Seguem                |
| **3**   | Escala      | Os serviços migram para **EKS**, com ingress próprio                                                                                                 | Seguem                |

A migração entre estágios é **blue/green no ALB**, com target groups ponderados: sobe o novo, desloca o peso e desliga o antigo.

### Dono da infra por estágio

| Destino       | Dono                                                                                   |
| ------------- | -------------------------------------------------------------------------------------- |
| EC2, ECS, EKS | **Terraform**: módulos `service-ec2`, `service-ecs` e `service-eks`, mais a plataforma |
| Lambda        | **Serverless**                                                                         |

O plugin Nx escolhe o deploy pelo **destino declarado no projeto**.

## Consequências

- **Ganhos**: o mesmo código vai para Lambda ou container por opção de deploy; a migração entre estágios não exige mudar o serviço; o domínio fica testável sem framework.
- **Custos**: cada serviço mantém dois entrypoints finos e, quando consome fila, dois drivers. As pontes por stack viram dependência.
- **Hoje**: **parcialmente implementado.** Os templates dos geradores `service-go` e `service-java` já separam o núcleo do entrypoint. Em **Go**, o `backoffice-bff` escolhe Lambda ou HTTP no `cmd/backoffice-bff/runtime.go`, por `AWS_LAMBDA_RUNTIME_API` (HTTP com `PORT`, `GET /health` e `SIGTERM` limpo, e o mesmo router nos dois modos pelo `aws-lambda-go-api-proxy`). O `activity-worker` tem os dois modos com papéis diferentes: no container é worker do Temporal ([ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md)), e na Lambda atende só a conferência de um campo por HTTP ([ADR 0054](./0054-conferencia-de-campo-por-api-externa.md)). Em **Java (Quarkus)**, cada serviço separa o núcleo em Java puro (`<serviço>-core`, sem Quarkus no classpath) da aplicação, e escolhe o runtime **no build**: `-Pruntime=lambda` (o padrão, com `quarkus-amazon-lambda-http`, artefato `function.zip`) ou `-Pruntime=container` (sem a extensão, artefato `quarkus-run.jar` que sobe como servidor HTTP com `PORT`, `/health` e `SIGTERM` limpo). O artefato de Lambda só roda dentro dela. Os módulos Terraform `service-ec2`, `service-ecs` e `service-eks` existem ([ADR 0011](./0011-estrutura-profissional-do-terraform.md)). Os dois workers rodam em container no ECS, com imagem no ECR: o `run-worker`, em Quarkus ([ADR 0040](./0040-topologia-de-mensagens-da-execucao.md)), e o `activity-worker`, em Go ([ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md)); o `backoffice-bff` roda em modo HTTP em container no ECS do Floci, com imagem distroless no ECR, e o painel em desenvolvimento roda como tarefa ECS, um modo de desenvolvimento fora do contrato de container ([ADR 0050](./0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)); o `access` é a primeira API de domínio em container, no ECS do Floci, de uma a três instâncias, e só em container, sem a opção da Lambda ([ADR 0066](./0066-access-no-ecs.md)), e o canal de tempo real do BFF vai para container na AWS quando a borda existir ([ADR 0045](./0045-tempo-real-do-painel-por-sse-no-bff.md); [guia de imagens de container](../guides/imagens-de-container.md)). **Não existe** a escolha de destino pelo plugin Nx. O health do contrato é `/health` em todas as stacks.
- **Pendência resolvida (PoC no Floci 2.4.0, 2026-11-14, ainda não refeita na versão fixada)**: a instância EC2 do Floci é um container privilegiado, e o Docker aninhado roda a imagem do serviço com `tmpfs` em `/var/lib/docker`. O estágio 1 usa o mesmo artefato (`<repositório>:sha-<commit>`, mesmo digest) de ECS e EKS, e o invariante do artefato único se mantém; o fallback com systemd não foi preciso ([módulo `service-ec2`](../../infra/terraform/modules/service-ec2/README.md)).
- **Gatilho de revisão**: o Floci deixar de suportar a rota de Lambda ou de container de um serviço, ou uma ponte por stack deixar de ser mantida.
