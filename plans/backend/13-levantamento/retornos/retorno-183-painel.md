# F5 (issue #183), painel e e2e da correlação por chave: retorno

Situação: FINAL

Abreviações: `BO` = `apps/frontend/backoffice/src`, `P` = `BO/app/(painel)/processos`, `E2E` = `apps/frontend/backoffice-e2e/src`. As linhas citadas do serviço são as do commit `9be2405a`.

## Resumo

- Os seis itens do pedido estão escritos, com teste. A correlação entrou como aba nova da janela "Definições" e como campos novos nos módulos das mensagens, sem estrutura paralela.
- A conferência de tipos do painel com os testes dá **zero erro**, em duas das três rodadas permitidas.
- Rodou só o permitido: um arquivo do Vitest por vez, o Biome e a conferência de tipos do painel. **Não rodaram** build, e2e, suíte inteira nem cobertura, e os tipos do `backoffice-e2e` não foram conferidos.
- O e2e está escrito e não executado. Os falsos dele foram exercitados num roteiro do Node, com uma página de mentira: nenhum desvio dos OpenAPI.
- Duas divergências entre o pedido e o código, detalhadas abaixo: a simulação não tem a recusa "ambígua", e a espera de mensagem não traz as chaves dela.

## Andamento por item do pedido

"Passou" é o arquivo rodado sozinho no Vitest, pelo wrapper.

| Item                    | Código                                                                                                                                                                                                                                                                                          | Teste                                                                                                                                                                                                 |
| ----------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1. Aba Correlação       | `P/definitions/correlation-tab.tsx:65`, `correlation-property-card.tsx:89`, `correlation-key-card.tsx:80`, `retrieval-expressions.tsx:54`, `expression-fields.tsx:102`; modelo em `P/model/correlation.ts` e `correlation-edits.ts`; leitura e gravação em `draft-declarations.ts` e `draft.ts` | passou: `correlation-tab` (15), `correlation` (16), `draft-declarations` (10), `declaration-edits` (17), `definitions-dialog` (25)                                                                    |
| 2. Prazo de retenção    | `P/definitions/retention-field.tsx:30`, no cartão da mensagem (`declaration-card.tsx:195`); `BO/shared/process/message-retention.ts`                                                                                                                                                            | passou: `retention-field` (6), `message-retention` (20), `time-inputs` (5)                                                                                                                            |
| 3. Validação e revisões | a expressão com problema mostra o texto no campo (`retrieval-expressions.tsx:65`), e os demais, no cartão; a comparação já mostrava o tipo que o serviço dá, e não mudou                                                                                                                        | passou: `correlation-issues` (17, um por código), `comparison-view` (10)                                                                                                                              |
| 4. Simulação            | `BO/shared/api/process-simulation-readers.ts:145`, `process-simulation-event-readers.ts:214`, `P/simulation-run.tsx:88` e `:192`, `P/simulation-event-text.ts:76`                                                                                                                               | passou: `simulation-run` (13), `simulation-event-text` (18), `simulation-step-details` (10), `process-simulation-readers` (37), `process-simulation-event-readers` (21), `process-api-simulation` (3) |
| 5. Execução             | `BO/shared/api/run-correlation-contract.ts:23`, `P/execucao/run-correlation.tsx:16` (em `run-diagram.tsx:109`), `P/correlation-keys.tsx:55`, `P/model/correlation-view.ts:129`; linha do tempo em `BO/shared/process/message-timeline-text.ts:56` e `:68`                                       | passou: `run-correlation` (5), `correlation-view` (6), `run-correlation-contract` (9), `message-timeline-text` (23)                                                                                   |
| 6. E2E                  | `E2E/process-correlation.spec.ts`, com oito casos; falsos em `E2E/support/execution/correlation.ts:98` e `message-delivery.ts:141`                                                                                                                                                              | não rodado (proibido); falsos conferidos num roteiro do Node                                                                                                                                          |

## Divergências entre o pedido e o código

1. **A simulação não recusa por ambiguidade.** O pedido lista três recusas: ambígua, divergente e extração que falhou. A simulação roda uma execução só, com a mensagem endereçada à etapa, e o núcleo só devolve `correlation-mismatch` e `correlation-not-extracted` (`RunCorrelations.refusalOf`, `packages/process-graph/.../RunCorrelations.java:97`). A ambígua (`message_ambiguous`) só existe na escolha entre execuções, no `run-worker`, e não tem fato: fica no log e na medida. A tela mostra o texto de qualquer recusa que o serviço mandar (`P/use-simulation.ts:69`), então não há nada a acrescentar nela.
2. **A espera não traz as chaves.** O pedido manda mostrá-las "se a leitura as trouxer". O `RunMessageSubscription` tem só ativação, etapa, nome, mensagem e borda (`apps/backend/run/openapi/openapi.yaml:551`). A tela mostra as chaves da execução, que são as mesmas que a espera confere.

## Decisões

### D1. Onde entra a correlação no modelo

- Opções: (a) tudo em `declaration-edits.ts` e `declarations.ts`; (b) módulos próprios (`correlation.ts`, `correlation-edits.ts`, `correlation-view.ts`), com poucas linhas nos que a outra frente também muda.
- Escolhida: (b). A leitura do rascunho ficou em `draft-declarations.ts`, num bloco só depois da mensagem.
- Por quê: um módulo de leitura à parte importaria os ajudantes privados desse arquivo e seria importado por ele, e o Biome recusa o ciclo. Tirar os ajudantes de lá mexeria no que o pedido manda não mexer.

### D2. Uma expressão por mensagem

- Opções: (a) uma linha para cada mensagem do processo, vazia ou não; (b) linhas que a pessoa acrescenta, só com as mensagens ainda sem expressão.
- Escolhida: (b) (`P/model/correlation-edits.ts:120`).
- Por quê: o serviço recusa duas expressões da mesma mensagem (`repeated-retrieval-expression`), e a linha vazia de uma mensagem que não leva o dado seria um erro (`retrieval-expression-blank`).

### D3. Como a pessoa escreve a expressão

- Opções: (a) só texto; (b) um seletor com os campos da estrutura e, ao lado, o texto.
- Escolhida: (b) (`P/definitions/expression-fields.tsx:42`). "A mensagem inteira" só aparece quando o tipo da propriedade é uma estrutura.
- Por quê: o pedido manda oferecer os campos, e a CEL aceita mais do que a leitura de um. O serviço só aceita a mensagem inteira na propriedade que é uma estrutura (`CorrelationRules.java:177`).

### D4. Trocar a mensagem de uma expressão

- Opções: (a) manter o texto; (b) limpar a leitura de um campo que a mensagem nova não tem.
- Escolhida: (b) (`correlation-edits.ts:179`). Por quê: é a regra da troca de mensagem no bloco de envio (D3 do retorno da F4).

### D5. Expressão que veio noutra linguagem

- Opções: (a) só mostrar o problema; (b) tirar a linguagem quando a pessoa reescreve a expressão.
- Escolhida: (b) (`correlation-edits.ts:212`). A CEL escrita por extenso continua como estava.
- Por quê: o que se escreve na tela é CEL. Sem isso, a única saída do `retrieval-expression-language` seria remover a linha.

### D6. Nome que falta

- Opções: (a) "sem nome", como nas outras definições; (b) o id.
- Escolhida: (b) (`P/model/correlation.ts:42`). Por quê: aqui o nome é opcional (02:02-100 e 02:02-109), e o serviço usa o id nos textos e em `missing`.

### D7. Estrutura com o nome de um tipo simples

- Opções: (a) oferecê-la como tipo; (b) deixá-la de fora.
- Escolhida: (b) (`correlation-property-card.tsx:42`). Por quê: o serviço lê `text`, `number`, `date` e `boolean` como tipo simples antes de procurar a estrutura (`RunKeyType.of`).

### D8. Remover e renomear o que está em uso

- Opções: (a) deixar a validação apontar; (b) recusar a remoção com o motivo e levar o id novo a quem o usa.
- Escolhida: (b) (`correlation.ts:95`, `:104` e `:128`). Vale para a mensagem e a estrutura usadas por uma propriedade e para a propriedade usada por uma chave. Por quê: é o padrão das outras definições.

### D9. Campo do prazo de retenção

- Opções: (a) texto em ISO 8601; (b) o campo de duração que o painel já tem, com limites; (c) um campo novo.
- Escolhida: (b): o `DurationInput` ganhou `limits` e `disabled` (`P/properties/time-inputs.tsx:47`). Sem `limits`, ele se comporta como antes.
- Por quê: reuso. As semanas ficam de fora, porque o serviço lê o prazo com `Duration.parse`, que não as aceita. O prazo começa em 24 horas, o exemplo do desenho. O gravado que não serve continua à vista, com a oferta de trocá-lo.

### D10. Efeitos da chave que a trilha da simulação mostra

- Opções: (a) ler os três efeitos novos; (b) ler só `correlation-updated`.
- Escolhida: (b) (`BO/shared/api/process-simulation-event-contract.ts:5`).
- Por quê: o serviço manda, junto da divergência e da chave sem valor, um `node-problem` com o motivo e os nomes (`RunCorrelations.java:149` e `:161`), que já aparece na trilha, nos problemas e no registro da etapa. Ler os dois repetiria a linha. Efeito não lido sai da trilha sem derrubar a resposta, com teste.

### D11. Onde ficam as chaves na execução

- Opções: (a) no painel da etapa; (b) uma seção da página, abaixo da linha do tempo.
- Escolhida: (b), com a mesma lista na simulação (`P/correlation-keys.tsx:55`). Por quê: a chave é da execução, e não de uma etapa (D26 do desenho).

### D12. Chave que nenhuma mensagem preencheu

- Opções: (a) não mostrar, porque a leitura não a traz; (b) mostrar como "Ainda sem valor".
- Escolhida: (b). Por quê: a pessoa precisa saber que a primeira mensagem a preenche (D03 do desenho). A lista sai das definições da versão.

### D13. Chave de um processo chamado, na simulação

- Opções: (a) escondê-la; (b) mostrá-la com o que o serviço diz.
- Escolhida: (b), com a etapa que o chamou. Por quê: as definições do processo chamado não estão no desenho aberto. O nome da chave vem da trilha; o das propriedades não vem, e aparece o id.

### D14. Textos que a F5 deixou errados

- Opções: (a) só avisar; (b) corrigir.
- Escolhida: (b). Por quê: a ajuda da entrada "Publica mensagem" dizia que, sem espera, a mensagem não é entregue (`BO/app/(painel)/administracao/integracoes/inbound-view.ts:42`). Ela agora fica guardada e é escolhida pelas chaves. A ajuda do nome da mensagem passou a apontar a aba Correlação (`P/definitions/declaration-texts.ts:22`).

### D15. Retenção no detalhe da enviada

- Opções: (a) "guardada por 24 horas"; (b) "se ninguém a esperar, fica guardada por 24 horas".
- Escolhida: (b) (`message-timeline-text.ts:56`). Por quê: o fato traz o prazo declarado, e não se ela foi guardada.

### D16. O que o `run` simulado do e2e calcula

- Opções: (a) o teste diz o resultado; (b) o falso lê a chave da mensagem registrada.
- Escolhida: (b), só para `mensagem.<campo>`; outra expressão é erro do teste. A escolha entre execuções, a ambígua e a guardada não são simuladas.
- Por quê: assim o caso prova o caminho da tela até a chave preenchida. O resto não passa pela tela e tem teste no `run`.

### D17. Um spec de e2e

- Opções: (a) dois, como nas mensagens; (b) um.
- Escolhida: (b), o nome do pedido. Por quê: são oito casos, em cerca de 330 linhas.

## Requisitos da F5 na camada do painel

O efeito no motor é do núcleo e da execução; aqui está só a tela.

| Requisito                                             | No painel                                                                                                  | Arquivos                                                                                                  |
| ----------------------------------------------------- | ---------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------- |
| 01:01-036, 02:02-074                                  | aba Correlação e as chaves da execução                                                                     | `P/definitions/correlation-tab.tsx`, `P/execucao/run-correlation.tsx`                                     |
| 02:02-080, 02:02-082, 02:02-089, 02:02-098            | uma expressão por mensagem; a chave incompleta aparece no cartão dela                                      | `P/definitions/retrieval-expressions.tsx`, `correlation-key-card.tsx`                                     |
| 02:02-083                                             | o aviso da mensagem sem chave no cartão dela; a recusa por falta de valor na simulação e na linha do tempo | `P/definitions/declaration-card.tsx:211`, `message-timeline-text.ts:68`                                   |
| 02:02-084, 02:02-097, 02:02-102                       | a chave é formada por uma ou mais propriedades                                                             | `correlation-key-card.tsx:33`                                                                             |
| 02:02-085, 02:02-088, 02:02-105, 02:02-107, 02:02-129 | a chave ainda livre, e a mensagem que a preencheu na trilha                                                | `P/correlation-keys.tsx`, `P/simulation-event-text.ts:76`                                                 |
| 02:02-087, 02:02-104, 02:02-106                       | a recusa da mensagem de outra execução                                                                     | `P/use-simulation.ts:69`, `message-timeline-text.ts:68`                                                   |
| 02:02-099, 02:02-108, 02:02-112                       | documentação na chave, na propriedade e na expressão; id e extensões lidos e gravados sem mudança          | `P/definitions/documentation-field.tsx`, `expression-fields.tsx:177`, `P/model/draft-declarations.ts:295` |
| 02:02-100, 02:02-109                                  | nome opcional, com o id no lugar                                                                           | `P/model/correlation.ts:42`                                                                               |
| 02:02-101                                             | a chave aceita ficar sem propriedade no rascunho                                                           | `correlation-key-card.tsx:33`                                                                             |
| 02:02-110                                             | tipo simples ou estrutura                                                                                  | `correlation-property-card.tsx:42`                                                                        |
| 02:02-111, 02:02-113, 02:02-114                       | a mensagem e o texto da expressão, com o problema no campo                                                 | `expression-fields.tsx:102`                                                                               |
| 05:05-078, 05:05-081                                  | cada processo declara o próprio tipo e a própria expressão                                                 | os mesmos da aba                                                                                          |
| D18 (retenção)                                        | o prazo na mensagem e no detalhe da enviada                                                                | `retention-field.tsx:30`, `message-timeline-text.ts:56`                                                   |

Os demais da fatia (02:02-073, 075 a 079, 081, 086, 103; 05:05-005, 077, 079, 080; 07:07-236; 08:08-196; 10:10-006 e 321) não pedem tela própria, segundo o "Resta" do retorno do núcleo.

## Critério de aceite de observabilidade do painel

| Item                                                                       | Situação                                                                                                                                                                                                 |
| -------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Os dois motivos novos da recusa têm texto na linha do tempo                | `BO/shared/process/message-timeline-text.ts:68`; `message-timeline-text.spec.ts` e o e2e                                                                                                                 |
| O prazo aparece no detalhe da mensagem enviada                             | `message-timeline-text.ts:56`; `message-timeline-text.spec.ts`                                                                                                                                           |
| Nenhum valor de chave em log do navegador nem em texto de erro             | os arquivos novos não têm `console`; `run-correlation.spec.tsx:122` procura o valor em tudo o que a tela escreve no console e no texto da recusa. O teste cobre a tela da execução, e não a da simulação |
| A chave que não pôde ser calculada fica à vista, com o nome da propriedade | `P/correlation-keys.tsx:55`; `run-correlation.spec.tsx`, `simulation-run.spec.tsx` e o e2e                                                                                                               |

As linhas, as medidas, o vencimento da guardada e o quadro do Grafana não são desta camada. A guardada que vence e a ambígua não aparecem em nenhuma tela: não viram fato.

## Por qual tela cada recurso é usado

- **Declarar propriedades e chaves**: Processos, botão "Definições", aba "Correlação" (`/processos`), com `processes:update`; sem ela, só leitura.
- **Prazo de retenção**: a mesma janela, aba "Mensagens", "Guardar a mensagem que chega antes da espera".
- **Simular**: Processos, "Simular", "Mensagem recebida" na etapa aberta; "Chaves de correlação" fica acima da trilha.
- **Ver as chaves da execução**: `/processos/execucao?run=<id>`, "Chaves de correlação", com `executions:read`.
- **Entregar a mensagem à execução com a chave sem valor**: a mesma tela, "Registrar mensagem" na etapa, da F4.

## O que entrou nos oito arquivos que a outra frente também muda

- `P/process-editor.tsx`, `P/editor-dialogs.tsx` e `P/process-workspace.tsx`: **não mudaram**; a janela que eles abrem já recebe tudo.
- `P/definitions/definitions-dialog.tsx` (só acréscimo): a importação de `CorrelationTab`; a constante `CORRELATION_TAB`, depois de `ITEMS_TAB`; uma linha no fim do comentário do componente; o `CTab` "Correlação", depois da lista de abas; e o `CTabPanel` dela, de três linhas, depois da lista de painéis.
- `P/model/declarations.ts` (só acréscimo): `retention?` em `MessageDeclaration`, com o comentário; logo depois, as interfaces `RetrievalExpression`, `CorrelationProperty` e `CorrelationKey`; e `correlationProperties` e `correlationKeys` logo depois de `messages` em `Declarations`, em `EMPTY_DECLARATIONS` e em `isEmptyDeclarations`.
- `P/model/draft.ts` (só acréscimo): `const { correlationProperties, correlationKeys } = declarations;` depois da linha das mensagens, e as duas linhas que gravam cada lista só quando ela tem conteúdo.
- `P/model/draft-declarations.ts`: três tipos na importação; em `readMessage`, **a linha do `return` virou** a leitura com o `retention`; logo depois, as funções `readExpressionBase`, `readRetrievalExpression`, `readCorrelationProperty` e `readCorrelationKey`; e, em `readDeclarations`, as duas listas depois de `messages`.
- `P/model/declaration-edits.ts`: a importação de `./correlation`; em `declarationIds`, o laço dos ids da correlação; em `declarationUsage`, o uso da mensagem por uma propriedade, antes do `return`; e **duas linhas alteradas**: o fim de `itemUsage` ganhou `.concat(structureUsage(...))`, e o `return` de `renameItem` passou a chamar `withRenamedStructure`.

Quem juntar as duas branches precisa conferir as três linhas alteradas. Nos quatro arquivos proibidos (`panel-commands.ts`, `blocks.ts`, `edit-commands.ts` e `composite.ts`) e na notação, nada mudou, e a fatia não pede nada neles.

## O que rodou

- **Vitest, um arquivo por vez, pelo wrapper**: 44 specs, todos verdes na última rodada de cada um: os 8 novos, os 10 alterados e 26 que já existiam e exercitam o que mudou (janela das definições, rascunho, simulação, tela da execução, durações, contratos e integrações).
- Dois casos falharam na primeira rodada e o erro era do teste (a expressão sem id e o resultado vazio da simulação). Um terceiro achou um **defeito do código novo**, corrigido: a chave de um processo chamado, com id igual ao de uma chave deste, pegava o nome errado.
- **Conferência de tipos do painel com os testes**, pela trava e pelo wrapper: três erros na primeira rodada, todos em specs; zero na segunda. Depois dela, só mudou um comentário.
- **Biome** (`check`) nos 74 arquivos novos e alterados de `apps/frontend`: sem erro.
- `check-instructions`, `check-floci-only` e `check-legacy-name`: ok. O golden `node-types.json` do e2e é igual ao do serviço.
- **Falsos do e2e**, num roteiro do Node fora do repositório: a mensagem com a chave livre, igual, divergente, sem valor e sem o campo, a simulação com `correlations` e a validação com `itemId`. Nenhum desvio dos OpenAPI do `process` e do `run`.

## O que não rodou e o que não foi conferido

- Build, e2e, suíte inteira e cobertura. A meta de 90% no que foi criado ou alterado **não foi medida**.
- Os tipos do `backoffice-e2e`: a permissão era só para os do painel.
- A aparência no navegador: a aba, o cartão da propriedade com várias mensagens e as chaves em tela estreita.
- Outros specs que importam os módulos alterados não foram rodados, como os do cartão no quadro, que usam o falso da execução; a mudança neles é um campo a mais.
- Outro trabalho mudava o serviço `process` e a `process-graph` nesta worktree enquanto eu escrevia. Se o OpenAPI mudar, os falsos precisam de nova conferência.

## Bloqueios e pontos para quem orquestra

Nenhum bloqueio, e nenhuma dependência nova.

1. **`draft-declarations.ts` tem 497 linhas** e `declaration-edits.ts`, 374, acima da referência de 300. Já passavam antes. A divisão (ajudantes de leitura num módulo, correlação noutro) cabe depois que as duas branches se juntarem.
2. **Apoio de teste repetido**: `P/definitions/definitions-test-kit.tsx` repete a montagem que o `definitions-dialog.spec.tsx` tem dentro dele. Não mexi no spec por ser da janela que a outra frente muda.
3. **`docs/`** não é desta camada: se algum guia descreve a janela "Definições" ou a tela da execução, falta citar a correlação (não conferido).

## Arquivos

### Painel (`backoffice`), novos

- `BO/shared/api/`: `run-correlation-contract.ts`, `run-correlation-contract.spec.ts`
- `BO/shared/process/`: `message-retention.ts`, `message-retention.spec.ts`
- `P/`: `correlation-keys.tsx`
- `P/definitions/`: `correlation-tab.tsx`, `correlation-tab.spec.tsx`, `correlation-issues.spec.tsx`, `correlation-property-card.tsx`, `correlation-key-card.tsx`, `retrieval-expressions.tsx`, `expression-fields.tsx`, `retention-field.tsx`, `retention-field.spec.tsx`, `remove-action.tsx`, `definitions-test-kit.tsx`
- `P/execucao/`: `run-correlation.tsx`, `run-correlation.spec.tsx`
- `P/model/`: `correlation.ts`, `correlation.spec.ts`, `correlation-edits.ts`, `correlation-view.ts`, `correlation-view.spec.ts`

### Painel (`backoffice`), alterados

- `BO/shared/api/`: `process-api-fake.ts`, `process-api-fake.spec.ts`, `process-api-simulation.spec.ts`, `process-simulation-contract.ts`, `process-simulation-event-contract.ts`, `process-simulation-event-readers.ts`, `process-simulation-event-readers.spec.ts`, `process-simulation-readers.ts`, `process-simulation-readers.spec.ts`, `run-api-fake.ts`, `run-contract-readers.ts`, `run-contract.ts`
- `BO/shared/process/`: `message-timeline-text.ts`, `message-timeline-text.spec.ts`
- `BO/app/(painel)/administracao/integracoes/`: `inbound-view.ts`
- `P/`: `comparison-view.spec.ts`, `simulation-event-text.ts`, `simulation-event-text.spec.ts`, `simulation-run.tsx`, `simulation-run.spec.tsx`, `simulation-step-details.ts`, `simulation-step-details.spec.ts`, `simulation-test-kit.ts`
- `P/definitions/`: `declaration-card.tsx`, `declaration-texts.ts`, `definitions-dialog.tsx`, `definitions-types.ts`, `documentation-field.tsx`
- `P/execucao/`: `run-diagram.tsx`
- `P/model/`: `declaration-edits.ts`, `declarations.ts`, `declarations-test-kit.ts`, `draft.ts`, `draft-declarations.ts`, `draft-declarations.spec.ts`, `event-capture.spec.ts`, `expression-roots.ts`
- `P/properties/`: `time-inputs.tsx`
- `apps/frontend/backoffice/`: `AGENTS.md`, `README.md`

### E2E (`backoffice-e2e`), novos

- `E2E/`: `process-correlation.spec.ts`
- `E2E/support/`: `process-correlation.ts`
- `E2E/support/execution/`: `correlation.ts`

### E2E (`backoffice-e2e`), alterados

- `E2E/support/`: `process-events.ts`, `process-messages.ts`
- `E2E/support/execution/`: `message-delivery.ts`, `process-runs.ts`, `records.ts`
- `E2E/support/process-service/`: `simulation-answers.ts`
- `E2E/support/run-service/`: `run-handlers.ts`
- `apps/frontend/backoffice-e2e/`: `AGENTS.md`

Nenhum spec das outras fatias do e2e mudou.
