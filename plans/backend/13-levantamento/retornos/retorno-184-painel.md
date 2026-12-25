# F6 (issue #184), painel e e2e da correlação por contexto e por predicado: retorno

Situação: FINAL

Abreviações: `BO` = `apps/frontend/backoffice/src`, `P` = `BO/app/(painel)/processos`, `E2E` = `apps/frontend/backoffice-e2e/src`, `MC` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/MessageCorrelation.java`, `PM` = `apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/PublishMessage.java`.

## Resumo

Os seis itens do pedido estão escritos. A pessoa declara na aba Correlação quais chaves o processo calcula pelos dados dele; o bloco que recebe a mensagem diz se a espera é por chave, por predicado ou só pelo nome; a comparação de revisões, a simulação e a execução mostram a chave calculada, o dado que falta e todas as esperas que a mesma mensagem alcança. Nenhuma rota, permissão, cor ou símbolo mudou, e o BFF não foi tocado. Os testes unitários dos arquivos tocados passam; o e2e novo está escrito e **não foi rodado** (o pedido reserva `tsc`, build e e2e a quem orquestra).

## Conferido antes de escrever

- **O leitor da simulação não aceitava a origem `context`** (o pedido dizia "já aceita, confira"). O leitor da F5 devolvia `null` com origem desconhecida ou com `step` e `messageName` vazios, e um efeito `null` recusa a trilha inteira (`BO/shared/api/process-simulation-trail-readers.ts:275`): a simulação de um processo com chave calculada não abriria. Corrigido em `BO/shared/api/process-simulation-event-readers.ts:215` e `:236`.
- **A regra do predicado** (`MC:57`, `MC:88`, `MC:211` a `:224`): recebem a mensagem todas as esperas com ao menos uma chave calculada com valor em que tudo casa (`byPredicate`); entre as demais, no máximo uma. A mensagem leva a chave quando todas as propriedades dela têm expressão CEL não vazia para aquela mensagem; a assinatura vale quando há vínculo CEL não vazio para todas as propriedades da chave e, da mesma chave, vale a primeira.
- **A execução** (`retorno-184-execucao.md`, "O que o painel e o BFF precisam saber"): a chave calculada vem desde o início em `correlationKeys` (`apps/backend/run/openapi/openapi.yaml:532` e `:662`), com `missing` pelo nome das propriedades, e a leitura não diz a origem. `POST .../runs/{runId}/messages` (`openapi.yaml:1665`) é endereçada a **uma** ativação; a entrega a várias só acontece com a mensagem publicada pelo nome (`PM:251` e `:266`), por outra execução ou pela entrada externa.

## Andamento por item do pedido

| Item                              | Código  | Teste                            |
| --------------------------------- | ------- | -------------------------------- |
| 1. Definições, aba Correlação     | escrito | passa                            |
| 2. Evento e tarefa de recebimento | escrito | passa                            |
| 3. Validação e revisões           | escrito | passa                            |
| 4. Simulação                      | escrito | passa                            |
| 5. Execução                       | escrito | passa                            |
| 6. E2E                            | escrito | não rodado (pedido); Biome passa |

## Decisões

### D1. Onde a pessoa declara a assinatura

- **Opções**: uma seção na aba Correlação, ao lado das propriedades e das chaves; uma caixa dentro do cartão da chave; uma aba própria.
- **Escolhida**: a seção "Assinaturas de correlação" na aba que existe (`P/definitions/correlation-subscriptions.tsx:17`), com as três seções no mesmo componente (`P/definitions/correlation-section.tsx:21`).
- **Por quê**: o pedido manda entrar na aba da F5, sem estrutura paralela, e a assinatura é um elemento próprio do processo (`declarations.correlationSubscriptions`), com id e documentação; dentro do cartão da chave, a assinatura cuja chave sumiu não teria onde aparecer.

### D2. Quando o vínculo nasce

- **Opções**: criar um vínculo vazio por propriedade junto com a assinatura; criar só quando a pessoa escreve a expressão.
- **Escolhida**: só quando ela escreve (`P/model/correlation-subscription-edits.ts:188`); a tela mostra uma linha por propriedade da chave, com ou sem vínculo (`:88`).
- **Por quê**: o vínculo vazio troca o problema "falta o vínculo" (`missing-correlation-binding`) por "expressão em branco" em toda assinatura nova e grava no rascunho um elemento que ninguém escreveu.

### D3. Vínculos que não valem

- **Opções**: escondê-los; apagá-los ao abrir; mostrá-los à parte, com remover.
- **Escolhida**: mostrá-los em "Vínculos que não valem" (`P/definitions/correlation-subscription-card.tsx:89`).
- **Por quê**: o repetido e o de propriedade fora da chave chegam de um documento importado ou de uma chave editada, e a validação os aponta (`repeated-correlation-binding`, `correlation-binding-outside-key`): sem linha na tela, o erro não teria conserto. Apagar ao abrir mudaria o rascunho sem a pessoa pedir.

### D4. Trocar a chave da assinatura

- **Opções**: limpar todos os vínculos; manter todos; manter os das propriedades que a chave nova também tem.
- **Escolhida**: a terceira (`P/model/correlation-subscription-edits.ts:134`).
- **Por quê**: a expressão de uma propriedade comum às duas chaves continua certa, e as outras virariam vínculo fora da chave, que é erro.

### D5. Qual chave a assinatura nova recebe

- **Opções**: nenhuma, com o select obrigatório; a primeira chave sem assinatura.
- **Escolhida**: a primeira livre, escolhida pela própria função que acrescenta a assinatura (`P/model/correlation-subscription-edits.ts:26`); sem nenhuma livre, "Nova assinatura" fica desligada, e o select do cartão só oferece as livres.
- **Por quê**: `correlationKeyRef` é obrigatório no documento, e a chave tem no máximo uma assinatura (`repeated-correlation-subscription`).

### D6. Remover a chave ou a propriedade em uso

- **Opções**: remover em cascata; remover e deixar o erro; recusar dizendo quem usa.
- **Escolhida**: recusar (`P/model/correlation.ts:185` e `:198`).
- **Por quê**: é o que a F5 já faz com a propriedade usada por uma chave e a F4 com a mensagem em uso.

### D7. Ajuda de escrita da expressão do vínculo

- **Opções**: campo de texto só; construtor visual; o mesmo quadro de dados das outras expressões.
- **Escolhida**: o mesmo quadro, `AvailableData` (`P/properties/available-data.tsx:60`), com os dados do processo principal, uma vez por assinatura.
- **Por quê**: o pedido manda a mesma ajuda das outras expressões. São os dados do processo principal porque o `dataPath` só lê `etapas.<bloco>.<dado>` dele; o que se produz num subprocesso chega pelas saídas dele.

### D8. Fixar a chave do dado copiado com um subprocesso aberto

- **Opções**: reaproveitar o `pinKeys` das propriedades, que grava no canvas aberto; não fixar; um comando que grava sempre no processo principal.
- **Escolhida**: o comando `pinDataKeys` (`P/declaration-commands.ts:109`) sobre uma função pura (`P/model/pinned-keys.ts:29`).
- **Por quê**: a janela Definições abre de qualquer nível, e sem fixar, renomear o bloco quebraria a expressão. O `DataPick` mudou para `model/pinned-keys.ts` e quatro arquivos de `P/properties` trocaram só o import.

### D9. Quem decide o critério da espera

- **Opções**: cada tela calcular o seu; uma função pura comum.
- **Escolhida**: `P/model/message-criterion.ts`: `messageCriterion` (`:93`), `calculatedKeyIds` (`:66`) e `reachesEveryWait` (`:137`), usadas no editor, na simulação e na execução.
- **Por quê**: as três telas dizem a mesma regra do `MC`; em três lugares, ela divergiria na primeira mudança.

### D10. Onde o critério aparece

- **Opções**: em todo bloco que cita mensagem; só em quem recebe.
- **Escolhida**: uma nota comum (`P/properties/message-criterion-note.tsx:45`) na tarefa de recebimento (`P/properties/message-fields.tsx:259`) e na definição de mensagem que captura (`P/properties/event-definition-row.tsx:180`).
- **Por quê**: quem envia não espera. O desenho citava `P/properties/event-fields.tsx`, que não tem a definição de mensagem: a tela dela é a `event-definition-row.tsx`.

### D11. Nome da assinatura na comparação de revisões

- **Opções**: o id que o serviço manda; o nome da chave.
- **Escolhida**: o nome da chave, procurado nas definições dos dois lados, a começar pelo mais novo (`P/comparison-view.ts:62`); sem a chave nos dois, fica o id.
- **Por quê**: a assinatura não tem nome, e o id não diz nada a quem compara.

### D12. O efeito da chave calculada na simulação

- **Opções**: aceitar `null` nos campos do efeito que existia; um tipo próprio, separado pela origem.
- **Escolhida**: união discriminada por `origin` (`BO/shared/api/process-simulation-event-contract.ts:118`), com o texto próprio (`P/simulation-event-text.ts:86`).
- **Por quê**: com `null` permitido, a linha "etapa: a mensagem X preencheu" poderia sair com campos vazios; a união obriga o texto a tratar os dois casos.

### D13. A mensagem que alcança várias esperas na simulação

- **Opções**: responder só pela etapa aberta e deixar as outras para a pessoa; mandar uma resposta por espera num pedido só.
- **Escolhida**: uma resposta por espera, no mesmo pedido, e a janela diz quais são (`P/simulation-delivery.ts:33`), só quando ao menos uma chave calculada tem valor.
- **Por quê**: o serviço resolve uma etapa por resposta (`apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/SimulationReader.java:85`). Se uma resposta fecha a espera seguinte, o serviço recusa essa com `message-not-awaited`, e a tela mostra o motivo.

### D14. A chave calculada sem valor

- **Opções**: o mesmo texto de falha, em vermelho, da F5; um texto próprio.
- **Escolhida**: texto comum, com a propriedade e de onde ela sai, por exemplo "Número do pedido (etapas.pedido.numero)" (`P/correlation-keys.tsx:15` e `P/model/correlation-view.ts:105`).
- **Por quê**: antes de a etapa rodar, faltar o dado é o esperado, e não uma falha.

### D15. De onde a execução sabe que a chave é calculada

- **Opções**: pedir a origem no contrato do `run`; tirá-la das definições da versão.
- **Escolhida**: das definições (`P/execucao/version-declarations.ts:5`), que a tela já lê para os nomes.
- **Por quê**: a origem é da versão e não muda durante a execução; o retorno da execução diz que o contrato não mudou.

### D16. Quem mais recebe a mensagem, na execução

- **Opções**: uma lista à parte na página; dizer em cada espera, no painel do bloco.
- **Escolhida**: em cada espera (`P/execucao/message-reach.ts:44` e `P/viewer/run-step-messages.tsx:13`), com o aviso de que o registro feito ali vai só a ela.
- **Por quê**: é onde a pessoa registra a mensagem, e a rota é endereçada: sem o aviso, ela acharia que o registro chega a todas. As esperas de **outras** execuções não vêm na leitura; o texto fala só desta execução.

### D17. Texto da entrada externa

- **Opções**: não mexer; corrigir.
- **Escolhida**: corrigir a frase de "Publica mensagem" (`BO/app/(painel)/administracao/integracoes/inbound-view.ts:41`).
- **Por quê**: ela dizia que a mensagem vai a uma única execução, o que deixou de valer com a chave calculada.

### D18. A chave calculada no `run` simulado do e2e

- **Opções**: o teste gravar a chave pronta com `runs.correlate`; calcular e gravar a cada decisão; calcular na leitura.
- **Escolhida**: na leitura, dos dados que a execução tem (`E2E/support/execution/context-correlation.ts:75`), por dentro do `runView`.
- **Por quê**: gravada pelo teste, a chave não provaria que ela acompanha o dado; calculada na leitura, nenhum caminho que grava dados fica de fora. Só a leitura de um dado é calculada; outra expressão é erro do teste, como já era com `mensagem.<campo>`.

### D19. A mensagem que chega a duas esperas no e2e

- **Opções**: registrar pela tela; publicar por fora, no falso.
- **Escolhida**: publicar por fora, com `runs.publishMessage` (`E2E/support/execution/message-delivery.ts:155`).
- **Por quê**: a rota da tela é endereçada a uma ativação, e a entrega a várias só existe na mensagem publicada pelo nome. O falso só simula a entrega por predicado: a que ninguém recebe assim é erro do teste, porque a escolha entre execuções tem teste no `run`.

### D20. A mudança do dado no e2e

- **Opções**: trocar o dado direto no estado; o processo voltar ao "Pedido".
- **Escolhida**: a volta, com uma decisão automática no desenho ("Número válido?") e a conclusão da tarefa por outra pessoa, `runs.completeElsewhere` (`E2E/support/execution/process-runs.ts:384`).
- **Por quê**: a etapa que roda de novo substitui o dado (ADR 0019), que é o caminho real; mexer no estado provaria só o falso.

### D21. `openBlock` no apoio do editor

- **Opções**: copiar a função do `process-messages.spec.ts`; mudar aquele spec para usar a comum; pôr a comum no apoio e não tocar no outro.
- **Escolhida**: a terceira (`E2E/support/process-editor-screen.ts:89`).
- **Por quê**: o pedido não deixa editar os specs das outras fatias. Fica uma cópia no `process-messages.spec.ts` (veja "Pontos para quem orquestra").

## Requisitos da F6 na camada do painel

Os 24 requisitos são do núcleo e da execução; a tela que faltava, pela tabela do `retorno-184-nucleo.md`:

| Requisito                                   | O que a tela faz                                                                                                                                                                   | Arquivo                                                                                                 |
| ------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------- |
| 02:02-091, 02:02-116, 04:04-144             | cria, mostra, altera e remove as assinaturas do processo, zero ou várias, uma por chave                                                                                            | `P/definitions/correlation-subscriptions.tsx:17`, `P/model/correlation-subscription-edits.ts`           |
| 02:02-092, 02:02-119                        | uma expressão por propriedade da chave, com o problema no campo                                                                                                                    | `P/definitions/binding-fields.tsx:20`                                                                   |
| 02:02-120, 02:02-123                        | documentação da assinatura e do vínculo; ids e extensões lidos e gravados sem perda                                                                                                | `P/definitions/correlation-subscription-card.tsx`, `P/model/draft-declarations.ts:363` a `:397`         |
| 02:02-121, 02:02-122                        | a chave escolhida num select e os vínculos dela                                                                                                                                    | `P/definitions/correlation-subscription-card.tsx:47`                                                    |
| 02:02-124, 02:02-125                        | `dataPath` em CEL, com os dados do processo à mão, e `correlationPropertyRef` pela linha da propriedade                                                                            | `P/definitions/binding-fields.tsx:20`, `P/properties/available-data.tsx:60`                             |
| 02:02-090, 02:02-115, 02:02-117             | o bloco diz que a espera é por predicado; a execução e a simulação mostram a chave calculada                                                                                       | `P/properties/message-criterion-note.tsx:45`, `P/correlation-keys.tsx`, `P/simulation-event-text.ts:86` |
| 02:02-093, 02:02-118, 02:02-126 a 02:02-128 | (tela além do que faltava) a chave aparece desde o início, com o dado que falta, e o valor acompanha a mudança                                                                     | `P/model/correlation-view.ts:129` e `:147`                                                              |
| 07:07-237, 08:08-197, 10:10-325             | (tela além do que faltava) todas as esperas que a mensagem alcança, inclusive as de borda                                                                                          | `P/execucao/message-reach.ts:44`, `P/simulation-delivery.ts:33`                                         |
| 02:02-079                                   | sem tela própria: a nota diz também as chaves da conversa que a mensagem leva                                                                                                      | `P/properties/message-criterion-note.tsx:14`                                                            |
| 11:11-153                                   | **não atendido por inteiro**: o gatilho é o subprocesso de evento, da parte 11; quando ele tiver a definição de mensagem na `event-definition-row.tsx`, a nota aparece sem mudança | nenhum                                                                                                  |

## Códigos de validação, e onde aparecem

| Código                                                                                                                                                                                                                          | Onde                                                                                            |
| ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------- |
| `unknown-correlation-key`, `repeated-correlation-subscription`                                                                                                                                                                  | no select "Chave" ou na lista do cartão da assinatura                                           |
| `unknown-correlation-property`, `repeated-correlation-binding`, `correlation-binding-outside-key`, `missing-correlation-binding`, `correlation-binding-language`, `correlation-binding-blank`, `correlation-binding-expression` | no campo da propriedade; do segundo em diante, e nos vínculos que não valem, na lista do cartão |
| `correlation-key-without-property`                                                                                                                                                                                              | no cartão da chave                                                                              |

O texto é o do serviço. Todos os códigos estão em `P/definitions/correlation-issues.spec.tsx:16`.

## Critério de aceite de observabilidade

Os três critérios do desenho (seção 5, F6) são do backend: a linha com a contagem e a medida `MessageDeliveries`, a falha do vínculo com o nome da propriedade e o `correlation-context.json` nas duas listas. Do painel:

| Item                                                           | Prova                                                                                                            |
| -------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------- |
| Nenhum valor de chave em log do navegador nem em texto de erro | `P/execucao/run-correlation.spec.tsx:125`: espia `log`, `info`, `warn`, `error` e `debug` e lê a recusa          |
| Quem opera vê que a chave mudou pelos dados                    | trilha da simulação: `P/simulation-event-text.spec.ts:168`; a linha diz a chave e as propriedades, nunca o valor |
| Quem opera vê por que a chave não tem valor                    | `P/execucao/run-correlation.spec.tsx:158`                                                                        |
| Quem opera vê quem recebe a mensagem                           | `P/execucao/run-message.spec.tsx:201` e `:225`                                                                   |

O painel não ganhou medida nem trace: nenhuma chamada nova ao BFF existe.

## Por qual tela cada recurso é usado

- **Assinaturas e vínculos**: Processos, editor, "Definições", aba "Correlação", seção "Assinaturas de correlação".
- **Critério da espera**: Processos, editor, propriedades da tarefa "Receber mensagem" e do evento que captura uma mensagem.
- **O que mudou entre versões**: Processos, "Versões", comparação de revisões.
- **Chave calculada e entrega a várias esperas na simulação**: Processos, editor, "Simular".
- **Chave calculada, dado que falta e quem recebe**: Processos, "Execuções", a execução: "Chaves de correlação" e a seção "Mensagem" do bloco.
- **Entrada externa que publica a mensagem**: Administração, Integrações, aba "Entradas" (só o texto).

## O que entrou nos arquivos que a outra sessão também muda

Só acréscimo, logo depois do que é das chaves de correlação:

- `P/model/declarations.ts` (+19): linhas 103 a 118, as interfaces `CorrelationPropertyBinding` e `CorrelationSubscription`, depois de `CorrelationKey`; linha 168, `correlationSubscriptions` em `Declarations`; linha 181, a lista vazia em `EMPTY_DECLARATIONS`; linha 194, a condição em `isEmptyDeclarations`.
- `P/model/draft-declarations.ts` (+43): linhas 8 e 9, os dois tipos no import; linhas 363 a 398, `readPropertyBinding` e `readCorrelationSubscription`, depois de `readCorrelationKey`; linhas 529 a 533, `correlationSubscriptions` em `readDeclarations`.
- `P/model/draft.ts` (+4): linha 83, a leitura do membro; linhas 94 a 96, o membro gravado só com conteúdo.
- `P/process-editor.tsx`, `P/editor-dialogs.tsx`, `P/process-workspace.tsx`, `P/model/declaration-edits.ts` e `P/definitions/definitions-dialog.tsx`: **nada**. A aba já existia, e o comando novo chega pelo `editor` que a janela recebe.
- `P/properties/panel-commands.ts`, `P/model/blocks.ts`, `P/edit-commands.ts` e `P/model/composite.ts`: **nada**, como pedido.

## O que rodou

- **Biome** (`check --write`) nos arquivos alterados e novos de `apps/frontend`: sem problema.
- `node tools/ai/check-instructions.mjs`: ok.
- **Vitest**, um arquivo por vez pelo `heavy-run`, todos passando:

  44 arquivos, 570 testes (caminho a partir de `P`, `BO/app/(painel)` ou `BO/..`).

- `administracao/integracoes/inbound-view.spec.ts`: 11
- `comparison-view.spec.ts`: 11
- `declaration-commands.spec.ts`: 11
- `definitions/correlation-issues.spec.tsx`: 27
- `definitions/correlation-subscriptions.spec.tsx`: 12
- `definitions/correlation-tab.spec.tsx`: 16
- `definitions/definitions-dialog.spec.tsx`: 25
- `editor-dialogs.spec.tsx`: 12
- `execucao/message-reach.spec.ts`: 4
- `execucao/run-correlation.spec.tsx`: 7
- `execucao/run-message.spec.tsx`: 9
- `execucao/run-step-states.spec.ts`: 20
- `model/correlation-subscription-edits.spec.ts`: 12
- `model/correlation-view.spec.ts`: 8
- `model/correlation.spec.ts`: 28
- `model/draft-declarations.spec.ts`: 12
- `model/event-capture.spec.ts`: 8
- `model/message-criterion.spec.ts`: 15
- `model/pinned-keys.spec.ts`: 4
- `process-editor-simulation.spec.tsx`: 2
- `properties/available-data.spec.tsx`: 4
- `properties/block-properties-for-each.spec.tsx`: 5
- `properties/condition-builder-group.spec.tsx`: 3
- `properties/data-flow-conditions.spec.tsx`: 9
- `properties/data-flow-keys.spec.tsx`: 5
- `properties/event-definitions.spec.tsx`: 26
- `properties/event-fields.spec.tsx`: 27
- `properties/message-criterion-note.spec.tsx`: 6
- `properties/message-fields.spec.tsx`: 13
- `revision-compare.spec.tsx`: 8
- `simulation-delivery.spec.ts`: 7
- `simulation-dialog.spec.tsx`: 7
- `simulation-event-answers.spec.tsx`: 14
- `simulation-event-text.spec.ts`: 21
- `simulation-run.spec.tsx`: 15
- `simulation-step-answers.spec.tsx`: 9
- `simulation-step-details.spec.ts`: 10
- `simulation-step.spec.tsx`: 10
- `simulation-trail-text.spec.ts`: 21
- `src/shared/api/process-simulation-event-readers.spec.ts`: 23
- `use-simulation.spec.tsx`: 8
- `viewer/process-run-viewer.spec.tsx`: 25
- `viewer/run-step-panel.spec.tsx`: 31
- `viewer/step-details.spec.ts`: 9

- **Cobertura** (41 specs, um por vez, em JSON, somados por arquivo): nos 50 fontes do painel que a fatia criou ou mudou, 97,1% de linhas (1546 de 1592) e 92,9% de ramos (1225 de 1318). Das linhas escritas nesta fatia, só dois ramos ficam sem teste, os dois de defesa: o documento que não se lê na comparação (`P/comparison-view.ts:101`) e a propriedade sem vínculo numa chave que a função já exigiu completa (`P/model/correlation-view.ts:117`). Os arquivos abaixo de 90% nessa soma (`draft.ts`, `block-properties.tsx`, `branch-editor.tsx`, `run-situation.tsx` e outros) têm só linhas anteriores descobertas, cobertas ou não por specs que não rodei.
- **Os falsos do e2e fora do navegador**: um roteiro de Node, fora do repositório, montou os mesmos mundos da fixture e passou pelo caminho do spec novo. Resultado: sem dado, a chave vem com `missing: ["Número do pedido"]`; com o número 0, o "Pedido" reabre com a chave 0; corrigido para 7, abrem as duas esperas; a mensagem publicada com 8 não casa com nenhuma; a publicada com 7 fecha as duas e abre "Encerrar o pedido"; a registrada pela etapa fecha só ela, e a de valor errado deixa `run.message-rejected.v1` na linha do tempo. As oito leituras da execução e a resposta da simulação com o efeito `context` passaram na conferência contra o OpenAPI do `run` e do `process`, sem desvio.

## O que não rodou

- `tsc`/`typecheck`, build, e2e e a suíte inteira (reservados a quem orquestra).
- **O e2e novo nunca foi executado.** Conferi por leitura os papéis, os nomes acessíveis e os textos contra os componentes, e os falsos contra o OpenAPI do `run`.
- A cobertura do painel inteiro: medi só os 50 arquivos da fatia (seção acima).

## Pontos não conferidos

- As telas não foram vistas no navegador.
- O e2e não cobre a simulação de uma mensagem que alcança várias esperas nem a comparação de revisões: os dois só têm teste unitário (`P/simulation-event-answers.spec.tsx:209`, `P/comparison-view.spec.ts:239`).

## Bloqueios

Nenhum.

## Pontos para quem orquestra

1. **Todo teste do e2e com execução passa pelo falso alterado**: `runView` (`E2E/support/run-service/run-handlers.ts:105`) agora lê o documento da versão em toda leitura de execução, e a versão que não estiver publicada no falso vira erro do teste. As etapas do roteiro já exigiam isso ao abrir; se algum spec antigo falhar com "não está publicada no e2e", a causa é essa.
2. **Tamanho de arquivo**: `P/model/draft-declarations.ts` tem 540 linhas (497 antes) e `E2E/support/execution/process-runs.ts`, 403 (a referência é cerca de 300); `P/definitions/correlation-subscription-card.tsx` tem 284, com a função do cartão acima de 80. Dividir o primeiro é da próxima fatia que mexer nele, porque a outra sessão também o edita.
3. **Achado que já existia, não corrigido**: o `pinKeys` das propriedades (`P/properties/block-properties.tsx:78`) grava `pick.stepKey` como chave do bloco sem conferir se o dado vem da captura de um evento; nesse caso, a chave da captura viraria a do bloco. O `withPinnedKeys` (`P/model/pinned-keys.ts:29`) já trata isso e pode substituí-lo.
4. **Cópia de `openBlock`** em `E2E/process-messages.spec.ts:66`: pode passar a usar a de `E2E/support/process-editor-screen.ts:89`.

## Arquivos

### Painel (`backoffice`), novos

- `P/definitions/binding-fields.tsx`
- `P/definitions/correlation-section.tsx`
- `P/definitions/correlation-subscription-card.tsx`
- `P/definitions/correlation-subscriptions.spec.tsx`
- `P/definitions/correlation-subscriptions.tsx`
- `P/execucao/message-reach.spec.ts`
- `P/execucao/message-reach.ts`
- `P/execucao/version-declarations.ts`
- `P/model/correlation-subscription-edits.spec.ts`
- `P/model/correlation-subscription-edits.ts`
- `P/model/message-criterion.spec.ts`
- `P/model/message-criterion.ts`
- `P/model/pinned-keys.spec.ts`
- `P/model/pinned-keys.ts`
- `P/properties/message-criterion-note.spec.tsx`
- `P/properties/message-criterion-note.tsx`
- `P/simulation-delivery.spec.ts`
- `P/simulation-delivery.ts`

### Painel (`backoffice`), alterados

- `apps/frontend/backoffice/AGENTS.md`
- `apps/frontend/backoffice/README.md`
- `BO/app/(painel)/administracao/integracoes/inbound-view.ts`
- `P/comparison-view.spec.ts`
- `P/comparison-view.ts`
- `P/correlation-keys.tsx`
- `P/declaration-commands.spec.ts`
- `P/declaration-commands.ts`
- `P/definitions/correlation-issues.spec.tsx`
- `P/definitions/correlation-key-card.tsx`
- `P/definitions/correlation-tab.spec.tsx`
- `P/definitions/correlation-tab.tsx`
- `P/definitions/definitions-dialog.spec.tsx`
- `P/definitions/definitions-test-kit.tsx`
- `P/definitions/definitions-types.ts`
- `P/editor-dialogs.spec.tsx`
- `P/execucao/run-correlation.spec.tsx`
- `P/execucao/run-correlation.tsx`
- `P/execucao/run-message.spec.tsx`
- `P/execucao/run-situation.tsx`
- `P/execucao/run-step-states.ts`
- `P/execucao/run-wait-marks.ts`
- `P/model/correlation-edits.ts`
- `P/model/correlation-view.spec.ts`
- `P/model/correlation-view.ts`
- `P/model/correlation.spec.ts`
- `P/model/correlation.ts`
- `P/model/declarations-test-kit.ts`
- `P/model/declarations.ts`
- `P/model/draft-declarations.spec.ts`
- `P/model/draft-declarations.ts`
- `P/model/draft.ts`
- `P/model/event-capture.spec.ts`
- `P/properties/available-data.spec.tsx`
- `P/properties/available-data.tsx`
- `P/properties/block-properties.tsx`
- `P/properties/branch-editor.tsx`
- `P/properties/condition-builder.tsx`
- `P/properties/event-definition-row.tsx`
- `P/properties/event-definitions.spec.tsx`
- `P/properties/for-each-fields.tsx`
- `P/properties/message-fields.spec.tsx`
- `P/properties/message-fields.tsx`
- `P/simulation-dialog.tsx`
- `P/simulation-event-answers.spec.tsx`
- `P/simulation-event-answers.tsx`
- `P/simulation-event-form.tsx`
- `P/simulation-event-text.spec.ts`
- `P/simulation-event-text.ts`
- `P/simulation-run.spec.tsx`
- `P/simulation-run.tsx`
- `P/simulation-step-answers.tsx`
- `P/simulation-step-details.spec.ts`
- `P/simulation-step.tsx`
- `P/simulation-trail-text.spec.ts`
- `P/simulation-trail-text.ts`
- `P/simulation-trail.tsx`
- `P/use-simulation.spec.tsx`
- `P/use-simulation.ts`
- `P/viewer/run-step-messages.tsx`
- `P/viewer/step-details.ts`
- `BO/shared/api/process-simulation-event-contract.ts`
- `BO/shared/api/process-simulation-event-readers.spec.ts`
- `BO/shared/api/process-simulation-event-readers.ts`
- `BO/shared/api/run-correlation-contract.ts`

### E2E (`backoffice-e2e`), novos

- `E2E/process-correlation-context.spec.ts`
- `E2E/support/execution/context-correlation.ts`
- `E2E/support/process-correlation-context.ts`

### E2E (`backoffice-e2e`), alterados

- `apps/frontend/backoffice-e2e/AGENTS.md`
- `E2E/support/execution/correlation.ts`
- `E2E/support/execution/message-delivery.ts`
- `E2E/support/execution/process-runs.ts`
- `E2E/support/process-editor-screen.ts`
- `E2E/support/run-service/run-handlers.ts`
