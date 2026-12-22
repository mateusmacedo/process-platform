# GH-80: relatório de decisões

Relatório da issue [#80](https://github.com/mateusmacedo/process-platform/issues/80), "Tirar a duplicação e dividir os arquivos grandes apontados pelo Escoteiro", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-80-duplicacao-e-arquivos-grandes.md](./GH-80-duplicacao-e-arquivos-grandes.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                                                                | Escolha                                                                                                                                                                                                                                        |
| ---------------- | ---------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir                                                            | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto                                                                                                                     |
| 21/12/2026 20:40 | Quantos PRs para as issues que restam                                  | Dois PRs no total (pedido do mantenedor: um PR por issue, com o CI completo, não é aceitável). Esta issue vai no PR 2                                                                                                                          |
| 22/12/2026 00:05 | `metrics.go` compartilhado (#80, decisão 7)                            | Manter as duas cópias do `metrics.go` e registrar o motivo. Opções: manter as cópias (recomendada), módulo Go em `packages/`, alvo de sincronização, biblioteca de terceiros                                                                   |
| 22/12/2026 00:05 | `StreamHandler` do `integration-consumer` (#80, decisão 8)             | Fora desta issue. Opções: fora (recomendada), dentro com o mesmo `StreamBatch`                                                                                                                                                                 |
| 22/12/2026 00:05 | Plano de divisão dos 10 arquivos acima de ~300 linhas (#80, decisão 9) | Aprovado o plano por arquivo, seguindo a rule `file-size-limits`, sem barrel e com mão única de import. Opções: aprovar o plano (recomendada), dividir só os que mais ganham em coesão, tratar os arquivos de apoio do e2e como fixtures       |
| 22/12/2026 00:07 | Como seguir, sem interromper                                           | Seguir até todas as issues entrarem na `main` pelos caminhos recomendados, registrando tudo, sem interromper a entrega com perguntas; o que só o mantenedor decide e não está nas decisões dele fica registrado como pendente, e o resto segue |

## Escolhidas pelo caminho recomendado

### Seguir o mapa da issue (22/12/2026, 00:12)

- **Questão**: o trabalho parte de um mapa da #80 feito só lendo o código (o retorno do agente de mapeamento, antes da implementação) e de uma crítica do mapa (o retorno do agente crítico), sobre a `main` de 21/12/2026.
- **Opções**: 1) seguir o mapa, relendo cada trecho de código antes de editar; ganha: aproveita o levantamento e as recomendações já pesadas; perde: os números de linha envelheceram (a #92 reformatou o Java) e cada citação precisa ser reconferida; 2) refazer o levantamento; perde: gasta tempo sem informação nova.
- **Escolhida**: 1. **Fonte**: retorno do agente de mapeamento e retorno do agente crítico (os dois conferidos no código desta worktree).
- **Por quê**: aproveita o levantamento e as recomendações já pesadas, e a releitura de cada trecho cobre os números de linha que envelheceram; refazer o levantamento gastaria tempo sem informação nova.

### Nome do plano e do relatório (22/12/2026, 00:12)

- **Questão**: a issue é trabalho transversal da milestone `Escoteiros`, sem entrega numerada.
- **Opções**: 1) `GH-80-duplicacao-e-arquivos-grandes.md` e `GH-80-relatorio-de-decisoes.md` em `plans/backend/`; ganha: o formato que a rule `decision-report` pede para trabalho transversal; 2) arquivo numerado de entrega; perde: a issue não é entrega.
- **Escolhida**: 1. **Fonte**: `.agents/rules/decision-report.md` (trabalho transversal).
- **Por quê**: a rule pede, para trabalho transversal, os arquivos `GH-<n>-...` em `plans/backend/`; o arquivo numerado de entrega não vale para uma issue sem entrega.

### Onde mora o código comum do `StreamHandler` (22/12/2026, 00:15)

- **Questão**: o `StreamHandler`, o `ChangeRecord` e o `Changes` são idênticos em `run-consumer`, `task-consumer` e `board-consumer`; a lib `packages/outbox` já guarda o `PublisherHandler` e o `SweepHandler`, que os cinco consumers indexam.
- **Opções**: 1) peças sem bean na lib (`StreamRecord`, `StreamChanges` e `StreamBatch`) e um `StreamHandler` fino (`@Named("stream")`) por consumer; ganha: não muda a descoberta do handler na Lambda, nem o `new StreamHandler(mapper, changes)` que os testes do Floci chamam; perde: sobra uma classe pequena por consumer; 2) bean `@Named("stream")` na lib, sem classe por consumer; perde: todo consumer que indexa a lib o descobre, e o `access-consumer` não tem implementação de `StreamChanges` e o `integration-consumer` já declara um `stream` (quebra de build e nome duplicado); 3) classe base abstrata na lib; perde: depende de a descoberta de handlers do `quarkus-amazon-lambda` ignorar classe abstrata, que ninguém conferiu.
- **Escolhida**: 1. **Fonte**: retorno do agente de mapeamento (decisão 3 da #80); `packages/outbox/build.gradle:9-15` (a lib é indexada só pelas aplicações de gatilhos); `PublisherHandler.java:41` (o `@Named("publisher")` por aplicação).
- **Por quê**: as peças sem bean na lib mantêm a descoberta do handler na Lambda e o `new StreamHandler(mapper, changes)` que os testes do Floci chamam, e evitam o bean duplicado do `integration-consumer` e a falta de `StreamChanges` no `access-consumer`; o custo é uma classe pequena por consumer.

### O que não entra na lib (22/12/2026, 00:15)

- **Questão**: o `PublisherHandler` tem um laço parecido (para na primeira falha e responde `batchItemFailures`), e o `LoggedChanges` se repete em `run`, `task` e `integration`.
- **Opções**: 1) deixar os dois como estão e reportar; ganha: o `PublisherHandler` conta publicados e rejeitados e o `LoggedChanges` é o ponto de partida do gerador, e nenhum dos dois está na lista da issue; perde: sobra o `response` de 8 linhas repetido; 2) unificar o `response` na lib; perde: amplia o escopo e mexe num handler de produção que a issue não cita.
- **Escolhida**: 1, reportado como achado do Escoteiro. **Fonte**: `PublisherHandler.java:60-110`; texto da issue #80.
- **Por quê**: o `PublisherHandler` conta publicados e rejeitados e o `LoggedChanges` é o ponto de partida do gerador, e nenhum dos dois está na lista da issue; unificar ampliaria o escopo e mexeria num handler de produção.

### A categoria do log passa a ser a da lib (22/12/2026, 00:16)

- **Questão**: o laço logava na categoria `dev.processplatform.<serviço>.consumer.adapters.in.stream.StreamHandler`; dentro da lib, a categoria vira `dev.processplatform.outbox.StreamBatch`.
- **Opções**: 1) aceitar a categoria nova, com os mesmos textos de log (`Stream batch handled` e `Stream record failed`); ganha: o laço fica sem parâmetro de logger; perde: um filtro por categoria deixaria de casar; 2) o `StreamHandler` fino passar o `Logger` dele; perde: um parâmetro a mais só para manter um nome que nada usa.
- **Escolhida**: 1. **Fonte**: busca nos `application.properties` dos consumers (só a categoria `dev.processplatform.metrics` é configurada), em `docs`, `infra` e no gerador: nada filtra pelo nome da classe nem pelo texto.
- **Por quê**: manter o nome antigo pediria um parâmetro de logger só para preservar um nome que nada filtra, e a busca não achou filtro por categoria nem por texto.

### Os testes do `StreamHandler` (22/12/2026, 00:17)

- **Questão**: os três consumers têm `StreamHandlerTest` e `StreamHandlerLogContextTest` idênticos (só muda o `package`).
- **Opções**: 1) os casos vão uma vez para o `StreamBatchTest` da lib, sem mudar asserção, e cada consumer fica com um `StreamHandlerTest` fino (a falha parcial pelo handler e as guardas de nulo) e o `StreamHandlerWiringTest`; ganha: a cobertura da lib vem dos testes da própria lib e o caso não se repete três vezes; perde: três testes saem dos consumers; 2) manter os seis testes em cada consumer só com os tipos renomeados; perde: a duplicação de teste fica, e a cobertura da lib continuaria sem teste próprio.
- **Escolhida**: 1. **Fonte**: o diff dos três `StreamHandlerTest` e `StreamHandlerLogContextTest` (só a linha do `package`); `sonar-project.properties` deixa `**/src/test/**` fora da análise, então a escolha é de manutenção, não de duplicação do Sonar.
- **Por quê**: o caso idêntico passa a existir uma vez, onde está o código, e a cobertura da lib vem de testes da própria lib; cada consumer segue provando o handler fino e a ligação dele.

### O gerador `dynamodb-stream` fica como está (22/12/2026, 00:17)

- **Questão**: o template `dynamodb-stream` do `nx-serverless` ainda gera a cópia completa do `StreamHandler`, do `ChangeRecord` e do `Changes`.
- **Opções**: 1) não editar o gerador e reportar; ganha: o `tools/serverless` não é da lista desta issue e os geradores têm spec próprio; perde: o próximo consumer gerado nasce com a cópia; 2) trocar o template pelo `StreamHandler` fino; perde: amplia o escopo e muda o contrato do gerador sem alinhar.
- **Escolhida**: 1, reportado como pendência para outra issue. **Fonte**: `tools/serverless/src/generators/service-java/files/dynamodb-stream/`.
- **Por quê**: o gerador não é da lista da issue e tem spec próprio, e mudar o contrato dele sem alinhar amplia o escopo; a pendência fica reportada.

### Onde mora o comparador da ordem por nome do `access` (22/12/2026, 00:21)

- **Questão**: a ordem por nome normalizado (sem espaços nas pontas, em minúsculas com `Locale.ROOT`, desempate pelo id) está escrita no `ListMyWorkspaces`, no `AccessTable.workspaceByName` (que monta a chave do índice) e nos dois `InMemoryWorkspaces`; as quatro formas são literalmente iguais.
- **Opções**: 1) `Workspace.normalizedName()` e `Workspace.BY_NAME` no registro do domínio, usados pelo caso de uso, pela tabela e pelos dois repositórios de teste; ganha: um único lugar, no núcleo, que a tabela e os testes já importam; perde: o registro ganha uma constante pública; 2) um comparador em classe própria do núcleo; perde: um arquivo a mais para uma regra de uma linha do próprio `Workspace`; 3) deixar a chave da tabela com a normalização própria e unificar só o comparador; perde: a normalização continuaria em dois lugares.
- **Escolhida**: 1. A chave do índice não muda: só a normalização passa a ser a do domínio. **Fonte**: retorno do agente de mapeamento (item 2 da #80); `Workspace.java`, `ListMyWorkspaces.java`, `AccessTable.java:73-80` e os dois `InMemoryWorkspaces` desta worktree.
- **Por quê**: a regra é do próprio `Workspace`, que a tabela e os testes já importam; um único lugar no núcleo tira as quatro cópias e a normalização repetida sem mudar a chave do índice.

### Testes da ordem do `access` (22/12/2026, 00:21)

- **Questão**: a chave do DynamoDB (`NAME#<normalizado>#<id>`) e o comparador divergem quando um nome normalizado é prefixo de outro e o caractere seguinte é menor que `#` (por exemplo `ab` e `ab c`); a divergência já existia.
- **Opções**: 1) um `WorkspaceTest` para a ordem e a normalização, e um `AccessTableTest` que documenta a divergência sem mudar a chave; ganha: a unificação fica coberta e a divergência fica escrita; perde: um teste que descreve um comportamento que talvez se queira consertar; 2) mudar a chave para ordenar como o comparador; perde: exige migração dos dados gravados e muda comportamento; 3) não escrever nada; perde: a divergência continua escondida.
- **Escolhida**: 1, e a divergência vai para os problemas em aberto. **Fonte**: `DynamoWorkspacesTest.ordersTheWorkspaceInTheIndexByItsNormalizedNameAndId`; retorno do agente de mapeamento (risco 3).
- **Por quê**: a unificação precisa de teste próprio, e a divergência com a chave já existia: documentá-la sem mudar a chave evita migração de dado e comportamento novo.

### O auxiliar de cópia do `ProcessRun` (22/12/2026, 00:21)

- **Questão**: o `ProcessRun` monta o record à mão em 3 criações (`start`, `startChild`, `startMigrated`) e em 6 cópias (`markSteps`, `closeMigrated`, `close`, `with`, `withActivations`, `withIncidents`); a issue fala em 9 cópias.
- **Opções**: 1) métodos privados por campo, como o `Card.withTitle` e o `Card.withChildren`: reaproveitar `with`, `withActivations` e `withIncidents`, e acrescentar `withSteps` (do `markSteps`) e `closedAs(Closing, Optional<RunId>)` (do `close` e do `closeMigrated`, que montam a mesma execução fechada e só diferem no `migratedTo`); ganha: segue a convenção do repositório e tira as três cópias de 7 linhas; perde: dois métodos privados novos; 2) um único método de cópia com todos os campos opcionais; perde: parâmetros nulos ou `Optional` de tudo, mais difícil de ler; 3) incluir também as 3 criações; perde: cada uma herda coisas diferentes e a leitura piora.
- **Escolhida**: 1; as criações e as montagens dos testes ficam como estão. **Fonte**: retorno do agente de mapeamento (item 5 da #80); `Card.withTitle` e `Card.withChildren` (`board-core`); `ProcessRun.java` desta worktree.
- **Por quê**: segue a convenção do `Card.withTitle` e do `Card.withChildren` e tira três cópias de 7 linhas sem parâmetros opcionais de tudo; as criações herdam coisas diferentes e ficam como estão.

### Onde mora a constante da sessão expirada (22/12/2026, 00:21)

- **Questão**: o texto "Sua sessão expirou. Entre de novo para continuar." está em oito constantes `SESSION_EXPIRED` locais, no literal do `accessErrorMessage` e no JSX do estado `expired` do `default-layout.tsx`.
- **Opções**: 1) `SESSION_EXPIRED_MESSAGE` em `shared/api/api-result.ts`, ao lado de `API_ERROR_MESSAGES`, onde já moram os textos de tela de erro; ganha: nenhum arquivo novo, e o `default-layout` importa dali sem ciclo (a dependência de `layout` para `shared` é permitida); perde: um texto de 401 num módulo organizado por `ApiErrorKind`; 2) um arquivo `session-expired.ts` só com a constante; perde: um arquivo a mais para um conceito que o `api-result.ts` já acolhe.
- **Escolhida**: 1. **Fonte**: retorno do agente de mapeamento (decisão 6 da #80); `.agents/rules/file-organization.md` (item 4); `apps/frontend/backoffice/AGENTS.md` (sentido permitido das dependências).
- **Por quê**: o `api-result.ts` já abriga os textos de tela de erro e o `default-layout` importa dali sem ciclo; não cria arquivo para um conceito que ele já acolhe.

### Teste do texto no estado `expired` (22/12/2026, 00:21)

- **Questão**: o `default-layout.spec.tsx` só confere os botões do estado `expired`, e nenhum spec confere o texto que o JSX mostra; a troca do literal pela constante ficaria sem rede nesse arquivo.
- **Opções**: 1) um teste novo que confere o texto no `alert`, sem mexer nos existentes; ganha: a troca fica coberta; perde: um teste a mais; 2) não acrescentar; perde: o arquivo que perdeu o literal fica sem cobertura do texto.
- **Escolhida**: 1. **Fonte**: `default-layout.spec.tsx` desta worktree; os specs dos módulos de erro continuam com o texto literal, como oráculo.
- **Por quê**: sem o teste, a troca do literal pela constante ficaria sem rede nesse arquivo, e um caso novo não mexe nos existentes.

### O motivo de manter as duas cópias do `metrics.go` (22/12/2026, 00:30)

- **Questão**: o mantenedor decidiu manter as duas cópias (decisão 7 da tabela acima); o critério de aceite 1 da issue pede o motivo registrado.
- **Opções**: as quatro da decisão (manter, módulo Go em `packages/`, alvo de sincronização, biblioteca de terceiros), já pesadas pelo mantenedor; aqui só se registra o porquê da escolhida.
- **Escolhida**: manter. Motivos conferidos no código: o repositório não tem módulo Go compartilhado, e os `Dockerfile` copiam só `go.*`, `cmd` e `internal` do serviço (`apps/backend/backoffice-bff/Dockerfile:16-21`); a rule `services-go` proíbe pacote `util` ou `common` (`apps/backend/.agents/rules/services-go.md:19`) e a promoção para `packages/` não cobre Go (`.agents/rules/file-organization.md`, item 3, só descreve pnpm e Gradle); o precedente de compartilhar com Go é copiar dado, e não código (`contracts:sync-go`, `packages/contracts/project.json:19`); o módulo compartilhado mexeria nos dois `Dockerfile`, no build Lambda do `backoffice-bff`, no cache de `go.sum` do CI, no `gomodTidy` do Renovate, no Nx e no Sonar, por 101 linhas que só diferem no nome do serviço (`metrics.go:15`). O risco de as cópias divergirem fica registrado: só o `backoffice-bff` tem `metrics_test.go`. Nenhum arquivo Go muda nesta issue. **Fonte**: decisão do mantenedor de 22/12/2026 00:05; retorno do agente de mapeamento (item 3 e decisão 1 da #80).
- **Por quê**: é o motivo da decisão do mantenedor: o módulo compartilhado custaria mais (dois `Dockerfile`, o build Lambda, o cache do CI, o Renovate, o Nx e o Sonar) do que 101 linhas que só diferem num nome; o risco de divergência fica registrado.

### O `FlociCapacityTest` leva o ajuste de Javadoc da #79 (22/12/2026, 00:30)

- **Questão**: o `FlociCapacityTest` é da #80 (o `ChangeRecord` vira `StreamRecord`) e a #79 pede a troca do nome antigo `FlociFollowChildrenTest` no Javadoc dele.
- **Opções**: 1) trocar o nome no mesmo arquivo, pelo dono dele; ganha: um arquivo, uma mão; perde: as outras ocorrências do nome antigo ficam com a #79; 2) deixar para a #79; perde: dois PRs editam o mesmo arquivo.
- **Escolhida**: 1, por `FlociParentFollowsChildrenTest`, a classe que prova a leitura do stream; só a linha 112 muda. **Fonte**: instruções de quem orquestra a entrega; retorno do agente de mapeamento da #79 (item sobre textos desatualizados).
- **Por quê**: o arquivo já é da #80 pela troca do `ChangeRecord`, e uma só mão nele evita dois PRs no mesmo arquivo; as demais ocorrências do nome antigo ficam com a #79.

### A divisão dos arquivos por declaração, com os importadores reescritos por script (22/12/2026, 00:30)

- **Questão**: cada divisão de arquivo troca o caminho de import em dezenas de arquivos (39 só no `blocks.ts`), e a validação desta rodada não tem `typecheck`.
- **Opções**: 1) um script que separa o arquivo por declaração, exporta o que passa a ser usado entre os arquivos novos, recusa ciclo de import e reescreve cada importador (inclusive os multilinha e os specs), conferido depois pelo `tsc`; ganha: nenhum import esquecido e a mão única garantida; perde: o resultado passa pelo formatador do Biome; 2) editar à mão; perde: 39 importadores e a chance de um import de tipo errado, que o Vitest não pega; 3) reexportar do arquivo antigo; perde: é barrel, proibido pela rule `file-organization`.
- **Escolhida**: 1. **Fonte**: `.agents/rules/file-organization.md` (sem barrel, a dependência aponta para dentro); `biome.json` (`noImportCycles`).
- **Por quê**: são dezenas de importadores (39 só no `blocks.ts`); o script garante nenhum import esquecido e a mão única, e o `tsc` confere o tipo que o Vitest não pega; reexportar seria barrel.

### `readDuration` fica com o legado, e não com os leitores simples (22/12/2026, 00:30)

- **Questão**: o plano do `draft-fields.ts` põe `readDuration` em `draft-reading.ts` e `legacyDuration` em `draft-legacy.ts`, mas o `readDuration` chama o `legacyDuration`, e o `draft-legacy.ts` importa o `Reading` do `draft-reading.ts`: seria um ciclo.
- **Opções**: 1) `readDuration` vai para `draft-legacy.ts`, ao lado de `readChannel` e `readOutcome`, que também aceitam o formato antigo; ganha: mão única (`draft-fields` -> `draft-structures` e `draft-legacy` -> `draft-reading`); perde: o arquivo do legado ganha 12 linhas; 2) `legacyDuration` vai para `draft-reading.ts`; perde: o legado se espalha por dois arquivos; 3) um quinto arquivo; perde: arquivo novo por uma função.
- **Escolhida**: 1. **Fonte**: `draft-fields.ts` antes da divisão (`readDuration` chama `legacyDuration`); plano de divisão aprovado em 22/12/2026 00:05, no que não conflita com a mão única.
- **Por quê**: é a posição que mantém a mão única de import, sem ciclo, e o `readDuration` fica junto de `readChannel` e `readOutcome`, que também aceitam o formato antigo.

### Os componentes do `run-step-panel.tsx` ganham o prefixo `RunStep` (22/12/2026, 00:30)

- **Questão**: `StepRecords`, `Connections`, `Owner` e `Exceptions` eram privados do arquivo; ao irem para `run-step-records.tsx` e `run-step-links.tsx`, passam a ser exportados.
- **Opções**: 1) renomear para `RunStepRecords`, `RunStepConnections`, `RunStepOwner` e `RunStepExceptions`, como o plano da divisão e os irmãos da pasta (`RunStepItems`, `RunStepTimers`, `RunStepSignals`); ganha: nome único e coerente com o arquivo; perde: o painel muda 4 nomes; 2) exportar com o nome curto; perde: `Owner` e `Exceptions` genéricos no escopo do módulo.
- **Escolhida**: 1. **Fonte**: nomes dos irmãos em `viewer/` (`run-step-items.tsx`, `run-step-timers.tsx`, `run-step-signals.tsx`).
- **Por quê**: o nome fica único e coerente com os irmãos da pasta, e evita `Owner` e `Exceptions` genéricos no escopo do módulo.

### O `RunLevels` vira hook e componente, com o corpo movido sem mudança (22/12/2026, 00:30)

- **Questão**: o `RunLevels` tem 232 linhas, acima da referência de ~80 de função; separar só o arquivo não resolveria.
- **Opções**: 1) `use-run-levels.ts` com o estado e os manipuladores, `run-levels.tsx` com o desenho e `run-arrangement.ts` com as funções puras, como no plano aprovado; os corpos saem sem alteração, e o `process-run-viewer.tsx` mantém só a entrada, o `'use client'` e o CSS do React Flow; ganha: o componente de desenho fica com ~80 linhas e o comportamento não muda; perde: o hook ainda tem ~190 linhas, acima da referência de função; 2) quebrar o hook em vários hooks; perde: o `openStep` e o `openLevel` mexem nos três estados (nível aberto, arrumações e foco), e separar exige repassar setters, uma mudança de código que o plano não aprovou.
- **Escolhida**: 1; o tamanho do hook vai para os problemas em aberto. **Fonte**: `process-run-viewer.tsx` antes da divisão; `.agents/rules/file-size-limits.md` (não quebrar módulo de forma mecânica); skill `skill-react-component-structure`.
- **Por quê**: dividir só o arquivo não resolveria a função de 232 linhas; o hook com o estado e o componente com o desenho mantêm o comportamento, e quebrar o hook pediria repassar setters, mudança fora do plano aprovado.

> Nota de registro: nem toda entrada foi gravada antes da edição que ela rege. As entradas das 00:12 (o mapa e o nome do plano) e das 00:15 às 00:17 (o código comum do `StreamHandler`, o que não entra na lib, a categoria do log, os testes e o gerador) vieram antes das edições. As demais foram gravadas depois de a edição estar feita, e antes de qualquer commit ou validação: a ordem do `access` e os testes dela, o auxiliar do `ProcessRun`, a constante da sessão expirada e o teste do texto (00:21); o motivo do `metrics.go`, o Javadoc do `FlociCapacityTest`, o script de divisão, o `readDuration`, o prefixo `RunStep` e o `RunLevels` (00:30, tomadas entre 00:22 e 00:30, enquanto as divisões eram aplicadas); e as entradas de validação, do tamanho do `task-contract-readers.ts` e do nome dos specs (a partir das 01:06).

### Como validar (22/12/2026, 01:06)

- **Questão**: os alvos do CI e o e2e são de quem orquestra, mas as divisões trocam o caminho de import em dezenas de arquivos, e o Vitest não confere tipo.
- **Opções**: 1) uma rodada pelo `heavy-run` com o Biome (`check --write`) nos arquivos alterados, o `tsc --noEmit` do `backoffice` e do `backoffice-e2e`, o Vitest dos specs dos arquivos alterados e dos vizinhos deles, e o Gradle (`spotlessApply` e os testes das classes alteradas, mais a compilação dos testes do Floci do `board-consumer`); ganha: pega o import de tipo errado, que o Vitest não pega, e confere o que mudou sem a suíte inteira; perde: o `tsc` se parece com o `typecheck` do CI e pesa na fila; 2) só Vitest e Gradle; perde: um import de tipo errado só apareceria na esteira; 3) a suíte inteira; perde: proibido pela regra de uso de recursos, e nada novo a aprender.
- **Escolhida**: 1. Além disso, um script próprio conferiu que cada nome importado dos módulos alterados existe no arquivo de destino (1069 imports, 0 erros), porque o `tsc` do painel exclui os specs. **Fonte**: `.agents/rules/agent-orchestration.md` (validação por agente); `apps/frontend/backoffice/tsconfig.json` (`exclude` dos specs).
- **Por quê**: o import de tipo errado só o `tsc` pega, e a divisão troca o caminho em dezenas de arquivos; a suíte inteira é proibida e não ensinaria nada novo.

### Troca de abordagem depois da falha da primeira rodada (22/12/2026, 01:06)

- **Questão**: na primeira rodada, o Gradle passou, mas o `tsc` recusou `--incremental false` (TS6379: projeto composto) e o Vitest não achou arquivo, porque o filtro levava o prefixo `apps/frontend/backoffice/` e o Vitest roda de dentro do projeto.
- **Opções**: 1) repetir só o `tsc` (com `--tsBuildInfoFile` fora do repositório) e o Vitest (com o caminho relativo ao projeto); ganha: o Gradle e os arquivos continuam como estavam, e nenhum arquivo foi editado entre as rodadas; 2) repetir tudo; perde: tempo de fila sem informação nova.
- **Escolhida**: 1. Resultado: `tsc` dos dois projetos sem erro, Vitest com 47 arquivos e 605 testes passando, Gradle com `outbox`, os três consumers, `access-core`, `access` e `run-core` passando. **Fonte**: saída do `tsc` (TS6379) e do Vitest (`No test files found`) da primeira rodada.
- **Por quê**: o Gradle e os arquivos continuavam como estavam e nenhum arquivo foi editado entre as rodadas, então repetir só o que falhou dá a mesma informação sem a fila.

### `task-contract-readers.ts` fica com 301 linhas (22/12/2026, 01:06)

- **Questão**: depois do Biome expandir os imports, o arquivo dos leitores do `task` ficou com 301 linhas, a uma linha da referência de ~300.
- **Opções**: 1) manter; ganha: o plano aprovado de dois arquivos por contrato (como `board`, `connection`, `process` e `webhook`) e a referência é heurística; perde: está no limite; 2) tirar os leitores de campo (`toField`, `toOption` e auxiliares) para um terceiro arquivo; perde: sai do plano aprovado e cria um conceito novo (leitores de campo da tarefa) que o `run-incident-contract` já importa de lá.
- **Escolhida**: 1, e o tamanho vai para os problemas em aberto. **Fonte**: `wc -l` do arquivo depois do Biome; `.agents/rules/file-size-limits.md` (os números são heurísticas).
- **Por quê**: a referência de ~300 é heurística e o plano aprovado tem dois arquivos por contrato; um terceiro arquivo criaria um conceito novo, fora do plano, por uma linha.

### O nome dos specs que seguem os módulos divididos (22/12/2026, 01:11)

- **Questão**: o `run-contract.spec.ts` foi renomeado para `run-contract-readers.spec.ts`, mas o `blocks.spec.ts` e o `fields.spec.ts` passaram a testar código de outros arquivos.
- **Opções**: 1) `git mv blocks.spec.ts block-specs.spec.ts`, que só testa o catálogo do `block-specs.ts`, e manter o `fields.spec.ts` inteiro; ganha: cada spec com o nome do módulo que testa onde isso é possível sem editar o conteúdo; perde: o `fields.spec.ts` continua com a validação e a leitura juntas; 2) dividir o `fields.spec.ts` em `field-validation.spec.ts` e `field-parsing.spec.ts`; perde: os campos de exemplo (`note`, `reason`, `amount` e outros) são compartilhados pelos quatro `describe`, então a divisão pede duplicar ou criar um arquivo de apoio, e o plano aprovado a deixa como opcional; 3) não renomear nenhum; perde: o `blocks.spec.ts` ficaria com o nome de um arquivo que só tem tipos. O `draft-fields.spec.ts` não muda: o `sanitizeBlockData` continua no `draft-fields.ts`.
- **Escolhida**: 1. **Fonte**: `fields.spec.ts` (campos de exemplo nas linhas 4 a 34, usados pelos `describe` de validação e de leitura); `.agents/rules/testing-conventions.md` (o teste fica ao lado do código); retorno do agente de mapeamento (itens 7 e 14 da #80).
- **Por quê**: cada spec leva o nome do módulo que testa onde isso não exige editar o conteúdo; dividir o `fields.spec.ts` pediria duplicar os campos de exemplo ou criar um arquivo de apoio.

## Correções da revisão adversarial

A revisão adversarial da entrega (aprovada com ressalvas: 3 achados importantes e 6 menores) voltou em 22/12/2026. Cada decisão desta seção foi gravada antes da edição que ela rege, com a hora em que foi tomada.

### O que cada achado da revisão vira (22/12/2026, 01:52)

- **Questão**: o mantenedor mandou seguir pelos caminhos recomendados, sem interromper a entrega; os achados são o registro não incremental, os motivos de ficar fora da issue #80, a validação ainda parcial, a categoria do log fora do plano, o Javadoc do `Workspace.BY_NAME`, o tamanho de `useRunLevels` e de `task-contract-readers.ts`, a falta de `Por quê` nas entradas, o rodapé `Refs #80` e as pendências de outro dono.
- **Opções**: 1) corrigir na causa o que é código ou documento desta worktree e seguro; registrar como decisão o que fica; passar a quem orquestra, com o texto pronto, o que só a esteira do lote, o Sonar, o e2e, o GitHub ou o rebase de fechamento resolvem; ganha: nada fica sem dono e nada fora da worktree é tocado; perde: três achados dependem de um passo de quem orquestra; 2) corrigir tudo aqui, inclusive comentar na issue, abrir issues e reescrever os commits; perde: age fora da worktree, no GitHub e no histórico, sem pedido.
- **Escolhida**: 1. **Fonte**: retorno do revisor adversarial (achados 1 a 9 e a checagem dos critérios de aceite); `.agents/rules/agent-orchestration.md` (os alvos do CI e o e2e são de quem orquestra).
- **Por quê**: cada achado tem um dono claro, e a regra de orquestração tira do agente o que mexe na esteira, no GitHub e na história compartilhada.

### O registro não incremental desta entrega (22/12/2026, 01:52)

- **Questão**: a revisão aponta que a maioria das entradas da entrega foi gravada depois da edição que rege, contra a rule `decision-report`; a nota de registro acima já diz isso.
- **Opções**: 1) manter a nota como está, sem mudar nenhum horário, acrescentar esta entrada e levar o desvio ao corpo do PR; ganha: o registro continua honesto; perde: o desvio fica, porque o passado não se refaz; 2) reescrever os horários ou as ordens das entradas antigas; perde: falsifica o registro e a rule proíbe reconstruir depois do fato; 3) apagar ou suavizar a nota; perde: esconde o desvio.
- **Escolhida**: 1. A partir desta seção, cada entrada é gravada antes da edição que ela rege; o corpo do PR cita o desvio (passo de quem orquestra). **Fonte**: `.agents/rules/decision-report.md` (registro incremental e a proibição de reconstruir opções sem fonte); a nota de registro desta página.
- **Por quê**: o desvio já aconteceu e a única resposta honesta é declará-lo e não repeti-lo.

### Os motivos de ficar, na issue #80 (22/12/2026, 01:52)

- **Questão**: o critério de aceite 1 pede cada duplicação removida "ou registrada aqui com o motivo de ficar", e "aqui" é a issue #80; os motivos de ficar estão neste relatório, e a issue não tem comentário nenhum.
- **Opções**: 1) o relatório é a fonte durável e quem orquestra posta na issue um comentário curto com os motivos e o link para as entradas, antes de dar o critério por atendido; ganha: o comentário é uma ação do GitHub que o agente da worktree não faz, e o texto já vai pronto; perde: o critério só fecha depois desse passo; 2) comentar na issue daqui; perde: ação externa à worktree, sem pedido; 3) copiar os motivos para o corpo da issue; perde: duplica o relatório.
- **Escolhida**: 1. Os motivos de ficar são quatro: `metrics.go` (entrada "O motivo de manter as duas cópias do `metrics.go`"), o `StreamHandler` do `integration-consumer` e a constante `UNAUTHORIZED = 401` (as duas entradas seguintes) e o `LoggedChanges` (entrada "O que não entra na lib"); o texto da categoria do log está na entrada "A categoria do log passa a ser a da lib". **Fonte**: corpo da issue #80 (critérios de aceite), lido com `gh issue view 80`; retorno do revisor adversarial.
- **Por quê**: o comentário na issue muda estado fora da worktree, e a decisão de quando postar é de quem orquestra a entrega.

### O `StreamHandler` do `integration-consumer` fica fora (motivo, 22/12/2026, 01:52)

- **Questão**: a decisão 8 do mantenedor deixou o `StreamHandler` do `integration-consumer` fora, mas o motivo conferido no código não está numa entrada.
- **Opções**: 1) fora (recomendada, decidida pelo mantenedor); ganha: o `StreamBatch` abre um `LogContext` por registro, com as chaves de correlação no MDC, e loga a falha como `Stream record failed`, e o handler do `integration` não faz nenhuma das duas coisas (loga `Stream change failed`, sem MDC); levá-lo ao `StreamBatch` mudaria o MDC e o texto do log do `integration-consumer`, e a issue pede para não mudar comportamento; perde: a variante fica no repositório; 2) dentro, com o mesmo `StreamBatch`; perde: muda o log de outro serviço e o escopo da issue.
- **Escolhida**: 1. **Fonte**: `apps/backend/integration/consumer/.../adapters/in/stream/StreamHandler.java:64-69` (log de falha sem MDC); `packages/outbox/src/main/java/dev/processplatform/outbox/StreamBatch.java:68-69` e `:79-82` (`LogContext` por registro e o texto da falha); decisão do mantenedor de 22/12/2026 00:05.
- **Por quê**: a diferença é de comportamento observável (MDC e texto do log), e a issue só tira duplicação sem mudar comportamento.

### A constante `UNAUTHORIZED = 401` fica fora (22/12/2026, 01:52)

- **Questão**: `const UNAUTHORIZED = 401` se repete em 10 arquivos de `apps/frontend/backoffice/src/shared/api`; a escolha de deixá-la fora foi tomada na implementação (o plano diz só "só reportados") e não tem entrada própria, e as opções da época não estão registradas na fonte.
- **Opções**: 1) fora, reportada como achado do Escoteiro; ganha: a issue lista o texto da sessão expirada e não o número do status, e a constante é uma linha por módulo, sem efeito para o usuário; perde: a repetição fica; 2) `UNAUTHORIZED` ao lado do `SESSION_EXPIRED_MESSAGE`, em `shared/api/api-result.ts`, usada pelos 10 arquivos; perde: amplia o escopo da issue e mexe de novo nos mesmos arquivos de produção.
- **Escolhida**: 1. Motivo conferido agora, no código. **Fonte**: `rg 'const UNAUTHORIZED = 401'` em `apps/frontend/backoffice/src` (10 arquivos); corpo da issue #80 (a lista de escopo não cita a constante); plano, seção "Fora do escopo".
- **Por quê**: não está na lista da issue e não muda nada que o usuário veja; unificar fica para uma issue do Escoteiro.

### O `Por quê` nas 22 entradas anteriores (22/12/2026, 01:52)

- **Questão**: as 22 entradas gravadas até a validação têm Questão, Opções, Escolhida e Fonte, mas não o campo `Por quê` que a rule `decision-report` pede.
- **Opções**: 1) acrescentar uma linha `Por quê` curta a cada entrada, tirada do ganha e do perde já escritos nela, sem mudar horário, escolha nem texto; ganha: o formato da rule, sem inventar nada; perde: as linhas são de hoje, e não do momento de cada escolha (a hora desta entrada diz isso); 2) alinhar com o mantenedor que o formato sem `Por quê` basta; perde: a rule pede o campo, e os relatórios GH-75, GH-76 e GH-77 têm a mesma lacuna; 3) reescrever as entradas; perde: falsifica o registro.
- **Escolhida**: 1. As linhas `Por quê` das 22 entradas foram acrescentadas às 01:53 de 22/12/2026, e não no momento de cada escolha. **Fonte**: `.agents/rules/decision-report.md` (cada entrada com Opções, Escolhida e Por quê); retorno do revisor adversarial (achado 7).
- **Por quê**: cumpre o formato da rule com o que o relatório já dizia, sem mexer no passado.

### A mudança da categoria do log entra no plano (22/12/2026, 01:52)

- **Questão**: o plano promete "sem mudar comportamento", mas a categoria do logger do laço do stream mudou, e isso só está na entrada "A categoria do log passa a ser a da lib".
- **Opções**: 1) acrescentar ao plano, na linha do objetivo e no escopo 3, a mudança da categoria e o que continua igual; ganha: o plano diz tudo o que muda; perde: uma frase a mais; 2) deixar só no relatório; perde: o plano e o corpo do PR prometem mais do que a entrega faz.
- **Escolhida**: 1. O corpo do PR repete a frase (passo de quem orquestra). **Fonte**: `StreamBatch.java:37` (`Logger.getLogger(StreamBatch.class)`) e `:51` e `:80` (os textos); retorno do revisor adversarial (achado 4).
- **Por quê**: quem filtrar log pela categoria antiga precisa achar o aviso no plano, e a promessa de "sem mudar comportamento" fica exata.

### O Javadoc de `Workspace.BY_NAME` diz onde a ordem vale (22/12/2026, 01:52)

- **Questão**: o Javadoc diz que `BY_NAME` é "a ordem de toda listagem" e que a porta `Workspaces` o usa; mas a porta é uma interface, e o índice do DynamoDB ordena pela chave `NAME#<normalizado>#<id>`, que diverge do comparador quando um nome é prefixo de outro e continua com um caractere abaixo de `#` (como `ab` e `ab c`).
- **Opções**: 1) corrigir o Javadoc para o que vale (o caso de uso `ListMyWorkspaces` e os repositórios em memória de teste) e citar a divergência do índice e o `AccessTableTest` que a fixa; ganha: o comentário deixa de prometer o que o índice não cumpre; perde: o Javadoc fica maior; 2) mudar a chave do índice para ordenar como o comparador; perde: exige migração dos dados gravados e muda comportamento, fora da issue; 3) deixar o Javadoc como está; perde: o comentário é falso.
- **Escolhida**: 1. A divergência (que também contradiz o texto da porta `Workspaces`, que promete ordem por nome nas leituras) vai ao mantenedor como achado do Escoteiro, por quem orquestra. **Fonte**: `Workspace.java:17-22`, `AccessTable.java:73-80`, `AccessTableTest.java:25-37`, `Workspaces.java` (Javadoc da porta); retorno do revisor adversarial (achado 5).
- **Por quê**: corrigir o comentário é seguro e é o que a issue permite; consertar a ordem do índice é decisão de comportamento e de migração, do mantenedor.

### O tamanho de `useRunLevels` e de `task-contract-readers.ts` (22/12/2026, 01:52)

- **Questão**: `useRunLevels` tem 190 linhas, acima da referência de ~80 de função, e `task-contract-readers.ts` tem 301 linhas, a uma da referência de ~300; a rule `file-size-limits` manda avisar e propor a decomposição, e as duas já estavam nos problemas em aberto, sem a proposta.
- **Opções**: 1) manter os dois como estão, por serem heurísticas e por estarem no plano aprovado, e registrar a proposta de divisão para uma issue do Escoteiro; ganha: o corpo movido continua idêntico, sem mudança de comportamento; perde: os dois ficam no limite; 2) dividir agora; perde: o `useRunLevels` pede repassar setters entre hooks, mudança de código fora do plano aprovado, e o arquivo dos leitores ganharia um conceito novo.
- **Escolhida**: 1. Proposta para a issue: no `useRunLevels`, um hook de navegação (`openPath`, `crumbs`, `path`, `level`, `focus`, `askFocus`, `openLevel`) e um de arrumação (`arrangements`, `arrange`, `handleNodesChange`, `selectBlock`, `resizeLaneOnScreen`, `organize`, `restore`, `rearranged`), com o `openStep` na junção (muda o nível aberto e arruma o bloco), recebendo `key`, `drawn` e as arestas do nível; no `task-contract-readers.ts`, os leitores de campo (`toField`, `toOption` e auxiliares) para um `task-field-readers.ts`, que o `run-incident-contract.ts` já importa de lá. **Fonte**: `use-run-levels.ts:67-255`; `wc -l` de `task-contract-readers.ts`; `.agents/rules/file-size-limits.md`; retorno do revisor adversarial (achado 6).
- **Por quê**: a rule pede para avisar e propor, e não para dividir de forma mecânica; a divisão é trabalho com o seu próprio teste.

### O rodapé `Refs #80` e a divisão em commits por projeto (22/12/2026, 01:52)

- **Questão**: os 10 commits da entrega terminam em `Refs #80`, e nenhum commit da `main` tem rodapé (a issue se liga pelo `Closes #<n>` do PR); e a divisão em commits por projeto, com a constante da sessão e as 7 divisões do painel juntas no `d421ff68e` (82 arquivos), não tem entrada.
- **Opções**: 1) manter os commits como estão e tirar o rodapé no rebase de fechamento do lote, que já reescreve a história para o PR; ganha: os hashes que quem orquestra acompanha não mudam agora; perde: o rodapé fica até lá; 2) reescrever os 10 commits agora; perde: muda os hashes sem ganho de comportamento; 3) aceitar o rodapé; perde: foge do padrão dos 824 commits da `main`. Sobre a junção no `d421ff68e`: as opções da época não estão registradas na fonte; o plano diz que cada projeto Nx tem o seu commit, e o `backoffice` ficou com um só, de 82 arquivos, que reverte os dois temas juntos.
- **Escolhida**: 1; separar o `d421ff68e` em dois commits, se o mantenedor quiser, é reescrita do rebase de fechamento. **Fonte**: `git log origin/main --grep='^Refs #'` (0 de 824); `git show --stat d421ff68e`; plano, seção "Como voltar atrás".
- **Por quê**: o rodapé não afeta o código nem o CI, e reescrever a história de uma branch acompanhada por outro agente é passo de quem a fecha.

### As pendências de outro dono (22/12/2026, 01:52)

- **Questão**: a revisão aponta três coisas fora da lista da #80: o gerador `dynamodb-stream` ainda emite a cópia de `StreamHandler`, `ChangeRecord` e `Changes` (`tools/serverless/README.md:235`, `docs/guides/servico-serverless.md:261`); a issue #80 não tem a label `area:shared`, embora `packages/outbox` mude; e o `board/consumer/README.md` também é editado pela #79.
- **Opções**: 1) registrar as três como pendência de quem orquestra, com a proposta: abrir a issue do gerador (o template passa a gerar o `StreamHandler` fino sobre o `StreamBatch`), pôr `area:shared` na #80 e conferir o rebase do README do `board-consumer` entre a #79 e a #80; ganha: cada passo tem dono; perde: a entrega não os fecha sozinha; 2) editar o gerador e os guias aqui; perde: fora da lista da issue e do dono da worktree, e muda o contrato do gerador sem alinhar.
- **Escolhida**: 1. **Fonte**: `tools/serverless/src/generators/service-java/files/dynamodb-stream/`; `gh issue view 80` (labels); `git diff -U0` do README do `board-consumer` nas duas branches (`@@ -56` na #80, `@@ -85` na #79), citado pelo revisor; entrada "O gerador `dynamodb-stream` fica como está".
- **Por quê**: label, issue nova e rebase entre branches são ações no GitHub e na história compartilhada, de quem orquestra.

### Como validar esta rodada de correções (22/12/2026, 01:52)

- **Questão**: o achado de validação pede `pnpm format:check`, `nx affected` de `lint`, `typecheck`, `test` e `build`, o e2e e o Sonar; as correções desta rodada tocam só dois documentos de `plans/backend/` e o Javadoc de `Workspace.java`.
- **Opções**: 1) uma rodada só, pelo `heavy-run`, com o Biome (`check --write`) nos dois documentos e o Gradle (`spotlessApply` e os testes do `access-core` e do `access` que citam `Workspace.BY_NAME`); deixar para a esteira do lote o `nx affected`, o e2e, o Floci e a análise do Sonar do delta; ganha: confere o que mudou, uma vez, sem a suíte inteira; perde: o critério de aceite 3 só fecha na esteira do lote; 2) rodar aqui o `nx affected` e o e2e; perde: os alvos do CI e o e2e são de quem orquestra, e a máquina esgotou a memória com validações em paralelo; 3) não validar o Javadoc; perde: um erro de Javadoc passaria até o `spotlessCheck` do CI.
- **Escolhida**: 1. A cobertura do `use-run-levels.ts` (256 linhas movidas) é medida pela análise do Sonar do delta: pela leitura do `process-run-viewer.spec.tsx`, cada manipulador do hook tem caso (organizar, restaurar, largura da raia, trilha, abrir o subprocesso, selecionar o bloco), e só o retorno antecipado do `openStep` sem grafo fica sem caso; se o Sonar mostrar abaixo de 90%, acrescentam-se casos ao `process-run-viewer.spec.tsx`, sem mexer nas asserções existentes. **Fonte**: `.agents/rules/agent-orchestration.md` (validação) e `.agents/rules/local-ci-first.md` (quadro da esteira); `process-run-viewer.spec.tsx`.
- **Por quê**: o que depende da esteira inteira, do e2e, do Floci e do Sonar não se resolve nesta worktree, e o relatório diz isso em vez de dar o critério por cumprido.

### O resultado da rodada de correções e o que fica para o lote (22/12/2026, 01:55)

- **Questão**: depois das correções, o que a rodada única de validação mostrou e o que o critério de aceite 3 ainda precisa da esteira do lote.
- **Opções**: 1) registrar o resultado e a lista do que fica para quem orquestra, sem dar o critério 3 por cumprido; ganha: o relatório diz o que foi e o que não foi conferido; perde: o critério só fecha na esteira do lote; 2) dar o critério 3 por cumprido com a rodada parcial; perde: o relatório afirmaria uma verificação que não houve.
- **Escolhida**: 1. A rodada, pelo `heavy-run` e com o `flock` da validação, conferiu: o Biome (`check --write`) nos dois documentos desta entrega, sem correção a aplicar; e o Gradle do `access-core`, com `spotlessApply` e o `WorkspaceTest` (3 testes, 0 falhas), depois da troca do Javadoc do `Workspace.BY_NAME`. O Biome do `pre-commit` conferiu a versão final dos dois documentos, com esta entrada, sem correções. Ficam para a esteira do lote: `pnpm format:check`, `pnpm nx affected` de `lint`, `typecheck`, `test` e `build`, um por chamada, o e2e do `backoffice-e2e` (os três arquivos do simulador não têm spec próprio), os testes do Floci do `board-consumer` (só compilados) e a análise do Sonar do delta, com a conferência da cobertura do `use-run-levels.ts`. **Fonte**: saída do `heavy-run` desta rodada (Biome sem correções, `BUILD SUCCESSFUL`, `WorkspaceTest` com 3 testes e 0 falhas no relatório do Gradle); entrada "Como validar esta rodada de correções".
- **Por quê**: o relatório não pode afirmar uma verificação que ninguém fez, e o critério 3 depende de alvos que a regra de orquestração reserva a quem orquestra.

### Pós-merge (22/12/2026, 10:48)

- A issue entrou no PR #101, o lote 2, com a #83, a #79, a #81, a #80 e a #78. A esteira rodou na máquina em partes, por memória; o e2e (322 verdes), o smoke do BFF e o `flociTest` do `board-consumer` passaram; a análise do Sonar do PR ficou com o gate OK (cobertura nova de 92,9%, duplicação de 1,2% e nenhum achado, depois de corrigir os dois achados da primeira análise).
- O PR entrou na `main` por rebase (às 10:48 (`914172ecb`), com 92 commits), com os checks verdes, e a issue fechou com o `Target date` de 22/12/2026.
- As worktrees do lote foram para a lixeira, e as branches locais foram apagadas.
