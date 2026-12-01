---
name: skill-architecture-patterns
description: >-
  Arquitetura dos serviços do playground: hexagonal (núcleo puro, portas e adapters), entrypoints nativos por runtime (Lambda e `main-http`), camadas L0 a L6 com dono único Serverless x Terraform, contrato via SSM e a regra entre serviços (consulta de leitura sim, operação só por mensagem). Use ao decidir onde colocar código ou recurso em `apps/services`, `src/core`, `src/entrypoints`, `internal/core`, `cmd/<svc>`, `serverless.yml` ou Terraform, ao definir fronteiras entre camadas e ao ligar portas a adapters. NÃO usar para evolução e migração de estágio (use skill-evolutionary-architecture) nem para modelagem do domínio (use skill-ddd).
---

# Padrões de arquitetura

> **Status misto.** O **núcleo puro** e o **entrypoint Lambda** existem no `apps/services/backoffice-bff` (Go) e no `access` (Java), e o template HTTP do gerador `service-ts` (`tools/serverless/src/generators/service-ts/files/http`) é o modelo em TypeScript, que ainda não tem serviço. Os **adapters de runtime** (`main-http` e `main-lambda`), as **camadas L0 a L6**, o **Terraform** e o `contract:check` são **roadmap** (ADR 0008 e 0009, com PoC pendente): trate-os como padrão a seguir e não escreva código que suponha que existem. Este documento resume as decisões e aponta para os ADRs; não os copia.

## Quando usar

- Decidir onde um código novo mora: núcleo, entrypoint ou adapter.
- Decidir quem é dono de um recurso: Serverless ou Terraform.
- Ligar uma porta a uma implementação, ou ler configuração do ambiente.
- Revisar se um serviço respeita as fronteiras de camada.

## Hexagonal no repositório

```text
 entrypoints (entrada)                   adapters (saída)
 Lambda:    src/entrypoints/lambda.ts    DynamoDB, SQS, S3, SSM,
 Container: main-http (roadmap)          clientes HTTP
 Go:        cmd/<svc>                          ^ implementam as portas
        |                                      |
        v                                      |
 +----------------------------------------------------------+
 |  núcleo: src/core (TS) ou internal/core (Go)             |
 |  casos de uso -> domínio (agregados, VOs, eventos, erros)|
 |  portas: type (TS) ou interface (Go) que o núcleo declara|
 +----------------------------------------------------------+
```

| Peça | TypeScript | Go | Status |
| ---- | ---------- | -- | ------ |
| Núcleo | `src/core/` | `internal/core/` | Existe |
| Entrypoint Lambda | `src/entrypoints/lambda.ts` | `cmd/<svc>/main.go` com `lambda.Start` | Existe |
| Entrypoint de container | `main-http` (arquivo em `src/entrypoints/`) | `serve` em `cmd/<svc>/runtime.go` | Go existe no exemplo; TS é roadmap |
| Adapters de saída | `src/adapters/` | `internal/adapters/` | Padrão a seguir (o `backoffice-bff` põe os adapters em pacotes próprios de `internal/`, como `internal/oidc`) |

Os nomes das pastas de adapters não estão fixados em ADR: escolha um e mantenha igual em todos os serviços.

### Regra de dependência

| Pasta | Pode importar | Não pode importar |
| ----- | ------------- | ----------------- |
| Núcleo | só ele mesmo e a biblioteca padrão ou libs puras | `aws-lambda`, SDK da AWS, framework HTTP, `entrypoints/`, `adapters/` |
| Adapters | o núcleo (para implementar as portas) | `entrypoints/` |
| Entrypoints | núcleo e adapters (é a raiz de composição) | nada é proibido, mas não contêm regra de negócio |

O `src/core` do template `service-ts` não importa nem os tipos de `aws-lambda`; o `internal/core` do `backoffice-bff` só importa a biblioteca padrão. A fiscalização automática dessa regra é um padrão a seguir (veja a seção de fitness functions da skill `skill-evolutionary-architecture`). No Go o ciclo de import é erro de compilação; no TypeScript o Biome já trata `noImportCycles` como erro.

## Entrypoints nativos por runtime (ADR 0008)

O mesmo serviço vai para Lambda, ECS, EKS ou EC2 por **opção de deploy**. Cada runtime tem um entrypoint fino e nativo; o núcleo não muda. Pontes por stack, conforme o ADR:

| Stack | Ponte HTTP para a Lambda |
| ----- | ------------------------ |
| Node | `@fastify/aws-lambda`; no Nest, `@codegenie/serverless-express` |
| Go | `aws-lambda-go-api-proxy` (`httpadapter.NewV2`) |
| Quarkus | `quarkus-amazon-lambda-http`, escolhido no build (`-Pruntime=lambda\|container`; veja `apps/services/access`) |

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

Em TypeScript, o `lambda.ts` do template `service-ts` recebe o evento do HTTP API e chama o núcleo diretamente, sem framework HTTP. Para Node em container, o ADR não fixa como a imagem escolhe o modo; confirme na PoC antes de afirmar.

### Contrato de execução de container

`PORT`, health em `/health`, **logs JSON no stdout**, **shutdown gracioso** no `SIGTERM` e serviço **stateless**. Configuração por variável de ambiente e SSM; segredos no Secrets Manager. Estado que precisa sobreviver vai para um recurso de L2, nunca para disco ou memória da instância.

### Consumidor de fila: dois drivers, um caso de uso

| Driver | Onde | Papel |
| ------ | ---- | ----- |
| Handler de lote | Lambda | Recebe o `SQSEvent`, chama o núcleo e devolve `batchItemFailures` |
| Worker de long-polling | Container | Faz `ReceiveMessage` na fila e chama o **mesmo** caso de uso |

O gerador `service-ts --type=sqs` (e o `service-go`) traz o handler de lote e o caso de uso `processBatch` no núcleo; o worker de container é roadmap. Teste os dois drivers.

## Composição e injeção de dependência

O **entrypoint é a raiz de composição**: lê o ambiente, cria os adapters e passa as dependências ao caso de uso. DI manual é o padrão: explícita, rastreável e sem container no núcleo. Container de DI (Nest) só entra nas camadas de adapter, nunca no núcleo (veja `skill-nestjs-patterns`).

```ts
// WHY: ler o ambiente em um só lugar e falhar cedo evita `undefined` chegando
// ao núcleo e erro de configuração só em produção.
export const requireEnv = (name: string): string => {
  const value = process.env[name];
  if (!value) throw new Error(`Variável de ambiente ausente: ${name}`);
  return value;
};

export const loadConfig = () => ({
  ordersTable: requireEnv('ORDERS_TABLE'),
  logLevel: process.env.LOG_LEVEL ?? 'info',
});
```

`process.env` só aparece no entrypoint. Nos serviços (e no template `service-ts`), `LOG_LEVEL` chega pelo `serverless.yml` (`environment`, lendo o SSM) e não é lido pelo núcleo.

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

Um lado **nunca** lê o state do outro. O caminho é `/playground/<stage>/<região>/<domínio>/<recurso>/<atributo>`, e o `serverless.yml` lê assim:

```yaml
environment:
  LOG_LEVEL: ${ssm:/playground/${sls:stage}/${aws:region}/access/config/log-level, 'info'}
```

O `contract:check`, que falharia quando um `${ssm:...}` não existe no catálogo, é roadmap.

### Consulta entre serviços sim, operação só por mensagem

Regra do [ADR 0024](../../../docs/adr/0024-consulta-entre-servicos-e-operacoes-por-mensagem.md), que revê o item "serviços não dependem de serviços" do ADR 0009.

- **Consulta é permitida.** Um serviço de L4 pode ler outro de L4 por chamada síncrona à API de domínio dele: só leitura, sem efeito, repetível. O endereço vem do SSM canônico, a chamada tem prazo explícito e a indisponibilidade do outro lado vira erro claro ou resposta degradada. No núcleo, a consulta é uma porta na língua do domínio de quem consulta; o cliente HTTP fica no adaptador.
- **Operação, só por mensagem.** Tudo o que muda estado em outro serviço vai como comando para a fila do destinatário ou como evento no barramento de L2, gravado na mesma transação da mudança local (outbox). Nenhum serviço chama `POST`, `PUT`, `PATCH` ou `DELETE` de outro.
- **Sem ciclo.** Se A consulta B, B não consulta A, nem por intermédio de outro serviço. Quem consulta é implantado depois de quem é consultado.
- **Sem import.** Código reutilizável entre serviços vira lib em `packages/`, ligada por dependência de workspace do pnpm; nenhum serviço importa o código de outro.

A exceção é o BFF ([ADR 0009](../../../docs/adr/0009-camadas-e-ordem-de-implantacao.md) e [ADR 0021](../../../docs/adr/0021-identidade-com-cognito-e-servico-access.md)): ele chama as APIs de domínio do frontend que serve, com o `Bearer` da pessoa logada, e lê o endereço delas do SSM, inclusive para operações, porque repassa o pedido da pessoa. Entre APIs de domínio vale a regra acima: consulta sim, operação só por mensagem.

## Anti-padrões

| Anti-padrão | Correção |
| ----------- | -------- |
| Regra de negócio no handler ou no router | Mover para o núcleo; o entrypoint só traduz |
| Núcleo importando `aws-lambda`, SDK ou framework HTTP | Declarar uma porta e implementá-la em um adapter |
| `process.env` espalhado pelo código | Ler em um ponto do entrypoint e passar a configuração |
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
- Referências de código: `apps/services/backoffice-bff` (`internal/core`, `cmd/backoffice-bff`), `apps/services/access` (`core/` e `src/`) e o template HTTP do `service-ts` (`src/core`, `src/entrypoints`).
- Skills `skill-evolutionary-architecture`, `skill-ddd` e `skill-nestjs-patterns`.
