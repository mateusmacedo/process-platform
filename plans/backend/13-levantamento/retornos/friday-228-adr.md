# Retorno: ADR 0058 e revisão do ADR 0021 (fatia 9.2)

Situação: FINAL

Nada foi formatado nem validado. Só rodaram leituras (`rg`, `git diff`, `git show`, `git log`, `sed`), um script de conferência de links e de alinhamento das tabelas e uma busca na web.

## O que foi escrito

1. `docs/adr/0058-diretorio-do-espaco-e-candidatos-da-tarefa.md` (novo, 84 linhas): 12 decisões numeradas (5 do diretório, 7 da tarefa), 17 alternativas de uma linha, ganhos, custos e gatilho de revisão.
2. `docs/adr/0021-identidade-com-cognito-e-servico-access.md`: só o item 5 da Decisão ganhou duas frases (o `access` é dono do diretório, com link para o 0058; os grupos do diretório não são os do provedor). O resto foi lido inteiro e continua verdadeiro.
3. `docs/adr/README.md`: uma linha, a do 0058, depois da do 0056, com a mesma largura das vizinhas (230 colunas).

## Afirmação do ADR -> prova

Siglas: `AC` = `apps/backend/access/core/src/main/java/dev/processplatform/access/core`; `AA` = `apps/backend/access/src/main/java/dev/processplatform/access/adapters`; `TC` = `apps/backend/task/core/src/main/java/dev/processplatform/task/core`; `TA` = `apps/backend/task/src/main/java/dev/processplatform/task/adapters`; `TP` = `packages/task-persistence/src/main/java/dev/processplatform/task/persistence`; `FE` = `apps/frontend/backoffice/src`. "HEAD" é o código antes da 9.2, lido por `git show`.

### Contexto

| Afirmação                                                          | Prova                                                                                                       |
| ------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------- |
| O papel exige ao menos uma permissão                               | `AC/domain/model/Role.java:25`                                                                              |
| A tarefa tinha um responsável só: pessoa, papel ou qualquer membro | HEAD `TC/domain/model/HumanTask.java:47`; HEAD `TC/domain/model/TaskAssignee.java:52`, `:71`, `:90`         |
| O painel repetia a regra, com os papéis da pessoa                  | HEAD `FE/shared/process/task-handling.ts:37` a `:63`                                                        |
| O que o BPMN diz de quem executa a atividade                       | Só pelo desenho, D07 (`plans/backend/13-partes/09-recursos-e-interacao-humana.md:176`); ver "Não conferido" |

### Diretório (itens 1 a 5)

| Item | Afirmação                                                   | Prova                                                                                                                                                                                                                                           |
| ---- | ----------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1    | Grupo, cargo e unidade; a organização não é um tipo         | `AC/domain/model/GroupKind.java:8` a `:15`                                                                                                                                                                                                      |
| 1    | Não dá permissão; sem campo de hierarquia; o tipo não muda  | `AC/domain/model/DirectoryGroup.java:11` a `:22`, `:61`                                                                                                                                                                                         |
| 1    | Atributos em chave e valor de texto                         | `AC/domain/model/MemberAttributes.java:22`                                                                                                                                                                                                      |
| 1    | Nenhum outro serviço lê os atributos                        | `TA/out/rest/AccessClient.java:47`; `record Member` do `AccessClient` do `board` (`:47`); `process`, `run` e `integration` não têm `Member` nem `attributes` no cliente                                                                         |
| 2    | 1000 pessoas, pelo limite de 400 KB do item                 | `AC/domain/model/DirectoryGroup.java:25` a `:28`                                                                                                                                                                                                |
| 2    | 20 atributos, 200 caracteres, formato da chave              | `AC/domain/model/MemberAttributes.java:18`, `:24` a `:29`; `packages/process-graph/.../domain/model/DataKeys.java:26`                                                                                                                           |
| 2    | Só membro entra, com o convite pendente contando            | `AC/domain/model/Grants.java:235`; `apps/backend/access/README.md:58`                                                                                                                                                                           |
| 2    | Nome único por tipo, sem maiúsculas, `409 group_name_taken` | `AC/domain/model/DirectoryGroup.java:53`; `AA/out/persistence/DynamoGroups.java:116` a `:128`; `AA/in/rest/ErrorMapper.java:33`                                                                                                                 |
| 3    | Itens `GROUP#` e `GROUPNAME#`, com versão, em transação     | `AA/out/persistence/AccessTable.java:53`, `:54`, `:87`; `GroupItem.java:39`; `DynamoGroups.java:67` a `:101`                                                                                                                                    |
| 3    | Atributos no item do membro                                 | `AA/out/persistence/MembershipItem.java:63`                                                                                                                                                                                                     |
| 3    | Remoção numa transação; mais de 99 recusado                 | `AA/out/persistence/DynamoMemberships.java:32` a `:36`, `:91` a `:115`                                                                                                                                                                          |
| 3    | Sem tabela nem índice novo                                  | `git diff HEAD --stat -- infra` vazio                                                                                                                                                                                                           |
| 4    | `workspace:manage`, sem a regra de delegação                | `AC/domain/model/Grants.java:153` a `:178`                                                                                                                                                                                                      |
| 4    | Quem participa lê; o pendente não participa                 | `AC/domain/model/Grants.java:50` a `:57`; `AC/application/service/ResolveGrants.java:36`                                                                                                                                                        |
| 4    | Rotas da tabela                                             | `AA/in/rest/WorkspaceGroupsResource.java:38`, `:76`, `:105`, `:128`; `WorkspaceMembersResource.java:64`, `:112`, `:139`; `WorkspaceDetailsResponse.java:9`; `MemberResponse.java:20`; `apps/backend/access/serverless.yml` (os 4 eventos novos) |
| 4    | Remover membro pede `members:manage`                        | `AC/application/service/RemoveMember.java:35` a `:48`                                                                                                                                                                                           |
| 4    | Tela do espaço, e BFF que repassa                           | `FE/app/(painel)/administracao/espacos/espaco/workspace-screen.tsx:188`; `apps/backend/backoffice-bff/cmd/backoffice-bff/access_routes.go:29` a `:32`                                                                                           |
| 5    | As duas linhas, sem pessoa nem valor                        | `AA/in/rest/DirectoryLog.java:14` a `:19`, `:57` a `:68`                                                                                                                                                                                        |
| 5    | `workspaceId` e `operationId` no log                        | `AA/in/rest/RequestCapture.java:22` a `:43`; `DirectoryLog.java:36`                                                                                                                                                                             |

### Tarefa (itens 6 a 12)

| Item | Afirmação                                                                  | Prova                                                                                                                                                                              |
| ---- | -------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 6    | Consulta ao membro, com o `Bearer` de quem pede, sem guardar entre pedidos | `TA/out/rest/AccessPeople.java:25` a `:28`, `:60`; `TA/out/rest/AccessClient.java:33`                                                                                              |
| 6    | Só quando depende; a caixa sempre                                          | `TC/application/service/Callers.java:47`; `TC/application/service/ListMyTasks.java:57`                                                                                             |
| 6    | Prazos de 1 s e 5 s                                                        | `apps/backend/task/src/main/resources/application.properties:75`, `:76`                                                                                                            |
| 6    | `404` é "não participa"; o resto, `500 internal`                           | `TA/out/rest/AccessPeople.java:67` a `:70`; `packages/rest-errors/.../CommonErrorMapper.java:27`, `:46`                                                                            |
| 6    | O `access` não consulta o `task`                                           | `AC/application/service/DeleteGroup.java:18` a `:20`                                                                                                                               |
| 7    | De 1 a 20; `anyone` sozinho                                                | `TC/domain/model/TaskCandidates.java:25`, `:34` a `:45`                                                                                                                            |
| 7    | Tipos do candidato                                                         | `TA/in/rest/AssignmentRequest.java:40` a `:46`                                                                                                                                     |
| 7    | Assumir pede responder pela tarefa e `tasks:complete`                      | `TC/domain/model/HumanTask.java:278` a `:283`; `TC/application/service/ClaimTask.java:26`                                                                                          |
| 7    | Nasce com um candidato; despacho sem mudança                               | `TC/domain/model/HumanTask.java:167`; `packages/contracts/schemas/task.dispatched.v1.json:467` (`enum` `person` e `role`; opcional); `git diff HEAD` vazio em `packages/contracts` |
| 7    | A reatribuição troca tudo e solta a tarefa; a migração herda               | `TC/domain/model/HumanTask.java:317` a `:327`, `:209` a `:227`                                                                                                                     |
| 8    | Só as pessoas; `422` com `fields`                                          | `TC/application/service/AssignTask.java:25` a `:32`, `:87` a `:116`; `TA/in/rest/ErrorMapper.java:49`                                                                              |
| 9    | Primeiro no item; os outros em `CANDIDATE#`                                | `TP/TaskItem.java:79`, `:86`, `:107`, `:129`; `TP/CandidateItem.java:20` a `:56`                                                                                                   |
| 9    | Regravação e remoção na mesma transação                                    | `TP/DynamoTasks.java:155` a `:208`; `TP/CandidateItem.java:85`                                                                                                                     |
| 9    | `dynamodb:DeleteItem`                                                      | `apps/backend/task/serverless.yml:86`; `apps/backend/task/consumer/serverless.yml:58`                                                                                              |
| 9    | Partições, 4 por vez, sem repetir, leitura forte                           | `TC/application/service/ListMyTasks.java:63`; `TP/DynamoTasks.java:55`, `:270` a `:303`; `TP/TaskInbox.java:135` a `:162`                                                          |
| 9    | O `gsi4` já existia                                                        | `infra/terraform/envs/local/data/main.tf:177`                                                                                                                                      |
| 10   | `eligible` em toda tarefa devolvida, também na repetida                    | `TA/in/rest/TaskReplies.java:15` a `:38`; `TaskResponse.java:58`; `TaskAssignmentsResource.java:84` a `:89`                                                                        |
| 10   | Mesma regra de assumir e decidir; o que não diz                            | `TC/application/service/FindEligibleTasks.java:16` a `:26`; `HumanTask.java:247`, `:281`, `:353`                                                                                   |
| 10   | O painel usa `eligible`                                                    | `FE/shared/process/task-handling.ts:87`, `:95`; `FE/app/(painel)/quadro/details/use-step-tasks.ts:104`; `eligibilityOf` não existe mais em `FE`                                    |
| 11   | `candidates` nos dois fatos; antes, `assignee`                             | `TP/EventBodies.java:54`, `:77` a `:95`; HEAD `TP/EventBodies.java:50`, `:55`                                                                                                      |
| 11   | Internos, sem esquema                                                      | `TC/domain/model/TaskFact.java:11` a `:14`; `packages/contracts/schemas` não tem os dois                                                                                           |
| 11   | Histórico devolve como gravado; o painel lê as duas formas                 | `TA/in/rest/TaskActivityEntryResponse.java:23`; `FE/shared/process/task-activity-text.ts:53` a `:63`                                                                               |
| 12   | `activityState` e `actualOwner` derivados                                  | `TC/domain/model/ActivityState.java:24`; `HumanTask.java:255`, `:260`; ausentes em `TP/TaskItem.java:76` a `:120`                                                                  |
| 12   | Prioridade de 0 a 10, padrão 5, WS-HumanTask 1.1                           | `TC/domain/model/TaskPriority.java:3` a `:14`; `TP/TaskItem.java:117`                                                                                                              |
| 12   | `tasks:assign`, `task.prioritized.v1` e herança                            | `TC/application/service/ChangeTaskPriority.java:23`; `TaskFact.java:186`; `HumanTask.java:223`                                                                                     |

### Consequências

| Afirmação                                                   | Prova                                                                                                                         |
| ----------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- |
| Ler um membro ou o espaço lê todos os agrupamentos          | `AC/application/service/ViewMember.java:46`; `ViewWorkspace.java:46`; `DynamoGroups.java:50`                                  |
| O `board` usa a rota do membro                              | `AccessClient.java:33` do `board`                                                                                             |
| Teto do BFF de 1 para 5 MiB                                 | `access_routes.go:44`; HEAD `access_routes.go:38`                                                                             |
| Itens antigos legíveis                                      | `TP/TaskItem.java:174` a `:211`                                                                                               |
| Conferência não atômica; quem ficou no item reaparece       | `AC/application/service/UpdateGroup.java:50`; `ViewWorkspace.java:53`; `DirectoryGroup.java:71` a `:82`; `WorkspaceMember.of` |
| Agrupamento apagado: ninguém assume, e só `tasks:assign` vê | `TC/domain/model/TaskAssignee.java:113`; `HumanTask.java:265`                                                                 |
| Tarefa repetida entre páginas; o painel junta pelo ID       | `TP/TaskInbox.java:30` a `:33`; `FE/app/(painel)/processos/tarefas/use-my-tasks.ts:48`                                        |
| `500` com a mudança gravada; repetir devolve a tarefa       | `TaskAssignmentsResource.java:84` a `:89`; `TA/in/rest/Commands.java:52` a `:76`; `Callers.java:47`                           |
| Limite de 4 MB da transação                                 | `TP/CandidateItem.java:27` a `:31`                                                                                            |

As demais alternativas vêm das decisões D07, D08, D24, D25, D37 e D38 do desenho e das decisões dos retornos do `access` (1, 2, 3 e 11) e do `task` (2, 6 e 8) e, na última, das decisões 4 e 5 da entrada de 15:59 do relatório.

## Decisões

1. **Título.** Opções: manter o do pedido; ou alargar para citar os atributos da 9.1 (cobre o item 12; perde foco, e o arquivo já tem nome fixo). Escolhida: manter. Por quê: os atributos são um item de doze. Fonte: pedido, "O QUE ESCREVER", 1.
2. **O que da 9.1 é arquitetura.** Opções: nada (fica no README do `task`); ou um item com a derivação dos dois atributos, a escala e a herança da prioridade. Escolhida: um item. Por quê: a fonte de cada atributo e a escala são contrato da API. Fora ficaram o verbo da rota, o estado final e o filtro na tela, que são do README. Fonte: relatório, 15:59.
3. **Alternativa B da D08 (predicado CEL).** Opções: citar; ou deixar fora. Escolhida: fora. Por quê: ela é sobre filtrar por parâmetro, que não existe no código. A opção C (diretório externo) entrou, porque trata de onde o dado mora.
4. **Alternativa B da D37 (esperar uma issue).** Escolhida: fora. Por quê: é sobre processo de trabalho, e não arquitetura.
5. **Pontos que esperam o mantenedor.** Opções: só os do pedido; ou também os que o relatório marca com "Pede o mantenedor". Escolhida: também estes: formato da chave, quem lê os atributos, 200 caracteres por valor e o nome `activityState`. Sem número de decisão, porque ADR não cita plano. Fonte: relatório, 15:59 (1) e 18:20 (5, 6 e 7).
6. **O que o BPMN diz.** O pedido resume "indivíduo, grupo, cargo e unidade". Escolhida: a lista da D07 ("indivíduo, grupo, papel ou cargo organizacional e organização"). Por quê: a unidade é escolha da plataforma, e não do texto da norma que o desenho cita.
7. **Fatias seguintes.** O gatilho diz "cada entrega que mudar quem responde por uma tarefa ou quem lê o diretório", sem citar fatia nem recurso previsto. Fonte: "REGRA DO CONTEÚDO" do pedido.
8. **Uma frase a mais nos riscos**: estar num agrupamento não dá `tasks:complete`. Não estava nos retornos; sai de `ClaimTask.java:26`.

## Não conferido

- **Texto da especificação do BPMN**: a cópia não está nesta worktree, e fora dela eu não podia ler. A frase do Contexto se apoia só na D07. Uma busca na web não achou o texto literal. Se quiser certeza, confira a linha L7729 na cópia da especificação.
- **Tempo de leitura de um espaço grande**: não medido, e o ADR diz isso.
- **`request_completed` do `access` sem o espaço**: o retorno do `access` supõe isso por leitura. O ADR fala só das linhas escritas durante o pedido.
- **Nada foi visto rodando**: as afirmações são sobre o código, não sobre comportamento no Floci.

Suspeita descartada: `Uni.join().all` com lista vazia em `AssignTask.java:94` e `DynamoTasks.java:289` não trava. O `andFailFast` do Mutiny 3.3.0 trata esse caso (`UniJoin.java:142`).

## Trechos de outros ADRs que pedem mudança (não editados)

| Arquivo e linha                                                           | Trecho                                                                                  | Frase proposta                                                                                                                                                                                                                                                             |
| ------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `docs/adr/0040-topologia-de-mensagens-da-execucao.md:38`                  | "copia responsável, assunção e prazo para a tarefa nova"                                | "copia os candidatos, a assunção, o prazo e a prioridade para a tarefa nova ([ADR 0058](./0058-diretorio-do-espaco-e-candidatos-da-tarefa.md))"                                                                                                                            |
| `docs/adr/0049-migracao-de-execucoes-entre-versoes.md:28`                 | "a nova copia o responsável atual, a assunção e o prazo original"                       | "a nova copia os candidatos atuais, a assunção, o prazo original e a prioridade"                                                                                                                                                                                           |
| `docs/adr/0046-exclusao-de-workspace-e-evento-do-access.md:16`            | "Papéis e membros ficam intactos"                                                       | "Papéis, membros e agrupamentos do diretório ficam intactos"                                                                                                                                                                                                               |
| `docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md:22` | "comando que não consegue confirmar a permissão falha com erro controlado, sem efeito." | Acrescentar: "No `task`, a consulta que calcula o `eligible` da resposta vem depois da gravação: se ela falha, a resposta é `500` com a mudança gravada, e repetir com a mesma chave devolve a tarefa ([ADR 0058](./0058-diretorio-do-espaco-e-candidatos-da-tarefa.md))." |
| `docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md:19` | "por uma porta própria do núcleo (`People`, no `board`)"                                | Incompleto, não falso. Acrescentar: "No `task`, a mesma consulta traz também os papéis e os agrupamentos da pessoa."                                                                                                                                                       |

A prioridade nas duas primeiras linhas é da 9.1, já na `main`. Nos ADRs 0024, 0031, 0039 e 0043 não achei trecho que a 9.2 tenha tornado falso; o 0031 e o 0024 foram lidos inteiros, e o 0039, o 0040, o 0043, o 0046 e o 0049, só por busca de termos (responsável, `assignee`, candidato, prioridade, papel).

Fora dos ADRs, ainda descrevem a regra antiga no painel: `apps/frontend/backoffice/AGENTS.md:51` e `apps/frontend/backoffice/README.md:193`.

## Arquivos

- Criado: `docs/adr/0058-diretorio-do-espaco-e-candidatos-da-tarefa.md`
- Alterados: `docs/adr/0021-identidade-com-cognito-e-servico-access.md` (linha 41) e `docs/adr/README.md` (linha 96)
