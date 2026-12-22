# GH-79: relatório de decisões

Relatório da issue [#79](https://github.com/mateusmacedo/process-platform/issues/79), "Cobrir os contratos e as limpezas de teste apontados pelo Escoteiro", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-79-contratos-e-limpezas-de-teste.md](./GH-79-contratos-e-limpezas-de-teste.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                                                   | Escolha                                                                                                                                                               |
| ---------------- | --------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir                                               | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto                                            |
| 21/12/2026 20:40 | Quantos PRs para as issues que restam                     | Dois PRs no total (pedido do mantenedor: um PR por issue, com o CI completo, não é aceitável). Esta issue vai no PR 2, com #78, #80 e #81                             |
| 22/12/2026 00:07 | Seguir sem interromper a entrega com perguntas            | Decidir pelo caminho recomendado e registrar; o que só o mantenedor decide e não está nas decisões acima fica registrado como pendente, e o resto segue               |
| 22/12/2026 00:05 | O contrato do `process`: o que o teste cobre e como fecha | Aprovar a recomendação: esquemas fechados em memória, as 22 respostas com corpo, as 2 de 204 e uma amostra por status de erro; divergência real se corrige no serviço |

## Escolhidas pelo caminho recomendado

### Copiar o `GatewayRoutesParityTest` do `board` (22/12/2026, 00:13)

- **Questão**: os quatro testes de paridade novos (`access`, `process`, `run`, `task`) são cópias do modelo do `board` ou viram um helper compartilhado?
- **Opções**: 1) copiar o teste para cada serviço, mudando o pacote, as exceções e a rota do teste de remoção; ganha: segue o precedente do `board` e do `integration`, sem módulo novo e sem mexer em `settings.gradle` nem nos locks, e a análise do Sonar não lê `src/test` (`sonar-project.properties:20`); perde: seis cópias de cerca de 230 linhas para manter juntas; 2) extrair a leitura do contrato e do `serverless.yml` para um módulo de testes compartilhado; ganha: uma cópia só; perde: módulo novo, mudança em `settings.gradle` e nos locks de seis serviços, e mexe nos dois testes que já existem, fora do escopo da issue.
- **Escolhida**: 1. A extração do helper fica na lista do Escoteiro, para o mantenedor decidir. **Fonte**: `GatewayRoutesParityTest.java` do `board` e do `integration` (idênticos fora o pacote, o comentário do caminho e a rota do teste de remoção); retorno do agente de mapeamento (decisão sobre a cópia); rule `reuse-before-build` e o `AGENTS.md` da raiz (escopo: melhoria é reportada).

### O teste de paridade do `access`, sem a lista de exceções (22/12/2026, 00:14)

- **Questão**: o `board` declara `GET /health` como a única rota sem operação (`ROUTES_WITHOUT_OPERATION`) e tem o teste `exceptionsAreStillNeeded` para ela; o `access` não tem rota de saúde no `serverless.yml`, então a lista nasceria vazia.
- **Opções**: 1) copiar o teste inteiro com a lista vazia; ganha: a cópia é idêntica à do modelo; perde: o `exceptionsAreStillNeeded` percorre uma lista vazia e passa sem conferir nada, um teste morto; 2) tirar a lista, o `exceptionsAreStillNeeded` e o `unexplainedRoutes`, e deixar `everyGatewayRouteHasAnOperation` estrito; ganha: nenhum teste vazio, e a rota nova sem operação falha na hora; perde: uma exceção futura volta a pedir a lista (e o teste que a guarda) junto.
- **Escolhida**: 2. **Fonte**: `apps/backend/access/serverless.yml` (nenhum evento `httpApi` de `/health`; 21 rotas e 21 operações) e o `GatewayRoutesParityTest.java` do `board` (a lista e o teste das exceções).

### A rota usada no teste de remoção (22/12/2026, 00:14)

- **Questão**: o teste `reportsAnOperationWhoseGatewayRouteWasRemoved` remove uma rota real do `serverless.yml` e confere que só ela aparece como faltante; cada serviço precisa de uma rota que o contrato e o `serverless.yml` escrevam com o mesmo nome de parâmetro, e a variável do modelo se chama `automations`.
- **Opções**: 1) uma rota do próprio serviço (`POST /people` no `access`, `POST /v1/workspaces/{workspaceId}/processes` no `process`, `POST .../runs/{runId}/cancellations` no `run`, `POST .../tasks/{taskId}/decisions` no `task`) e a variável com nome neutro (`removed`); ganha: o teste lê o nome do que faz, sem herdar o "automations" do `board`; perde: as cópias deixam de ser idênticas ao modelo em mais uma linha; 2) manter o nome `automations`; perde: nome que engana em quatro arquivos.
- **Escolhida**: 1. **Fonte**: `serverless.yml` e `openapi/openapi.yaml` de cada serviço (os caminhos coincidem, parâmetro a parâmetro).

### De onde o teste de contrato lê o contrato (22/12/2026, 00:20)

- **Questão**: o teste do `process` confere o corpo contra o `openapi/openapi.yaml` versionado ou contra o documento que o serviço emite em `/q/openapi` durante o teste?
- **Opções**: 1) o arquivo versionado; ganha: é o contrato que os clientes e o e2e leem, e o teste pega o arquivo desatualizado em relação ao código; perde: o caminho relativo ao projeto, como no `GatewayRoutesParityTest`; 2) o `/q/openapi`; ganha: sempre em dia com o código; perde: o emissor de teste gera outro documento, então o teste nunca veria o que está versionado.
- **Escolhida**: 1. **Fonte**: `apps/backend/process/README.md` (seção Contrato: "os testes não gravam, porque o gerariam com o emissor de teste") e o `OpenApiContractTest` do `integration`, que só confere o documento emitido.

### A biblioteca e o escopo da dependência (22/12/2026, 00:20)

- **Questão**: com que biblioteca o teste valida o corpo contra o esquema, e em que escopo ela entra no `process`?
- **Opções**: 1) `com.networknt:json-schema-validator:2.0.8` em `testImplementation`; ganha: é a que o `board`, a lib `outbox` e a `board-persistence` já usam, no dialeto 2020-12 do OpenAPI 3.1, e o contrato do `process` não precisa de conversão; perde: o lock e a verificação do `process` mudam; 2) o Ajv, como o e2e (`openapi-contract.ts`); perde: roda em TypeScript e valida os fakes do painel, e não o serviço Java; 3) escrever a conferência à mão; perde: reinventa o que uma biblioteca madura já faz (rule `reuse-before-build`).
- **Escolhida**: 1, só em `testImplementation`, na mesma versão do `board`. **Fonte**: `apps/backend/board/build.gradle:44`, `packages/outbox/src/main/java/dev/playground/outbox/ContractSchemas.java` (uso do `SchemaRegistry` em 2020-12); decisão 6 do mantenedor (a `networknt` que o repositório já usa).

### Como fechar os esquemas em memória (22/12/2026, 00:20)

- **Questão**: dos 68 esquemas, nenhum declara `additionalProperties: false`; como o teste passa a recusar o campo a mais sem dar falso positivo no mapa, no objeto livre e nas alternativas?
- **Opções**: 1) `additionalProperties: false` em todo objeto que declara `properties` e não declara `additionalProperties`, percorrendo `properties`, `items`, `anyOf`, `oneOf` e o `additionalProperties` de mapa, e recusar `allOf` com uma exceção; ganha: o mapa (`states`, `data`, `progress`) e o `JsonObject` (`additionalProperties: true`) ficam abertos, cada ramo do `oneOf` fecha pelo `type` constante, e o contrato de hoje não tem `allOf`; perde: o dia em que aparecer um `allOf` o teste para, e a decisão é feita à mão; 2) `unevaluatedProperties: false` na raiz de cada esquema; ganha: tolera `allOf`; perde: o fechamento passa a depender de como a biblioteca avalia `$ref` e `oneOf`, mais difícil de ler e de depurar; 3) fechar tudo, inclusive os mapas; perde: o `JsonObject` e os mapas recusariam o que são feitos para aceitar.
- **Escolhida**: 1. **Fonte**: `apps/backend/process/openapi/openapi.yaml` (68 esquemas; só o `JsonObject` declara `additionalProperties`; nenhum `allOf`; um `oneOf`, o `SimulationEffectResponse`, com ramos de `type` constante); decisão 6 do mantenedor.

### O que cada teste de sucesso diz da operação (22/12/2026, 00:20)

- **Questão**: como o teste sabe a operação do contrato que confere, e como a guarda "operação nova sem teste falha" enxerga os testes?
- **Opções**: 1) uma anotação `@Covers("POST /v1/...")` em cada teste de sucesso, lida pelo `TestInfo` na conferência e por reflexão na guarda (`coversEveryOperationOfTheContract`, num teste simples, sem Quarkus); ganha: a operação aparece uma vez por teste, a guarda não depende de ordem nem de estado e roda também com um teste só filtrado; perde: uma anotação de teste nova; 2) um `@AfterAll` que compara um conjunto estático preenchido pelos testes; perde: falha quando se roda só um teste; 3) uma tabela de cenários com `@TestFactory`; perde: o `@BeforeEach` que esvazia os fakes não roda por teste dinâmico.
- **Escolhida**: 1. **Fonte**: `PermissionMatrixTest.java` do `process` (a guarda das operações contra a matriz) e a regra do JUnit 5 sobre `@BeforeEach` nos testes dinâmicos.

### O que a amostra de erros cobre (22/12/2026, 00:20)

- **Questão**: o contrato declara 160 respostas, 136 de erro; quantas o teste confere?
- **Opções**: 1) uma amostra por status de erro com corpo (400, 403, 404, 409, 412, 422 nas duas formas, 428 e 500), cada uma na operação que a produz naturalmente; ganha: cobre o `ErrorResponse`, o `Detail` com `fields` e o `InvalidGraphResponse` sem 136 testes; perde: não prova cada erro de cada rota; 2) as 136; perde: a maioria é difícil de provocar, e o custo cresce sem informação nova; 3) só o 400 e o 404; perde: deixa o 422 de grafo e o 500, que têm corpos próprios.
- **Escolhida**: 1. O 401 não tem corpo no contrato (nada a conferir) e já tem o `AuthenticationTest`. **Fonte**: `apps/backend/process/openapi/openapi.yaml` (9 códigos de erro; 401 sem `content`; 422 com `ErrorResponse` em duas rotas e `InvalidGraphResponse` na publicação); `CommonErrorMapper.java:40` da lib `rest-errors` (o 500 `internal`); decisão 6 do mantenedor.

### Duas simulações em vez de uma (22/12/2026, 00:20)

- **Questão**: a simulação é a resposta mais rica (`oneOf` de 13 efeitos, mapas, `issues`), e a operação tem um só código de sucesso.
- **Opções**: 1) dois testes na mesma operação, um parado numa etapa e outro concluído; ganha: a resposta concluída traz `outcome`, `step-resolved` e `process-finished`, que a primeira não traz; perde: um teste a mais que o mínimo de um por operação; 2) só o parado; perde: o `Outcome` e os efeitos de conclusão ficam sem conferência.
- **Escolhida**: 1. **Fonte**: `SimulationResourceTest.java` (`simulatesUpToTheFirstStepThatAsksForAPerson` e `replaysTheAnswersUpToTheEnd`, as duas formas da resposta).

### O limite do fechamento: o campo que falta (22/12/2026, 00:20)

- **Questão**: o contrato só marca `required` nos ramos do `oneOf` e nos pedidos; nos esquemas de resposta nenhum campo é obrigatório, então o campo que a resposta deixar de trazer passa.
- **Opções**: 1) manter o que o mantenedor aprovou, esquemas fechados, e registrar o limite; ganha: segue a decisão 6 sem alterar o contrato nem o teste do que ele não pediu; perde: a resposta sem um campo declarado não falha; 2) tornar todo campo declarado obrigatório em memória; ganha: pega o campo que some; perde: os campos anuláveis que o Jackson omitir passariam a falhar, e a decisão do mantenedor não cobre isso.
- **Escolhida**: 1. O "campo que falta" fica na lista do Escoteiro. **Fonte**: `apps/backend/process/openapi/openapi.yaml` (`required` só nos pedidos e nos ramos do `oneOf`); decisão 6 do mantenedor.

### O que o smoke do BFF apaga da pessoa descartável (22/12/2026, 00:21)

- **Questão**: a issue pede os itens `PERSON#` da pessoa; o que a pessoa deixa na tabela do `access` é mais que isso.
- **Opções**: 1) copiar o `delete_person` do smoke do `access` (consulta em `PERSON#<id>` e varredura por `personId` com `sk = LINK`), com o `NOTE:` do porquê da varredura, chamado no `cleanup` com o `personId` lido de `/auth/session`; ganha: apaga também `IDENTITY#<emissor>#<sub>` e `EMAIL#<e-mail>`, que ficam fora da partição da pessoa, e o código é o que o smoke do `access` já usa; perde: uma varredura a mais na saída do smoke; 2) só a consulta em `PERSON#<id>`, como a issue descreve; perde: os dois vínculos ficam na tabela, e o critério de aceite ("o smoke não deixa itens na tabela do `access`") não se cumpre.
- **Escolhida**: 1, com o `--consistent-read` que as outras varreduras do script já usam e sem projeção, como o `delete_person` do `access`, para uma diferença do Floci não calar a conferência do critério. O `personId` é lido logo depois do primeiro `200` de `/auth/session`, e o guarda de vazio ou `null` evita varrer a tabela sem filtro. **Fonte**: `apps/backend/access/scripts/smoke-local.sh` (`delete_person` e o `cleanup`), `AccessTable.java` (a chave de cada item da pessoa), `apps/backend/backoffice-bff/README.md` (`user.personId` na sessão). A saída foi conferida só com `bash -n`: o smoke pede o Floci, o painel e a Lambda implantada, e esta rodada não roda nada no Floci.

### Os itens de reconferência que pedem o Floci (22/12/2026, 00:21)

- **Questão**: o `FlociCommandsTest` e o `FlociPublisherTest` limpam o workspace logo depois das asserções e deixariam `card.run-released.v1` órfãos se um serviço implantado reagisse depois; a leitura do código basta para provar isso?
- **Opções**: 1) não mexer nos testes e registrar a reconferência como pendente, com o comando exato; ganha: a mudança só nasce de um órfão visto, sem esperar que o Floci reaja a ser medido; perde: o item da issue segue aberto até alguém rodar o Floci; 2) esperar a reação antes de limpar, por consulta repetida até a partição ficar quieta (a opção recomendada no mapa para o caso confirmado); perde: sem a confirmação, acrescenta segundos por teste e uma espera sem causa provada; 3) limpar duas vezes, com espera fixa; perde: espera fixa é frágil.
- **Escolhida**: 1. A leitura mostra o mecanismo possível (o `@AfterEach` apaga `begins_with(pk, WS#<workspace>#)`, e o `OutboxPublisher` implantado só atualiza item que existe, com `attribute_exists`), mas não que o consumidor, o publicador ou o `run-worker` implantados gravem depois da limpeza: isso depende do Floci. **Fonte**: `FlociCommandsTest.java:170-178` e `FlociPublisherTest.java:172-180`; `packages/outbox/.../OutboxPublisher.java` (atualização condicional); as instruções de quem orquestrou a entrega (a mudança só fica se a leitura provar o problema) e o critério de aceite da issue (itens corrigidos ou registrados como já resolvidos). O comando de reconferência está na seção "Reconferência pendente no Floci" do plano.

### A `run-inbox` disputada com o `run-worker` (22/12/2026, 00:21)

- **Questão**: o `FlociPublisherTest` disputa a `run-inbox` com o `run-worker` no ar; vale uma fila própria?
- **Opções**: 1) registrar como já resolvido, sem mudar código; ganha: o código já cria uma fila temporária e uma regra no barramento filtrada pelo `workspaceId` do teste, e apaga os dois no fim (`startInbox` e `removeStartInbox`); perde: nada; 2) criar outra fila; perde: duplica o que já existe.
- **Escolhida**: 1. **Fonte**: `FlociPublisherTest.java:340-360` e o Javadoc da classe (o `WHY:` sobre a fila temporária); o teste da varredura (`FlociPublisherTest.java:217`) ainda afirma `isPending` contra o publicador implantado, e a mensagem do `assertTrue` já nomeia o risco: segue como observação da reconferência no Floci, e não vira achado novo sem o teste oscilar.

### Os avisos de `act` do `workspaces-screen.spec.tsx` (22/12/2026, 00:21)

- **Questão**: o item pede reconferir dois testes do painel que terminam antes de a leitura da lista responder; o arquivo é da #81, que tem o teste do `recheck` nele.
- **Opções**: 1) não editar e passar à #81 o que falta, com os dois testes e a correção; ganha: um dono por arquivo, sem conflito de rebase; perde: o item fica registrado, e não feito, nesta issue; 2) editar aqui; perde: dois agentes no mesmo arquivo (rule `agent-orchestration`).
- **Escolhida**: 1. **Fonte**: a rule `agent-orchestration` (uma lista exclusiva de arquivos por agente; o spec tem o teste do `recheck` da #81) e o retorno do agente de mapeamento (os testes "não envia o formulário com o nome em branco" e "tem o título da página" do `WorkspacesPage`).

### Os textos desatualizados que a reconferência expôs (22/12/2026, 00:21)

- **Questão**: o Javadoc do `FlociPublisherTest` cita a `run-inbox` e um `FlociFollowChildrenTest` que não existe mais (hoje `FlociParentFollowsChildrenTest`), e o README do `board-consumer` e o comentário do `build.gradle` dizem o mesmo; entram na entrega?
- **Opções**: 1) listar no Escoteiro; ganha: o escopo fica no que o mantenedor pediu, e o `FlociCapacityTest`, que também cita o nome antigo, é da #80; perde: o texto errado segue; 2) corrigir junto; perde: não foi pedido, e o mapa deixou a correção para a aprovação do mantenedor.
- **Escolhida**: 1, depois revista na entrada seguinte. **Fonte**: o retorno do agente de mapeamento (item "Textos desatualizados") e a rule `agent-orchestration` (lista exclusiva de arquivos por agente).

### Os textos desatualizados entram na entrega (22/12/2026, 00:24)

- **Questão**: a decisão anterior listou os textos desatualizados no Escoteiro; as instruções de quem orquestrou a entrega, porém, dizem que a #80 faz, no `FlociCapacityTest`, "o ajuste de Javadoc da #79", o que faz do ajuste de texto um item desta issue e deixa só o arquivo da #80 fora das minhas mãos.
- **Opções**: 1) corrigir o nome antigo e a `run-inbox` nos arquivos que são só desta issue (`FlociPublisherTest`, `FlociAutomationsTest`, o `README.md` do `board-consumer` e o comentário do `build.gradle`) e deixar o `FlociCapacityTest` para a #80; ganha: a leitura prova os dois erros (a classe `FlociFollowChildrenTest` não existe, e o teste lê uma fila temporária), e o texto sai alinhado ao código; perde: quatro arquivos a mais no commit do `board-consumer`; 2) manter no Escoteiro; perde: contraria a lista de donos, que conta o ajuste como da #79.
- **Escolhida**: 1, só texto e Javadoc, sem mudar comportamento: o nome atual da classe que acompanha os filhos é o `FlociParentFollowsChildrenTest`, e a fila é a temporária do teste. O `FlociCapacityTest` (linha 111) segue com o mesmo nome antigo, a cargo da #80. **Fonte**: as instruções de quem orquestrou a entrega e a rule `agent-orchestration`; `FlociParentFollowsChildrenTest.java` (o modelo "pai acompanha os filhos"); `FlociPublisherTest.java:340-360` (a fila temporária).

### Os locks do `process` (22/12/2026, 00:24)

- **Questão**: a `networknt` entra no `process` só no teste, mas o lock é estrito e o `process` tem só a 2.0.1 numa configuração de deployment; como regenerar?
- **Opções**: 1) `:process:resolveAndLockAll --write-locks` e a variante `-Pruntime=container`, no mesmo comando de validação; ganha: só os dois locks do `process` mudam, e a verificação de checksum só se mexe se o Gradle apontar falta; perde: foge do comando da rule `services-java`, que roda o `resolveAndLockAll` de todos os projetos; 2) `./gradlew resolveAndLockAll --write-locks` na raiz; ganha: o comando da rule; perde: resolve todos os projetos para mudar um, mais memória e tempo na máquina que já falhou por falta dela.
- **Escolhida**: 1, conferindo no `git status` que só `process/gradle.lockfile` e `process/gradle-container.lockfile` mudaram. **Fonte**: `.agents/rules/services-java.md` (seção Dependências, que manda regenerar os locks no mesmo PR) e `apps/backend/board/gradle.lockfile:33` (a 2.0.8 já resolvida no repositório).

### Como validar (22/12/2026, 00:26)

- **Questão**: como conferir os testes novos sem rodar a suíte inteira nem o Floci, com outra validação pesada já na fila da máquina?
- **Opções**: 1) um comando só no `heavy-run`, sob a trava única: os locks do `process` (as duas variantes), o `spotlessApply` dos cinco projetos Java que mudaram, o `compileTestJava` do `board-consumer` (só texto e Javadoc) e só as classes novas dos quatro serviços; ganha: uma execução, sem repetir a suíte; perde: espera a vez e a memória livre; 2) um comando por projeto; perde: repete a subida do Gradle cinco vezes; 3) o `pnpm nx test` por projeto; perde: roda a suíte inteira de cada serviço, e o Nx acrescenta os alvos dependentes.
- **Escolhida**: 1, com o Gradle direto e sem daemon (`--no-daemon` e `GRADLE_OPTS=-Dorg.gradle.daemon=false`), e o Biome dos dois documentos num segundo `heavy-run`, depois da última edição deles. Na execução, a primeira tentativa parou na verificação de dependências (entrada dos checksums, abaixo), um `dependencyInsight` com `--dependency-verification=off`, só para diagnosticar, achou a causa, a segunda execução passou (os locks, os checksums, `classes`, `testClasses` e `:process:quarkusBuild` no runtime da Lambda, o Spotless e os testes das classes novas) e o Biome rodou depois, à parte. Não roda `flociTest`, o smoke nem o e2e. **Fonte**: a rule `agent-orchestration` (validação por quem edita só nos arquivos que mudou; alvos do CI e e2e são de quem orquestra) e `.agents/rules/services-java.md` (locks e Spotless).

### Os checksums da `networknt` no `process` (22/12/2026, 00:42)

- **Questão**: o `:process:resolveAndLockAll` recusou a resolução: a `networknt` 2.0.8 pede `jackson-databind` e `jackson-dataformat-yaml` 2.22.1, que o BOM do Quarkus força para 2.21.8, mas o Gradle lê o metadado da versão pedida, e o `jackson-databind-2.22.1.module` não está em `gradle/verification-metadata.xml`. Como seguir?
- **Opções**: 1) gerar os checksums que faltam com `--write-verification-metadata sha256`, como a rule `services-java` manda quando a dependência muda, e levar o arquivo no commit do `process`; ganha: a versão é a que o `board` usa, e o build com verificação estrita volta a passar; perde: o `gradle/verification-metadata.xml` da raiz ganha entradas (só as do metadado das versões pedidas); 2) usar a `networknt` 2.0.1, a do deployment do Quarkus, que já está verificada; perde: outra versão da biblioteca que o repositório usa (2.0.8) e, com ela, outra API para o `process`; 3) desligar a verificação de dependências; perde: tira a barreira de segurança do build, o que nenhuma regra autoriza.
- **Escolhida**: 1, no mesmo comando de validação: `--write-verification-metadata sha256` junto dos locks das duas variantes e das tarefas `classes`, `testClasses` e `:process:quarkusBuild` da rule, e conferir no `git diff` que só entradas novas entraram. **Fonte**: a saída do Gradle (verificação falhou em `:process:integrationTestCompileClasspath`), o `dependencyInsight` do `process` (a `networknt` 2.0.8 pede o 2.22.1 e o BOM o rebaixa para 2.21.8) e `.agents/rules/services-java.md` (seção Dependências). Os checksums foram escritos só nas duas resoluções dos locks e em `classes`, `testClasses` e `:process:quarkusBuild` (runtime da Lambda); a variante da rule com `-Pcoverage test :process:quarkusBuild -Pruntime=container` não rodou, porque é a suíte inteira do `process`; fica como pendência para a esteira de quem orquestra, caso a cobertura aponte um checksum a mais.

### Os testes novos citados nos READMEs dos serviços (22/12/2026, 01:07)

- **Questão**: o `integration/README.md` cita o `GatewayRoutesParityTest` na seção Contrato; os serviços que ganham o teste citam também, e o `access/README.md` é da #75?
- **Opções**: 1) uma frase na seção Contrato dos READMEs do `process`, do `run` e do `task`, e deixar o do `access` para quando a #75 mesclar; ganha: a convenção (documentar na mesma entrega o que muda) vale sem um arquivo disputado; perde: o `access` fica sem a citação por ora; 2) citar nos quatro; perde: conflito de rebase no `access/README.md`, que a #75 edita (rule `agent-orchestration`: lista exclusiva de arquivos por agente); 3) não citar; perde: a documentação deixa de descrever os testes que guardam o contrato.
- **Escolhida**: 1. A frase do `access` fica nos problemas em aberto. **Fonte**: `apps/backend/integration/README.md:101` (a frase do modelo), `.agents/rules/process-enforcement.md` (documentação na mesma entrega) e a rule `agent-orchestration` (lista exclusiva de arquivos por agente).

### A varredura da pessoa sem projeção (22/12/2026, 01:15)

- **Questão**: a primeira versão da varredura do `delete_person` do BFF projetava só `pk, sk`, e o modelo do `access` não projeta; com o `|| true` no `cleanup`, uma diferença do Floci no filtro por atributo não projetado falharia em silêncio contra o critério "o smoke não deixa itens".
- **Opções**: 1) tirar a projeção, como o modelo; ganha: o filtro por `personId` lê o item inteiro, igual ao smoke do `access`, que já roda no Floci; perde: lê mais atributos de cada item varrido; 2) manter a projeção; perde: o filtro por atributo fora da projeção não está provado no Floci por nenhum smoke.
- **Escolhida**: 1, corrigindo o commit do smoke. **Fonte**: `apps/backend/access/scripts/smoke-local.sh` (`delete_person`).
