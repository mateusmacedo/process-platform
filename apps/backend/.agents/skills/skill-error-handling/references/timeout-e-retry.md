# Timeout e erro de dependência (Java)

Complemento de `SKILL.md`. Referência viva: o `access`, cujas únicas chamadas externas são o DynamoDB, pelo cliente assíncrono do SDK, e o provedor de identidade, pelo OIDC do Quarkus. Em Go, veja a seção "Timeout" de `references/go.md`.

## Prazo na configuração do cliente

O prazo é configuração, e não código no adapter. Trecho do `application.properties` do `access`:

```properties
quarkus.oidc.connection-timeout=3s
quarkus.dynamodb.api-call-attempt-timeout=2s
quarkus.dynamodb.api-call-timeout=5s
```

- `api-call-attempt-timeout` limita cada tentativa; `api-call-timeout` limita a chamada inteira, com as retentativas do SDK.
- Os dois ficam bem abaixo do `timeout: 29` da função: sobra tempo para registrar o erro e responder.

## Adapter de saída

Falha de infraestrutura (rede, SDK, prazo estourado) **não** é erro de domínio. O adapter converte só a falha que tem sentido no domínio e deixa o resto subir; o `ErrorMapper` a trata como inesperada (500 e log com o stack). Trechos do `DynamoRoles` e do `AccessTable`:

```java
@Override
public Uni<Role> save(WorkspaceId workspace, Role role) {
  Uni<Role> write = Uni.createFrom()
      .completionStage(() -> roles.putItem(RoleItem.of(workspace, role)))
      .replaceWith(new Role(role.id(), role.name(), role.permissions(),
          role.version() + 1));
  return AccessTable.refusingStaleVersion(write, "O papel");
}
```

```java
static <T> Uni<T> refusingStaleVersion(Uni<T> write, String what) {
  return write.onFailure(ConditionalCheckFailedException.class)
      .transform(stale -> AccessError
          .conflict(what + " mudou desde a leitura; tente de novo"));
}
```

## Notas

- O cliente do SDK devolve `CompletionStage`; o adapter converte com `Uni.createFrom().completionStage(...)` na forma com `Supplier`, que só dispara a chamada quando alguém assina o `Uni` (e de novo a cada retentativa).
- A gravação condicional recusada é falha esperada (`conflict`, 409) e não se resolve repetindo a mesma escrita: quem chama relê e tenta de novo.
- O AWS SDK já tem retry com backoff: ajuste o cliente em vez de repetir a chamada por fora. Retentativa acima dele, só com o operador do Mutiny (`onFailure().retry()`), com backoff e limite.
- Retry só de operação idempotente. Para operação que não é, falhe e deixe a fila reentregar a mensagem.
