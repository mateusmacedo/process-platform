# Retorno: explicar caminho com fonte fora do ar (31/12/2026)

Pedido: [achados-da-conferencia.md](../pedidos/achados-da-conferencia.md).

## Causa

É uma lacuna de contrato, provada por leitura do código (nada foi executado). Uma falha do `run` que não seja 403 não entra em `unreadable`, e isso é do desenho: "não respondeu" é diferente de "não pode ler" (desenho-ajuda-e-piloto.md:75). O núcleo anota a fonte em `unavailable` (PathExplanationReading.java:278-285). O escritor junta todas as fontes numa única limitação `source_unavailable`, sem dizer qual (PathExplanationWriter.java:379, texto "Uma das fontes não respondeu." em PathExplanation.java:113-114). O painel só esconde "Este cartão ainda não tem execução." quando há `unreadable` com `source: execution` (path-explanation-result.tsx:105-111). Sem `runId`, ele mostra essa frase junto da limitação (path-explanation-result.tsx:140).

As duas frases aparecem juntas se, e somente se, a pessoa tem `executions:read` e a leitura da execução (`latestOf` ou `view`) falhou com algo que não é 403. Cartão realmente sem execução cai no ramo `Tasks.NONE` (PathExplanationReading.java:71-74) e não lê mais nada, portanto não gera `source_unavailable`. Sem `executions:read`, ou com 403 do `run`, há `unreadable[execution]` e a frase some.

Casos que juntam as duas:
(a) tempo esgotado (3 s por chamada em ExplanationQueries.java:22,37; `read-timeout` de 3 s do `run` em application.properties:65; orçamento total de 8 s em ExplainPath.java:45);
(b) 5xx ou falha de conexão;
(c) 404 na lista de execuções do cartão, ou 404 no `view` quando o `runId` não foi pedido pela pessoa;
(d) mais de 10 páginas de execuções no cartão, "Execuções demais no cartão" (ExplainedRunsAdapter.java:29,60-62), mesmo com o `run` no ar;
(e) `runId` pedido pela ação "explainRun" que não responde: a tela diz que o cartão não tem execução logo depois de a pessoa pedir uma execução específica.

## Evidência

- Base dos caminhos: CORE = apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core; APP = apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters; UI = apps/frontend/backoffice/src/app/(painel)/quadro/details; API = apps/frontend/backoffice/src/shared/api.
- Busca da execução do cartão: `run()` chama `latestOf` por `optional(EXECUTION, ...)` e depois `view(id, false)` (CORE/application/service/PathExplanationReading.java:89-99, 258). `latestOf` pagina `GET /cards/{cardId}/runs` e fica com a última (APP/out/rest/ExplainedRunsAdapter.java:41-73).
- `sourcesOf`: sem execução encontrada, só chama `withoutRun` se `couldNotReadTheRun()`, isto é, `unavailable` ou `unreadable` não vazios (PathExplanationReading.java:62-80).
- `miss`: só `FORBIDDEN` vira `unreadable`; todo o resto vai para `unavailable` (PathExplanationReading.java:278-285). `view` relança só o 404 de `runId` pedido (PathExplanationReading.java:101-107).
- Tradução do dono: 403 vira forbidden, 404 vira notFound, o resto segue como falha (APP/out/rest/ExplanationQueries.java:45-47). A repetição única cobre conexão recusada ou encerrada, 502, 503 e 504 (packages/rest-errors/src/main/java/dev/processplatform/rest/errors/UnansweredQueries.java:14-15,28; docs/adr/0066-access-no-ecs.md:22).
- `PathExplanationSources` separa `unreadable` (sem permissão) de `unavailable` (não respondeu) (CORE/domain/model/PathExplanationSources.java:11,26-27), mas a resposta só expõe `unreadable`.
- Desenho aprovado: falha de fonte opcional vira a limitação `source_unavailable`, diferente de `unreadable` (plans/backend/GH-275-levantamento/desenho-ajuda-e-piloto.md:75,155; retornos/backend-281b1a.md:41). O teste `tellsARunThatDidNotAnswerFromOneThatMayNotBeRead` exige `unreadable` vazio (ExplainPathTest.java:238-245). Por isso a premissa de que o caso deveria chegar como `unreadable` não vale.
- `board` (cartão): tempo esgotado ou 5xx vira `PathExplanationUnavailable` (CORE/application/service/ExplainPath.java:113-119), que sai como 503 `board_unavailable` (APP/in/rest/ErrorMapper.java:52-56). Tela: "A explicação do caminho está indisponível agora." com nova tentativa (UI/path-explanation.tsx:59-63).
- `board` 403: a tela mostra a mensagem do erro, sem nova tentativa (UI/path-explanation.tsx:47-48). `board` 404: "Não foi possível explicar o caminho." com nova tentativa (path-explanation.tsx:65).
- `run` (`latestOf`, ou `view` do mais recente), tempo esgotado, 5xx ou 404: sem `runId`, aparecem as duas frases (UI/path-explanation-result.tsx:110-111,140). 403: só "Não foi possível ler a execução: falta a permissão executions:read." (path-explanation-result.tsx:21-23).
- `run` (`view` de `runId` pedido): 404 derruba o pedido em 404, "Não foi possível explicar o caminho."; tempo esgotado ou 5xx dá as duas frases; 403 vira `unreadable` (PathExplanationReading.java:101-113).
- `run` linha do tempo (há `runId`, a frase de sem execução não aparece): falha gera "Uma das fontes não respondeu."; 403 vira `unreadable[execution]`; tempo esgotado só entra em `unavailable` se nenhum fato chegou (PathExplanationReading.java:138-155).
- `process` (versão, há `runId`): 403 vira `unreadable[definition]`; tempo esgotado, 5xx ou 404 vira `unavailable[definition]` (PathExplanationReading.java:172-181, 258-269; APP/out/rest/ExplainedVersionsAdapter.java:33), com `definition_unavailable` e `source_unavailable` (PathExplanationWriter.java:368-379).
- `task` (tarefa em espera, há `runId`): 404 é ignorado em silêncio; 403 vira `unreadable[tasks]`; tempo esgotado ou 5xx vira `unavailable[tasks]` (PathExplanationReading.java:202-214).
- `task` (lista de abertas, só quando a execução não foi lida): 403 vira `unreadable[tasks]`; 404, 5xx ou tempo esgotado vira `unavailable[tasks]` (PathExplanationReading.java:216-233).
- O painel não passa `runId` no primeiro pedido (UI/process-section.tsx:238-243). A leitura própria da seção Processo falha à parte, com "Não foi possível ler o processo do cartão." (process-section.tsx:199).

## Opções

- A) A limitação `source_unavailable` passa a dizer a fonte: uma por fonte, com o campo opcional `source` e texto próprio. O painel decide por `unreadable` ou `limitations` com `source: execution`. Ganha: Segue o desenho (a falha continua sendo limitação, desenho-ajuda-e-piloto.md:75). O painel decide por dado explícito. A tela diz qual fonte falhou, sem linha duplicada. A mudança é aditiva e `without(...)` não muda. Perde: Mexe no núcleo, no REST, no OpenAPI, no log e no painel. A medida de limitações de `source_unavailable` passa a contar fontes, e não pedidos.
- B) Só o painel: sem `runId` e com limitação `source_unavailable`, não afirmar que não há execução. Ganha: Um arquivo e um teste. É exata com o código de hoje. Perde: Depende de uma invariante implícita (cartão sem execução não lê mais nada, PathExplanationReading.java:71-74): se isso mudar, a frase some sem motivo. A tela continua sem dizer qual fonte falhou.
- C) Campo novo `unavailable: [execution|definition|tasks]` na resposta, espelhando `unreadable`. Ganha: Separação estrutural clara, igual a `PathExplanationSources`. Perde: Cria um segundo canal para a mesma lacuna: ou a tela repete a informação com a limitação genérica, ou a limitação sai, contra o desenho e os testes atuais. Passa por mais pontos, inclusive `without(...)`.
- D) Pôr a fonte sem resposta em `unreadable`, sem `permission` (o painel já aceita). Ganha: O painel não muda. Perde: Contraria o desenho (linha 75), o `permission` obrigatório de `Unreadable` e a asserção de ExplainPathTest.java:245. Mistura falta de permissão com falha no log e na medida.

## Desenho recomendado

Opção A, a de maior robustez.

1. CORE/domain/model/PathExplanation.java

- `Source` (linha 133) ganha o texto: `EXECUTION("execution", "A execução não respondeu.")`, `DEFINITION("definition", "A definição do processo não respondeu.")`, `TASKS("tasks", "As tarefas não responderam.")`, com o acessor `public String silence()`.
- `record Limitation(LimitationCode code, Optional<String> step, Optional<Reference> reference, Optional<Source> source)` (linha 286).
- Construtor de 3 argumentos que delega com `Optional.empty()`, para não tocar PathExplanationWriter.java:339, 355 e 384.
- `public static Limitation silent(Source source)`: devolve `SOURCE_UNAVAILABLE` com `Optional.of(source)`.
- `public String text()`: `source.map(Source::silence).orElseGet(code::text)`.

2. PathExplanationWriter.writeGaps (linhas 368-381): trocar o `if` de `unavailable` por `sources.unavailable().stream().sorted().map(PathExplanation.Limitation::silent).forEach(limitations::add);`. O `sorted()` fixa a ordem, porque as leituras são concorrentes.

3. APP/in/rest/PathExplanationResponse.java

- `record LimitationView(String code, String text, String step, ReferenceView reference, @Schema(enumeration = {"execution", "definition", "tasks"}) String source)` (linha 67).
- `limitationOf` (linhas 154-159) usa `limitation.text()` e `limitation.source().map(PathExplanation.Source::value).orElse(null)`.

4. APP/in/rest/PathExplanationLog.java (observabilidade)

- `LINE` ganha `unavailable=%s` depois de `unreadable=%s` (linhas 27-29).
- Em `explained`, `unavailable = explanation.limitations().stream().flatMap(l -> l.source().stream()).map(PathExplanation.Source::value).toList()`; `failed` passa `List.of()`.
- Atualizar a linha `path_explained` do README do assistance (README.md:78) para citar as fontes sem resposta.

5. openapi/openapi.yaml: `LimitationView.source` com o enum. O arquivo é gerado pelo build (application.properties:105); quem orquestra roda o build e versiona o resultado.

6. Painel

- API/explanation-contract.ts: `ExplanationLimitation` ganha `readonly source?: (typeof UNREADABLE_SOURCES)[number];`.
- API/explanation-readers.ts, `toLimitation` (linha 132): `source: knownOption({ value: value.source, options: UNREADABLE_SOURCES })`. Ausente ou desconhecido vira `undefined` e não recusa o corpo.
- UI/path-explanation-result.tsx (linhas 105-107): `const executionUnread = [...unreadable, ...limitations].some((entry) => entry.source === 'execution');`. A limitação já é desenhada com o texto do servidor (linha 140), então a tela passa a dizer "A execução não respondeu.".

`LimitationCode.SOURCE_UNAVAILABLE` e o código `source_unavailable` continuam iguais; os testes que olham só o código continuam válidos.

## Arquivos

- apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/domain/model/PathExplanation.java
- apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/domain/model/PathExplanationWriter.java
- apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationResponse.java
- apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationLog.java
- apps/backend/assistance/openapi/openapi.yaml
- apps/backend/assistance/README.md
- apps/frontend/backoffice/src/shared/api/explanation-contract.ts
- apps/frontend/backoffice/src/shared/api/explanation-readers.ts
- apps/frontend/backoffice/src/app/(painel)/quadro/details/path-explanation-result.tsx
- apps/frontend/backoffice/src/app/(painel)/quadro/details/path-explanation.spec.tsx
- apps/frontend/backoffice/src/shared/api/explanation-readers.spec.ts
- apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationResourceTest.java
- apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/ExplainPathTest.java

## Testes que falham antes

- `apps/frontend/backoffice/src/app/(painel)/quadro/details/path-explanation.spec.tsx`: com a execução sem resposta, não afirma que o cartão não tem execução. Resposta sem `runId`, `unreadable: []` e `limitations: [{ code: 'source_unavailable', text: 'A execução não respondeu.', source: 'execution' }]`: a região contém 'A execução não respondeu.' e `not.toContain('Este cartão ainda não tem execução.')`. Pela leitura do código, falha hoje na segunda. O teste da linha 204 (cartão sem execução) precisa continuar passando.
- `apps/frontend/backoffice/src/shared/api/explanation-readers.spec.ts`: guarda a fonte que não respondeu. `toPathExplanation({ ...EMPTY, limitations: [{ code: 'source_unavailable', text: 'A execução não respondeu.', source: 'execution' }] })?.limitations[0].source` é `'execution'`. Hoje é `undefined` (pela leitura do código).
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationResourceTest.java`: answersWithoutTheRunWhenItDoesNotAnswer (linha 147, asserção nova). `limitations.find { it.code == 'source_unavailable' }.source` é `execution` e `.text` é `A execução não respondeu.`. Compila hoje e falha, pela leitura do código.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationResourceTest.java`: namesTheSilentSourceInTheLine. Com `runs.fake().failWith(new IllegalStateException(...))`, a linha `path_explained` contém `unavailable=[execution]`. Falha hoje, porque o campo não existe na linha.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/ExplainPathTest.java`: tellsARunThatDidNotAnswerFromOneThatMayNotBeRead (linha 238, asserção nova). Há uma limitação `SOURCE_UNAVAILABLE` com `source()` igual a `Optional.of(EXECUTION)` e `unreadable()` continua vazio. Hoje falha na compilação, porque `source()` não existe.

## Riscos

- A medida de limitações e a contagem `unsupported` de `source_unavailable` passam a valer por fonte: um pedido com execução e tarefas caídas conta 2.
- No caso das mais de 10 páginas de execuções (ExplainedRunsAdapter.java:60-62), o texto "A execução não respondeu." é impreciso, porque o `run` respondeu. Separar esse caso pede decisão própria e não entra nesta correção.
- Implantação em ordem trocada: painel novo com serviço antigo se comporta como hoje; serviço novo com painel antigo mostra o texto novo e ainda a frase errada. O `assistance` e o painel precisam ser reimplantados para a conferência.
- Com a definição caída, a tela mostra a limitação `definition_unavailable` e também a linha da fonte sem resposta. É redundância que já existe hoje.
- Achado fora do escopo: duas ou mais tarefas em espera com 403 repetem `unreadable[tasks]`, porque `miss` acrescenta sem deduplicar (PathExplanationReading.java:282; cópia sem `distinct` na linha 135), e o painel usa `key={entry.source}` (path-explanation-result.tsx:146). O resultado são linhas repetidas com chave React duplicada.

## Não conferido

- Nenhum teste, build ou typecheck foi executado; as falhas previstas vêm da leitura do código.
- Qual falha o `run` devolveu de fato na conferência (tempo esgotado, 5xx ou 404).
- Se o `run` responde lista vazia ou 404 para um cartão sem execução: se responder 404, um cartão sem execução também cairia no caso das duas frases.
- Se o `backoffice-bff` repassa o corpo sem transformar e qual é o prazo dele para essa rota; a busca pelos tipos da explicação não achou arquivo dele.
- Se o e2e confere a resposta do `assistance` contra o OpenAPI (process-card-explanation.spec.ts não precisa mudar, porque o campo é opcional).
- Origem no serviço do 503 `access_unavailable`: só o tratamento no painel foi lido (path-explanation.tsx:50-52).
- Restrição de ferramentas: além de `rg`, `cat` e `git log`, usei `sed`, `ls`, `fd`, `head` e `cut`, somente para leitura. Isso saiu da lista das regras comuns do pedido. Nada foi escrito, e não usei subagente, Docker, AWS, Gradle, Nx, testes nem rede.

## Conferente: causa confirmada

- Opção A: a limitação da fonte EXECUTION passa a dizer "A execução não respondeu.". Porquê: A correção cria uma nova contradição. Com o `view` respondido e só a linha do tempo falhando (exceção, ou prazo sem nenhum fato), a fonte EXECUTION entra em `unavailable`. A tela mostraria o caminho registrado dessa execução ao lado de "A execução não respondeu.", junto de "A linha do tempo não foi lida por inteiro.". A conclusão só aponta a imprecisão no caso das mais de 10 páginas. O mesmo texto também é falso quando o `run` responde 404 no `view`. Evidência: apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/PathExplanationReading.java:138-155 (timeline: falha chama `miss(EXECUTION)` mesmo com fatos já lidos, e `whole` falso marca a linha do tempo como cortada) e 101-113 (`view`: 404 não pedido vai para `miss`); core/.../domain/model/PathExplanationWriter.java:368-379.
- As opções levantadas (A a D) cobrem os caminhos possíveis, e A é necessária para a tela saber qual fonte falhou. Porquê: Falta o caminho que segue a convenção já existente: um código por fonte, `execution_unavailable`, como `definition_unavailable`. Ele dispensa campo novo, construtor, `openapi.yaml`, contrato e leitor do painel. A medida e o log já separam por código, sem campo novo na linha. Muda o enum, o escritor, `READING_GAPS` e a condição do painel. O custo: a lista de códigos é fechada no desenho, e há testes que esperam `source_unavailable` quando o `run` falha, então é uma troca real a apresentar. A opção B também foi descartada por um argumento fraco: se a invariante mudar, ela só omite a frase, que é o lado seguro. Evidência: core/.../domain/model/PathExplanation.java:94-96 (`definition_unavailable`) e 113-114; adapters/in/rest/PathExplanationLog.java (`READING_GAPS` e `countedByCode` agrupam por `code`); plans/backend/GH-275-levantamento/desenho-ajuda-e-piloto.md:147 e 155; core/src/test/.../ExplainPathTest.java:244; src/test/.../PathExplanationResourceTest.java:151; ExplainedRunsClientTest.java:26.
- A observabilidade fica resolvida com `unavailable=[...]` na linha `path_explained`. Porquê: O motivo da falha continua descartado. `miss` recebe o `Throwable` e guarda só a fonte, então tempo esgotado, 5xx, 404, erro de conversão do corpo e teto de páginas ficam iguais. Por isso o próprio retorno não sabe o que o `run` devolveu na conferência. A rule observability-delivery proíbe descartar em silêncio o que o código ignora. Evidência: PathExplanationReading.java:278-285; apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/out/rest/ExplanationQueries.java (`ask`, sem log); packages/rest-errors/src/main/java/dev/processplatform/rest/errors/UnansweredQueries.java (registra só a repetição, e o prazo estourado não repete). Não conferido se o cliente REST registra algo por configuração.
- O teste da tela proposto prova a decisão do painel pelo campo `source`. Porquê: Ele também passa com uma implementação que esconde a frase para qualquer `source_unavailable`, sem olhar `source`. Além disso, entrega o objeto já tipado, sem passar pelo leitor; a preservação do campo depende só do teste do leitor. É uma lacuna menor, porque pelo código de hoje o estado que separaria as duas implementações não ocorre sem `runId`. Evidência: apps/frontend/backoffice/src/app/(painel)/quadro/details/path-explanation.spec.tsx:204-227 e 261 (`setup`/`explain` simulados); path-explanation-result.tsx:105-111.

### Falta

- Texto por fonte que continue verdadeiro em leitura parcial, por exemplo "Nem tudo da execução pôde ser lido.", e o mesmo critério para definição e tarefas.
- Teste no núcleo para o `view` respondido com a linha do tempo falhando por exceção, conferindo que o texto não nega a resposta da execução. O teste existente cobre só o prazo depois da primeira página (ExplainPathTest.java:337), que gera `timeline_truncated`.
- Log do motivo por fonte (serviço e status ou classe da exceção), por exemplo em `ExplanationQueries.ask`. O prazo total do núcleo (`budget.left()`) cancela a chamada e pode não passar por esse ponto.
- Caso a somar ao item (b): o `run` devolve 503 `access_unavailable` (apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/CardRunsResource.java:40-43); é repetido uma vez, cai em `unavailable` e junta as duas frases.
- Item fechado do `notChecked`: o BFF repassa status e bytes sem remontar o corpo (apps/backend/backoffice-bff/cmd/backoffice-bff/relay_routes.go:112-113; rota em assistance_routes.go:13), com prazo de 10 s (main.go:95). O campo novo chega ao painel.
- Item fechado em parte: `ListRuns` só exige a permissão e lista pelo filtro, sem buscar o cartão (run/core/.../ListRuns.java, `execute`), logo não há 404 no caso de uso para cartão sem execução. O adaptador de persistência não foi conferido.
- O e2e valida o fake contra o OpenAPI do `assistance` (session-test.ts:213), e o CI reprova contrato não regravado (.github/workflows/ci.yml:207-222). O `openapi.yaml` sai do `quarkusBuild`, e não do `testClasses`.
- Atualizar a tabela de códigos do desenho (desenho-ajuda-e-piloto.md:155) com a regra de uma limitação por fonte.
- Não conferido: nenhum teste, build ou typecheck foi executado; a falha real do `run` na conferência; `ErrorMapper.java:52-56` e `process-section.tsx:238-243` não foram relidos.

### Conselho

A causa se confirma no código: a tela junta as duas frases quando há `executions:read` e `latestOf` ou `view` falha com algo diferente de 403, porque a resposta não diz qual fonte falhou. A opção A é viável, e o BFF não a atrapalha. Antes de implementar: (1) trocar \"A execução não respondeu.\" por um texto que valha também para leitura parcial, senão a correção gera outra contradição quando só a linha do tempo falha; (2) registrar o motivo da falha por fonte; (3) levar como alternativa o código `execution_unavailable`, no padrão de `definition_unavailable`, que mexe em menos arquivos mas altera a lista fechada do desenho e testes existentes. Se o objetivo for só tirar a frase falsa, a opção B resolve com um arquivo de produção e erra para o lado seguro. Se ficar a A, regravar o `openapi.yaml` pelo `quarkusBuild`. Restrição: além de `rg`, `git log` e `cat`, usei `sed`, `wc`, `head`, `ls`, `cut` e `git status`, só para leitura; nada foi escrito nem executado além disso.
