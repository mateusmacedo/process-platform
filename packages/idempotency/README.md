# idempotency

Lib Java compartilhada pelos projetos do repositório, no pacote `dev.processplatform.idempotency`. O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':idempotency')
}
```

## Comandos

```bash
pnpm nx test idempotency
pnpm nx spotlessCheck idempotency
./gradlew :idempotency:test -Pcoverage
```

## O que a lib entrega

| Tipo                                | Para quê                                                                             |
| ----------------------------------- | ------------------------------------------------------------------------------------ |
| `IdempotencyKey`                    | Formato da chave: 1 a 128 caracteres ASCII visíveis                                  |
| `RequestHash`                       | SHA-256 de método, caminho e corpo cru                                               |
| `ReceiptScope`                      | Dono (composto pelo serviço) e chave                                                 |
| `Receipts`, `Receipt`, `NewReceipt` | Porta de leitura, o recibo guardado e o recibo a gravar; validade padrão de 24 horas |
| `Replay.find`                       | Devolve o recibo do mesmo pedido; chave usada em outro pedido falha com `KEY_REUSED` |
| `IdempotencyRefusal`                | `INVALID_KEY` ou `KEY_REUSED`, que o entrypoint traduz para o próprio corpo de erro  |

A lib não grava nem depende da AWS: o adaptador de persistência do serviço grava o `NewReceipt` na mesma `TransactWriteItems` da mudança ([ADR 0032](../../docs/adr/0032-outbox-eventos-e-idempotencia.md)). Não registra log nem medida: isso é do entrypoint de quem a usa.
