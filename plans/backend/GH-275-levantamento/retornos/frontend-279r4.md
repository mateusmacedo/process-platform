# R4 (#279, frontend): modelo do ajuste assistido

## Arquivos

Base: `apps/frontend/backoffice/src/`; `proc/` é `app/(painel)/processos/`.

- `proc/model/condition-builder.ts`: `swapOperator`; `readPresence` exige nome de dado (no ramo, `bloco.dado`), como o `ConditionWriting` do servidor; `DATA_PATH` exportado.
- `proc/model/field-visibility-rule.ts`: a comparação do campo exige nome de dado.
- `proc/description/model/materialize-deadlines.ts`: implementado, com `deadlinePropertyOf` e `withDeadline`.
- `proc/description/model/materialize.ts`: chama `applyDeadlines`; `withLevel` e `LevelChange` exportados.
- `proc/assisted-rule/model/`: `rule-target.ts`, `current-rule.ts`, `apply-rule.ts` (com `citedData`), `proposed-rule.ts` e `rule-texts.ts`.
- `shared/api/assistance-contract-readers.ts`: `toUnguaranteedData`; `toSuggestion` lê `proposal`.
- `shared/api/assistance-errors.ts`: `HAND_WRITTEN_RULE_MESSAGE`, `advanced_expression` e `out_of_dialect`.

Nenhum `.tsx` nem teste alterado por mim: no `git status` do painel, os `.spec` modificados ou novos são os da R3. Não sobra `Error('GH-279')` em `src`.

## Conferência

Um arquivo do Vitest por vez, pelo `heavy-run`, todos verdes: conformidade 99, modelo do ajuste 41, prazos 16, mensagens 12, leitor do contrato 8; e os antigos `condition-builder` 10, `field-visibility-rule` 29, `field-visibility` 27, `materialize` 21, `materialize-gaps` 14, `condition-builder-group` 3, `data-flow-conditions` 9, `assistance-api` 19, `assistance-part-content` 2 e `assistance-api-fake` 5.

Biome (`check --write`) nos 11 arquivos alterados: sem erro, 4 reformatados.

**Não rodou**: `tsc`, lint do Nx, build, e2e e a suíte inteira. `assisted-rule.spec.tsx` não rodou (espera a tela, R5). Rodar `pnpm nx typecheck backoffice`.

## Decisões

Fontes: `desenho` é `../desenho-regras-e-teste.md`; `Java` é `apps/backend/assistance/core/.../domain/model/`; `proc/` como acima.

| Questão                                   | Opções                                                            | Escolhida                                                                      | Por quê e fonte                                                                                                                                             |
| ----------------------------------------- | ----------------------------------------------------------------- | ------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Quanto estreitar o nome do dado           | só recusar os 5 casos / o padrão do servidor                      | o do servidor                                                                  | `Java/ConditionWriting.java:43-50` e `:103-106`; entrada 126                                                                                                |
| Texto de `out_of_dialect`                 | texto geral / texto próprio                                       | "A regra proposta não pôde ser escrita na linguagem de expressão do processo." | o desenho (2.5) não traz o texto; `assistance-errors.spec.ts` pede um diferente do geral                                                                    |
| Texto da limitação                        | repetir / constante em `shared/api`                               | constante em `assistance-errors.ts`, usada por `rule-texts.ts`                 | `shared` não importa de `app` (`AGENTS.md` do backoffice, "Estrutura")                                                                                      |
| Dado da condição do ramo                  | `readField` da materialização (compara com o id) / `offeredSteps` | `offeredSteps`                                                                 | dá a chave sugerida, o campo e o tipo (`proc/model/data-catalog.ts`, `offeredSteps`)                                                                        |
| Dado da regra de campo                    | pelo `dataNodeId` / campos do próprio bloco                       | do próprio bloco                                                               | o servidor lê `OfferedData.before(node, ...)` e não usa o `dataNodeId` (`Java/ProposalReview.java`, `requireRule`)                                          |
| Só obrigatoriedade, sem comparação        | documento intacto / gravar `required`                             | gravar `required`                                                              | o servidor aceita (`!operation.hasComparison()`, `requireRule`) e a materialização grava sempre (`materialize-fields.ts`, `applyFieldRules`); **sem teste** |
| Chave fixada na regra de campo            | bloco e campo / só o campo                                        | só o campo                                                                     | desenho 2.5                                                                                                                                                 |
| Só o operador, na regra de campo          | trocar o símbolo / reescrever                                     | reescrever                                                                     | desenho 2.5 fala da condição do ramo                                                                                                                        |
| `currentRule` de prazo em bloco sem prazo | `editable` vazio / `undefined`                                    | `undefined`                                                                    | o tipo não aceita prazo (desenho 2.3)                                                                                                                       |
| `understanding` da proposta               | campo novo em `ProposalStep` / última parte que fala do elemento  | última parte                                                                   | não muda o tipo que os specs montam à mão (`materialize-deadlines.spec.ts`)                                                                                 |
| `proposal` no leitor                      | sempre / só quando vem                                            | só quando vem                                                                  | como os demais campos opcionais (`assistance-contract-readers.ts`, `toSuggestion`)                                                                          |
| Nível do documento                        | copiar / exportar `withLevel`                                     | exportar                                                                       | um lugar só (`materialize.ts`)                                                                                                                              |

## Depende de outro papel

- R5: `DROPPED_NAMES` em `proc/description/proposal-panel.tsx` sem `setDeadline: 'prazos'`.
- **Assinatura do `applyRule` (limite, sem teste)**: sem o catálogo de atividades, a condição sobre resultado de atividade escreve o valor como texto (`> "1000"`), e a saída calculada de subprocesso também. A materialização da descrição já se comporta assim (`materialize-conditions.ts`, `conditionOf`). Para escrever o número, `applyRule` precisaria receber `activityResult`.
- **Não conferido**: condição sobre dado capturado por evento ou mensagem recebida. `applyRule` não recebe as declarações e pode devolver o documento sem mudança ou usar a chave do bloco. Precisaria de `declarations`.
- Observabilidade: nada novo aqui (modelo puro); os sinais são do servidor e da tela.
