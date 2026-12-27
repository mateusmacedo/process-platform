Situação: FINAL 2

# Retorno: tela de importação de contratos (I6, I7, I10c)

## Atenção ao e2e: o que difere do primeiro aviso dos nomes

- A aba é `Serviços` (`definitions-dialog.tsx:108`); "Interfaces de serviço" é o título da seção dentro dela.
- A escolha do tipo de importação é um `group` (fieldset), não um `radiogroup`.
- Nomes novos da reimportação: regions `Mudadas`, `Novas`, `Sumiram do arquivo`, `Não podem ser importadas`, `Iguais`; combobox `Operação que <nome> substitui`.
- Escape e foco entre os dois diálogos não foram conferidos no navegador (só o retorno do foco ao botão, em jsdom).

## Nomes acessíveis

Decididos antes do diálogo; o e2e pode se basear neles. Onde o nome tem `<...>`, é o nome do contrato, da operação ou do campo.

### Aba `Serviços` (dentro do diálogo "Definições do processo"), seção "Interfaces de serviço"

O nome da aba é `Serviços` (`definitions-dialog.tsx:108`).

| Controle                          | Papel  | Nome                |
| --------------------------------- | ------ | ------------------- |
| Abrir a importação                | button | `Importar contrato` |
| Criar interface à mão (já existe) | button | `Nova interface`    |

### Diálogo de importação

Irmão do diálogo "Definições do processo", por cima dele.

| Passo        | Controle              | Papel                              | Nome                                                                           |
| ------------ | --------------------- | ---------------------------------- | ------------------------------------------------------------------------------ |
| todos        | diálogo               | dialog                             | `Importar contrato` (na reimportação, `Atualizar contrato`)                    |
| todos        | desistir              | button                             | `Cancelar`                                                                     |
| 1            | escolha do tipo       | group (fieldset, não é radiogroup) | `O que você vai importar`                                                      |
| 1            | opções                | radio                              | `Contrato de serviço` (marcada ao abrir), `Exemplo de JSON`                    |
| 1            | arquivo               | campo de arquivo (label)           | `Arquivo do contrato` ou `Arquivo do exemplo`; escolher o arquivo já o envia   |
| 1, 3         | falha de rede         | alert + button                     | `Tentar de novo`                                                               |
| 1            | recusa do arquivo     | alert                              | texto do código                                                                |
| 2            | busca                 | searchbox                          | `Buscar operação`                                                              |
| 2            | lista                 | group (fieldset)                   | `Operações`                                                                    |
| 2            | cada operação aceita  | checkbox                           | `<nome da operação>` (a linha do transporte é a descrição)                     |
| 2            | operação recusada     | texto, sem checkbox                | `Não pode ser importada: <motivo>`                                             |
| 2            | conexão               | combobox                           | `Conexão do serviço`                                                           |
| 2            | sem conexão no espaço | link                               | `Criar conexão`                                                                |
| 2            | avançar e voltar      | button                             | `Ver a prévia`, `Voltar`                                                       |
| 3            | prévia                | region                             | `Prévia do contrato`                                                           |
| 3 (exemplo)  | nome da mensagem      | textbox                            | `Nome da mensagem`                                                             |
| 3 (exemplo)  | envelope              | textbox só de leitura              | `Envelope para enviar a mensagem`                                              |
| 3 (exemplo)  | copiar o envelope     | button                             | `Copiar o envelope` (texto visível `Copiar`)                                   |
| 3            | aplicar               | button                             | `Usar no processo`                                                             |
| reimportação | grupos (region cada)  | region                             | `Mudadas`, `Novas`, `Sumiram do arquivo`, `Não podem ser importadas`, `Iguais` |
| reimportação | marcar operação       | checkbox                           | `<nome da operação>` (mudadas vêm marcadas; novas, não)                        |
| reimportação | ligar nova à antiga   | combobox                           | `Operação que <nome> substitui`                                                |

Aplicar fecha o diálogo e devolve o foco ao botão que o abriu.

### Cartão do contrato

| Controle           | Papel                       | Nome                                                                                          |
| ------------------ | --------------------------- | --------------------------------------------------------------------------------------------- |
| cartão             | region                      | `Contrato <nome do contrato>`                                                                 |
| conexão do serviço | combobox (dentro da region) | `Conexão do serviço`                                                                          |
| reimportar         | button                      | `Atualizar com novo arquivo: <nome do contrato>` (texto visível `Atualizar com novo arquivo`) |
| remover            | button                      | `Remover o contrato <nome do contrato>` (texto visível `Remover`)                             |

No cartão da operação (region `Operação <nome>`, já existe): a linha `Transporte: <método> <caminho>` e a table `Para onde vai cada campo`.

### Bloco guiado (painel de propriedades da tarefa automatizada e do envio)

| Controle   | Papel                | Nome                             |
| ---------- | -------------------- | -------------------------------- |
| operação   | combobox (já existe) | `Operação do serviço`            |
| atividade  | combobox (já existe) | `Atividade`                      |
| conexão    | combobox (já existe) | `Conexão`                        |
| entradas   | group (já existe)    | `Entrada da atividade`           |
| cada campo | textbox (já existe)  | `Expressão de <título do campo>` |

## Andamento

Itens A a F feitos. Caminhos abaixo relativos a `apps/frontend/backoffice/src`; `P/` é `app/(painel)/processos/`.

- A: o rascunho lê e grava `implementationRef`, `endPoints` e `serviceContracts` (`P/model/draft-contracts.ts`, `P/model/draft.ts`).
- B: bloco guiado (`P/model/operation-activity.ts`, `P/activity-switch.ts`, `P/properties/block-operation-field.tsx`).
- C: a linha `Transporte: ...` aparece na versão publicada (`P/properties/block-operation-field.tsx`) e no painel da execução (`P/viewer/run-step-operations.tsx`).
- D: diálogo em `P/definitions/contract-import/`; rota `shared/api/process-api.ts:228`; serviço do editor `P/use-editor-services.ts:34`.
- E: `P/definitions/contract-card.tsx:31`, `P/definitions/operation-transport.tsx:58`, `P/model/contract-edits.ts`, `contract-compare.ts:119`, `contract-refresh.ts:191`.
- F: sete textos em `shared/api/process-errors.ts:37-49`.

## O que mudou em relação ao desenho

1. Os códigos de validação novos não ganharam texto no painel: a tela mostra a mensagem que o serviço manda (`shared/api/process-contract-readers.ts:197-199` exige `message` preenchida). Se o serviço simulado do e2e devolver esses códigos, a mensagem é a dele.
2. A marca "não está mais no contrato" não tem membro no documento: fica em `extensionElements.missingFromContract` da operação (`P/model/contract-refresh.ts:19`); o teste `contract-refresh.spec.ts` confere que sobrevive à leitura do rascunho.
3. A reimportação tem um quinto grupo, `Não podem ser importadas`, para a operação que o processo tem e o arquivo novo recusa.
4. O cartão mostra os problemas do contrato e do ponto de acesso (`unknown-endpoint`, `endpoint-connection-missing`, `endpoint-connection-unknown`), e a janela abre em `Serviços` por eles (`P/definitions/contract-card.tsx`, `definitions-opening.ts`). Os `binding-*` e `unknown-implementation` levam o id da operação ou da interface e aparecem nos cartões delas; `activity-without-binding` e `operation-connection-mismatch` são do bloco.
5. O envelope já mostra o nome com o número de desempate que a mensagem vai ter. Na reimportação, no máximo 50 mudadas vêm marcadas.
6. A comparação da reimportação chama a rota em levas de 50 (`P/definitions/contract-import/contract-proposal.ts:56`).
7. Os tipos de conexão oferecidos são os `http`, também para SOAP (as duas atividades guiadas usam conexão `http`).
8. O diálogo tem `Cancelar` e `Voltar`; no passo 3 de um exemplo, `Voltar` vai ao passo 1.

## Decisões

| Questão                                          | Opções                                                               | Escolhida                                                                                                                 | Porquê                                                                |
| ------------------------------------------------ | -------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------- |
| `endPoints`/`serviceContracts` em `Declarations` | opcionais; obrigatórios                                              | obrigatórios, gravados só quando não vazios                                                                               | o código não repete `?? []` e o documento gravado não muda            |
| Leitura do vínculo no rascunho                   | remontar campo a campo; validar e devolver o objeto                  | validar e devolver o original                                                                                             | não perde membro que o painel não conhece                             |
| Editor da atividade guiada                       | editor novo; moldar o catálogo por bloco                             | moldar o catálogo                                                                                                         | os editores existentes funcionam sem mudança                          |
| Sair da atividade guiada                         | limpar a conexão; manter                                             | manter                                                                                                                    | a pessoa não perde a escolha                                          |
| Lista simples na resposta                        | com ou sem `payloadList`                                             | sem (serve de fonte do "para cada")                                                                                       | pedido do item B                                                      |
| Ids da proposta                                  | usar os da proposta; trocar todos                                    | trocar todos (`P/model/proposal-ids.ts`)                                                                                  | não colidem entre importações                                         |
| Nome repetido                                    | recusar; numerar                                                     | numerar (" 2")                                                                                                            | a importação não trava                                                |
| Nome na reimportação                             | manter o da pessoa; o do arquivo                                     | o do arquivo, sem repetir; o que só tinha o número do desempate fica com ele                                              | desenho 5.6, item 3                                                   |
| Remover contrato                                 | deixar mensagens e erros; tirar os órfãos                            | tirar o que só ele usava; recusar se uma operação estiver em uso                                                          | não deixa lixo nem quebra bloco                                       |
| Diálogo de importação                            | dentro do diálogo das definições; irmão                              | irmão, com `focus={false}` no de fora                                                                                     | Escape não fecha os dois                                              |
| Envio do arquivo                                 | botão "Enviar"; ao escolher                                          | ao escolher                                                                                                               | igual à importação de JSON Schema                                     |
| Texto da recusa                                  | só o do painel; só o do serviço; o do painel com o motivo do serviço | o do painel, seguido do motivo em `contract_not_readable`, `contract_format_not_supported` e `contract_selection_invalid` | o texto de cada `code` é do painel; o motivo é o que o `code` não diz |
| Nada marcado na reimportação                     | bloquear; aplicar                                                    | aplicar (atualiza a origem e marca as sumidas), sem chamar a rota                                                         | a marca não depende de escolha                                        |

## Estados da tela e os testes

Arquivos: `CI` = `P/definitions/contract-import/contract-import.spec.tsx`, `CC` = `contract-card.spec.tsx`, `CP` = `contract-import-parts.spec.tsx` (mesma pasta).

| Estado                                                       | Teste                                                   |
| ------------------------------------------------------------ | ------------------------------------------------------- |
| lista, prévia, nada muda até "Usar no processo", foco volta  | CI "lista, mostra a prévia..."                          |
| busca sem resultado                                          | CI "filtra pela busca..."                               |
| operação recusada com motivo                                 | CI "mostra o motivo, sem caixa..."                      |
| aviso do Postman presente e ausente; título já existente     | CI "avisa sobre o caminho..." e "não mostra o aviso..." |
| voltar mantendo a escolha                                    | CI "volta da prévia..."                                 |
| mais de 2 MiB, sem enviar; arquivo vazio; arquivo ilegível   | CI (dois) e CP "diz quando o navegador não lê..."       |
| 413 `contract_too_large` e `payload_too_large`               | CI "mostra o texto do 413 ..."                          |
| falha de rede com "Tentar de novo"                           | CI "oferece tentar de novo..."                          |
| proposta que o leitor do documento não entende               | CI "recusa a proposta..."                               |
| exemplo de JSON, nome e envelope                             | CI "mostra o envelope..."                               |
| quem só lê não vê o botão; "Cancelar" não muda nada          | CI (dois)                                               |
| conexão: lendo, falha, nenhuma (link), fora da lista         | CP "ConnectionField"                                    |
| trocar conexão e blocos; remover; remover em uso             | CC                                                      |
| reimportar mantendo ids e marcando a sumida; ligar renomeada | CC                                                      |

Também testados: "Lendo o arquivo…" e "Convertendo as operações…" anunciados, falha na conversão com "Tentar de novo" e recusa 400 `contract_not_readable` com o texto do serviço, sem nova tentativa (`contract-import-states.spec.tsx`); problema do ponto de acesso e do contrato no cartão, abrindo em `Serviços` (CC); um desfazer devolve ponto de acesso e blocos (`P/use-process-editor.spec.ts`); proposta com os membros que o serviço grava passa sem ajuste e sem sobrar id (`P/model/contract-real-proposal.spec.ts`; montada a partir de `ContractDeclarations.java:58-115`, não é uma resposta capturada).

## Textos de erro (`shared/api/process-errors.ts:37-49`)

`contract_format_unknown`, `contract_format_not_supported`, `contract_not_readable`, `contract_without_operations`, `contract_too_many_operations`, `contract_selection_invalid`, `contract_too_large`: cada um diz o que houve e o que fazer. Do arquivo, no navegador: "O arquivo passa de 2 MiB. Envie um arquivo menor.", "O arquivo <nome> está vazio.", "Não foi possível ler o arquivo <nome>."

## Observabilidade e dados

O painel não registra nada novo, como a importação de JSON Schema: não há `console` nem `client_event` nos arquivos novos, e o conteúdo do arquivo só vai no corpo do pedido. Pelo retorno dos leitores (`retorno-importacao-leitores.md`, seção 7, worktree `agent-a23fd74ae3046c69f`): o `process` registra a linha do pedido (`requestId`, estado, duração, `code` da recusa), o span, a duração por rota e a contagem de recusas, mais uma linha `INFO` na conversão; o BFF registra a linha e a medida da rota quando ela está na lista dele. Não conferido nesta worktree, que ainda não tem a rota.

## Roteiro da conferência pela tela

1. Abrir um processo, "Definições do processo", aba `Serviços`.
2. "Importar contrato", escolher um OpenAPI, marcar uma operação, escolher a conexão, "Ver a prévia", "Usar no processo".
3. Conferir o cartão, a linha do transporte e a tabela de campos.
4. Num bloco de tarefa automatizada, escolher a operação: a atividade, a conexão e um campo por dado aparecem.
5. Trocar a conexão no cartão e conferir o bloco; desfazer uma vez volta os dois.
6. "Atualizar com novo arquivo" com uma operação mudada, uma a menos e uma renomeada.
7. "Remover o contrato" com bloco usando (recusa) e sem uso.
8. "Exemplo de JSON": conferir o envelope e publicar a mensagem pela entrada de eventos.

## Texto para o guia de uso

**Importar o contrato de um serviço.** Em "Definições do processo", na aba "Serviços", use "Importar contrato" e escolha um arquivo OpenAPI 3 ou uma coleção do Postman de até 2 MiB. Marque até 50 operações, escolha a conexão e confira a prévia; nada muda no processo antes de "Usar no processo". No bloco, ao escolher a operação, a atividade, a conexão e os campos de entrada já vêm prontos. Quando o serviço mudar, use "Atualizar com novo arquivo": o que você já ligou continua ligado, e a operação que saiu do arquivo fica marcada. Para só descrever uma mensagem recebida, importe um "Exemplo de JSON" e copie o envelope.

## Pendências conhecidas

- Os componentes não foram medidos contra o limite de ~80 linhas por função; a divisão foi a dos dois hooks citados.

## Testes rodados (Vitest, um arquivo por vez, `heavy-run`)

- Novos: `draft-contracts` 13, `operation-activity` 18, `guided-operation` 5, `run-step-operations` 2, `contract-reading-readers` 7, `process-api-contracts` 3, `contract-edits` 8, `contract-refresh` 10, `contract-import` 15, `contract-card` 6, `contract-import-parts` 9, `contract-import-states` 4, `contract-real-proposal` 1, `contract-soap` 2: todos passaram. `use-process-editor` (38, com o teste novo) também.
- Antigos que importam os módulos mudados (44 arquivos de `P/definitions`, editor, workspace, erros e rota, além de `viewer/run-step-*` e os do bloco): todos passaram.
- Não rodados: `tsc`, build, e2e e a suíte inteira; cobertura não medida.

## Rodada de correções

Os números de linha citados acima são de antes desta rodada e da formatação.

| Item | O que mudou                                                                                                                                                                                                                                                      | Teste                                                                                                            | Resultado            |
| ---- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------- | -------------------- |
| 1    | `serviceDetail` extraída para `shared/api/api-result.ts` e usada por `connection-errors.ts` e `process-errors.ts` (`CODES_WITH_SERVICE_DETAIL`); `reading-failure.ts` só trata o 413 sem `contract_`; texto curto nos três códigos                               | `process-errors.spec.ts` (motivo, `title` igual ao código, código sem motivo), `contract-import-states.spec.tsx` | passou               |
| 2    | cartão diz "1 operação" / "n operações"                                                                                                                                                                                                                          | `contract-card.spec.tsx`                                                                                         | passou               |
| 3    | cada contrato acima das interfaces dele; as escritas à mão no fim (`interfaces-tab.tsx`, `serviceCards`)                                                                                                                                                         | `contract-card.spec.tsx`, dois contratos                                                                         | passou               |
| 4    | botão de copiar o envelope, com aviso de sucesso e de falha (`envelope-box.tsx`); o nome do campo não mudou                                                                                                                                                      | `contract-import-parts.spec.tsx`                                                                                 | passou               |
| 5    | `implementationRef` sem uso removido                                                                                                                                                                                                                             | `tsc` não rodado por mim                                                                                         | a conferir           |
| 6    | `refreshedInterfaces` escolhe antes a interface que recebe as novas, sem alterar variável de fora                                                                                                                                                                | `contract-refresh.spec.ts`                                                                                       | passou               |
| 7    | `Group` genérico, sem `as` nem `refused.find`; títulos `<h3 className="h6">`                                                                                                                                                                                     | `contract-card.spec.tsx`                                                                                         | passou               |
| 8    | tipos nomeados e objeto único nas funções citadas                                                                                                                                                                                                                | testes dos arquivos                                                                                              | passou               |
| 9    | comentário movido para `InterfacesTab`                                                                                                                                                                                                                           | sem teste                                                                                                        | -                    |
| 10   | `biome check --write apps/frontend/backoffice`; removida uma variável sem uso                                                                                                                                                                                    | `biome check`                                                                                                    | sem erro e sem aviso |
| 11   | hooks divididos por papel: leituras (`use-import-readings.ts`), arquivo (`use-contract-import.ts`), escolhas (`use-import-choices.ts`), aplicação (`apply-import.ts`, `applyChosen`); `useImportSteps` 65, `useImportReadings` 76, `useContractImport` 43 linhas | testes da importação                                                                                             | passou               |
| 12   | "Tentar de novo" na conversão (teste já existia) e na comparação da reimportação (teste novo). O teste novo achou um defeito: a nova tentativa refazia a comparação, mas não marcava as mudadas; agora passa pelo mesmo caminho da primeira                      | `contract-import-states.spec.tsx` (5)                                                                            | passou               |

Rodados depois das mudanças: 41 arquivos de teste (importação, `definitions/`, contrato no modelo, rascunho, atividade guiada, `use-process-editor`, erros e rota), um por vez: todos passaram.

## Arquivos

```text
 M app/(painel)/processos/activity-choices.spec.ts
 M app/(painel)/processos/activity-choices.ts
 M app/(painel)/processos/activity-problems.ts
 M app/(painel)/processos/activity-switch.ts
 M app/(painel)/processos/declaration-commands.ts
 M app/(painel)/processos/definitions/correlation-subscriptions.tsx
 M app/(painel)/processos/definitions/definitions-dialog.tsx
 M app/(painel)/processos/definitions/definitions-opening.ts
 M app/(painel)/processos/definitions/definitions-test-kit.tsx
 M app/(painel)/processos/definitions/interfaces-tab.tsx
 M app/(painel)/processos/definitions/operation-card.tsx
 M app/(painel)/processos/editor-dialogs.tsx
 M app/(painel)/processos/model/data-catalog.spec.ts
 M app/(painel)/processos/model/data-catalog.ts
 M app/(painel)/processos/model/declaration-edits.ts
 M app/(painel)/processos/model/declarations-test-kit.ts
 M app/(painel)/processos/model/declarations.ts
 M app/(painel)/processos/model/draft-declarations.ts
 M app/(painel)/processos/model/draft-interfaces.ts
 M app/(painel)/processos/model/draft.ts
 M app/(painel)/processos/model/event-capture.spec.ts
 M app/(painel)/processos/model/interfaces.ts
 M app/(painel)/processos/process-editor.tsx
 M app/(painel)/processos/process-workspace.tsx
 M app/(painel)/processos/properties/activity-fields.tsx
 M app/(painel)/processos/properties/block-operation-field.tsx
 M app/(painel)/processos/properties/block-operation-test-kit.tsx
 M app/(painel)/processos/properties/block-properties.tsx
 M app/(painel)/processos/use-editor-services.ts
 M app/(painel)/processos/use-process-editor.spec.ts
 M app/(painel)/processos/viewer/run-step-operations.tsx
 M app/(painel)/processos/viewer/step-operations.spec.ts
 M app/(painel)/processos/viewer/step-operations.ts
 M shared/api/activity-type-contract-readers.ts
 M shared/api/activity-type-contract.ts
 M shared/api/api-result.ts
 M shared/api/connection-errors.ts
 M shared/api/process-api-fake.ts
 M shared/api/process-api.ts
 M shared/api/process-errors.spec.ts
 M shared/api/process-errors.ts
?? app/(painel)/processos/definitions/contract-card.tsx
?? app/(painel)/processos/definitions/contract-import/apply-import.ts
?? app/(painel)/processos/definitions/contract-import/connection-field.tsx
?? app/(painel)/processos/definitions/contract-import/contract-card.spec.tsx
?? app/(painel)/processos/definitions/contract-import/contract-file.ts
?? app/(painel)/processos/definitions/contract-import/contract-import-dialog.tsx
?? app/(painel)/processos/definitions/contract-import/contract-import-parts.spec.tsx
?? app/(painel)/processos/definitions/contract-import/contract-import-states.spec.tsx
?? app/(painel)/processos/definitions/contract-import/contract-import-test-kit.ts
?? app/(painel)/processos/definitions/contract-import/contract-import.spec.tsx
?? app/(painel)/processos/definitions/contract-import/contract-proposal.ts
?? app/(painel)/processos/definitions/contract-import/envelope-box.tsx
?? app/(painel)/processos/definitions/contract-import/file-step.tsx
?? app/(painel)/processos/definitions/contract-import/import-actions.tsx
?? app/(painel)/processos/definitions/contract-import/import-body.tsx
?? app/(painel)/processos/definitions/contract-import/operations-step.tsx
?? app/(painel)/processos/definitions/contract-import/preview-step.tsx
?? app/(painel)/processos/definitions/contract-import/proposal-preview.tsx
?? app/(painel)/processos/definitions/contract-import/reading-failure.ts
?? app/(painel)/processos/definitions/contract-import/reading-status.tsx
?? app/(painel)/processos/definitions/contract-import/refresh-step.tsx
?? app/(painel)/processos/definitions/contract-import/use-contract-import.ts
?? app/(painel)/processos/definitions/contract-import/use-contract-reading.ts
?? app/(painel)/processos/definitions/contract-import/use-import-choices.ts
?? app/(painel)/processos/definitions/contract-import/use-import-dialog.ts
?? app/(painel)/processos/definitions/contract-import/use-import-readings.ts
?? app/(painel)/processos/definitions/contract-import/use-import-steps.ts
?? app/(painel)/processos/definitions/operation-transport.tsx
?? app/(painel)/processos/model/contract-compare.ts
?? app/(painel)/processos/model/contract-edits.spec.ts
?? app/(painel)/processos/model/contract-edits.ts
?? app/(painel)/processos/model/contract-merge.ts
?? app/(painel)/processos/model/contract-real-proposal.spec.ts
?? app/(painel)/processos/model/contract-refresh.spec.ts
?? app/(painel)/processos/model/contract-refresh.ts
?? app/(painel)/processos/model/contract-soap.spec.ts
?? app/(painel)/processos/model/contracts-test-kit.ts
?? app/(painel)/processos/model/draft-contracts.spec.ts
?? app/(painel)/processos/model/draft-contracts.ts
?? app/(painel)/processos/model/operation-activity.spec.ts
?? app/(painel)/processos/model/operation-activity.ts
?? app/(painel)/processos/model/proposal-ids.ts
?? app/(painel)/processos/model/proposal-test-kit.ts
?? app/(painel)/processos/model/service-contracts.ts
?? app/(painel)/processos/properties/guided-operation.spec.tsx
?? app/(painel)/processos/viewer/run-step-operations.spec.tsx
?? shared/api/contract-reading-contract.ts
?? shared/api/contract-reading-readers.spec.ts
?? shared/api/contract-reading-readers.ts
?? shared/api/process-api-contracts.spec.ts
```
