---
paths:
  - "**/*.java"
  - "**/*.gradle"
  - "**/application.properties"
  - "**/gradle*.lockfile"
---

# Java nos serviços

Vale para todo serviço Java com Quarkus. Referência viva: `access` (com o núcleo em `access-core`). Detalhes de build, runtime e medidas: [guia](../../../../docs/guides/servico-serverless.md#serviço-java-quarkus).

Prefira o modelo reativo, com Mutiny, **onde ele fizer sentido**: onde há I/O, espera ou composição assíncrona. Ele não é lei: código sem I/O fica síncrono e simples. Os princípios estão na rule global `~/.claude/rules/reactive-event-driven.md` do mantenedor (seção Java): I/O não bloqueante, pipelines com operadores, sem `synchronized` à mão, as 8 falácias da rede.

## Dois projetos por serviço

- Cada serviço Java são dois projetos Gradle, que viram dois projetos do Nx: o `<serviço>-core` (pasta `core/`, Java **puro**, com o domínio e os casos de uso) e o `<serviço>` (a aplicação Quarkus, na pasta do `serverless.yml`).
- O serviço que consome o próprio DynamoDB Streams ganha um terceiro projeto: o `<serviço>-<nome>` (pasta `<nome>/` dentro da do serviço, como `board-consumer` em `apps/backend/board/consumer`), a aplicação Quarkus separada de gatilhos não HTTP, só com `quarkus-amazon-lambda` e sobre o mesmo `-core` ([ADR 0008](../../../../docs/adr/0008-adapters-de-runtime.md)). Ela nunca importa a aplicação HTTP; os adaptadores da tabela que as duas usam vão para uma lib do serviço em `packages/` (referência: `board-persistence`, tag `scope:<serviço>`), e cada raiz de composição produz o que é dela (o nome da tabela, o relógio).
- O núcleo **nunca** importa Quarkus: ele não está no classpath do `core`, e o compilador barra o import.
- **Quando o código é assíncrono, o tipo é o Mutiny, também no núcleo.** Porta e caso de uso que fazem I/O devolvem `Uni` (ou `Multi`, quando há fluxo). O núcleo depende só da biblioteca `io.smallrye.reactive:mutiny`, que não traz o Quarkus ([ADR 0022](../../../../docs/adr/0022-mutiny-no-nucleo-dos-servicos-java.md)).
- **Use o reativo onde ele paga.** Cálculo, validação, value object e regra sem I/O ficam síncronos: não embrulhe em `Uni` o que não espera por nada. Se o operador deixa o código mais difícil de ler sem ganho, prefira a forma simples.
- Não use `CompletionStage` nem `CompletableFuture` como tipo assíncrono do serviço: é um contorno para evitar o Mutiny. Biblioteca que só devolve `CompletionStage` é convertida no adaptador, com `Uni.createFrom().completionStage(...)`.
- Serviço novo nasce do gerador: `pnpm nx g ./tools/serverless:service-java <nome>`; o consumidor do stream, de `--type=dynamodb-stream --service=<serviço>`.
- Código Java que dois ou mais serviços usam vai para uma lib em `packages/`, criada por `pnpm nx g ./tools/serverless:lib-java <nome>` e usada com `implementation project(':<lib>')` ([ADR 0034](../../../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)). O corpo de erro HTTP comum já está na lib `rest-errors`: o serviço escreve só o `ErrorMapper` do próprio erro de domínio, com `ErrorReplies.reply`.

## Pacotes

**OBRIGATÓRIO** em serviço com domínio. Referência viva: `access`. Cada serviço é um contexto (skill `skill-ddd`), e as camadas da arquitetura hexagonal (skill `skill-architecture-patterns`) ficam direto no pacote do núcleo, com os nomes de pacote usuais em Java.

**OBRIGATÓRIO**: nenhum pacote repete um segmento. O nome do serviço aparece uma vez: `dev.processplatform.access.core.domain.model`, e nunca `dev.processplatform.access.core.access.domain.model`.

```text
access/core  (dev.processplatform.access.core, Java puro)
  domain/model/            entidades, agregados e value objects
  domain/port/out/         portas que o domínio declara (repositório, publicação)
  application/service/     casos de uso
  AccessError              erro de domínio, na raiz do núcleo
access  (dev.processplatform.access, a aplicação Quarkus: a infraestrutura)
  adapters/in/rest/         recursos JAX-RS, corpos de requisição e resposta, tradução de erro
  adapters/in/stream/       handler de lote do DynamoDB Streams e tradução do registro no caso de uso (na aplicação de gatilhos não HTTP)
  adapters/in/queue/        consumidor de fila SQS: lote na Lambda ou long-polling no container, traduzindo a mensagem no caso de uso
  adapters/in/engine/       workflow e atividades do motor de execução, chamados pelo Temporal (no worker do `run`)
  adapters/out/contract/    leitores do contrato de um serviço externo (OpenAPI, WSDL 1.1, Postman e exemplo de JSON), atrás de uma porta do núcleo
  adapters/out/engine/      cliente do motor de execução, atrás da porta `ExecutionEngine`
  adapters/out/events/      publicação no barramento de domínio (o `PutEvents` do publicador da outbox)
  adapters/out/identity/    administração de pessoas e grupos no provedor de identidade (o SDK do Cognito), atrás de uma porta do núcleo
  adapters/out/persistence/ adaptadores das portas de dados (DynamoDB e S3) e os itens da tabela
  adapters/out/rest/        adaptadores que consultam outro serviço por HTTP (REST Client do Quarkus)
  adapters/out/validation/  adaptadores de biblioteca de validação (o validador de JSON Schema)
  config/                   configuração e a raiz de composição (`UseCases`)
```

- **Um caso de uso por classe, com um único método público `execute`** e nome de ação (`CreateRole`, e não `ManageRoles` com `create` e `update`). O caso de uso carrega, chama o domínio, persiste e devolve; a regra de negócio fica no `domain/model` (skill `skill-ddd`).
- A dependência aponta para dentro: `adapters` e `config` conhecem o núcleo; `application` conhece `domain`; `domain` não conhece ninguém.
- Não crie pasta fora desta lista nem nome de camada próprio. Caso que a lista não cobre é levado ao usuário, com as referências, antes de escrever.
- Lib de domínio em `packages/` (código de núcleo que dois serviços usam, como a `process-graph`) mantém as camadas do núcleo de onde o código saiu, sob o pacote da lib (`dev.processplatform.process.graph.domain.model`, `.domain.port.out`), e é Java puro, como o `core`. Lib de adaptadores (como a `board-persistence`) e lib de adaptador de biblioteca (como a `process-cel`, o CEL atrás da porta `ExpressionEngine`) podem ser planas, no pacote da lib.
- O tipo `http` do gerador `service-java` ainda não segue esta estrutura; o `dynamodb-stream` já nasce com `adapters/in/stream`.

## Gradle e Quarkus

- O build é **Gradle 9.7.0 pelo wrapper `./gradlew`**, multi-projeto na **raiz** (`settings.gradle`, `build.gradle` e `gradle.properties`). Não use um Gradle instalado na máquina. Versões do Quarkus e da plataforma ficam no `gradle.properties`.
- Os targets do Gradle (`test`, `spotlessCheck` e os demais) vêm do `@nx/gradle`; `quarkusDev`, `quarkusRun` e `quarkusRemoteDev` também vêm dele, mas recusam no `build.gradle` da raiz, porque o serviço roda no Floci e não no host (`pnpm nx deploy <projeto>` na Lambda, `pnpm nx docker:run <projeto>` no worker de container; [ADR 0050](../../../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)); no projeto da aplicação, `build`, `pre-deploy`, `deploy` e `remove` vêm do plugin serverless, que vem **depois** do `@nx/gradle` no `nx.json`. No `<serviço>-core`, o `build` é do Gradle e roda o `check` (testes e Spotless).
- O `build` usa a configuration `floci` (JVM, `java21`) por padrão e o build **nativo** nos stages `dev`, `homolog` e `prod`. O nativo exige Docker, leva cerca de 8 min e chegou a cerca de 4,3 GB de pico: **rode um build nativo por vez** e pare o daemon depois com `./gradlew --stop`.
- Não suba os limites de memória de `gradle.properties` nem do `application.properties` (`native-image-xmx`, `--memory`) sem medir: a máquina divide a RAM com o Floci e o editor.
- O adapter de runtime é escolhido no build (`-Pruntime=lambda|container`), e o artefato de Lambda só roda dentro dela. O `access` e o `run-worker` são só container e não têm a opção.
- No `nx.json`, `quarkusGenerateCode` e `quarkusGenerateCodeTests` rodam com `excludeDependsOn: false`: quando o Nx exclui do Gradle a tarefa que monta o modelo da aplicação (por cache ou por rodá-la à parte), o plugin do Quarkus não acrescenta as dependências condicionais (no `access`, os clientes HTTP do AWS SDK), e o lock estrito recusa a resolução. Não tire essa opção. Pelo mesmo motivo, o `compileJava` e o `compileTestJava` levam em `includeDependsOnTasks`, além da geração de código que o `@nx/gradle` já inclui, as tarefas do modelo da aplicação (`quarkusGenerateAppModel` e `quarkusGenerateTestAppModel`): sem elas, quando só o código-fonte muda, o lote do Nx roda a geração de código, que está no cache, sem o modelo, e falha (issue #30). Se o plugin mudar o que infere nessa opção, revise a lista do `nx.json`.

## Dependências

**OBRIGATÓRIO**: dependência nova ou atualizada regenera os locks e os checksums, e os arquivos entram no mesmo PR. O build falha se uma dependência resolvida não bater com o lock ou com o `gradle/verification-metadata.xml`.

```bash
./gradlew resolveAndLockAll --write-locks
./gradlew -Pruntime=container :<serviço>:resolveAndLockAll --write-locks
./gradlew --write-verification-metadata sha256 :<serviço>-<nome>:quarkusBuild   # se o serviço tem o consumidor do stream
./gradlew --write-verification-metadata sha256 classes testClasses spotlessCheck :<serviço>:quarkusBuild
./gradlew --write-verification-metadata sha256 -Pcoverage test :<serviço>:quarkusBuild -Pruntime=container
```

## Formatação (Spotless)

- **O Java é formatado pelo Spotless, e não pelo Biome**: Eclipse 4.41 com o perfil `tools/java/eclipse-formatter.xml` (2 espaços, 80 colunas). Use `pnpm nx spotlessApply <projeto>` para corrigir e `pnpm nx spotlessCheck <projeto>` para verificar.
- O `spotlessCheck` dos projetos afetados roda no `Checks` do PR e, em todos, no `release.yml` e no `pnpm check:full`. O `pre-commit` e o `pre-push` não o rodam: corrija à mão com `./gradlew spotlessApply` antes do push.

## Testes

- JUnit 5 nos dois projetos; na aplicação, `@QuarkusTest` com REST Assured. `pnpm nx run-many -t test -p <serviço> <serviço>-core`.
- A meta de cobertura (acima de 90% em linhas e ramos) é cobrada pelo `jacocoTestCoverageVerification` com `-Pcoverage`.
- Nomes de teste em inglês, no padrão do `access` (`listsTheMembersOfAWorkspace`), um comportamento por teste.
- Teste de integração contra o Floci (referência: `FlociConcurrencyTest` do `board`): `@QuarkusTest` com a tag JUnit `floci`, num arquivo próprio do `src/test`, e um `QuarkusTestProfile` que aponta o cliente da AWS para o Floci, com as credenciais fictícias, e tira os fakes `@Mock` da descoberta de beans (`quarkus.arc.exclude-types`). O `test` exclui a tag, e a task `flociTest` do projeto roda só ela, sem cache e com `-Pruntime=container`, porque no runtime `lambda` o servidor de teste atende um pedido por vez. Fica fora do CI ([ADR 0028](../../../../docs/adr/0028-retirada-do-motor-e-do-localstorage-do-painel-por-etapas.md)). No consumidor do stream, que só tem o runtime da Lambda, o `flociTest` é um JUnit sem `@QuarkusTest` que lê o stream do Floci pelo SDK e chama o handler (referência: `FlociAutomationsTest` do `board-consumer`).
