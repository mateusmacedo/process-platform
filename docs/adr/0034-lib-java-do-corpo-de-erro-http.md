# ADR 0034: Lib Java do corpo de erro HTTP e gerador de lib Java

- **Status**: Aceito
- **Data**: 2026-12-04

## Contexto

Todo serviço Java responde erro com o mesmo corpo, `{"error":{"code","message","requestId"}}`, com `fields` na entrada inválida (`apps/backend/AGENTS.md`). Quem escreve esse corpo é o `ErrorMapper` de `adapters/in/rest`, junto com o `ErrorResponse`: os dois nasceram no `access` e são copiados, quase sem mudança, em cada serviço Java novo. Só uma parte depende do serviço: a tradução do erro de domínio (`AccessError` e equivalentes) para o status HTTP. O resto é igual em todos: a resolução do `requestId` (o do cabeçalho `X-Request-Id` ou um gerado), os campos recusados na validação, o repasse de `WebApplicationException` e o 500 `internal` para a falha inesperada, registrada uma vez no log.

A cópia tem dois custos. Uma mudança no corpo comum vira uma edição por serviço, e as cópias tendem a divergir. E o gate do SonarQube reprova duplicação acima de 3% no código novo ([ADR 0015](./0015-metas-de-qualidade-e-gate-obrigatorio.md)): com quatro serviços novos copiando o mapper, a duplicação chegou a 9,6%. Excluir as cópias da análise contraria o mesmo ADR, que não aceita exclusão para esconder um achado.

A rule `file-organization` manda promover para uma lib em `packages/` o código que dois ou mais projetos usam, e o `AGENTS.md` da raiz manda criar lib nova por gerador do Nx. `packages/` ainda não tinha nenhuma lib, e não existia gerador de lib Java: o `@nx/gradle` 24 só tem os geradores `init` e `ci-workflow`, e o plugin local `tools/serverless` só gerava serviços.

## Decisão

- **Gerador `lib-java`** no plugin local, ao lado do `service-java` e com os auxiliares dele: `pnpm nx g ./tools/serverless:lib-java <nome>`. Ele cria `packages/<nome>` com o projeto Gradle `:<nome>` incluído no `settings.gradle`, o projeto Nx de mesmo nome (`projectType: library`, tags `type:lib`, `scope:shared` e `stack:java`), um `build.gradle` só para as dependências da lib (o da raiz já aplica o `java-library`, o Spotless, o JaCoCo e o lock), uma classe de exemplo com teste e o lock gravado. Cada hífen do nome vira um segmento de pacote: `rest-errors` gera `dev.processplatform.rest.errors`. Nos serviços o hífen some, porque o nome do serviço vira um segmento só.
- **Lib `rest-errors`**, a primeira, gerada por ele. Ela guarda o `ErrorResponse` e o mapper comum: a violação de validação vira 400 `invalid_input` com os campos recusados, a `WebApplicationException` passa com a própria resposta, e qualquer outra falha vira 500 `internal`, registrada uma vez no log com o `requestId`. A resolução do `requestId` e a montagem da resposta são públicas, para o mapper do serviço usar, inclusive a resposta de outro código que lista os campos recusados em `fields` (como o `422 invalid_card_fields` do `board`).
- **O id do pedido também é da lib**: um filtro do Vert.x, antes da autenticação, aceita o `X-Request-Id` recebido (até 64 letras, números, pontos, hífens ou sublinhados) ou gera um id, e o grava no cabeçalho do pedido e no MDC. O corpo de erro, os fatos gravados e o log leem o mesmo valor. A configuração da lib (`META-INF/microprofile-config.properties`) liga o log de acesso do Quarkus, com uma linha `request_completed` por pedido, e declara o repasse do cabeçalho pelos clientes REST com `@RegisterClientHeaders`; o `application.properties` do serviço ainda vence. O id da invocação da Lambda não entra: o Quarkus o põe no MDC de outra thread, e ele não ligaria um serviço ao outro.
- **Fica em cada serviço** o erro de domínio, na raiz do núcleo e com os `code` dele, e um mapper que só traduz esse erro para o status HTTP, com a lib montando o corpo.
- **Dependências**: só as do BOM do Quarkus que os serviços já usam (`quarkus-rest-jackson` e `quarkus-hibernate-validator`), sem dependência nova no repositório. Os serviços usam a lib como dependência de projeto do Gradle (`implementation project(':rest-errors')`).
- **Descoberta pelo Quarkus**: a lib tem um `META-INF/beans.xml` vazio. O Quarkus monta um índice único com as classes da aplicação e das dependências que têm `beans.xml` (guia de CDI do Quarkus, seção "Bean discovery"), e é nesse índice que o REST do Quarkus encontra os `@ServerExceptionMapper`. Entre o mapper da lib, para `Throwable`, e o do serviço, para o erro de domínio, vale o do tipo de exceção mais próximo, pela regra do Jakarta REST que o guia REST do Quarkus segue.
- **Fora do `nx release`**: o grupo `services-git-tag` só versiona projetos com a tag `platform:serverless`. A lib não tem essa tag e não é publicada.

Alternativas que ficaram de fora:

- Manter as cópias: reprova o gate de duplicação e multiplica cada mudança do corpo de erro.
- Excluir as cópias da análise do SonarQube: contraria o ADR 0015.
- Plugin Gradle do Jandex (`org.kordamp.gradle.jandex`) para indexar a lib: dependência nova no build para o que o `beans.xml` já resolve.
- `quarkus.index-dependency` em cada serviço: configuração repetida, que um serviço novo esquece.
- Criar a lib à mão: contraria a regra do gerador e deixa a segunda lib Java copiar a primeira.
- Plugin novo em `tools/` só para libs: um projeto que nenhum gerador cria (o `@nx/plugin` não está instalado), com os auxiliares Java do `service-java` movidos para uma lib comum.

## Consequências

- **Ganhos**: uma única fonte do corpo de erro HTTP dos serviços Java, e uma mudança nele é uma edição só. Serviço novo escreve só a tradução do próprio erro. Lib Java nova já nasce no build, no Spotless, no JaCoCo e no lock do repositório.
- **Custos e riscos**: uma mudança na lib afeta todos os serviços Java, e o `nx affected` roda os testes de todos. A lib depende de extensões do Quarkus e não serve a código Java fora dele. O log da falha inesperada passa a sair com o nome do logger da lib. O nome `rest-errors` fica mais estreito do que o conteúdo, que inclui o id e a linha do pedido. O modelo da rota vem do pedido corrente do RESTEasy Reactive (`CurrentRequestManager`), que não é API pública do Quarkus: uma atualização pode mudá-lo, e o teste com o serviço no ar acusa. O plugin `nx-serverless` passa a gerar também lib, e o nome dele fica mais estreito do que o conteúdo. O SonarQube passa a ler `packages/` (fontes, testes e cobertura).
- **Gatilho de revisão**: um serviço Java que precise de outro formato de erro, um runtime Java sem Quarkus, ou geradores de workspace suficientes para justificar um plugin próprio.
