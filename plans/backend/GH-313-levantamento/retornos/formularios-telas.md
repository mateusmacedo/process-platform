# Retorno do frontend: telas do grupo, da opção citada e da exceção no incidente (passo E), #352

Entregue. Biome limpo em `src`; 93 arquivos de spec afetados rodados um a um: 8 casos antigos falham pela mudança de regra (lista no fim). Typecheck, build e e2e **não rodados**.

## Decisões

1. **Condição de linha.** Opções: passar regras e respostas do topo para dentro do grupo; um segundo avaliador; o campo de grupo já visível ganhar `rowFields(linha)`. Escolhida: `rowFields`, montado por `visibleFields`. Por quê: é o mesmo motor do topo, e tarefa, simulação e incidente ficam iguais sem código próprio.
2. **Número da linha na recusa.** O servidor conta as linhas enviadas, sem as em branco. A tela traduz por `sentRowPositions`.
3. **Linha só com valor escondido.** A tela a aponta na própria linha ("Preencha ou remova esta linha."), como o servidor recusa (decisão 97 do relatório da entrega).
4. **Sem redesenhar a tabela.** Opções: estado por célula; linha em `React.memo` com comparador próprio. Escolhida: a linha memorizada, com as ações do grupo estáveis. Não medido com 50 x 20: o teste do qa ou o navegador prova.
5. **Importação em ciclo.** `CheckedFieldInput` passou a usar `ScalarFieldInput` (só texto é conferido), para o grupo poder importá-lo. O Biome passou sem `noImportCycles`.
6. **Nome acessível das células.** O `fieldset` "Grupo, linha N" já dá o contexto ao rótulo do subcampo. Opções: repetir o caminho inteiro em `aria-label`; manter o agrupamento. Escolhida: manter, porque o rótulo visível e o nome acessível ficam iguais e os specs existentes consultam por ele. **Difere do texto do desenho ("Grupo, linha N, campo")**: confirmar na revisão.
7. **Foco ao remover linha.** Mantido o comportamento que já existia (linha seguinte, ou o botão de acrescentar). **Difere do desenho** (botão da linha anterior): os specs existentes cobrem o atual.
8. **Arquivo no incidente.** A confirmação não recebe arquivo (ADR 0053): os subcampos de arquivo saem do grupo nessa tela, e o obrigatório impede a confirmação, como no topo.
9. **Aviso "não conferido" no incidente.** O texto antigo ficou falso; passou a "O valor é conferido na API ao confirmar.".
10. **Exceção no incidente.** O bloco só aparece depois do `422`. Mudar um valor apaga a recusa e a exceção (senão o servidor responde `400`). Mudar justificativa ou confirmação renova a chave; repetir igual mantém. A justificativa é contada sem os espaços das pontas e enviada sem eles (`CheckOverride` aceita 10 a 500).
11. **Nome da permissão.** "Concluir sem a conferência por API" (o pedido prevalece sobre a proposta do retorno do backend).
12. **Menu de condição do subcampo.** Opções: só a expressão escrita; o mesmo menu com a raiz `linha`. Escolhida: o mesmo menu, citando os subcampos anteriores; regra que cita `formulario.` fica em "Escrever a expressão".
13. **Lista e arquivo em célula.** O controle não tem lugar para a recusa: ela vem abaixo, ligada ao bloco por `aria-describedby`.
14. **Aviso do limite da conexão (decisão 95).** No editor, o subcampo conferido avisa quando a conexão aceita menos de 50 conferências por minuto; a mensagem do `429` diz o mesmo.
15. **Histórico.** A exceção aparece no texto do pedido de resolução, com os campos pelo endereço (`sub (linha N de grupo)`, pelos ids) e a justificativa; quem e quando vêm da própria entrada.
16. **Arquivos divididos.** `group-field-input.tsx` passou a `group-row-state.ts`, `group-row-actions.ts`; o diálogo do incidente, a `confirm-field.tsx`.

## Componentes e módulos novos

| Arquivo                                                       | Props ou função                                                                                                                  |
| ------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------- |
| `shared/process/group-row.tsx` (`GroupRowFields`, memorizado) | `label, rowKey, position, values, subfields, errors, rowError?, checkStates?, focusedField?, focusSignal, checkNotice?, actions` |
| `shared/process/group-cell.tsx` (`GroupCell`)                 | `field, value, error?, send, check?, checkNotice?, onChange, onPendingChange`                                                    |
| `shared/process/group-errors.ts` (`readGroupErrors`)          | `groupId, groupLabel, subfields, sentRows, refused`                                                                              |
| `shared/process/group-row-state.ts`, `group-row-actions.ts`   | estado, foco e ações das linhas                                                                                                  |
| `intervencoes/override-block.tsx` (`OverrideBlock`)           | `allowed, override, onChange`                                                                                                    |
| `intervencoes/confirm-field.tsx`                              | `ConfirmField {field, form}`, `CheckOverrideChoice {form}`                                                                       |
| `intervencoes/incident-fields.ts`                             | `withoutRowFiles`, `fileFieldsOf`                                                                                                |

`GroupFieldInput` ganhou `sendFile?, onPendingChange?(pending, célula), checks?, checkNotice?, refused?`.

## Casos a provar (qa)

Unitários:

- subcampos `long-text`, `list`, `file` e conferido, na tarefa, na simulação e na prévia;
- condição de linha por `linha.` e `formulario.`, e subcampo escondido fora do envio; linha só com valor escondido;
- recusa do servidor em `g/N/sub` e `g/N` com linhas em branco no meio (número traduzido), lista `role="alert"` e foco na primeira;
- conferência por célula, estado que acompanha a linha quando outra sai; `groupId` no corpo de `field-checks` e de `files`; arquivo de célula enviado como `fileId`; decisão esperando o envio;
- 50 x 20: digitar numa célula não redesenha as outras linhas;
- incidente: erro por campo, "Concluir mesmo assim" com e sem `executions:override-check`, justificativa de 9, 10, 500 caracteres, chave nova ao mudar e igual ao repetir, exceção some ao mudar valor, arquivo obrigatório de linha impede;
- histórico com a exceção; marca "não conferido" por célula na execução e no card;
- editor: tipo dos itens, regras de arquivo, condição e conferência por subcampo, limite de 5 somando topo e linha, `choice-option`, aviso do limite da conexão.

E2E: grupo com lista, arquivo e conferido numa tarefa; recusa na célula; incidente com exceção; editor do grupo.

A simulação do e2e precisa ganhar: `groupId` em `field-checks` e `files`; `422 field_check_refused` com `fields` por endereço; `override` na resolução e o `400` sem campo barrado; `notChecked` e `override` no evento `run.incident-resolution-requested.v1`; a permissão `executions:override-check`.

## Specs antigos que falham pela regra nova (não editados)

1. `form-builder/group-settings.spec.tsx` "aponta o tipo que o grupo não aceita": `long-text` agora é aceito.
2. `intervencoes/incident-resolution-dialog.spec.tsx` "diz que a confirmação não confere o valor na API": agora confere.
3. `model/group-fields.spec.ts` "só deixa no subcampo o que ele pode ter": a regra de exibição fica.
4. `model/step-fields.spec.ts` "lê do rascunho só o que o grupo e o subcampo podem ter": idem.
5. `model/validation-step-fields.spec.ts` "...tipo recusado": `list` agora é aceito.
6. `shared/api/task-contract-readers.spec.ts` "recusa o grupo com subcampo de outro tipo": `long-text` agora é aceito.
7. `shared/process/field-check.spec.ts` "mantém a conferência só no texto de primeiro nível": o subcampo também confere.
8. `shared/process/field-parsing.spec.ts` "lê os subcampos, sem os ilegíveis, os de outro tipo...": mais um tipo aceito.

## O que falta ou não foi conferido

- **`choice-option` "leva ao item":** o problema aparece no painel do campo e do subcampo, como os demais problemas de campo; não há salto novo do aviso do nó até o item.
- **Observabilidade no navegador:** a base registra erros de tela e Web Vitals (`client-events`); o grupo e a exceção **não** ganharam relato novo. A exceção e a recusa são registradas no servidor. Não conferi medida de abandono para estas telas.
- Desempenho com 50 x 20 não medido.
- Typecheck do painel, build e e2e: ficam com quem orquestra.
- Arquivos acima de ~300 linhas: diálogo do incidente, `use-incident-resolution.ts`, `use-task-decision.ts`, `task-decision-dialog.tsx`, `timeline-text.ts`, `run-api.ts`, `task-api.ts`, `task-contract-readers.ts` (a maioria já estava perto ou acima).
- `settings.gradle` aparece modificado na worktree e **não é meu**.
