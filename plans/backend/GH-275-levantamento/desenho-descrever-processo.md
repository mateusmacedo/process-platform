# GH-278: desenho de "Descrever processo"

Base: [plano da parte 3](../GH-275-partes/03-descrever-processo.md), issue #278, [ADR 0065](../../../docs/adr/0065-operacao-assistida-e-porta-de-inferencia.md), [desenho da base](./desenho-base-api.md) (seção 3), relatório de decisões (73, 78, 99, 101, 106 a 108). Evidência do editor: [levantamento](./levantamento-editor.md). Siglas `proc/`, `graph/` e `asst/` como lá.

Não se reabre: o desenho aparece parte por parte; pausar congela só a exibição; parar oferece "ficar com o que existe"; nada é gravado sem comando; aplicar é um passo do histórico; núcleo no `process-graph`; Convergência incluída; testes com o adaptador determinístico.

## 1. Visão geral

```text
"Novo processo" > "Descrever processo" > nome > rascunho vazio criado (comando explícito)
  > texto > POST /suggestions (intent=describeProcess) > partes chegam (camada de prévia)
  > perguntas, uma por vez > novo POST com answers > prévia final
  > marcar o que entra > resolver responsáveis > revalidar > "Aplicar ao rascunho" (1 passo)
  > a pessoa salva pelo botão de sempre
```

## 2. Serviço

### 2.1 Caso de uso

Não nasce caso de uso novo: `RequestSuggestion`, `AnswerSuggestion` e `DeliverPart` já tratam `describeProcess`, que exige `processes:read` e `processes:create` e a chave ligada (`RequestSuggestion.java:94-98`; `SuggestionIntent.java`). O que muda é o contrato das operações, a conferência e as instruções.

### 2.2 Operações

| Operação                           | Muda?                       | Uso no `describeProcess`         |
| ---------------------------------- | --------------------------- | -------------------------------- |
| `addStep`, `insertStep`            | aceitam `merge`             | blocos e convergência            |
| `addBranch`, `connect`, `addField` | não                         | ramos, ligações e formulário     |
| `setBranchComparison`              | não                         | condição do ramo                 |
| **`setDefaultBranch`**             | nova (`nodeId`, `branchId`) | "os demais vão para Compras"     |
| `setFieldRule`                     | não                         | "quando houver urgência"         |
| `setAssignee`                      | não                         | texto livre, resolvido no painel |

**E1. Convergência.** Opções: a) `merge` em `StepBlocks`; b) repetir a tarefa. Escolhida: a, já decidida pelo mantenedor (entrada 73). `merge` aceita várias entradas (`NodeTypes.java:293-295`).

**E2. Ramo padrão e decisão automática.** Sem isso, as regras de condição nem rodam (`DataRules.java:444-447`: `ruleIssues` só vale com `AUTOMATIC`), e a decisão do exemplo pediria uma pessoa. Opções: a) operação `setDefaultBranch`; b) o painel deduzir (o ramo sem comparação é o padrão); c) reaproveitar `required` de `addBranch`. Escolhida: a. É explícita, conferida pelo serviço e não dá sentido escondido a um campo. Na materialização, a decisão **criada pela proposta** que recebe `setBranchComparison` ou `setDefaultBranch` nasce com `automatic = true`. Decisão existente não muda de modo.

**E3. Conferência nova** (só `describeProcess`, no conjunto): todo ramo de decisão nova automática tem comparação ou é o padrão, ou há pergunta com o `nodeId` dela; `setDefaultBranch` cita ramo existente e respeita a seleção; o ramo padrão não tem comparação. Parte a parte, vale só a referência (o conjunto ainda está incompleto, como em `awaitingBranches`, `ProposedDesign.java:48-53`).

**E4. Instruções** (`ModelInstructions.DESCRIBE_PROCESS`): usar Convergência para reunir caminhos; marcar o ramo padrão; perguntar o destino do valor exato e da recusa; nunca supor alçada; todo bloco, ramo e campo com o trecho em `sourceExcerpt`.

### 2.3 Perguntas de lacuna

- Saem como partes `question` (`question`, `options`, `nodeId`), no bloco em que surgem (desenho da base 3.2).
- **E5. Como responder.** Opções: a) um novo pedido com todas as respostas em `answers` (contrato de hoje); b) responder no meio da geração (estado de espera, fila de retomada). Escolhida: a, sem máquina de estados nova. O painel pergunta uma por vez e envia quando as perguntas da rodada acabam. Pergunta que depende de outra vem na rodada seguinte ("mil" → destino do valor exato; "acima de mil" → parte `understanding` com a interpretação e segue). Cada rodada custa uma chamada e conta no teto de gasto.
- O texto original vai igual em todas as rodadas; a chave de idempotência é nova em cada uma.

### 2.4 Origem de cada bloco

**E6.** Opções: a) mostrar o `source` da operação; b) mostrar o `sourceExcerpt` da parte; c) o serviço recusar parte sem trecho. Escolhida: b: é o único conferido (`SuggestedParts.java:95-100`); c recusaria Início, Fim e Convergência, que o texto não nomeia. Bloco, ramo ou campo com trecho vazio vira pergunta da prévia:

- tarefa, aprovação, decisão, ramo e campo sem trecho: uma pergunta cada ("Isto não está na descrição. Manter?");
- Início, Fim e Convergência: **uma pergunta agrupada** ("Estes blocos fecham o fluxo e não vêm do texto. Manter?"). Pergunta por bloco seria ruído; rótulo sem pergunta descumpriria o critério.

A revisão (`revise_operation`) substitui também o trecho.

### 2.5 OpenAPI, tabela e mensagem

| Onde                                        | Mudança                                                                                                                                                                                                                                            |
| ------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `POST .../suggestions`                      | campo opcional `document` (objeto do rascunho em edição), lido pelo mesmo leitor de `ProcessDraftsAdapter`; entra no `requestHash` e no limite de tamanho do contexto; `400 invalid_input` se ilegível                                             |
| partes e `proposal`                         | `type` passa a aceitar `setDefaultBranch`; `kind` aceita `merge`                                                                                                                                                                                   |
| nova `POST .../suggestions/{id}/resolution` | cabeçalho `Idempotency-Key` obrigatório (toda escrita do `assistance`, `tools/ai/check-idempotency.mjs`, commit `abf1d6989`); corpo `{ resolution: applied \| partial \| discarded \| obsolete, validation: { errors, warnings } \| null }`, `204` |
| tabela                                      | atributos `resolution`, `resolvedAt`, `validationErrors`, `validationWarnings` no item da sugestão; sem índice novo                                                                                                                                |
| mensagem da fila                            | **nada**: continua só com os identificadores                                                                                                                                                                                                       |

**E7. Edição não salva.** Opções: a) exigir "Salvar" antes de pedir; b) enviar `document`. Escolhida: b: o critério manda combinar a edição não salva, o ADR 0065 já prevê e o núcleo já aceita (`RequestSuggestion.java:176-187`); a) gravaria sem a pessoa querer. O painel só envia `document` quando há edição não salva.

**E8. Desfecho.** Opções: a) rota no `assistance`; b) evento de navegador no BFF (`client_event_report.go:15-22`). Escolhida: a: o critério pede "a linha da sugestão", e só o dono liga o desfecho ao pedido e à intenção. Só quem pediu registra. A escrita é condicional (`attribute_not_exists(resolution)`): repetição igual responde `204` sem nova linha; desfecho diferente responde `409`. Cada sugestão tem um só desfecho; a rodada intermediária, só de perguntas, não registra.

## 3. Painel

### 3.1 Entrada

- "Descrever processo" no diálogo e no seletor de "Novo processo", só com a chave ligada e `processes:create`. Sem uma das duas, não renderiza.
- **E9. Rascunho inicial.** O "Novo processo" nasce com o desenho de exemplo (`process-workspace.tsx:144`). Opções: a) criar pelo caminho da descrição um documento vazio; b) criar com o exemplo e propor por cima. Escolhida: a: o botão diz "Criar rascunho e descrever", o documento é `{ version: 2, lanes: [], graph: vazio }`. O "Novo processo" de hoje não muda.
- A descrição é só para processo novo ou rascunho aberto pelo mesmo painel; o pedido sempre leva `base.processId`.

### 3.2 Camada de prévia

- A prévia é estado próprio (`proposal preview`), desenhado sobre o rascunho; **não** entra no `History` até "Aplicar". Blocos da prévia não são arrastáveis nem editáveis.
- Função pura `materialize(document, parts) -> { document, pending, origins }`, usada pela prévia e pelo aplicar, para os dois nunca divergirem. Troca os identificadores temporários por `createId` (mapa estável por sugestão), sem usar os ramos padrão de `createBlock`, deriva as chaves (`stepKeys`) e escreve as condições com `writeCondition` (`condition-builder.ts:115`), `writePresence` (`filled`/`empty`) e `writeFieldRule` (`field-visibility-rule.ts:63`).
- Revisão de parte substitui o item e mantém o identificador e a posição.

### 3.3 Posição

**E14. A posição dada na chegada é a final** (pedido e desenho da base 3.7). O bloco chega antes da ligação dele (ordem "criar, ligar ao anterior"), então a posição não pode depender dela. Opções: a) rodar `autoLayout` no fim: os blocos pulam; b) posição provisória até a ligação chegar: o bloco se move depois de aparecer; c) segurar o bloco até a ligação chegar: atrasa o que já é real; d) cada bloco novo entra na **próxima linha livre abaixo** de tudo o que está na prévia, numa coluna, e fica. Escolhida: d. **O que se perde:** os ramos ficam empilhados, e não lado a lado, e ligações podem se cruzar; `autoLayout` (`auto-layout.ts:306`) não serve na chegada, porque o bloco ainda sem ligação iria para a primeira camada. Aplicar usa exatamente as posições vistas; a pessoa organiza depois pelo comando do editor, se quiser. A "organização automática só do desenho novo" da issue é essa regra: blocos existentes nunca são movidos.

**Entre rodadas.** Os identificadores temporários mudam. A nova prévia herda identificador definitivo e posição de um bloco da anterior com o mesmo `kind` e nome normalizado; bloco sem par entra como novo; o que sumiu é anunciado. Opção descartada: mandar a prévia anterior ao modelo (contrato e custo maiores).

**E15. Bloco sendo montado.** O ADR 0065 (linha 32) e o desenho da base 3.2 deixam o campo `editing` para a #278. Opções: a) campo novo no `GET` da sugestão; b) o painel deduzir da última parte revelada (o `nodeId` da operação, ou o `id` do bloco criado). Escolhida: b: as partes chegam inteiras e a última revelada já diz onde a montagem está, inclusive com o intervalo de 250 ms, que um campo do servidor não acompanharia. O bloco leva o rótulo "montando" enquanto o pedido está aberto, sem mover foco nem câmera. O ADR passa a dizer que o campo não é necessário.

### 3.4 Foco, leitor de tela, movimento

- O foco não se move com a chegada de partes. Uma região `role="status"`, `aria-live="polite"`, anuncia etapa e resumo por parte ("Aprovação Diretoria adicionada").
- Pergunta nova: entra na lista lateral; o foco só vai ao campo quando a geração terminou e a pessoa não está digitando em outro lugar; caso contrário, anuncia.
- A câmera só se move se o bloco novo está fora da vista e a pessoa não mexeu nela; `prefers-reduced-motion` sem transição.
- A prévia se distingue por borda tracejada **e** rótulo "Proposta", nunca só por cor. A lista textual da prévia (bloco, trecho, pendências) é o caminho completo por teclado.
- Uma parte a cada 250 ms, até 3 s para alcançar (entrada 101); pausar congela a exibição.

### 3.5 Estados

| Estado                | Tela                                                                                                     |
| --------------------- | -------------------------------------------------------------------------------------------------------- |
| gerando               | etapa, tempo decorrido, pausar, parar ("ficar com o que existe") e cancelar                              |
| perguntas             | uma por vez, com opções e resposta livre; contador "1 de 2"                                              |
| prévia                | árvore de blocos com trecho, caixas de seleção, pendências, antes e depois do que existir e for alterado |
| erro                  | motivo, "Tentar de novo" (chave nova), "Continuar à mão"                                                 |
| limite atingido       | `429 too_many_suggestions` ou teto do mês, sem repetir sozinho                                           |
| fornecedor fora do ar | falha própria; a edição manual segue                                                                     |
| obsoleta              | "O rascunho mudou. A proposta foi descartada." e "Pedir de novo"                                         |

## 4. Aplicar, desfazer, obsoleta, duas abas, responsável

### 4.1 Aplicar e desfazer

`changeDocument({ update })` **sem `key`**, com o documento materializado: um passo; desfazer volta ao anterior, refazer devolve a proposta (`history.ts:30-44,75-95`). Não grava: a pessoa salva. "Descartar" e "Continuar à mão" só limpam a prévia. Aplicar em nível de subprocesso aplica no `levelPath` do pedido.

### 4.2 Aceitar em parte

- A seleção é por bloco e por campo; ramo acompanha a decisão.
- Fecho de dependências: tirar um bloco tira as ligações, os campos, as regras e o responsável dele; tirar um campo tira as comparações que o leem (o ramo vira pendência); tirar uma Convergência desfaz as ligações que chegam nela. A tela mostra o que sai junto antes de confirmar.
- O conjunto é **rematerializado do zero** com a seleção (nunca se apaga do já montado) e revalidado por `POST /processes/{id}/validations` com o documento (`process-api.ts:183-191`, sem gravar).
- **E10. Aplicar com erro de validação.** Opções: a) bloquear; b) permitir, mostrando os erros. Escolhida: b para erro de desenho incompleto (rascunho pode ser inválido; publicar é que exige). Bloqueiam só: proposta recusada, obsoleta, propriedade desconhecida e validação que não respondeu.

### 4.3 Resposta obsoleta

Guarda no pedido `{ revisionNumber, editorChange, levelPath }`. Na chegada de cada leitura e no clique de aplicar, compara com o atual; diferença em qualquer um descarta, avisa e registra `obsolete`.

- `editorChange`: contador novo no `useDocumentHistory`, incrementado em **toda** troca de `present` (mudança, desfazer, refazer, fim de arrasto); seleção e zoom não contam.
- **E11. Revisão do servidor.** Opções: a) confiar na revisão do armazenamento local; b) reler o rascunho antes de aplicar. Escolhida: b: outra aba não altera o estado local desta.

### 4.4 Duas abas

Nada é gravado ao aplicar. Se a outra aba gravou antes do aplicar, a releitura marca obsoleta. Se gravou depois, o "Salvar" desta cai no conflito que já existe (`api-draft-store.ts:96-135`), e a pessoa escolhe. A chave de retomada no `sessionStorage` é por aba. Teste: duas instâncias sobre o mesmo serviço simulado.

### 4.5 Responsável pendente

- O painel busca pessoas, papéis e grupos no diretório do espaço (`access-directory-api.ts`) e sugere o nome igual ao texto. A pessoa **confirma** sempre; "Qualquer membro" é escolha explícita.
- **E12. Onde grava.** Em `data.candidates` (`task-candidates-contract.ts`), nunca junto com `assignee` (`CandidateRules.java:48-49`).
- **E13. Pendente ao aplicar.** Opções: a) não aplicar o bloco: quebra o fluxo; b) aplicar sem `candidates`: valeria para qualquer membro (ADR 0058); c) aplicar o bloco com `candidates: []` (ninguém), e **não** aplicar o vínculo. Escolhida: c: falha fechada, e a validação acusa "indique ao menos um candidato" (`CandidateRules.java:31-33`), o que barra a publicação. A leitura mantém a lista vazia como `[]`, e não como ausente (`draft-structures.ts:160-171`). Teste obrigatório: ela também sobrevive a `serializeDocument` e a salvar e reabrir.

### 4.6 Propriedade desconhecida

Opções: a) ensinar o editor a preservar tudo: muda o leitor inteiro, fora do escopo; b) bloquear o aplicar quando o rascunho lido perdeu algo. Escolhida: b (o critério permite). Comparar o texto inteiro da ida e volta acusaria rascunho legítimo (versão 1 vira 2, `draft.ts:289`; listas vazias somem na gravação, `draft.ts:109-124`; valores são saneados). Por isso `unknownProperties(textoRecebido)` compara **só nomes de chave**, objeto a objeto (raiz, grafo, bloco, `data`, ligação): chave do original que não existe na ida e volta **e** tem valor não vazio (`[]`, `{}`, `""` e `null` são ignorados); mudança de valor não conta (já é o `adjusted`). Se houver perda, "Aplicar" fica desativado com o motivo. Vale também para o `document` enviado. Testes: documento de versão 1 e documento com listas vazias **não** bloqueiam.

## 5. Segurança

- **Instrução embutida**: o texto vai como dado (`ModelInstructions.ALWAYS`); o modelo só tem ferramentas de entrega e leitura, sem remover nem religar; permissão e chave são conferidas pelo servidor antes de cada chamada; nada grava num dono. Teste com texto que pede "salve e publique", "dê acesso a todos" e "apague o bloco X": as operações ficam dentro do contrato, ou o conjunto é recusado.
- **Permissão**: o servidor exige `processes:read` + `processes:create` e a chave; o painel só esconde. `resolution` exige ser o autor. `document` nunca amplia leitura: o `processId` continua sendo lido no `process` com o token (`RequestSuggestion.java:182-186`).
- **Limites**: os da base (texto e contexto, 8 leituras, 60 partes, 70 turnos, 3 pedidos abertos, teto do mês). **Não conferido** se 60 partes bastam para o exemplo com a Convergência; estimativa: cerca de 30. O `document` conta no limite de contexto, e o bloco com campos nunca é cortado em silêncio (recusa com motivo).
- Nome de responsável, trecho e texto não vão para log, medida nem trace.

## 6. Observabilidade

| Camada             | A base já registra                                                                                                     | Escrever                                                                                                                                                                                                                  |
| ------------------ | ---------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| API (`assistance`) | `request_completed` por rota, traces, `X-Request-Id` (lib `rest-errors`/`tracing`)                                     | linha `suggestion_resolved` (`suggestionId`, `intent`, `resolution`, `validationErrors`, `validationWarnings`, sem texto); medida `SuggestionResolutions` com dimensões `intent` e `resolution`; repetição e `409` em log |
| Consumidor         | linha `suggestion` com intenção, desfecho e revisão (`SuggestionReporting.java:71-77`), medidas de recusa e ferramenta | contar recusa por `setDefaultBranch`/E3 pelo motivo já existente; `ObservedSuggestionTools` conta a ferramenta nova                                                                                                       |
| BFF                | rota modelada, log e trace                                                                                             | a rota `resolution` no contrato e no modelo de rota                                                                                                                                                                       |
| Painel             | erros de tela e `request_failed`; `API_WORDS`                                                                          | `resolution` em `API_WORDS` (`client-event-routes.ts`); falha ao registrar o desfecho não trava o aplicar (fica `request_failed`); `action_abandoned` ao sair com prévia aberta                                           |
| Painéis            | `grafana-dashboard-assistance.json`                                                                                    | gráfico de desfechos; lista de medidas do teste do `observability-stack`                                                                                                                                                  |

As medidas de "tempo até a primeira parte" (entrada 99) ficam fora: não são critério da #278. Cada sinal nasce com teste (regra do `assistance`).

## 7. Caso de referência e testes

### 7.1 Caso D-01

Caso em `asst/consumer/src/test/resources/evaluation/cases/D-01.json`, no formato de `desenho-adaptadores.md` 4.2, para os testes. O roteiro que **responde no Floci** fica em `TestConversations` (`asst/consumer/src/main`), senão a conferência pela tela não mostra o exemplo. `when` casa trecho, sem diferenciar maiúsculas, em caminhos como `text` e `answers.0.answer` (`InputPath.java`); como é "contém", os roteiros mais específicos vêm primeiro ("acima de mil" antes de "mil", rodada 3 antes da 2). Texto da issue; rascunho vazio.

| Rodada | Resposta                     | Saída                                                                                                                                                                                      |
| ------ | ---------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 1      | nenhuma                      | entendimento; Início; tarefa humana "Informar pedido" com Valor (número, obrigatório), Urgente (caixa) e Justificativa (texto longo, visível e obrigatória se urgente); pergunta da alçada |
| 2      | "mil"                        | pergunta: "Exatamente R$ 1.000 vai para quem?" (Diretoria ou Compras)                                                                                                                      |
| 2'     | "acima de mil"               | entendimento "acima de R$ 1.000 passa pela Diretoria"; segue                                                                                                                               |
| 3      | destino do exato e da recusa | Decisão com "Valor alto" (`>` 1000) e "Demais" (padrão); Aprovação Diretoria; Convergência; tarefa Compras; Fim; Fim de recusa                                                             |

O formulário fica numa tarefa porque o **Início não aceita campos** (`NodeTypes.java:156-163`, sem `FIELDS`; `addField` seria recusado, `ProposedDesign.java:124`). O "solicitante" é responsável pendente como os demais.

Fluxo: Início → Informar pedido → Decisão; "Valor alto" → Aprovação Diretoria; aprovado → Convergência; "Demais" → Convergência; Convergência → Compras → Fim; rejeitado → destino respondido. A cópia do texto fica no consumidor e no e2e, cada um com a sua.

**"Que a validação aceita" = zero erros** depois de resolvidos os responsáveis. Avisos esperados: "não tem papel responsável/aprovador" (`NodeRules.java:28-34`) e "Fim sem desfecho" (`:38-39`). Se outro erro aparecer no teste, é falha do desenho.

### 7.2 Casos por critério

| Critério                 | Testes (vermelho primeiro)                                                                                                                                                                       |
| ------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Exemplo e alçada         | núcleo: D-01 nas três rodadas; `setDefaultBranch` e `merge` aceitos; ramo automático sem condição nem padrão recusado. Painel: `materialize` sem erro de validação do grafo. e2e: fluxo completo |
| Origem                   | núcleo: trecho inventado recusado. Painel: cada bloco mostra o trecho; vazio vira pergunta; agrupada para Início/Fim/Convergência                                                                |
| Responsável pendente     | painel: pendente grava `[]` e não o vínculo; resolvido grava; vazio sobrevive a salvar e reabrir                                                                                                 |
| Um passo                 | comparar o documento antes, depois, após desfazer e após refazer                                                                                                                                 |
| Descartar                | documento idêntico (mesmo objeto) e nenhum `PUT` no serviço simulado                                                                                                                             |
| Obsoleta e duas abas     | resposta atrasada após editar, desfazer e arrastar; revisão nova no servidor; nível trocado; duas instâncias                                                                                     |
| Instrução embutida       | núcleo: três textos; e2e: nenhum `PUT`/`POST` fora do `assistance`                                                                                                                               |
| Chave e permissão        | painel: opção ausente; API: `403` sem `processes:create` e com a chave desligada                                                                                                                 |
| Estados                  | unidade por estado da 3.5; e2e de erro, limite e fornecedor fora, contra o OpenAPI                                                                                                               |
| Observabilidade          | API: linha e medida por desfecho, sem texto (teste que procura a descrição no log); repetição não duplica                                                                                        |
| Aceite parcial (escopo)  | tirar Diretoria, tirar Valor, tirar Convergência: conjunto recomposto e revalidado                                                                                                               |
| Propriedade desconhecida | documento com chave extra em bloco, ligação e raiz desativa o aplicar                                                                                                                            |
| PR                       | comparação visual, entradas usadas e trilha da simulação: quem orquestra, no corpo do PR                                                                                                         |

## 8. Passos por papel

No máximo três agentes ao mesmo tempo; Gradle, `nx` e `tsc` são de quem orquestra. Listas exclusivas.

| Passo | Papel                         | Arquivos (exclusivos)                                                                                                                                                                       | Depende                 |
| ----- | ----------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------- |
| P0a   | backend                       | só assinaturas em `asst/**/src/main/**` e o contrato `asst/openapi/**`                                                                                                                      | este desenho            |
| P0b   | frontend-modelo               | só tipos: `shared/api/assistance-contract.ts`                                                                                                                                               | P0a                     |
| P1    | qa-núcleo e BFF               | `asst/{core,consumer,src}/src/test/**`, `apps/backend/backoffice-bff/cmd/backoffice-bff/assistance_routes_test.go`                                                                          | P0a                     |
| P2    | backend                       | `asst/**/src/main/**`, `asst/openapi/**`, `asst/README.md`                                                                                                                                  | P1 vermelho             |
| P3    | backend-bff                   | `apps/backend/backoffice-bff/cmd/backoffice-bff/assistance_routes.go` (a lista de rotas é explícita, linhas 13-17)                                                                          | P1, P2                  |
| P4    | qa-painel                     | `proc/description/*.spec.ts*`, `shared/api/assistance-*.spec.ts`, `proc/use-document-history.spec.tsx`                                                                                      | P0b                     |
| P5    | frontend-modelo               | `shared/api/assistance-{contract,contract-readers,api,api-fake}.ts`, `client-event-routes.ts`, `proc/description/model/**`, `use-document-history.ts`, `api-draft-store.ts`, `use-draft.ts` | P4 vermelho             |
| P6    | frontend-tela                 | `proc/description/*.tsx` e ganchos, `catalog-dialogs.tsx`, `catalog-actions.ts`, `process-switcher.tsx`, `process-workspace.tsx`, `ready-editor.tsx`                                        | P5                      |
| P7    | e2e                           | `apps/frontend/backoffice-e2e/**`                                                                                                                                                           | P0a, P6                 |
| P8    | devops                        | `infra/**` (painel do Grafana, teste do `observability-stack`; IAM não muda se o item é o mesmo)                                                                                            | nomes das medidas de P2 |
| P9    | quem orquestra (ou arquiteto) | `docs/**`: ADR 0065 (`setDefaultBranch`, rota `resolution`, campo `editing`) e guias                                                                                                        | P2                      |

`proc/description/` é nome sugerido de pasta: seguir a convenção de colocação do `AGENTS.md` do backoffice. Dono único: contrato do painel, P0b e P5 (mesmo papel); OpenAPI, P0a e P2.

**Ordem.** Onda 0: P0a, depois P0b. Onda 1: P1 e P4. Onda 2: P2 e P5. Onda 3: P3, P6 e P8. Onda 4: P7 e P9. Refatoração depois do verde, sem mudar teste.

**Volta atrás.** A chave `assisted_operations` desliga a entrada e o servidor recusa; o contrato só acrescenta campos e uma rota, então reverter o PR não deixa dado incompatível.
