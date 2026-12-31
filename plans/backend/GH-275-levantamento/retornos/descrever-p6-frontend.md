# P6 (frontend): retorno

## Situação

- Telas de "Descrever processo" implementadas. No `description-screen.spec.tsx` original: **15 passam, 9 falham** (limite de 30 s por teste).
- As 9 falhas vêm de uma suposição do spec (seção "Defeito do spec"). Numa cópia temporária com essa espera corrigida: **24/24**. A cópia foi para a lixeira; o spec não foi alterado.
- Pedido central conferido por sonda temporária no canvas: 1 nó, 2 nós, 1 ligação, 3 nós, 2 ligações, 4 nós, 3 ligações, um passo por vez, com cada nó parado onde nasceu (0, 128, 256, 384 px).
- Não houve conferência no navegador.

## Defeito do spec (decisão do time-lead ou do qa)

O `useReveal` agenda a parte seguinte depois do render. Dentro de um único `act` (`pass(5000)`), ele entrega uma parte por vez, e o spec já existente `use-suggestion.spec.tsx:492` exige exatamente isso.

| Linha                                         | O que supõe                                                                        | Correção certa                                                                     |
| --------------------------------------------- | ---------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------- |
| 244-250 (`previewReady`)                      | que a proposta está completa quando "Aprovação Diretoria" aparece (4ª de 8 partes) | revelar em passos: `for (let step = 0; step < 40; step += 1) await pass(PACE_MS);` |
| 381 e 404 (`pass(5000)`, falham em 382 e 405) | que um só avanço mostra várias partes                                              | o mesmo laço                                                                       |
| teste inteiro                                 | cabe em 5 s reais                                                                  | limite maior (usei `--testTimeout=30000` na conferência)                           |

Falhas: linhas 382, 405, 527 (cinco testes de aplicar), 656 e 739.

Alternativa não adotada: o temporizador do `useReveal` se reagendar sozinho. Sem folga, testei: a cópia com só o `previewReady` corrigido deu 24/24, mas o `use-suggestion.spec.tsx:492` quebrou, e a mudança foi desfeita. Com uma folga (cerca de 300 ms) os dois specs talvez passem; **não testei**, e seria código de produção moldado ao `act`.

## Arquivos

Base: `apps/frontend/backoffice/src`; `proc/` = `app/(painel)/processos/`.

- **Novos**, em `proc/description/`: `description-panel.tsx`, `proposal-panel.tsx`, `proposal-list.tsx`, `origin-confirmations.tsx`, `question-card.tsx`, `assignee-field.tsx`, `generation-controls.tsx`, `block-phrases.ts`, `canvas-preview.ts`, `described-document.ts`, `description-session.ts`, `use-assistance-enabled.ts`, `use-description-flow.ts`, `use-elapsed-seconds.ts`, `use-preview-announcement.ts`, `use-preview-canvas.ts`, `use-preview-materialization.ts`. `model/**` não foi tocado.
- **Da lista do P6**: `proc/catalog-dialogs.tsx`, `proc/catalog-actions.ts`, `proc/process-switcher.tsx`, `proc/process-workspace.tsx`, `proc/ready-editor.tsx`.
- **Fora da lista do P6** (o estado do editor e o canvas só existem neles): `proc/process-editor.tsx`, `proc/editor-layout.tsx` (prop opcional `description`, painel no lugar das propriedades), `proc/process-canvas.tsx` (desenha a prévia), `proc/process-text-dialogs.tsx` (oferta no "Novo processo"), `scss/_process-editor.scss` (borda tracejada e rótulo "Proposta"), `shared/hooks/use-suggestion.ts` (`parts` memorizado: era um array novo a cada render e causava laço).
- O `apps/frontend/backoffice/README.md` aparece modificado, mas **não é meu** (outro agente, durante o trabalho).

## Estados e onde moram

| Estado                                              | Arquivo                                                                                   |
| --------------------------------------------------- | ----------------------------------------------------------------------------------------- |
| pensando, chegando (etapa, tempo, "montando")       | `generation-controls.tsx`, `proposal-list.tsx`                                            |
| pausado, parado com o que existe, cancelado         | `generation-controls.tsx`, `proposal-panel.tsx`                                           |
| perguntas (uma por vez, "1 de 2")                   | `question-card.tsx`, `use-description-flow.ts`                                            |
| pronto (Manter?, responsável, "sai junto", aplicar) | `proposal-panel.tsx`, `origin-confirmations.tsx`, `assignee-field.tsx`                    |
| recusado, falhou, limite do mês                     | `description-panel.tsx` (mensagens de `assistance-errors.ts`, sem repetir sozinho)        |
| obsoleto ("Pedir de novo")                          | `description-panel.tsx`, `use-description-flow.ts`                                        |
| sem permissão, chave desligada                      | botão ausente: `use-assistance-enabled.ts`, `process-switcher.tsx`, `catalog-dialogs.tsx` |

## Decisões

1. **Arquivos fora da lista.** Opções: editar minimamente o editor e o canvas; ou injetar a prévia em `editor.document`. Escolhida a primeira: a segunda mudaria `editorChange` e dispararia validação. Não avisei o time antes de editar, só neste retorno.
2. **"Aplicar" só depois da última parte revelada** (e da conferência do rascunho no servidor). Opções: liberar quando o serviço conclui, aplicando partes ainda não vistas; ou esperar a revelação. Escolhida a segunda: a pessoa só aplica o que viu (desenho 3.4 e pedido do dono).
3. **"Manter?" e responsáveis aparecem já durante a chegada.** O spec os lê antes do fim, e não há risco, porque aplicar continua desligado.
4. **Câmera** só segue bloco fora da vista se a pessoa não mexeu, sem animação com `prefers-reduced-motion`, e não age em canvas menor que 120 px (no jsdom, 1×1, o `setCenter` gerava `NaN` e o `MiniMap` entrava em laço).
5. **Nós da prévia** sem arrastar, selecionar ou ligar; as medidas do React Flow ficam no estado da prévia. `@xyflow/react` 13 não tem `useStore` (uso `useViewportStore`) e entrega `NodeChangeset`.
6. **Identidades e posições** são repassadas ao `materialize` a cada parte; entre rodadas, `inheritIdentities`.
7. **Desfecho**: no máximo um por sugestão, sem esperar a resposta; "descartado" só com a proposta pronta.
8. **Abandono**: `useAbandonReport` com `action: 'create_process'`. Uma ação própria exigiria mudar o BFF, fora do escopo.
9. **Alerta de tamanho**: `use-description-flow.ts` tem 339 linhas e a função passa de 80. Proposta: extrair `use-proposal-selection` (exclusões e responsáveis) e `use-apply-proposal`. Não dividi agora.

## Não feito ou não testado

- Retomada depois de recarregar (chave no `sessionStorage`).
- "Antes e depois" do que já existe e é alterado.
- Aviso de acompanhamento parado (`suggestion.stalled`) não aparece no painel.
- Aplicar dentro de subprocesso, câmera, `reduced-motion`, leitor de tela e a aparência da borda "Proposta": sem teste de tela e sem navegador.
- Sem `tsc`, build, e2e nem análise do Sonar.

## Validação

- Biome (`check --write` em `proc/`, `shared/hooks` e o SCSS): sem pendências.
- `description-screen.spec.tsx`: 15/24; cópia com a espera corrigida: 24/24.
- Vizinhos, um arquivo por chamada, todos verdes (`use-suggestion` 49/49, `process-workspace*`, `process-editor*`, `process-canvas`, `use-process-editor*`, `catalog-actions`, `process-text-dialogs`, `workspace-switch`, `page` e os demais). Essa rodada foi feita ainda com o reagendamento no `useReveal`; depois de desfazê-lo e de mudar `use-preview-materialization.ts`, repeti só o spec de tela, `process-canvas`, `process-editor`, `process-workspace`, `process-workspace-catalog`, `process-text-dialogs` e `use-suggestion`.
