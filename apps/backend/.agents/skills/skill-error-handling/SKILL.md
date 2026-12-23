---
name: skill-error-handling
description: >-
  Tratamento de erros nos serviços de `apps/backend`: erros de domínio tipados no núcleo (projeto `core/` em Java, `internal/core` em Go), tradução em resposta HTTP (`ErrorMapper` no Quarkus, `cmd/<svc>` em Go), falha parcial de lote SQS e saída de processo nos entrypoints, logs JSON no stdout e nenhum detalhe interno na resposta. Use ao definir erros de domínio, tratar falha em recurso JAX-RS ou handler Go, mapear erro para status HTTP, devolver `batchItemFailures`, configurar log estruturado ou timeout em chamada externa. NÃO usar para validação do formato dos campos de entrada nem para estados de erro de tela do painel `apps/frontend/backoffice`.
---

# Tratamento de erros

**Obrigatório:** toda operação com efeito é segura para rodar mais de uma vez (chave de idempotência, checagem atômica, mesma resposta na repetição) e todo código é projetado para a falha (timeout, retentativa com backoff, circuit breaker, dead letter queue), como definem as seções 3 e 4 da rule global `~/.claude/rules/senior-engineering.md` do mantenedor; os logs seguem os 7 princípios e o checklist da seção 5 da mesma rule. Esta skill detalha a aplicação aqui.

> **Status.** O `access` (Java) traduz o erro de domínio no `ErrorMapper`, com o resto na lib `rest-errors`, e é a referência viva deste padrão; os trechos Java abaixo vêm dele. O `backoffice-bff` (Go) traduz cada erro do núcleo na própria rota (`errors.Is`), e o router do template do `service-go` (`recoverPanic`) só traduz o inesperado em 500 genérico, sem o mapa de `code` para status. Só o gerador `service-go --type=sqs` traz falha parcial de lote; não há consumidor de fila em Java. O corpo de erro (`{"error":{"code","message","requestId"}}`, com o 500 como `internal`) está no `AGENTS.md` de `apps/backend`; ele **não** está fixado em ADR: alinhe com quem consome (o painel, por exemplo) antes de mudá-lo.

## Princípios

1. **O núcleo diz o que aconteceu; o entrypoint decide o que fazer.** O núcleo falha com um erro tipado com um `code`. Status HTTP, falha de item na fila e código de saída do processo são decisão do entrypoint.
2. **Detalhe interno vai para o log, nunca para a resposta.** Stack, mensagem de SDK, SQL e caminhos ficam no log; o cliente recebe `code`, uma mensagem segura e um `requestId`.
3. **Esperado é diferente de inesperado.** Regra de negócio violada vira 4xx e não aciona alarme (no `access` ela nem vai para o log; se for registrada, `info` ou `warn`); bug ou dependência fora do ar vira 500 e é registrado em `error`.
4. **Nada de `catch` vazio nem falha engolida.** Quem captura trata, relança ou registra.
5. **Uma linha JSON por evento no stdout** (contrato do ADR 0008).

## Erro de domínio no núcleo

Um tipo só por serviço, na raiz do núcleo, com `code` de um conjunto fechado, em vez de hierarquia com `statusCode`. Assim o núcleo não conhece HTTP. Trecho do `AccessError` (`dev.processplatform.access.core`; o arquivo tem também `invalidInput` e `forbidden`):

```java
package dev.processplatform.access.core;

import java.util.Objects;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama.
 */
public final class AccessError extends RuntimeException {

  public enum Code {
    INVALID_INPUT("invalid_input"),
    FORBIDDEN("forbidden"),
    NOT_FOUND("not_found"),
    CONFLICT("conflict");

    private final String value;

    Code(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  private final Code code;

  private AccessError(Code code, String message) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
  }

  public static AccessError notFound(String message) {
    return new AccessError(Code.NOT_FOUND, message);
  }

  public static AccessError conflict(String message) {
    return new AccessError(Code.CONFLICT, message);
  }

  public Code code() {
    return code;
  }
}
```

- A mensagem é **segura para exibir**: escreva-a para quem consome a API, em PT-BR. Dado interno não entra nela.
- No código síncrono do domínio, lance: `throw AccessError.forbidden(...)`, como no `Actor.requirePlatformAdmin`. No pipeline do caso de uso, falhe o `Uni`: `onItem().ifNull().failWith(() -> AccessError.notFound("Workspace não encontrado"))`, como no `ResolveGrants`. A exceção lançada dentro de `map` ou `flatMap` também vira falha do `Uni`.
- Bug não é erro de domínio: a pré-condição que a fronteira já garantiu (argumento nulo, id vazio) usa `Objects.requireNonNull` ou `IllegalArgumentException`, como o `WorkspaceId`, e acaba em 500.
- Falha de infraestrutura (SDK, rede, timeout) **não** é erro de domínio e sobe como está. O adapter converte só a falha que tem sentido no domínio: no `access`, a gravação condicional recusada vira `conflict` (exemplo em `references/timeout-e-retry.md`).
- Entrada malformada é barrada na fronteira, com Bean Validation no recurso (`@NotBlank`, `@NotNull @Valid`); a regra que só o domínio conhece (nome comprido, papel sem permissão) é `invalidInput` do núcleo.

## Tradução no entrypoint HTTP

No Quarkus a tradução se divide em duas partes ([ADR 0034](../../../../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)). O mapa de `code` para status fica num lugar só por serviço: o `ErrorMapper` dele (`adapters/in/rest/`), com `@ServerExceptionMapper`. O corpo comum, a validação de entrada e a falha inesperada ficam na lib `rest-errors` (`packages/rest-errors`), igual para todos os serviços. O `switch` sem `default` sobre o enum faz a compilação falhar quando um `code` novo não tem status. Trecho do `access` (constantes e imports omitidos):

```java
public class ErrorMapper {

  @ServerExceptionMapper
  public Response domain(AccessError error, HttpHeaders headers) {
    return ErrorReplies.reply(statusOf(error.code()), error.code().value(),
        error.getMessage(), headers);
  }

  private static int statusOf(AccessError.Code code) {
    return switch (code) {
      case INVALID_INPUT -> BAD_REQUEST;
      case FORBIDDEN -> FORBIDDEN;
      case NOT_FOUND -> NOT_FOUND;
      case CONFLICT -> CONFLICT;
    };
  }
}
```

- `domain`: erro esperado, sem log; o corpo leva `code`, a mensagem do erro e o `requestId`. É o único mapper que o serviço escreve.
- `CommonErrorMapper.invalid`, da lib: a `ResteasyReactiveViolationException` da Bean Validation vira 400 `invalid_input`, com `fields`, a lista de `{name, message}` dos campos recusados.
- `CommonErrorMapper.unexpected`, da lib: o resto vira 500 `internal` com `Erro interno`, e o detalhe vai para o log uma vez, com o mesmo `requestId`. `WebApplicationException`, que já traz a resposta do JAX-RS, passa com ela. O mapper do serviço vence este no erro de domínio, porque o Quarkus escolhe o mapper do tipo de exceção mais próximo.
- O `requestId` é o que a lib deu ao pedido antes da autenticação (`RequestIds`): o `X-Request-Id` recebido, quando o formato é aceito, ou um id gerado. O `ErrorReplies.requestId` o lê, e ele é o mesmo do log (`mdc.requestId`). O corpo é o record `ErrorResponse` da lib.

O recurso não tem `try/catch`: devolve o `Uni` do caso de uso, e a falha chega ao `ErrorMapper`. Trecho do `WorkspaceRolesResource`:

```java
@POST
@ResponseStatus(CREATED)
public Uni<RoleResponse> createRole(@RestPath @NotBlank String id,
    @NotNull @Valid RoleRequest request) {
  return caller.actor()
      .flatMap(actor -> createRole.execute(new CreateRole.Command(actor,
          new WorkspaceId(id), request.name(), request.granted())))
      .map(RoleResponse::of);
}
```

O mesmo `ErrorMapper` vale na Lambda e no container, porque o runtime é escolhido no build (`-Pruntime=lambda|container`). Falha na partida (configuração obrigatória ausente) derruba o processo com código diferente de zero, para o orquestrador reiniciar. O `SIGTERM` não é erro: o Quarkus faz o shutdown gracioso do contrato do ADR 0008 (`quarkus.shutdown.timeout=10s`) e sai com 0.

## Fila: falha parcial de lote

Hoje só o Go tem consumidor de fila: o gerador `service-go --type=sqs` traz o handler de lote e configura `ReportBatchItemFailures` no `serverless.yml`. Não há consumidor em Java. O código está em `references/go.md` e na `skill-go-queue-patterns`; as regras valem para qualquer linguagem:

- Lançar (ou devolver erro) do handler reprocessa o lote inteiro. Devolva só os itens que falharam em `batchItemFailures`.
- Mesmo o erro permanente (mensagem inválida, `invalid_input`) volta como falha, registrado em `warn`; o inesperado, em `error`. Com `maxReceiveCount` e DLQ configurados, a mensagem ruim acaba na DLQ para inspeção, sem se perder e sem travar a fila. Descartar uma mensagem exige regra de negócio explícita e log.
- Um resumo por lote (`batch_completed`, com `total`, `failed`, `durationMs` e `status`), emitido também quando o lote falha no meio.
- A entrega é **ao menos uma vez**: o tratamento da mensagem precisa ser idempotente.
- Quem é dono da DLQ segue o ADR 0004: a DLQ da própria função é do Serverless; fila cujas mensagens importam, ou que mais de um serviço usa, é do Terraform.
- No container o worker de long-polling usa o mesmo caso de uso: erro retentável deixa a mensagem na fila (sem `DeleteMessage`); sucesso a apaga.

## Log JSON

O núcleo não loga. O entrypoint e os adapters escrevem uma linha JSON por evento no stdout, com o nível de `LOG_LEVEL` (o `serverless.yml` o lê do SSM). No Quarkus isso é configuração, e não código: a extensão `quarkus-logging-json` e o `application.properties` do `access`.

```properties
quarkus.log.level=${LOG_LEVEL:INFO}
quarkus.log.console.json.key-overrides=timestamp=time
%test.quarkus.log.console.json.enabled=false
```

- O Quarkus só renomeia a chave: o nível sai em maiúsculas e o id do pedido fica em `mdc.requestId`; no consumidor, sem pedido HTTP, o da invocação da Lambda fica em `mdc.AWSRequestId` (o formato mínimo comum está no `AGENTS.md` de `apps/backend`). No teste o log volta a ser texto.
- Use o logger do JBoss (`org.jboss.logging.Logger`), com uma mensagem estável no começo (`request_failed`) e o contexto na linha (`requestId=...`). A exceção vai como primeiro argumento (`LOG.errorf(failure, ...)`), e o JSON a inclui com o stack.
- Em Java não há lista de chaves seguras: o que vai ao logger sai como está. **Nunca** registre segredo, token, senha, dado pessoal nem o corpo da requisição. Em Go, a chave fora de `safeKeys` sai como `[redacted]` (`references/go.md`).
- Uma mensagem estável (`request_failed`, `message_failed`) e os dados em campos: facilita filtrar.

## Timeout e retry em chamada externa

Toda chamada externa tem prazo **menor** que o `timeout` da função (`timeout: 29` no HTTP API, que corta em 30 s). No `access` o prazo é configuração do cliente: `quarkus.dynamodb.api-call-attempt-timeout=2s` (cada tentativa), `quarkus.dynamodb.api-call-timeout=5s` (o total, com as retentativas do SDK) e `quarkus.oidc.connection-timeout=3s` (chaves e perfil do provedor). A conversão de falha no adapter está em `references/timeout-e-retry.md`; em Go, `context.WithTimeout` em `references/go.md`.

- Retry só de operação idempotente, com limite e backoff. O AWS SDK já faz retry: ajuste o cliente em vez de envolver a chamada em outro laço. No Mutiny a retentativa é operador (`onFailure().retry()`, com backoff e limite), nunca laço à mão.
- Na fila o retry é da própria fila (reentrega). Não segure o handler em laço de retry por falha longa.

## Go

Erros são valores: `(T, error)`, contexto com `%w`, identidade com `errors.Is` e `errors.As`, e a tradução em `cmd/<svc>`. Veja `references/go.md`.

## Anti-padrões

| Anti-padrão | Correção |
| ----------- | -------- |
| `statusCode` ou `Response` dentro do erro de domínio | `code` no núcleo; o mapa de status no `ErrorMapper` |
| Mensagem de exceção do SDK na resposta ao cliente | Mensagem genérica, `requestId` e o detalhe no log |
| `catch (Exception e) {}` ou `onFailure().recoverWithNull()` que esconde a falha | Tratar, relançar ou registrar |
| `try/catch` no recurso JAX-RS para montar o corpo de erro | Deixar o `Uni` falhar; o `ErrorMapper` traduz |
| Lançar do handler SQS por uma mensagem ruim | `batchItemFailures` só com os ids que falharam |
| `System.out.println` ou texto livre | Logger com JSON no stdout |
| `LOG.error(e.getMessage())` | `LOG.errorf(failure, "request_failed ...")`, com a exceção inteira |
| Registrar e relançar em cada camada | Registrar uma vez, onde a falha é tratada |
| Erro de domínio esperado logado como `error` | Sem log, ou `info` e `warn`; `error` é para o inesperado |
| Retry em laço dentro do handler | Retry da fila, do SDK ou o operador do Mutiny |

## Checklist

- [ ] Erros de domínio com `code` e sem status HTTP; mensagem segura para exibir.
- [ ] Todo `code` tem tradução (o `switch` sem `default` do `ErrorMapper` garante na compilação).
- [ ] Erro inesperado: 500 genérico com `requestId`, detalhe só no log.
- [ ] Lote SQS devolve `batchItemFailures`; tratamento idempotente; DLQ com o dono certo.
- [ ] Logs em JSON no stdout, sem segredo nem dado pessoal.
- [ ] Chamada externa com timeout menor que o da função.
- [ ] Nenhum `catch` vazio nem falha engolida.

## Veja também

- `references/go.md` (erros em Go) e `references/timeout-e-retry.md` (prazo e falha de dependência em Java).
- O `ErrorMapper` do `access`, em `apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/`, e a lib `rest-errors` (`ErrorResponse`, `ErrorReplies` e `CommonErrorMapper`), em `packages/rest-errors/`.
- `docs/adr/0008-adapters-de-runtime.md` (contrato de container e logs JSON) e `docs/adr/0004-serverless-e-terraform.md` (dono da fila e da DLQ).
- `docs/guides/servico-serverless.md` (tipo `sqs`) e as skills `skill-ddd`, `skill-architecture-patterns` e `skill-go-queue-patterns`.
