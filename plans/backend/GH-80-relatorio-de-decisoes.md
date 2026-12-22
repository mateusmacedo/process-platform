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

### Nome do plano e do relatório (22/12/2026, 00:12)

- **Questão**: a issue é trabalho transversal da milestone `Escoteiros`, sem entrega numerada.
- **Opções**: 1) `GH-80-duplicacao-e-arquivos-grandes.md` e `GH-80-relatorio-de-decisoes.md` em `plans/backend/`; ganha: o formato que a rule `decision-report` pede para trabalho transversal; 2) arquivo numerado de entrega; perde: a issue não é entrega.
- **Escolhida**: 1. **Fonte**: `.agents/rules/decision-report.md` (trabalho transversal).

### Onde mora o código comum do `StreamHandler` (22/12/2026, 00:15)

- **Questão**: o `StreamHandler`, o `ChangeRecord` e o `Changes` são idênticos em `run-consumer`, `task-consumer` e `board-consumer`; a lib `packages/outbox` já guarda o `PublisherHandler` e o `SweepHandler`, que os cinco consumers indexam.
- **Opções**: 1) peças sem bean na lib (`StreamRecord`, `StreamChanges` e `StreamBatch`) e um `StreamHandler` fino (`@Named("stream")`) por consumer; ganha: não muda a descoberta do handler na Lambda, nem o `new StreamHandler(mapper, changes)` que os testes do Floci chamam; perde: sobra uma classe pequena por consumer; 2) bean `@Named("stream")` na lib, sem classe por consumer; perde: todo consumer que indexa a lib o descobre, e o `access-consumer` não tem implementação de `StreamChanges` e o `integration-consumer` já declara um `stream` (quebra de build e nome duplicado); 3) classe base abstrata na lib; perde: depende de a descoberta de handlers do `quarkus-amazon-lambda` ignorar classe abstrata, que ninguém conferiu.
- **Escolhida**: 1. **Fonte**: retorno do agente de mapeamento (decisão 3 da #80); `packages/outbox/build.gradle:9-15` (a lib é indexada só pelas aplicações de gatilhos); `PublisherHandler.java:41` (o `@Named("publisher")` por aplicação).

### O que não entra na lib (22/12/2026, 00:15)

- **Questão**: o `PublisherHandler` tem um laço parecido (para na primeira falha e responde `batchItemFailures`), e o `LoggedChanges` se repete em `run`, `task` e `integration`.
- **Opções**: 1) deixar os dois como estão e reportar; ganha: o `PublisherHandler` conta publicados e rejeitados e o `LoggedChanges` é o ponto de partida do gerador, e nenhum dos dois está na lista da issue; perde: sobra o `response` de 8 linhas repetido; 2) unificar o `response` na lib; perde: amplia o escopo e mexe num handler de produção que a issue não cita.
- **Escolhida**: 1, reportado como achado do Escoteiro. **Fonte**: `PublisherHandler.java:60-110`; texto da issue #80.

### A categoria do log passa a ser a da lib (22/12/2026, 00:16)

- **Questão**: o laço logava na categoria `dev.playground.<serviço>.consumer.adapters.in.stream.StreamHandler`; dentro da lib, a categoria vira `dev.playground.outbox.StreamBatch`.
- **Opções**: 1) aceitar a categoria nova, com os mesmos textos de log (`Stream batch handled` e `Stream record failed`); ganha: o laço fica sem parâmetro de logger; perde: um filtro por categoria deixaria de casar; 2) o `StreamHandler` fino passar o `Logger` dele; perde: um parâmetro a mais só para manter um nome que nada usa.
- **Escolhida**: 1. **Fonte**: busca nos `application.properties` dos consumers (só a categoria `dev.playground.metrics` é configurada), em `docs`, `infra` e no gerador: nada filtra pelo nome da classe nem pelo texto.

### Os testes do `StreamHandler` (22/12/2026, 00:17)

- **Questão**: os três consumers têm `StreamHandlerTest` e `StreamHandlerLogContextTest` idênticos (só muda o `package`).
- **Opções**: 1) os casos vão uma vez para o `StreamBatchTest` da lib, sem mudar asserção, e cada consumer fica com um `StreamHandlerTest` fino (a falha parcial pelo handler e as guardas de nulo) e o `StreamHandlerWiringTest`; ganha: a cobertura da lib vem dos testes da própria lib e o caso não se repete três vezes; perde: três testes saem dos consumers; 2) manter os seis testes em cada consumer só com os tipos renomeados; perde: a duplicação de teste fica, e a cobertura da lib continuaria sem teste próprio.
- **Escolhida**: 1. **Fonte**: o diff dos três `StreamHandlerTest` e `StreamHandlerLogContextTest` (só a linha do `package`); `sonar-project.properties` deixa `**/src/test/**` fora da análise, então a escolha é de manutenção, não de duplicação do Sonar.

### O gerador `dynamodb-stream` fica como está (22/12/2026, 00:17)

- **Questão**: o template `dynamodb-stream` do `nx-serverless` ainda gera a cópia completa do `StreamHandler`, do `ChangeRecord` e do `Changes`.
- **Opções**: 1) não editar o gerador e reportar; ganha: o `tools/serverless` não é da lista desta issue e os geradores têm spec próprio; perde: o próximo consumer gerado nasce com a cópia; 2) trocar o template pelo `StreamHandler` fino; perde: amplia o escopo e muda o contrato do gerador sem alinhar.
- **Escolhida**: 1, reportado como pendência para outra issue. **Fonte**: `tools/serverless/src/generators/service-java/files/dynamodb-stream/`.

### Onde mora o comparador da ordem por nome do `access` (22/12/2026, 00:21)

- **Questão**: a ordem por nome normalizado (sem espaços nas pontas, em minúsculas com `Locale.ROOT`, desempate pelo id) está escrita no `ListMyWorkspaces`, no `AccessTable.workspaceByName` (que monta a chave do índice) e nos dois `InMemoryWorkspaces`; as quatro formas são literalmente iguais.
- **Opções**: 1) `Workspace.normalizedName()` e `Workspace.BY_NAME` no registro do domínio, usados pelo caso de uso, pela tabela e pelos dois repositórios de teste; ganha: um único lugar, no núcleo, que a tabela e os testes já importam; perde: o registro ganha uma constante pública; 2) um comparador em classe própria do núcleo; perde: um arquivo a mais para uma regra de uma linha do próprio `Workspace`; 3) deixar a chave da tabela com a normalização própria e unificar só o comparador; perde: a normalização continuaria em dois lugares.
- **Escolhida**: 1. A chave do índice não muda: só a normalização passa a ser a do domínio. **Fonte**: retorno do agente de mapeamento (item 2 da #80); `Workspace.java`, `ListMyWorkspaces.java`, `AccessTable.java:73-80` e os dois `InMemoryWorkspaces` desta worktree.

### Testes da ordem do `access` (22/12/2026, 00:21)

- **Questão**: a chave do DynamoDB (`NAME#<normalizado>#<id>`) e o comparador divergem quando um nome normalizado é prefixo de outro e o caractere seguinte é menor que `#` (por exemplo `ab` e `ab c`); a divergência já existia.
- **Opções**: 1) um `WorkspaceTest` para a ordem e a normalização, e um `AccessTableTest` que documenta a divergência sem mudar a chave; ganha: a unificação fica coberta e a divergência fica escrita; perde: um teste que descreve um comportamento que talvez se queira consertar; 2) mudar a chave para ordenar como o comparador; perde: exige migração dos dados gravados e muda comportamento; 3) não escrever nada; perde: a divergência continua escondida.
- **Escolhida**: 1, e a divergência vai para os problemas em aberto. **Fonte**: `DynamoWorkspacesTest.ordersTheWorkspaceInTheIndexByItsNormalizedNameAndId`; retorno do agente de mapeamento (risco 3).

### O auxiliar de cópia do `ProcessRun` (22/12/2026, 00:21)

- **Questão**: o `ProcessRun` monta o record à mão em 3 criações (`start`, `startChild`, `startMigrated`) e em 6 cópias (`markSteps`, `closeMigrated`, `close`, `with`, `withActivations`, `withIncidents`); a issue fala em 9 cópias.
- **Opções**: 1) métodos privados por campo, como o `Card.withTitle` e o `Card.withChildren`: reaproveitar `with`, `withActivations` e `withIncidents`, e acrescentar `withSteps` (do `markSteps`) e `closedAs(Closing, Optional<RunId>)` (do `close` e do `closeMigrated`, que montam a mesma execução fechada e só diferem no `migratedTo`); ganha: segue a convenção do repositório e tira as três cópias de 7 linhas; perde: dois métodos privados novos; 2) um único método de cópia com todos os campos opcionais; perde: parâmetros nulos ou `Optional` de tudo, mais difícil de ler; 3) incluir também as 3 criações; perde: cada uma herda coisas diferentes e a leitura piora.
- **Escolhida**: 1; as criações e as montagens dos testes ficam como estão. **Fonte**: retorno do agente de mapeamento (item 5 da #80); `Card.withTitle` e `Card.withChildren` (`board-core`); `ProcessRun.java` desta worktree.

### Onde mora a constante da sessão expirada (22/12/2026, 00:21)

- **Questão**: o texto "Sua sessão expirou. Entre de novo para continuar." está em oito constantes `SESSION_EXPIRED` locais, no literal do `accessErrorMessage` e no JSX do estado `expired` do `default-layout.tsx`.
- **Opções**: 1) `SESSION_EXPIRED_MESSAGE` em `shared/api/api-result.ts`, ao lado de `API_ERROR_MESSAGES`, onde já moram os textos de tela de erro; ganha: nenhum arquivo novo, e o `default-layout` importa dali sem ciclo (a dependência de `layout` para `shared` é permitida); perde: um texto de 401 num módulo organizado por `ApiErrorKind`; 2) um arquivo `session-expired.ts` só com a constante; perde: um arquivo a mais para um conceito que o `api-result.ts` já acolhe.
- **Escolhida**: 1. **Fonte**: retorno do agente de mapeamento (decisão 6 da #80); `.agents/rules/file-organization.md` (item 4); `apps/frontend/backoffice/AGENTS.md` (sentido permitido das dependências).

### Teste do texto no estado `expired` (22/12/2026, 00:21)

- **Questão**: o `default-layout.spec.tsx` só confere os botões do estado `expired`, e nenhum spec confere o texto que o JSX mostra; a troca do literal pela constante ficaria sem rede nesse arquivo.
- **Opções**: 1) um teste novo que confere o texto no `alert`, sem mexer nos existentes; ganha: a troca fica coberta; perde: um teste a mais; 2) não acrescentar; perde: o arquivo que perdeu o literal fica sem cobertura do texto.
- **Escolhida**: 1. **Fonte**: `default-layout.spec.tsx` desta worktree; os specs dos módulos de erro continuam com o texto literal, como oráculo.

### O motivo de manter as duas cópias do `metrics.go` (22/12/2026, 00:30)

- **Questão**: o mantenedor decidiu manter as duas cópias (decisão 7 da tabela acima); o critério de aceite 1 da issue pede o motivo registrado.
- **Opções**: as quatro da decisão (manter, módulo Go em `packages/`, alvo de sincronização, biblioteca de terceiros), já pesadas pelo mantenedor; aqui só se registra o porquê da escolhida.
- **Escolhida**: manter. Motivos conferidos no código: o repositório não tem módulo Go compartilhado, e os `Dockerfile` copiam só `go.*`, `cmd` e `internal` do serviço (`apps/backend/backoffice-bff/Dockerfile:16-21`); a rule `services-go` proíbe pacote `util` ou `common` (`apps/backend/.agents/rules/services-go.md:19`) e a promoção para `packages/` não cobre Go (`.agents/rules/file-organization.md`, item 3, só descreve pnpm e Gradle); o precedente de compartilhar com Go é copiar dado, e não código (`contracts:sync-go`, `packages/contracts/project.json:19`); o módulo compartilhado mexeria nos dois `Dockerfile`, no build Lambda do `backoffice-bff`, no cache de `go.sum` do CI, no `gomodTidy` do Renovate, no Nx e no Sonar, por 101 linhas que só diferem no nome do serviço (`metrics.go:15`). O risco de as cópias divergirem fica registrado: só o `backoffice-bff` tem `metrics_test.go`. Nenhum arquivo Go muda nesta issue. **Fonte**: decisão do mantenedor de 22/12/2026 00:05; retorno do agente de mapeamento (item 3 e decisão 1 da #80).

### O `FlociCapacityTest` leva o ajuste de Javadoc da #79 (22/12/2026, 00:30)

- **Questão**: o `FlociCapacityTest` é da #80 (o `ChangeRecord` vira `StreamRecord`) e a #79 pede a troca do nome antigo `FlociFollowChildrenTest` no Javadoc dele.
- **Opções**: 1) trocar o nome no mesmo arquivo, pelo dono dele; ganha: um arquivo, uma mão; perde: as outras ocorrências do nome antigo ficam com a #79; 2) deixar para a #79; perde: dois PRs editam o mesmo arquivo.
- **Escolhida**: 1, por `FlociParentFollowsChildrenTest`, a classe que prova a leitura do stream; só a linha 112 muda. **Fonte**: instruções de quem orquestra a entrega; retorno do agente de mapeamento da #79 (item sobre textos desatualizados).

### A divisão dos arquivos por declaração, com os importadores reescritos por script (22/12/2026, 00:30)

- **Questão**: cada divisão de arquivo troca o caminho de import em dezenas de arquivos (39 só no `blocks.ts`), e a validação desta rodada não tem `typecheck`.
- **Opções**: 1) um script que separa o arquivo por declaração, exporta o que passa a ser usado entre os arquivos novos, recusa ciclo de import e reescreve cada importador (inclusive os multilinha e os specs), conferido depois pelo `tsc`; ganha: nenhum import esquecido e a mão única garantida; perde: o resultado passa pelo formatador do Biome; 2) editar à mão; perde: 39 importadores e a chance de um import de tipo errado, que o Vitest não pega; 3) reexportar do arquivo antigo; perde: é barrel, proibido pela rule `file-organization`.
- **Escolhida**: 1. **Fonte**: `.agents/rules/file-organization.md` (sem barrel, a dependência aponta para dentro); `biome.json` (`noImportCycles`).

### `readDuration` fica com o legado, e não com os leitores simples (22/12/2026, 00:30)

- **Questão**: o plano do `draft-fields.ts` põe `readDuration` em `draft-reading.ts` e `legacyDuration` em `draft-legacy.ts`, mas o `readDuration` chama o `legacyDuration`, e o `draft-legacy.ts` importa o `Reading` do `draft-reading.ts`: seria um ciclo.
- **Opções**: 1) `readDuration` vai para `draft-legacy.ts`, ao lado de `readChannel` e `readOutcome`, que também aceitam o formato antigo; ganha: mão única (`draft-fields` -> `draft-structures` e `draft-legacy` -> `draft-reading`); perde: o arquivo do legado ganha 12 linhas; 2) `legacyDuration` vai para `draft-reading.ts`; perde: o legado se espalha por dois arquivos; 3) um quinto arquivo; perde: arquivo novo por uma função.
- **Escolhida**: 1. **Fonte**: `draft-fields.ts` antes da divisão (`readDuration` chama `legacyDuration`); plano de divisão aprovado em 22/12/2026 00:05, no que não conflita com a mão única.

### Os componentes do `run-step-panel.tsx` ganham o prefixo `RunStep` (22/12/2026, 00:30)

- **Questão**: `StepRecords`, `Connections`, `Owner` e `Exceptions` eram privados do arquivo; ao irem para `run-step-records.tsx` e `run-step-links.tsx`, passam a ser exportados.
- **Opções**: 1) renomear para `RunStepRecords`, `RunStepConnections`, `RunStepOwner` e `RunStepExceptions`, como o plano da divisão e os irmãos da pasta (`RunStepItems`, `RunStepTimers`, `RunStepSignals`); ganha: nome único e coerente com o arquivo; perde: o painel muda 4 nomes; 2) exportar com o nome curto; perde: `Owner` e `Exceptions` genéricos no escopo do módulo.
- **Escolhida**: 1. **Fonte**: nomes dos irmãos em `viewer/` (`run-step-items.tsx`, `run-step-timers.tsx`, `run-step-signals.tsx`).

### O `RunLevels` vira hook e componente, com o corpo movido sem mudança (22/12/2026, 00:30)

- **Questão**: o `RunLevels` tem 232 linhas, acima da referência de ~80 de função; separar só o arquivo não resolveria.
- **Opções**: 1) `use-run-levels.ts` com o estado e os manipuladores, `run-levels.tsx` com o desenho e `run-arrangement.ts` com as funções puras, como no plano aprovado; os corpos saem sem alteração, e o `process-run-viewer.tsx` mantém só a entrada, o `'use client'` e o CSS do React Flow; ganha: o componente de desenho fica com ~80 linhas e o comportamento não muda; perde: o hook ainda tem ~190 linhas, acima da referência de função; 2) quebrar o hook em vários hooks; perde: o `openStep` e o `openLevel` mexem nos três estados (nível aberto, arrumações e foco), e separar exige repassar setters, uma mudança de código que o plano não aprovou.
- **Escolhida**: 1; o tamanho do hook vai para os problemas em aberto. **Fonte**: `process-run-viewer.tsx` antes da divisão; `.agents/rules/file-size-limits.md` (não quebrar módulo de forma mecânica); skill `skill-react-component-structure`.

> Nota de registro: nem toda entrada foi gravada antes da edição que ela rege. As entradas das 00:12 (o mapa e o nome do plano) e das 00:15 às 00:17 (o código comum do `StreamHandler`, o que não entra na lib, a categoria do log, os testes e o gerador) vieram antes das edições. As demais foram gravadas depois de a edição estar feita, e antes de qualquer commit ou validação: a ordem do `access` e os testes dela, o auxiliar do `ProcessRun`, a constante da sessão expirada e o teste do texto (00:21); o motivo do `metrics.go`, o Javadoc do `FlociCapacityTest`, o script de divisão, o `readDuration`, o prefixo `RunStep` e o `RunLevels` (00:30, tomadas entre 00:22 e 00:30, enquanto as divisões eram aplicadas); e as entradas de validação, do tamanho do `task-contract-readers.ts` e do nome dos specs (a partir das 01:06).

### Como validar (22/12/2026, 01:06)

- **Questão**: os alvos do CI e o e2e são de quem orquestra, mas as divisões trocam o caminho de import em dezenas de arquivos, e o Vitest não confere tipo.
- **Opções**: 1) uma rodada pelo `heavy-run` com o Biome (`check --write`) nos arquivos alterados, o `tsc --noEmit` do `backoffice` e do `backoffice-e2e`, o Vitest dos specs dos arquivos alterados e dos vizinhos deles, e o Gradle (`spotlessApply` e os testes das classes alteradas, mais a compilação dos testes do Floci do `board-consumer`); ganha: pega o import de tipo errado, que o Vitest não pega, e confere o que mudou sem a suíte inteira; perde: o `tsc` se parece com o `typecheck` do CI e pesa na fila; 2) só Vitest e Gradle; perde: um import de tipo errado só apareceria na esteira; 3) a suíte inteira; perde: proibido pela regra de uso de recursos, e nada novo a aprender.
- **Escolhida**: 1. Além disso, um script próprio conferiu que cada nome importado dos módulos alterados existe no arquivo de destino (1069 imports, 0 erros), porque o `tsc` do painel exclui os specs. **Fonte**: `.agents/rules/agent-orchestration.md` (validação por agente); `apps/frontend/backoffice/tsconfig.json` (`exclude` dos specs).

### Troca de abordagem depois da falha da primeira rodada (22/12/2026, 01:06)

- **Questão**: na primeira rodada, o Gradle passou, mas o `tsc` recusou `--incremental false` (TS6379: projeto composto) e o Vitest não achou arquivo, porque o filtro levava o prefixo `apps/frontend/backoffice/` e o Vitest roda de dentro do projeto.
- **Opções**: 1) repetir só o `tsc` (com `--tsBuildInfoFile` fora do repositório) e o Vitest (com o caminho relativo ao projeto); ganha: o Gradle e os arquivos continuam como estavam, e nenhum arquivo foi editado entre as rodadas; 2) repetir tudo; perde: tempo de fila sem informação nova.
- **Escolhida**: 1. Resultado: `tsc` dos dois projetos sem erro, Vitest com 47 arquivos e 605 testes passando, Gradle com `outbox`, os três consumers, `access-core`, `access` e `run-core` passando. **Fonte**: saída do `tsc` (TS6379) e do Vitest (`No test files found`) da primeira rodada.

### `task-contract-readers.ts` fica com 301 linhas (22/12/2026, 01:06)

- **Questão**: depois do Biome expandir os imports, o arquivo dos leitores do `task` ficou com 301 linhas, a uma linha da referência de ~300.
- **Opções**: 1) manter; ganha: o plano aprovado de dois arquivos por contrato (como `board`, `connection`, `process` e `webhook`) e a referência é heurística; perde: está no limite; 2) tirar os leitores de campo (`toField`, `toOption` e auxiliares) para um terceiro arquivo; perde: sai do plano aprovado e cria um conceito novo (leitores de campo da tarefa) que o `run-incident-contract` já importa de lá.
- **Escolhida**: 1, e o tamanho vai para os problemas em aberto. **Fonte**: `wc -l` do arquivo depois do Biome; `.agents/rules/file-size-limits.md` (os números são heurísticas).

### O nome dos specs que seguem os módulos divididos (22/12/2026, 01:11)

- **Questão**: o `run-contract.spec.ts` foi renomeado para `run-contract-readers.spec.ts`, mas o `blocks.spec.ts` e o `fields.spec.ts` passaram a testar código de outros arquivos.
- **Opções**: 1) `git mv blocks.spec.ts block-specs.spec.ts`, que só testa o catálogo do `block-specs.ts`, e manter o `fields.spec.ts` inteiro; ganha: cada spec com o nome do módulo que testa onde isso é possível sem editar o conteúdo; perde: o `fields.spec.ts` continua com a validação e a leitura juntas; 2) dividir o `fields.spec.ts` em `field-validation.spec.ts` e `field-parsing.spec.ts`; perde: os campos de exemplo (`note`, `reason`, `amount` e outros) são compartilhados pelos quatro `describe`, então a divisão pede duplicar ou criar um arquivo de apoio, e o plano aprovado a deixa como opcional; 3) não renomear nenhum; perde: o `blocks.spec.ts` ficaria com o nome de um arquivo que só tem tipos. O `draft-fields.spec.ts` não muda: o `sanitizeBlockData` continua no `draft-fields.ts`.
- **Escolhida**: 1. **Fonte**: `fields.spec.ts` (campos de exemplo nas linhas 4 a 34, usados pelos `describe` de validação e de leitura); `.agents/rules/testing-conventions.md` (o teste fica ao lado do código); retorno do agente de mapeamento (itens 7 e 14 da #80).
