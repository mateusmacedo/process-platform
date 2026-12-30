# assistance-persistence

Os adaptadores do serviço `assistance` no DynamoDB, no pacote `dev.processplatform.assistance.persistence`: as implementações das portas de dados do `assistance-core` (`SettingsStore`, `Suggestions` e `Spending`) e a tabela própria, com as chaves que começam pelo workspace.

A lib existe porque o serviço tem duas aplicações Quarkus sobre o mesmo núcleo, a API (`assistance`) e o consumidor da fila (`assistance-consumer`), e as duas leem e gravam a mesma tabela ([ADR 0065](../../docs/adr/0065-operacao-assistida-e-porta-de-inferencia.md)). Ela é do `assistance` (tag `scope:assistance`): nenhum outro serviço a usa.

O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## A tabela

A partição é `WS#<espaço>`.

| `sk`              | O que guarda                                                                                          | Quanto fica               |
| ----------------- | ----------------------------------------------------------------------------------------------------- | ------------------------- |
| `SETTINGS`        | A configuração do espaço, com a revisão que a próxima mudança precisa conhecer.                       | Sempre                    |
| `SUGGESTION#<id>` | A sugestão. O texto da pessoa, as respostas e o recorte do desenho saem na mesma escrita do desfecho. | Um dia depois da validade |
| `SPEND#<aaaa-mm>` | O gasto do mês, em milionésimos de dólar.                                                             | 400 dias                  |

- Cada escrita leva a condição do estado que ela espera encontrar; quem chega depois não muda nada.
- O gasto e a marca da tentativa cobrada vão na mesma transação: repetir a soma da mesma tentativa não muda o total.
- A tabela apaga o item vencido com atraso; por isso ele já não existe para a leitura nem para a criação.

## Uso

No `build.gradle` da aplicação:

```groovy
dependencies {
  implementation project(':assistance-persistence')
  implementation 'software.amazon.awssdk:netty-nio-client'
}
```

Os adaptadores são beans de CDI (`META-INF/beans.xml`). O nome da tabela (`TableName`), o teto de gasto (`SpendLimit`) e o relógio vêm da raiz de composição de cada aplicação. O valor do teto está em `processplatform.assistance.monthly-limit-micros`, no `microprofile-config.properties` desta lib, e o `application.properties` de uma aplicação o troca.

## Comandos

```bash
pnpm nx test assistance-persistence
pnpm nx spotlessCheck assistance-persistence
./gradlew :assistance-persistence:test -Pcoverage
```
