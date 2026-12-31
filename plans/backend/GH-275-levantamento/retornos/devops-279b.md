# R0b (#279, devops): `process-cel` no `assistance`

## Feito

| Arquivo                                            | Linha nova                                                                      |
| -------------------------------------------------- | ------------------------------------------------------------------------------- |
| `apps/backend/assistance/build.gradle:32`          | `implementation project(':process-cel')`, entre `:outbox` e `:process-document` |
| `apps/backend/assistance/consumer/build.gradle:19` | a mesma linha, entre `:outbox` e `:tracing`                                     |

Nada no `core`, nenhum lock, `verification-metadata` nem `application.properties` editado.

## Comparação com os vizinhos

- API: `apps/backend/process/build.gradle:44`, `apps/backend/run/build.gradle:32`, `apps/backend/board/build.gradle:34` e `apps/backend/task/build.gradle:36` declaram `implementation project(':process-cel')`.
- Consumidor e worker: `apps/backend/board/consumer/build.gradle:23`, `apps/backend/task/consumer/build.gradle:20` e `apps/backend/run/worker/build.gradle:28`, do mesmo modo.
- Núcleo: só `testImplementation` (`apps/backend/board/core/build.gradle:20`, `apps/backend/task/core/build.gradle:22`). Não repetido no `assistance-core`, como o pedido manda.

## Build nativo, índice e reflexão: nenhuma linha a mais pedida pelos vizinhos

Conferido em `process`, `run`, `run/worker`, `task/consumer`, `board/consumer`, `assistance`, `assistance/consumer` e `packages/process-cel`:

- Em `src/main` de nenhum deles há arquivo `native-image`, `*reflect*.json`, `resources-config*`, `beans.xml` ou índice Jandex (`find`, contagem 0 em todos).
- `grep -nE 'quarkus\.native|index-dependency|additional-build-args|initialize-at|reflect'` nos `application.properties`:
  - `index-dependency` existe só para a `outbox` (`task/consumer:32-33`, `board/consumer:40-41`), nunca para a `process-cel`;
  - `resources.includes` cobre só contratos (`process:42`, `task/consumer:65`, `board/consumer:73`), e não o CEL;
  - as demais linhas são o `container-build` e os tetos de memória, que o `assistance` já tem (`application.properties:17-23` nos dois).
- `packages/process-cel/src/main` não tem anotação `@ApplicationScoped`, `@Singleton`, `@Inject` nem `@RegisterForReflection` (`grep -rnE`, nenhuma ocorrência), e os vizinhos criam o motor com `new CelExpressionEngine()` (`process/.../config/UseCases.java:147`, `run/.../config/UseCases.java:97`).
- Nenhum `Dockerfile`, `.json`, `.yml`, `.mjs` ou `.ts` de `apps/`, `tools/` e `.github/` cita `process-cel`.

**Não conferido**: se o build nativo do `assistance` funciona com o CEL, e o peso no cold start e no tamanho do artefato. Não achei registro sobre CEL no nativo em `docs/`, e a falta de configuração nos vizinhos não prova que funciona. O `teto` de memória do `assistance` (`xmx=2g`) é menor que o dos vizinhos com CEL (`3g` a `4g`): se o nativo faltar memória, o ajuste pede medida (rule `services-java`).

## Comandos para quem orquestra

Um por vez, pela trava de validação e pelo `heavy-run`, na worktree GH-279:

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon resolveAndLockAll --write-locks'
~/.claude/bin/heavy-run './gradlew --no-daemon -Pruntime=container :assistance:resolveAndLockAll --write-locks'
```

Devem mudar só `apps/backend/assistance/gradle.lockfile`, `apps/backend/assistance/gradle-container.lockfile` e `apps/backend/assistance/consumer/gradle.lockfile` (entram ao menos `dev.cel:*`, `antlr4-runtime` e `re2j`; a lista completa de transitivas não foi conferida). Mudança em outro lock é desvio a conferir.

Conferência recomendada (decisão 3), nos dois runtimes:

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance:testClasses :assistance-consumer:testClasses :assistance:quarkusBuild :assistance-consumer:quarkusBuild'
~/.claude/bin/heavy-run './gradlew --no-daemon -Pruntime=container :assistance:quarkusBuild'
```

Os demais comandos da rule `services-java` ("Dependências"), preenchidos, se a verificação de checksum falhar:

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon --write-verification-metadata sha256 :assistance-consumer:quarkusBuild'
~/.claude/bin/heavy-run './gradlew --no-daemon --write-verification-metadata sha256 classes testClasses spotlessCheck :assistance:quarkusBuild'
~/.claude/bin/heavy-run './gradlew --no-daemon --write-verification-metadata sha256 -Pcoverage test :assistance:quarkusBuild -Pruntime=container'
```

O último roda testes (ver a contradição na decisão 3).

- `gradle/verification-metadata.xml` **não deve mudar**: já tem 6 componentes `dev.cel`, 2 `org.antlr` e 1 `com.google.re2j`, usados pelos vizinhos.
- `protobuf-java:4.35.0` já está nos locks do `assistance`, a versão com que o `cel:0.13.1` foi escolhido (`packages/process-cel/build.gradle:9-11`).

## Decisões

1. **Posição da linha**
   - Opções: (a) entre `:outbox` e a lib seguinte, em ordem alfabética, como `process/build.gradle:44-45` e `task/consumer/build.gradle:19-20`; (b) no fim do bloco de projetos.
   - Escolhida: (a). Porquê: segue os vizinhos e a ordem que os dois arquivos já têm.
2. **Alcance da regeneração dos locks**
   - Opções: (a) `resolveAndLockAll` inteiro, como manda a rule `services-java`, seção "Dependências"; (b) só `:assistance` e `:assistance-consumer`, mais leve.
   - Escolhida: (a). Porquê: é a convenção escrita do projeto, e o diff dos locks mostra se algo além do esperado mudou.
3. **Checksums**
   - Opções: (a) rodar todos os `--write-verification-metadata` da rule, o último deles com `test`; (b) conferir compilando e regravar só se falhar.
   - Escolhida: (b). Porquê: os artefatos já estão no arquivo, e a rule `local-ci-first` proíbe rodar testes na máquina antes do PR.
   - **Contradição a levar ao mantenedor**: `services-java` ("Dependências") lista um comando com `test`; `local-ci-first` ("O que roda na máquina") o proíbe.

## Não testado

Nada rodou (Gradle, `nx`, build). Com o lock estrito, a resolução do `assistance` falha até os locks serem regenerados.

## Depende de outro papel

- Quem orquestra: os comandos acima.
- Backend (R2): produzir o `ExpressionEngine` (`new CelExpressionEngine()`) nas raízes de composição do consumidor e da API.
