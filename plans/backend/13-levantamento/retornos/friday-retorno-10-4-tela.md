# Retorno: a tela da etapa que se repete (fatias 10.4, 10.5 e 10.7, issue #165)

Worktree GH-234, branch `feat/GH-169-item-structures`. **Nada foi validado** (proibido no pedido): nenhum teste, lint, typecheck, formatação ou build rodou, em nenhuma frente. Os specs foram escritos e conferidos só por leitura. Sem commit.

## 1. Situação das frentes

| Frente                     | Situação                                                                            |
| -------------------------- | ----------------------------------------------------------------------------------- |
| 1. Editor                  | escrita, com specs; nada rodou                                                      |
| 2. Simulação               | escrita, com specs; nada rodou                                                      |
| 3. Execução e intervenções | escrita, com specs; nada rodou                                                      |
| 4. Tarefas e quadro        | escrita, com specs; nada rodou                                                      |
| 5. E2E                     | escrita: motor simulado e `process-step-repetition.spec.ts` com 5 casos; nada rodou |

## 2. Decisões

### D1. A ligação de uma saída que some ao ligar a repetição

- **Opções**: (a) seguir o editor: `withBlockData` tira a conexão da saída que deixou de existir, no mesmo passo do histórico, e a tela avisa antes; (b) deixar a conexão no documento e mostrar `repetition-exits-connected`.
- **Escolhida**: (a), com o aviso junto da caixa "Repetir esta etapa" e um passo só de desfazer. O problema `repetition-exits-connected` continua mostrado no campo, para o rascunho que chega com a ligação.
- **Por quê**: o pedido manda seguir o que o editor já faz quando um bloco perde uma saída, e ele já faz isso (`model/editing.ts`, `withBlockData`; `properties/expiry-fields.tsx`, `REMOVES_EXIT`). Em (b), o React Flow não desenha a conexão sem o ponto de saída, e a pessoa não a veria para apagar. `repetition-history.spec.ts` prova que um desfazer devolve as conexões.

### D2. A instância como um tipo só

- **Opções**: (a) um tipo por contrato (simulação, `run`, `task`, incidente); (b) um tipo `StepInstance` em `shared/process`, com um leitor só (`shared/api/step-instance-contract.ts`).
- **Escolhida**: (b). **Por quê**: os quatro OpenAPI trazem a mesma forma (`mode`, `loopCounter`, `instancesToGenerate`, `item`). Instância ilegível fica de fora sem derrubar a página.

### D3. A linha de um grupo como item

- **Opções**: (a) mostrar a chave do subcampo, que é o que o serviço manda; (b) buscar o rótulo no desenho da versão; (c) não mostrar o item.
- **Escolhida**: (a), em "chave: valor", booleano como "Sim" e "Não". **Por quê**: a tarefa e a linha do tempo não trazem o rótulo, e (b) pediria outra leitura em cada tela. Está em Dúvidas.

### D4. "Dispensada" só para o que a condição tirou

- **Opções**: (a) toda instância que sai sem resposta é "dispensada"; (b) só a do motivo `completion_condition`; a de interrupção e a do caminho terminado seguem "retirada".
- **Escolhida**: (b). **Por quê**: o pedido define "dispensada" como a retirada pela condição.

### D5. Onde o motivo da tarefa dispensada aparece

- **Opções**: (a) na linha do tempo e no histórico da tarefa, que trazem o motivo; (b) deduzir de `superseded` com `repetition` na lista de tarefas.
- **Escolhida**: (a). **Por quê**: a `TaskResponse` não traz o motivo, e (b) erraria na exceção que interrompe e no caminho terminado. Lacuna do contrato, em Dúvidas.

### D6. A origem é expressão, com as listas anteriores como sugestão

- **Opções**: (a) só um seletor de listas, como no "Para cada"; (b) campo de expressão, com um seletor "Lista de uma etapa anterior" que preenche o caminho e fixa as chaves citadas.
- **Escolhida**: (b). **Por quê**: o contrato é uma expressão (`source.expression`), e a lista pode vir filtrada. O seletor oferece listas, grupos e o que um "Para cada" ou outra etapa que se repete deixa.

### D7. A condição que cita a própria etapa fixa a chave dela

- **Opções**: (a) deixar a chave sugerida pelo nome; (b) gravar a chave no mesmo passo do histórico em que a condição passa a citá-la.
- **Escolhida**: (b), só quando a chave ainda não foi escrita. **Por quê**: é o que o editor faz com as outras expressões (`pinKeys`); em (a), renomear a etapa quebraria a condição.

### D8. O prazo na etapa que se repete

- **Opções**: (a) manter os textos da política de vencimento; (b) dizer o que acontece com a instância.
- **Escolhida**: (b): "Encerrar a instância sem resposta", e as duas ajudas sem falar da saída que não existe. **Por quê**: com a repetição não há saída "Prazo expirado", e a instância vencida termina sem resposta (`RunRepetitions.terminate`).

### D9. O marcador do desenho

- **Opções**: (a) estender `NotationMarker` e `nodeNotation`; (b) componente próprio (`nodes/repetition-marker.tsx`), que lê `data.repetition.mode`.
- **Escolhida**: (b). **Por quê**: o marcador de tipo (pessoa, aprovação) continua no canto, e a notação guarda um marcador por bloco; (a) mexeria em arquivos em conflito. O nome acessível é "Etapa que se repete, ao mesmo tempo" ou "…, uma de cada vez".

### D10. O rascunho com repetição ilegível

- **Opções**: (a) recusar o rascunho; (b) tirar só o que não se lê, com o aviso de ajuste que o editor já mostra.
- **Escolhida**: (b): modo ou origem desconhecidos tiram a repetição inteira; teto no "uma de cada vez" e expressão na origem por candidato saem sozinhos; teto fora de 1 a 100 fica, para o campo apontar. **Por quê**: é o tratamento dos outros campos em `model/draft-fields.ts`.

### D11. Os dados da etapa para as seguintes

- **Opções**: (a) mudar as regras de `data-catalog.ts`; (b) arquivo próprio (`model/repeated-data.ts`), que transforma tudo em lista, com uma nota em "Dados disponíveis" sobre a posição vazia.
- **Escolhida**: (b). **Por quê**: `data-catalog.ts` está no limite de linhas e em conflito.

### D12. Pular uma instância

- **Opções**: (a) pedir a saída, como na aprovação; (b) não pedir nem enviar `exit`.
- **Escolhida**: (b); confirmar o resultado de uma aprovação continua pedindo. **Por quê**: é o que o contrato do `run` aceita numa instância.

### D13. A causa `repetition-input`

- **Opções**: (a) só a mensagem do serviço; (b) a frase do painel mais a mensagem do serviço.
- **Escolhida**: (b), com "Repetir" explicado como calcular de novo com os dados atuais. **Por quê**: é o modelo das outras causas em `incident-text.ts`.

### D14. O aviso da exceção numa instância

- **Opções**: (a) texto em cada tela; (b) um componente só (`shared/process/instances-leave-note.tsx`).
- **Escolhida**: (b), e só com exceção que interrompe. **Por quê**: o quadro e as tarefas usam o mesmo diálogo.

### D15. O exemplo da condição

- **Opções**: (a) uniformizar os números; (b) copiar as formas que o motor avalia: `repeticao.concluidas >= 1.0` e `size(...) >= 2`.
- **Escolhida**: (b). **Por quê**: em CEL, a contagem da repetição é decimal, e a de `size()`, inteira.

### D16. Os nomes dos dados que o motor junta, e a lista toda vazia

- **Opções**: (a) mostrar as chaves `saida` e `parecer`; (b) os nomes que o serviço já usa nos dados da tarefa ("Caminho seguido", "Parecer" na aprovação e "Observação" na tarefa de pessoa), sem a linha em que nenhuma instância tem valor.
- **Escolhida**: (b), em `shared/process/repeated-step-data.ts`. **Por quê**: é o que o `run` faz em `RunTaskData` (`isEmptyColumn`); a execução e a tarefa passam a dizer o mesmo.

### D17. O que o roteiro do e2e diz e o que o simulado lê

- **Opções**: (a) avaliar no e2e a origem e a condição; (b) o roteiro dizer o resultado (`instances`, `endsWith` e `failure`), e o simulado ler o modo e o teto do bloco publicado.
- **Escolhida**: (b). **Por quê**: o e2e não calcula expressão em nenhum outro bloco, e o "para cada" já lê o teto do bloco (`execution/collections.ts`). **Limite**: o e2e prova a tela diante do resultado, e não que a expressão desenhada dá aquele resultado; isso é do teste do serviço.

### D18. Onde fica o motor simulado da repetição

- **Opções**: (a) dentro de `collections.ts`; (b) um arquivo só; (c) por papel: registros, respostas, abertura, fim e leitura (`execution/repetition-*.ts`).
- **Escolhida**: (c). **Por quê**: (a) crescia um arquivo que a outra frente mudou, e (b) passava de 300 linhas. `decision-keeping.ts` nasceu para `task-decisions.ts` não crescer. Quatro nomes que já existiam (`scriptedStep`, `isSimpleValue`, `chosenExitName` e `DecisionData`) passaram a ser exportados, em vez de copiados.

### D19. A repetição sem instância no e2e

- **Opções**: (a) simular a etapa que segue sem abrir tarefa; (b) recusar o roteiro com erro.
- **Escolhida**: (b). **Por quê**: o texto dessa situação já tem teste de componente (`repetition-text.spec.ts`), e o pedido manda não repetir no navegador.

### D20. Um caso a mais no e2e: a decisão que chega tarde

- **Opções**: (a) só os quatro casos do pedido; (b) um quinto, com a pessoa de janela aberta quando a condição encerra a etapa.
- **Escolhida**: (b). **Por quê**: a seção 10.7 pede a recusa com o texto na tarefa, e nenhum teste de componente junta a retirada pela condição com a janela aberta.

### D21. A linha do README do painel

- **Opções**: (a) mudar as linhas "Valor inicial" e "Formulário", que falam do "Para cada"; (b) uma linha nova, no fim da tabela "Dados entre etapas".
- **Escolhida**: (b). **Por quê**: o arquivo está em conflito, e nenhuma linha dali ficou falsa.

## 3. Arquivos no limite de tamanho

Só linhas de encaixe: `shared/process/timeline-text.ts` 299 para 303, `viewer/step-details.ts` 300 para 303, `shared/process/task-decision-dialog.tsx` 299 para 306, `quadro/details/process-steps.tsx` 305, `model/conversion.ts` 367 para 370, `intervencoes/incident-resolution-dialog.tsx` 325, `shared/api/task-contract-readers.ts` 367, `shared/api/process-simulation-contract.ts` 399. `model/data-catalog.ts` ficou em 307 e `properties/block-fields.tsx` não mudou. **Proposta**, sem fazer: dividir `incident-resolution-dialog.tsx` e `task-contract-readers.ts` por papel, depois da junção.

No e2e: `execution/records.ts` 479, `task-service/task-handlers.ts` 307 e o spec com 428, no tamanho dos vizinhos.

## 4. Dúvidas e lacunas (com a recomendação)

1. **Ligação apagada ao ligar a repetição** (D1): o pedido diz "não apague ligação sem a pessoa pedir". O editor apaga, com aviso antes e desfazer num passo. Recomendo manter.
2. **`TaskResponse` sem o motivo da retirada** (D5): a lista e o detalhe da tarefa não dizem "dispensada". Recomendo o `task` devolver `supersededReason`.
3. **Rótulo do subcampo na linha de grupo** (D3): recomendo o serviço mandar os rótulos junto do item.
4. **Copiar e colar**: a cópia leva a repetição, mas a condição continua citando a chave da etapa original; reescrever a expressão no painel seria um avaliador de CEL. A validação do serviço não acusa quando a original ainda vem antes. Recomendo aceitar.
5. **Comparação de revisões**: mostra "Repetição", o nome que o `process` manda; na tela o campo é "Repetir esta etapa". Não mudei nada: recomendo aceitar.
6. **01:01-422 sem prova no navegador**: a origem com o resultado de outra etapa que se repete tem teste de modelo (`repeated-data.spec.ts`), e a seção 10.5 pede e2e. O caso (a) do pedido usa a lista de um campo. Recomendo aceitar o teste de modelo ou pedir mais um caso.
7. **O problema de expressão na linha do tempo**: a 10.5 pede e2e, e `run.repetition-problem.v1` não é simulado. Há teste de texto (`repetition-timeline-text.spec.ts`). Recomendo aceitar.
8. **01:01-420 (id próprio da característica)**: o campo `repetition` do contrato não tem id. A tela não fecha este requisito; quem fecha o pacote precisa dizer como ele se prova ou se fica parcial.

## 5. Arquivos por projeto

Raízes: `P` = `apps/frontend/backoffice/src/app/(painel)/processos`, `SH` = `apps/frontend/backoffice/src/shared`, `E` = `apps/frontend/backoffice-e2e/src`. O asterisco marca o arquivo com spec ao lado, novo ou alterado.

**backoffice, novos**

- `SH/process/`: `step-instance.ts`, `step-instance-text.ts`_, `step-instance-line.tsx`, `repetition-text.ts`_, `repetition-timeline-text.ts`_, `instance-incident-text.ts`_, `instances-leave-note.tsx`_, `repeated-step-data.ts`_
- `SH/api/`: `step-instance-contract.ts`_, `process-simulation-repetition-contract.ts`, `process-simulation-repetition-readers.ts`_
- `P/model/`: `repetition.ts`_, `repeated-steps.ts`_, `draft-repetition.ts`_, `repeated-data.ts`_, `instance-data.ts`_, `completion-condition.ts`_, `repetition-candidates.ts`_, `repetition-sources.ts`_
- `P/properties/`: `repetition-fields.tsx`*, `repetition-source-fields.tsx`, `repetition-mode-fields.tsx`, `completion-condition-field.tsx`, `reference-list.tsx`
- `P/`: `nodes/repetition-marker.tsx`_, `simulation-repetition-text.ts`_, `step-instances.ts`_, `execucao/repetition-records.ts`_, `viewer/run-step-instances.tsx`*, `intervencoes/incident-resolution-instance.spec.tsx`, `repetition-history.spec.ts`

**backoffice, alterados**

- `README.md`, `src/scss/_process-shapes.scss`
- `SH/api/`: `migration-api.spec.ts`, `migration-block-texts.ts`, `process-simulation-contract.ts`, `process-simulation-readers.ts`, `process-simulation-trail-readers.ts`, `run-contract.ts`, `run-contract-readers.ts`, `run-incident-contract.ts`, `run-incident-fake.ts`, `task-contract.ts`, `task-contract-readers.ts`
- `SH/process/`: `incident-text.ts`_, `process-data.ts`, `step-marks.ts`, `task-activity-text.ts`_, `task-brief.tsx`, `task-decision-dialog.tsx`, `timeline-text.ts`, `wait-withdrawals.ts`
- `P/model/`: `blocks.ts`, `conversion.ts`_, `data-catalog.ts`, `draft-fields.ts`, `list-sources.ts`, `ports.ts`, `step-fields.ts`_
- `P/properties/`: `available-data.tsx`_, `block-properties.tsx`, `expiry-fields.tsx`_, `for-each-fields.tsx`
- `P/form-builder/`: `field-settings.tsx`, `field-type-palette.tsx`, `form-assembly.tsx`, `form-builder-dialog.tsx`, `form-builder-test-kit.tsx`, `form-preview.tsx`, `preview-fields.ts`_, `repetition-data.tsx`_
- `P/`: `nodes/element-shape.tsx`, `simulation-step.tsx`_, `simulation-step-answers.tsx`, `simulation-step-details.ts`, `simulation-trail-text.ts`, `execucao/run-event-records.ts`, `execucao/run-step-states.ts`, `viewer/run-marks.ts`_, `viewer/run-node-types.tsx`*, `viewer/run-step-incidents.tsx`, `viewer/run-step-panel.tsx`, `viewer/run-step-records.tsx`, `viewer/step-details.ts`, `intervencoes/incident-resolution-dialog.tsx`, `intervencoes/incident-table.tsx`, `intervencoes/use-incident-resolution.ts`, `tarefas/task-subject.tsx`, `tarefas/task-inbox-subject.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/quadro/details/`: `process-steps.tsx`, `step-heading.tsx`, `process-section-tasks.spec.tsx`

**backoffice-e2e, novos**: `E/process-step-repetition.spec.ts`, `E/support/process-repetition.ts` e, em `E/support/execution/`, `decision-keeping.ts`, `repetition-answers.ts`, `repetition-opening.ts`, `repetition-records.ts`, `repetition-settling.ts` e `repetition-views.ts`

**backoffice-e2e, alterados**: `AGENTS.md` (o campo `repetition` do roteiro); em `E/support/execution/`, `collections.ts`, `incident-resolution-effects.ts`, `incident-resolution-rules.ts`, `incidents.ts`, `records.ts`, `run-entries.ts`, `run-flow.ts`, `run-scripts.ts`, `step-data.ts`, `task-decisions.ts` e `task-opening.ts`; `E/support/run-service/incident-handlers.ts` e `run-handlers.ts`; `E/support/task-service/task-activity.ts`, `task-handlers.ts` e `task-process-data.ts`

`plans/backend/13-relatorio-de-decisoes.md` também aparece alterado na worktree, e não é meu.

## 6. O que não foi testado

**Nada rodou**: lint, tipos, formatação, testes de componente e e2e. Pontos em que eu olharia primeiro numa falha:

- **Formatação**: conferi por leitura as linhas acima de 80 colunas e os imports que caberiam em uma; o `pnpm format:check` pode ainda pedir ajuste. Resta uma chamada em `P/simulation-step.spec.tsx:17` que talvez caiba numa linha.
- **Tipos**: `Record` por causa, efeito e resolução (`repetition-input` e os quatro efeitos da simulação).
- **e2e (a)**: a lista de fornecedores vem do valor inicial do roteiro, e não é digitada; "10, 12, 9" conta com o grupo mais recente de "Dados do processo" já aberto.
- **Contrato no e2e**: a chave `repetition` é omitida, e não nula, em tarefa, etapa em curso e intervenção; `item: null` vai quando não há item.
- **Sem prova em teste nenhum**: a exceção acionada numa instância de ponta a ponta (só o aviso tem teste), a instância vencida e o `skip` e o `confirm` dela no navegador, a migração com a repetição em curso (só o texto do bloqueio) e a comparação de revisões.

## 7. O que quebra fora da lista e a junção com a outra frente

Fora da lista, nada que eu saiba quebra. A rule `simulated-run.md` do e2e fica incompleta (texto pronto na seção 8).

Arquivos que as duas frentes mudaram, com o que cuidar:

| Arquivo                                                                                                                                                                                                                                                    | O que a outra frente faz                                                                              | Cuidado                                                                                                |
| ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------ |
| `SH/api/run-incident-contract.ts`, `SH/process/incident-text.ts`                                                                                                                                                                                           | causas `timer-not-evaluated` e `history-limit`, ajuda de repetir parcial, funções de texto reescritas | manter as três causas novas e o texto próprio de `repetition-input`                                    |
| `P/execucao/run-step-states.ts`, `run-event-records.ts`                                                                                                                                                                                                    | decisões movidas para `run-decisions.ts`                                                              | levar o encaixe das instâncias junto                                                                   |
| `P/properties/block-properties.tsx`                                                                                                                                                                                                                        | `pinKeys` vira `keysToPin`; muda `upstream` e `boundary`                                              | o meu bloco usa `pinKeys` e `available`: trocar os nomes                                               |
| `P/model/ports.ts`, `data-catalog.ts`, `conversion.ts`, `blocks.ts`, `draft-fields.ts`, `P/viewer/step-details.ts`, `P/simulation-step-details.ts`, `simulation-step-answers.tsx`, `P/nodes/element-shape.tsx`, `SH/process/timeline-text.ts`, `README.md` | linhas vizinhas                                                                                       | manter os dois lados                                                                                   |
| `E/support/execution/run-scripts.ts`                                                                                                                                                                                                                       | `boundaryClocks` depois de `items`, no mesmo lugar do meu `repetition`                                | manter os dois campos                                                                                  |
| `E/support/execution/run-flow.ts`                                                                                                                                                                                                                          | relógios das bordas, `openEntries`, `openBeside`, `enterChildren`                                     | o ramo `openRepetition` entra onde a etapa abre                                                        |
| `E/support/run-service/run-handlers.ts`                                                                                                                                                                                                                    | `activationView(at)`, `boundaries`, `blockBoundaries`                                                 | manter `...repetitionView(activation)` e `repetitionProgress`                                          |
| `E/support/execution/records.ts`, `collections.ts`                                                                                                                                                                                                         | `BoundaryClockRecord`, `dropCollection`                                                               | manter os dois lados; quem encerra o "para cada" pela borda talvez precise encerrar a repetição também |

## 8. Textos prontos

**Rule `apps/frontend/backoffice-e2e/.agents/rules/simulated-run.md`**, item novo depois de "Tarefas humanas" (arquivo fora da minha lista):

```md
- **Etapa que se repete** (`execution/repetition-records.ts`, `execution/repetition-opening.ts`, `execution/repetition-settling.ts`, `execution/repetition-answers.ts` e `execution/repetition-views.ts`): `ScriptStep.repetition` abre uma tarefa por instância da tarefa humana ou da aprovação com `repetition` no bloco publicado. O modo e o teto vêm do bloco; `instances` diz as instâncias que a origem daria, cada uma com o `item`, o `candidate` ou os `initialValues` dela. Uma de cada vez, a seguinte abre quando a anterior é respondida. `endsWith: { exit, answers }` diz quando a condição de conclusão vale: as tarefas abertas ficam `superseded`, com o motivo `completion_condition` no histórico, e a etapa termina. No fim, cada dado da etapa vira uma lista na ordem das instâncias, com a posição vazia de quem não respondeu. `failure` é a mensagem da origem que não se calcula: a etapa para no incidente `repetition-input`, que só aceita `retry`, e o `retry` abre as instâncias. A tarefa, a etapa em curso e o incidente levam `repetition`, e o andamento sai em `stepStates.progress`. A linha do tempo ganha `run.repetition-started.v1` e `run.repetition-ended.v1`. Não são simulados o cálculo da origem e da condição, `run.repetition-problem.v1`, a origem sem instância (é erro do teste), a exceção acionada numa instância, o `skip` e o `confirm` da instância vencida e a migração com a repetição em curso. A amostra é `src/support/process-repetition.ts`. Exemplo: `src/process-step-repetition.spec.ts`.
```

Na mesma rule, em "Tarefas humanas", a lista do histórico passa a: "(a abertura, cada troca de candidatos, a tomada, a decisão, cada mudança de prioridade e a dispensa pela condição de conclusão)".

**ADR 0041**: já descreve a etapa que se repete (commit `cf1e6eeb`). Parágrafo da tela, no fim daquele trecho:

```md
No painel, a opção se chama "Repetir esta etapa", nas propriedades da tarefa humana e da aprovação, e cada tarefa se identifica como "Instância 2 de 3". A tarefa que a condição de conclusão retira é "dispensada". Ligar a repetição tira as conexões das saídas que deixam de existir, com o aviso antes e um desfazer só.
```

**ADR 0016** (formas do editor), no item da forma do BPMN:

```md
A atividade que se repete leva o marcador do BPMN no centro da base: três linhas verticais quando as instâncias abrem ao mesmo tempo, três horizontais quando abre uma de cada vez. O marcador do tipo continua no canto.
```

## 9. Requisitos que a tela fecha

"Fecha" vale depois de os testes rodarem. O e2e prova a tela sobre serviços simulados.

| Requisito                             | O que a tela mostra                                                                       | Teste                                                                                                                                                  |
| ------------------------------------- | ----------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 01:01-161 (parte da tarefa de pessoa) | desenhar, publicar e executar a tarefa que se repete                                      | e2e "desenha a cotação por item da lista…"                                                                                                             |
| 01:01-162, 08:08-118                  | o rascunho guarda e devolve a mesma repetição                                             | `draft-repetition.spec.ts` "lê e grava de volta a mesma repetição"                                                                                     |
| 01:01-421, 08:08-119                  | escolher ao mesmo tempo ou uma de cada vez; o começo é ao mesmo tempo                     | `repetition-fields.spec.tsx` "abre uma de cada vez sem o teto…"; `repetition.spec.ts` "começa com todas ao mesmo tempo…"                               |
| 07:07-071, 07:07-072                  | três linhas verticais ou horizontais na base, junto do tipo                               | `repetition-marker.spec.tsx`; e2e "desenha a cotação…" e "uma de cada vez…"                                                                            |
| 08:08-112                             | origem por lista, por número ou por candidato                                             | `repetition-fields.spec.tsx` "usa a lista de uma etapa anterior…" e "troca a origem para número…"; `repetition.spec.ts` "grava a expressão da origem…" |
| 08:08-121                             | a origem inválida vira intervenção com a mensagem, e repetir calcula de novo              | e2e "a origem que não se calcula…"; `incident-resolution-instance.spec.tsx` "diz por que a etapa parou…"                                               |
| 08:08-123                             | o problema da validação aparece junto da caixa                                            | `repetition-fields.spec.tsx` "mostra o problema %s junto da caixa"                                                                                     |
| 08:08-241                             | em sequência aparece uma; ao mesmo tempo, todas                                           | e2e "desenha a cotação…" e "uma de cada vez…"                                                                                                          |
| 01:01-422                             | a origem oferece o que outra etapa que se repete deixou                                   | `repeated-data.spec.ts` "serve de lista de origem para a repetição seguinte…"; sem e2e (dúvida 6)                                                      |
| 01:01-423                             | `repeticao.item` oferecido no valor inicial, só na origem por lista                       | `repetition-data.spec.tsx` "oferece, na etapa que se repete…"; `instance-data.spec.ts`                                                                 |
| 08:08-124                             | uma tarefa por item, com o item escrito                                                   | e2e "desenha a cotação…"; `step-instance-contract.spec.ts` "lê o item que é %s"                                                                        |
| 08:08-127, 08:08-265                  | as respostas chegam à etapa seguinte na ordem das instâncias, mesmo respondidas fora dela | e2e "desenha a cotação…"; `repeated-data.spec.ts` "oferece cada campo e o parecer…"                                                                    |
| 08:08-142                             | escrever a condição, com exemplos prontos; dois de três encerram e o processo segue       | `completion-condition.spec.ts`; `repetition-fields.spec.tsx` "usa a condição pronta…"; e2e "uma por candidato…"                                        |
| 08:08-151                             | quantas foram dispensadas, na linha do tempo e nos detalhes                               | e2e "uma por candidato…"; `repetition-text.spec.ts`; `execucao/repetition-records.spec.ts`                                                             |
| 08:08-246                             | a tarefa restante é dispensada, e a decisão tardia é recusada com o motivo                | e2e "uma por candidato…" e "a decisão que chega depois…"                                                                                               |

**Ficam com o serviço** (a tela não prova): 08:08-096, 08:08-120, 08:08-137, 08:08-242, 08:08-243, 08:08-244, 08:08-250, 08:08-258, 08:08-261, 08:08-130, 08:08-262, 08:08-264, 08:08-267 e 08:08-152. **01:01-420**: dúvida 8. **Fora do escopo revisto, pela minha leitura dele** (a sessão confirma): a tarefa de serviço do 01:01-161, o tipo formal do item (01:01-419, 08:08-131 e 08:08-133) e as transformações da entrada e da saída (08:08-263 e 08:08-132). O 08:08-122 a parte 10 já trata como só documentado (D01).
