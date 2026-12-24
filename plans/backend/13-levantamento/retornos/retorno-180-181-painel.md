# GH-179, fatias F2 (#180) e F3 (#181): retorno da camada painel e e2e

Worktree: ``, branch `feat/GH-179-bpmn-errors`. Sem commit, push ou PR.

Abreviações: `BO` = `apps/frontend/backoffice/src`, `P` = `BO/app/(painel)/processos`, `E2E` = `apps/frontend/backoffice-e2e/src`.

## Resumo

- Escalação e sinal entraram nos módulos da F1, sem estrutura paralela: definições, propriedades dos blocos, notação, simulação, linha do tempo, diagrama e entrada externa (`PUBLISH_SIGNAL`).
- Uma lacuna contra o desenho 4.10: a tela da execução não mostra o que cada etapa está escutando, porque a API REST do `run` não expõe as inscrições (ver Bloqueios).
- Specs unitários afetados rodados um a um: 93 de 98 passaram na primeira rodada; os 5 que falharam e todos os specs criados ou mudados depois passaram ao serem rodados de novo.
- E2E escrito e não executado. Sem `tsc`, sem build, sem cobertura medida.

## Decisões

### D1. Onde moram escalação e sinal

- Opções: (a) módulos próprios por tipo, ao lado dos de erro; (b) os mesmos módulos, parametrizados por tipo.
- Escolhida: (b), com a tabela `EVENT_TYPE_SPECS` em `P/model/event-types.ts`.
- Por quê: briefing ("problema igual, solução igual"). Fonte: retorno-179-painel.md.

### D2. Arquivo novo para os auxiliares por tipo

- Opções: (a) manter em `declarations.ts`; (b) mover para `event-types.ts`.
- Escolhida: (b). Por quê: limite de tamanho (rule `file-size-limits`); `declarations.ts` ficou só com os tipos.

### D3. `escalations` e `signals` no modelo

- Opções: (a) opcionais; (b) sempre listas em memória, omitidas quando vazias na gravação.
- Escolhida: (b). Por quê: mesmo tratamento de `errors`. Fonte: `P/model/event-capture.spec.ts`, "não grava as definições vazias".

### D4. Tipos de definição permitidos por bloco

- Opções: (a) ler do catálogo (`eventDefinitionTypes`); (b) mapa no painel, como na F1.
- Escolhida: (b), `EVENT_CAPABILITY_BY_KIND` em `P/properties/event-block.ts`: fim lança os três; `throw-event` lança escalação e sinal; borda captura os três; `wait-event` captura sinal.
- Por quê: continuidade da D8 da F1.

### D5. Títulos das seções do bloco

- Opções: (a) uma seção por tipo; (b) uma seção "Eventos lançados" ou "Eventos capturados", com um botão de adicionar por tipo permitido.
- Escolhida: (b). Por quê: a ordem das definições é uma só no documento.

### D6. Quando a simulação oferece cada resposta

- Opções: (a) sempre; (b) só onde o serviço aceita.
- Escolhida: (b). `child-escalated` em etapa `subprocess` e `pending`; `signal-received` quando a trilha mostra inscrição aberta e não fechada para a ficha (`P/simulation-run.tsx`).
- Por quê: inferido de `RunEscalations.childEscalated` e `RunSignalEvents.received` (núcleo, lidos antes da implementação).

### D7. Código obrigatório ao criar no bloco

- Opções: (a) opcional; (b) obrigatório para erro e escalação lançados.
- Escolhida: (b); sinal não tem campo de código (`P/properties/new-declaration-form.tsx`).

### D8. Formulário de resposta da simulação

- Opções: (a) um formulário por resposta; (b) um formulário de código ou nome mais carga, com lista de sugestões.
- Escolhida: (b), `P/simulation-event-form.tsx`, usado por falha, escalação do chamado e sinal (`P/simulation-event-answers.tsx`).

### D9. Fatos da execução no diagrama

- Opções: (a) um módulo por tipo; (b) um só.
- Escolhida: (b), `P/execucao/run-event-records.ts` (substitui `run-error-events.ts`).

### D10. Inscrição na execução

- Opções: (a) registrar na etapa; (b) não mostrar.
- Escolhida: (b). Por quê: a API do `run` não mudou (retorno-181-execucao.md, "O que o painel precisa saber").

### D11. Rótulo "Erro técnico" da borda

- Opções: (a) trocar por texto neutro; (b) manter.
- Escolhida: (b). Por quê: dois specs e2e existentes dependem dele (`E2E/process-editor-acceptance.spec.ts`, `E2E/process-editor-reference.spec.ts`), e um está fora do que posso editar.

### D12. Ordem das abas

- Escolhida: Itens de dados, Sinais, Erros, Escalações (ordem do desenho 4.10). Opções não registradas na fonte além dela.

### D13. Interrupção travada

- Opções: (a) travar toda borda com definição; (b) só a de erro.
- Escolhida: (b) (`P/properties/event-fields.tsx`, `InterruptingField`). Por quê: erro sempre interrompe; escalação e sinal podem não interromper (objetivo da F2 no desenho).

### D14. Spec renomeado da falha na simulação

- `simulation-failure.spec.tsx` virou `simulation-event-answers.spec.tsx` (`git mv`), porque o componente testado mudou de arquivo. Os casos antigos continuam. O mesmo com `run-event-records.spec.ts`. As duas renomeações estão no índice do git.

### D15. Falso de integração no e2e

- Opções: (a) falso novo; (b) ensinar o existente.
- Escolhida: (b): `E2E/support/integration-service/inbound-service.ts` aceita `PUBLISH_SIGNAL` e recusa alvo fora de `CREATE_CARD`.

### D16. Apoio dos specs novos de e2e

- Opções: (a) repetir semente e simulação em cada spec; (b) um arquivo de apoio.
- Escolhida: (b), `E2E/support/process-events.ts`. Os fatos da execução são gravados direto por `runs.world.record`, sem módulo novo em `support/execution`.

## Requisitos da F2 na camada do painel

O efeito no motor é do núcleo e da execução; aqui está só a tela.

| Requisito                                                      | No painel                                                                                         | Arquivos                                                                                                                           |
| -------------------------------------------------------------- | ------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------- |
| 02:02-147, 149, 151, 152; 03:03-123 (Escalation, nome, código) | aba Escalações: criar, ver, alterar, remover, com aviso de uso                                    | `P/definitions/declarations-tab.tsx`, `declaration-card.tsx`, `declaration-texts.ts`, `P/model/declaration-edits.ts`               |
| 02:02-148, 150 (ItemDefinition, structureRef)                  | escolha da estrutura na declaração e campos da carga no bloco                                     | `declaration-card.tsx`, `P/properties/event-payload-fields.tsx`                                                                    |
| 10:10-011, 013 (propagação, criticidade)                       | borda escolhe a escalação, interrompe ou não; textos na simulação e na linha do tempo             | `P/properties/event-definitions.tsx`, `event-fields.tsx`, `P/simulation-event-text.ts`, `BO/shared/process/event-timeline-text.ts` |
| 10:10-014 (sem captura)                                        | registro "Escalação sem captura" no diagrama, na trilha e na linha do tempo; não gera intervenção | `P/execucao/run-event-records.ts`, `P/viewer/run-step-records.tsx`                                                                 |
| 10:10-161 a 163 (fim de escalação)                             | fim lança a escalação, com símbolo próprio                                                        | `P/properties/event-block.ts`, `P/model/block-notation.ts`, `P/block-symbol.tsx`                                                   |
| 11:11-035, 036 (EscalationEventDefinition, escalationRef)      | escolher ou criar a definição, contida ou reutilizável                                            | `P/properties/event-definition-row.tsx`, `new-declaration-form.tsx`, `P/definitions/reusable-definitions.tsx`                      |

## Requisitos da F3 na camada do painel

| Requisito                                         | No painel                                                                                                   | Arquivos                                                                                                                                                                                                |
| ------------------------------------------------- | ----------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 11:11-071, 072 (SignalEventDefinition, signalRef) | aba Sinais (sem código) e escolha no bloco                                                                  | `P/definitions/*`, `P/properties/*`                                                                                                                                                                     |
| 10:10-219, 221 (lançar e capturar por posição)    | `throw-event` e fim lançam; espera e borda capturam; marcadores vazado e cheio                              | `P/properties/event-block.ts`, `P/model/block-specs.ts`, `block-notation.ts`                                                                                                                            |
| 10:10-007, 009, 220 (difusão por nome)            | simulação informa o sinal recebido; linha do tempo diz lançado e capturado; entrada externa publica o sinal | `P/simulation-event-answers.tsx`, `BO/shared/process/event-timeline-text.ts`, `BO/app/(painel)/administracao/integracoes/inbound-draft.ts`, `inbound-view.ts`, `BO/shared/api/inbound-integration-*.ts` |
| 10:10-222 (sinal x erro)                          | borda de sinal pode não interromper; a de erro, não                                                         | `P/properties/event-fields.tsx`                                                                                                                                                                         |

Início por sinal não entrou: é da parte 3 (retorno-181-execucao.md, linha 33). Os casos da suíte de conformidade não são desta camada.

## Por qual tela cada recurso é usado

- Escalações e sinais: `/processos`, botão "Definições", abas "Escalações" e "Sinais" (`processes:read` para ver, `processes:update` para mudar).
- Escolha no evento: painel de propriedades do editor, seções "Eventos lançados" e "Eventos capturados".
- Simulação: `/processos`, "Simular".
- Execução: linha do tempo do cartão e diagrama em `/processos/execucao`.
- Publicar sinal de fora: `/administracao/integracoes`, aba "Entradas", tipo "Publica sinal" (`workspace:manage`).

## O que rodou

- Vitest, um arquivo por vez, pelo `heavy-run`: 98 specs afetados; depois, os 5 que falharam e os criados ou ampliados. Todos passaram na última execução de cada um. Logs em `scratchpad/specs-f23-logs/`.
- Biome nos 87 arquivos alterados: sem pendência.
- `check-instructions`, `check-legacy-name`, `check-floci-only`: ok.

## O que não rodou

- `tsc`, build, e2e e suíte inteira (briefing). O typecheck do painel e do e2e nunca foi feito sobre estas mudanças.
- Cobertura: não medida. Há specs para o código novo, mas o percentual de 90% não está conferido.
- Os specs `E2E/process-escalations.spec.ts` e `E2E/process-signals.spec.ts` foram escritos a partir do código e do contrato, sem execução: tratar como não conferidos.
- Conferência no navegador e no Floci.

## Pontos não conferidos

- "Mensagem recebida" continua oferecida numa espera por evento que tem sinal; não conferi se o `process` recusa a combinação.
- O botão "Registrar sinal" numa espera com `signalRef` segue o comportamento anterior; não conferi contra o `run`.

## Bloqueios e pendências para quem orquestra

1. **Esperas de sinal na execução (desenho 4.10 e linha "Painel" da F3, `run-step-signals.tsx`)**: a API REST do `run` não expõe as inscrições, então a tela não mostra o que a etapa escuta. Precisa de mudança no `run` (contrato e leitura), fora de `apps/frontend`. O arquivo `run-step-signals.tsx` não foi alterado.
2. **Tamanho de arquivo** (rule `file-size-limits`, ~300 linhas; antes para depois): `simulation-step.tsx` 466 para 499; `block-notation.ts` 292 para 399; `draft-declarations.ts` 364 para 394; `declaration-edits.ts` 275 para 344; `conversion.ts` 322 para 340; `process-simulation-contract.ts` 303 para 326; `timeline-text.ts` 288 para 302; `event-data.ts` 392 para 388. Proposta: separar de `simulation-step.tsx` as respostas por tipo de etapa e de `block-notation.ts` a notação dos eventos. Não dividi sem alinhar.
3. O relatório de decisões da entrega aparece modificado na worktree e não foi por mim. As decisões acima ainda não foram passadas para ele.
4. Nenhum arquivo da lista de exclusão foi necessário. Nenhuma dependência nova.

## Arquivos

### Novos

- `P/definitions/declaration-card.tsx`, `declaration-texts.ts`, `declarations-tab.tsx`
- `P/execucao/run-event-records.ts`
- `P/model/event-types.ts`, `event-types.spec.ts`
- `P/properties/new-declaration-form.tsx`
- `P/simulation-event-answers.tsx`, `simulation-event-form.tsx`, `simulation-event-text.ts`, `simulation-event-text.spec.ts`
- `BO/shared/api/process-simulation-event-contract.ts`, `process-simulation-event-readers.ts`, `process-simulation-event-readers.spec.ts`
- `BO/shared/process/event-timeline-text.ts`, `event-timeline-text.spec.ts`
- `E2E/process-escalations.spec.ts`, `process-signals.spec.ts`, `support/process-events.ts`

### Removidos (lixeira)

- `P/definitions/error-card.tsx`, `errors-tab.tsx`
- `P/execucao/run-error-events.ts`
- `P/properties/new-error-form.tsx`
- `P/simulation-failure.tsx`

### Alterados

- `apps/frontend/backoffice/README.md`
- `BO/app/(painel)/administracao/integracoes/`: `inbound-draft.ts`, `inbound-draft.spec.ts`, `inbound-view.ts`
- `BO/shared/api/`: `inbound-integration-api.ts`, `inbound-integration-contract.ts`, `inbound-integration-contract-readers.ts`, `process-simulation-contract.ts`, `process-simulation-trail-readers.ts`
- `BO/shared/process/`: `step-marks.ts`, `task-kind-text.ts`, `timeline-text.ts`
- `P/`: `block-symbol.tsx`, `declaration-commands.ts`, `simulation-run.tsx`, `simulation-step.tsx`, `simulation-step-details.ts`, `simulation-trail-text.ts`, `definitions/definitions-dialog.tsx`, `definitions/reusable-definitions.tsx`, `execucao/run-step-states.ts`, `nodes/block-body.tsx`, `nodes/event-node.tsx`, `nodes/node-details.ts`, `viewer/run-step-records.tsx`
- `P/model/`: `block-notation.ts`, `block-notation-keywords.ts`, `block-specs.ts`, `blocks.ts`, `conversion.ts`, `data-catalog.ts`, `declaration-edits.ts`, `declarations.ts`, `declarations-test-kit.ts`, `draft.ts`, `draft-declarations.ts`, `event-data.ts`, `exceptions.ts`, `ports.ts`
- `P/properties/`: `block-properties.tsx`, `event-block.ts`, `event-definition-row.tsx`, `event-definitions.tsx`, `event-fields.tsx`, `event-payload-fields.tsx`, `panel-commands.ts`, `panel-commands-test-kit.ts`
- Specs ampliados ou ajustados em `P/` (dialog, comandos, modelo, propriedades, notação, símbolo, portas, simulação, detalhes do nó, registros da execução)
- `E2E/support/process-service/node-types.json` (cópia do golden do `process`), `E2E/support/integration-service/inbound-service.ts`, `inbound-world.ts`
