---
name: skill-architecture-patterns
description: >-
  Arquitetura dos serviços do Process Platform: hexagonal (núcleo puro, portas e adapters), entrypoints nativos por runtime (Lambda e container), camadas L0 a L6 com dono único Serverless x Terraform, contrato via SSM e a regra entre serviços (consulta de leitura sim, operação só por mensagem). Use ao decidir onde colocar código ou recurso em `apps/backend`, `internal/core`, `cmd/<svc>`, no `core/` e na aplicação Quarkus de um serviço Java, `serverless.yml` ou Terraform, ao definir fronteiras entre camadas e ao ligar portas a adapters. NÃO usar para evolução e migração de estágio (use skill-evolutionary-architecture) nem para modelagem do domínio (use skill-ddd).
---

# Padrões de arquitetura

> **Status misto.** O **núcleo puro** e os **entrypoints de Lambda e de container** existem no `apps/backend/backoffice-bff` (Go, que escolhe o modo na partida) e no `access` (Java, que escolhe no build). A escolha de destino pelo plugin Nx, as **camadas L0 a L6** fora do ambiente local, o **Terraform** de outros ambientes e o `contract:check` são **roadmap** (ADR 0008 e 0009): trate-os como padrão a seguir e não escreva código que suponha que existem. Este documento resume as decisões e aponta para os ADRs; não os copia.

## Quando usar

- Decidir onde um código novo mora: núcleo, entrypoint ou adapter.
- Decidir quem é dono de um recurso: Serverless ou Terraform.
- Ligar uma porta a uma implementação, ou ler configuração do ambiente.
- Revisar se um serviço respeita as fronteiras de camada.

## Hexagonal no repositório

```text
 entrypoints (entrada)                   adapters (saída)
 Go:   cmd/<svc> (Lambda ou HTTP)        DynamoDB, SQS, S3, SSM,
 Java: recursos JAX-RS da aplicação      clientes HTTP
       Quarkus (src/)                          ^ implementam as portas
        |                                      |
        v                                      |
 +----------------------------------------------------------+
 |  núcleo: internal/core (Go) ou core/ (Java)              |
 |  casos de uso -> domínio (agregados, VOs, eventos, erros)|
 |  portas: interfaces que o núcleo declara                 |
 +----------------------------------------------------------+
```

| Peça | Java | Go | Status |
| ---- | ---- | -- | ------ |
| Núcleo | projeto `core/` (`<svc>-core`) | `internal/core/` | Existe |
| Entrypoint Lambda | aplicação Quarkus com `-Pruntime=lambda` | `cmd/<svc>/main.go` com `lambda.Start` | Existe |
| Entrypoint de container | aplicação Quarkus com `-Pruntime=container` | `serve` em `cmd/<svc>/runtime.go` | Existe; hoje têm imagem o `run-worker` e o `activity-worker` (o mesmo binário também é a Lambda da conferência de campo, ADR 0054) |
| Adapters de saída | `adapters/out` da aplicação (`access`) | `internal/adapters/` | Java existe; Go é padrão a seguir (o `backoffice-bff` põe os adapters em pacotes próprios de `internal/`, como `internal/oidc`) |

Os nomes das pastas de adapters não estão fixados em ADR: escolha um e mantenha igual em todos os serviços.

### Regra de dependência

| Pasta | Pode importar | Não pode importar |
| ----- | ------------- | ----------------- |
| Núcleo | só ele mesmo e a biblioteca padrão ou libs puras (em Java, o Mutiny, ADR 0022) | runtime da Lambda, SDK da AWS, framework HTTP (Quarkus), `entrypoints/`, `adapters/` |
| Adapters | o núcleo (para implementar as portas) | `entrypoints/` |
| Entrypoints | núcleo e adapters (é a raiz de composição) | nada é proibido, mas não contêm regra de negócio |

O `internal/core` do `backoffice-bff` só importa a biblioteca padrão; o `access-core` não tem o Quarkus no classpath, e o compilador barra o import. No Go, a fiscalização automática dessa regra é um padrão a seguir (veja a seção de fitness functions da skill `skill-evolutionary-architecture`), e o ciclo de import é erro de compilação.

## Entrypoints nativos por runtime (ADR 0008)

O mesmo serviço vai para Lambda, ECS, EKS ou EC2 por **opção de deploy**. Cada runtime tem um entrypoint fino e nativo; o núcleo não muda. Pontes por stack, conforme o ADR:

| Stack | Ponte HTTP para a Lambda |
| ----- | ------------------------ |
| Go | `aws-lambda-go-api-proxy` (`httpadapter.NewV2`) |
| Quarkus | `quarkus-amazon-lambda-http`, escolhido no build (`-Pruntime=lambda\|container`; veja `apps/backend/board`; o `access` é só container, ADR 0066) |

O `backoffice-bff` é a referência mais próxima: o mesmo `router` atende os dois modos, e o `main` escolhe pela presença de `AWS_LAMBDA_RUNTIME_API` (resumido; o real monta o router com a configuração e falha cedo se ela faltar):

```go
func main() {
	router := newRouter()
	if runningOnLambda() {
		lambda.Start(httpadapter.NewV2(router).ProxyWithContext)
		return
	}
	serve(router)
}
```

No Quarkus, a escolha é no build: `-Pruntime=lambda` (o padrão) liga a `quarkus-amazon-lambda-http`, que serve os mesmos recursos JAX-RS dentro da Lambda, e `-Pruntime=container` gera o `quarkus-run.jar`, que sobe como servidor HTTP com `PORT`, `/health` e `SIGTERM` limpo. O artefato de Lambda só roda dentro dela.

### Contrato de execução de container

`PORT`, health em `/health`, **logs JSON no stdout**, **shutdown gracioso** no `SIGTERM` e serviço **stateless**. Configuração por variável de ambiente e SSM; segredos no Secrets Manager. Estado que precisa sobreviver vai para um recurso de L2, nunca para disco ou memória da instância.

### Consumidor de fila: dois drivers, um caso de uso

| Driver | Onde | Papel |
| ------ | ---- | ----- |
| Handler de lote | Lambda | Recebe o `SQSEvent`, chama o núcleo e devolve `batchItemFailures` |
| Worker de long-polling | Container | Faz `ReceiveMessage` na fila e chama o **mesmo** caso de uso |

O gerador `service-go --type=sqs` traz o handler de lote (`handleSQS`) e o caso de uso `ProcessMessage` no núcleo; em Go, o worker de long-polling no container é roadmap. Em Java, o consumidor de fila tem os dois drivers: o lote na Lambda (a função `commands` dos `*-consumer`, como o `board-consumer` e o `task-consumer`) e o long-polling no container (o `run-worker`, `service-java --type=worker`, lendo a `run-inbox` pelo cliente SQS da `quarkus-amazon-sqs`), sempre sobre um caso de uso do núcleo; os consumidores do DynamoDB Streams (`service-java --type=dynamodb-stream`) têm só o lote da Lambda. Teste os dois drivers quando houver dois.

## Composição e injeção de dependência

O **entrypoint é a raiz de composição**: lê o ambiente, cria os adapters e passa as dependências ao caso de uso. Em Go, a DI é manual: o `main` monta tudo, de forma explícita e rastreável. Em Java, o CDI do Quarkus faz esse papel só na aplicação: o `UseCases` do `access` produz cada caso de uso com `@Produces`, e o núcleo, sem o Quarkus no classpath, recebe as portas pelo construtor.

O ambiente é lido em um só lugar e a partida falha cedo se faltar algo, para nenhum valor vazio chegar ao núcleo nem o erro de configuração aparecer só em produção:

- Go: o `loadConfig(getenv)` do `backoffice-bff` (`cmd/backoffice-bff/config.go`) recebe o `os.Getenv` do `main`, junta todos os problemas e devolve erro com a lista completa.
- Java: a configuração é uma interface `@ConfigMapping`, preenchida pelo `application.properties` a partir das variáveis de ambiente; sem valor padrão, a falta da variável derruba a partida.

```java
@ConfigMapping(prefix = "access")
public interface AccessConfig {

  String tableName();

  String platformAdminGroup();
}
```

```properties
access.table-name=${ACCESS_TABLE_NAME}
access.platform-admin-group=${ACCESS_PLATFORM_ADMIN_GROUP:platform-admins}
```

O núcleo nunca lê o ambiente. `LOG_LEVEL` chega pelo `serverless.yml` (`environment`, lendo o SSM).

## Camadas L0 a L6 e dono único (ADR 0009 e 0004)

**Roadmap.** Só o `infra-local` (Floci) e o deploy Serverless no Floci existem. A tabela resume; o detalhe (escopo, proibições, fases, promoção) está em `docs/adr/0009-camadas-e-ordem-de-implantacao.md`.

| Camada | Dono | Regra de bolso |
| ------ | ---- | -------------- |
| L0 bootstrap | Terraform | State, OIDC e budgets; uma vez por ambiente |
| L1 platform | Terraform | Rede, ECR, clusters, ALB, Cognito, KMS |
| L2 data | Terraform | Tudo stateful ou compartilhado: tabelas, buckets, filas, tópicos |
| L3 artefatos | Build do Nx | Zip e imagem OCI por SHA; não cria infraestrutura |
| L4 serviços | Serverless (Lambda) ou Terraform `services` (container) | Função, rotas, gatilhos, role, target group; não cria L1 nem L2 |
| L5 edge | Terraform | CloudFront, domínios, WAF; roda depois dos serviços |
| L6 verificação | Nx e CI | Smoke e `contract:check` |

A dependência só aponta para camadas de **número menor** (L5 usa L4, nunca o contrário), sempre pelo SSM canônico. O frontend Next é um serviço de L4.

### Quem é dono do recurso

A **primeira** regra que casar decide (ADR 0004):

1. O dado sobrevive ao código (tabela, bucket, fila cujas mensagens importam)? Terraform.
2. Mais de um serviço usa o recurso (barramento, fila de integração, tópico)? Terraform.
3. É fundação de rede, segurança ou identidade? Terraform.
4. É backend em container? Terraform.
5. Pertence 1:1 a uma Lambda e pode morrer com ela (função, role, gatilhos, DLQ da própria função, retenção de logs)? Serverless.

Serviço que precisa de recurso de dono Terraform muda **dois lugares no mesmo PR**: o módulo (ou o seed de `infra/local` enquanto o Terraform não existe) e o `serverless.yml` que lê o parâmetro.

### Contrato só pelo SSM

Um lado **nunca** lê o state do outro. O caminho é `/process-platform/<stage>/<região>/<domínio>/<recurso>/<atributo>`, e o `serverless.yml` lê assim:

```yaml
environment:
  LOG_LEVEL: ${ssm:/process-platform/${sls:stage}/${aws:region}/access/config/log-level, 'info'}
```

O `contract:check`, que falharia quando um `${ssm:...}` não existe no catálogo, é roadmap.

### Consulta entre serviços sim, operação só por mensagem

Regra do [ADR 0024](../../../docs/adr/0024-consulta-entre-servicos-e-operacoes-por-mensagem.md), que revê o item "serviços não dependem de serviços" do ADR 0009.

- **Consulta é permitida.** Um serviço de L4 pode ler outro de L4 por chamada síncrona à API de domínio dele: só leitura, sem efeito, repetível. O endereço vem do SSM canônico, a chamada tem prazo explícito e a indisponibilidade do outro lado vira erro claro ou resposta degradada. No núcleo, a consulta é uma porta na língua do domínio de quem consulta; o cliente HTTP fica no adaptador.
- **Operação, só por mensagem.** Tudo o que muda estado em outro serviço vai como comando para a fila do destinatário ou como evento no barramento de L2, gravado na mesma transação da mudança local (outbox). Nenhum serviço chama `POST`, `PUT`, `PATCH` ou `DELETE` de outro.
- **Sem ciclo.** Se A consulta B, B não consulta A, nem por intermédio de outro serviço. Quem consulta é implantado depois de quem é consultado.
- **Sem import.** Código reutilizável entre serviços vira lib em `packages/`, ligada por dependência de workspace do pnpm ou, em Java, de projeto do Gradle; nenhum serviço importa o código de outro.

A exceção é o BFF ([ADR 0009](../../../docs/adr/0009-camadas-e-ordem-de-implantacao.md) e [ADR 0021](../../../docs/adr/0021-identidade-com-cognito-e-servico-access.md)): ele chama as APIs de domínio do frontend que serve, com o `Bearer` da pessoa logada, e lê o endereço delas do SSM, inclusive para operações, porque repassa o pedido da pessoa. Entre APIs de domínio vale a regra acima: consulta sim, operação só por mensagem.

## Anti-padrões

| Anti-padrão | Correção |
| ----------- | -------- |
| Regra de negócio no handler ou no router | Mover para o núcleo; o entrypoint só traduz |
| Núcleo importando runtime da Lambda, SDK ou framework HTTP | Declarar uma porta e implementá-la em um adapter |
| `os.Getenv` ou `System.getenv` espalhado pelo código | Ler em um ponto do entrypoint (ou do `@ConfigMapping`) e passar a configuração |
| Estado em disco ou na memória da instância | Usar recurso de L2 (o serviço é stateless) |
| Recurso compartilhado declarado no `serverless.yml` | É do Terraform (regras 1 e 2 do ADR 0004) |
| Ler `terraform_remote_state` ou o state do outro lado | Ler só o parâmetro SSM |
| Serviço mudando estado de outro por chamada direta | Comando ou evento em recurso de L2, pela outbox (ADR 0024) |
| Consulta entre serviços sem prazo, ou formando ciclo | Prazo explícito e tratamento da indisponibilidade; desfazer o ciclo (ADR 0024) |
| Entrypoint Lambda e entrypoint de container com lógica duplicada | Uma função no núcleo, dois entrypoints finos |

## Checklist

- [ ] Núcleo sem import de runtime; entrypoint sem regra de negócio.
- [ ] Portas declaradas no núcleo e implementadas fora dele.
- [ ] Configuração lida só no entrypoint, falhando cedo se faltar.
- [ ] Cada recurso tem um único dono, decidido pela regra em ordem do ADR 0004.
- [ ] Contrato entre Terraform e Serverless só por SSM, no caminho canônico.
- [ ] Entre serviços: só consulta de leitura com prazo e sem ciclo; operação só por mensagem; nenhum import de código (ADR 0024).
- [ ] Nada do roadmap tratado como existente.

## Veja também

- `docs/adr/0008-adapters-de-runtime.md`, `docs/adr/0004-serverless-e-terraform.md` e `docs/adr/0009-camadas-e-ordem-de-implantacao.md`.
- `docs/architecture/overview.md`, `docs/guides/servico-serverless.md` e `docs/guides/ordem-de-implantacao.md`.
- Referências de código: `apps/backend/backoffice-bff` (`internal/core`, `cmd/backoffice-bff`), `apps/backend/access` (`core/` e `src/`).
- Skills `skill-evolutionary-architecture` e `skill-ddd`.
