# Retorno P4 (#278, qa): testes do painel de "Descrever processo"

**95 testes novos: 94 vermelhos e 1 que já passa** (a lista vazia de candidatos sobrevive a gravar e reabrir). Rodados um arquivo por vez com `~/.claude/bin/heavy-run 'pnpm vitest run <arquivo>'`, em `apps/frontend/backoffice`. Biome sem problema. Não rodei `tsc`, `nx`, build nem e2e. Nenhum código de produção editado. Sem commit e sem `git add`.

## Arquivos

Base: `apps/frontend/backoffice/src`; `proc/` = `app/(painel)/processos/`.

| Arquivo                                             | Testes | Falha de hoje                                                                                                     |
| --------------------------------------------------- | ------ | ----------------------------------------------------------------------------------------------------------------- |
| `proc/description/model/item-ref.spec.ts`           | 2      | `#278`                                                                                                            |
| `proc/description/model/proposal-steps.spec.ts`     | 2      | `#278`                                                                                                            |
| `proc/description/model/proposal-selection.spec.ts` | 7      | `#278`                                                                                                            |
| `proc/description/model/preview-layout.spec.ts`     | 3      | `#278`                                                                                                            |
| `proc/description/model/materialize.spec.ts`        | 21     | `#278` (20); 1 passa                                                                                              |
| `proc/description/model/inherit-identities.spec.ts` | 3      | `#278`                                                                                                            |
| `proc/description/model/origin-questions.spec.ts`   | 4      | `#278`                                                                                                            |
| `proc/description/model/unknown-properties.spec.ts` | 9      | `#278`                                                                                                            |
| `proc/description/model/stale-proposal.spec.ts`     | 6      | `#278`                                                                                                            |
| `proc/description/model/assembling-block.spec.ts`   | 4      | `#278`                                                                                                            |
| `proc/description/draft-revision.spec.ts`           | 2      | `store.revisionNumber is not a function`                                                                          |
| `proc/use-document-history.spec.tsx`                | 4      | `editorChange` é `undefined`                                                                                      |
| `shared/api/assistance-resolution.spec.ts`          | 4      | `resolveSuggestion is not a function` (2); sem texto para `resolution_conflict`; `resolution` vira `{id}` na rota |
| `proc/description/description-screen.spec.tsx`      | 24     | botão "Descrever processo" não encontrado                                                                         |

**Limite do vermelho da tela:** os 24 param no primeiro botão. O que vem depois (nomes de controle, sequência, tempos) nunca rodou; o P6 pode achar erro no próprio teste. Ajuste de seletor é com o qa, com o motivo dito.

## Suposições para o P6 (o desenho não fixa)

Nenhum nome de componente foi suposto: a tela é testada pelo `ProcessWorkspace`. O que foi suposto:

| Item      | Suposto                                                                                                                                                                                             |
| --------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Entrada   | botão `Descrever processo` no seletor; abre diálogo com o campo `Nome do processo` e o botão `Criar rascunho e descrever`                                                                           |
| Texto     | campo com nome acessível contendo "descri"; botão começando por "Gerar"                                                                                                                             |
| Gerando   | botões com "Pausar", "Retomar" (ou exatamente "Continuar"), "Parar" e começando por "Cancelar"; "ficar com o que existe" pode ser o próprio Parar ou um segundo botão                               |
| Prévia    | `region` com "Proposta" no nome; o item em montagem traz "montando"; a pendência de responsável contém "responsável"                                                                                |
| Seleção   | `checkbox` com o nome do bloco                                                                                                                                                                      |
| Perguntas | contador `1 de 2`; cada opção é um `button` com o texto exato                                                                                                                                       |
| Relógio   | o painel agenda com `setTimeout` e lê o tempo por `Date`; `setInterval` e `requestAnimationFrame` ficam reais (rule `testing-conventions`)                                                          |
| Leitura   | a tela recebe as partes em até 5 s de relógio falso                                                                                                                                                 |
| Portal    | a prévia, as perguntas e os botões podem estar em qualquer ponto do `document.body`; no teste de duas instâncias, o "Aplicar" da primeira fica **dentro** do contêiner dela (painel fora de portal) |

Textos fixados pelo desenho e usados literais: "Aplicar ao rascunho", "Descartar", "Continuar à mão", "Tentar de novo", "Pedir de novo", "Aprovação Diretoria adicionada", as duas perguntas "Manter?" e "O rascunho mudou. A proposta foi descartada.".

## Sabotagens

Previstas, **não executadas** (não há implementação). Uma linha por `it` ou `it.each`.

| Teste                                     | Sabotagem de uma linha                                                                                                                       |
| ----------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------- |
| item-ref: mesma chave                     | somar um contador à chave                                                                                                                    |
| item-ref: distingue                       | devolver só `ref.nodeId`                                                                                                                     |
| proposal-steps: ordem, sem operação       | não filtrar parte sem operação                                                                                                               |
| proposal-steps: revisão                   | acrescentar a revisão ao fim, sem trocar o item de `replaces`                                                                                |
| selection: nada desmarcado                | devolver `dropped: steps`                                                                                                                    |
| selection: fecho (6 casos)                | não olhar `targetId` (aprovação, Convergência); não olhar `dataKey` (campo lido); não olhar `fieldId` da regra; não olhar `nodeId` (decisão) |
| layout: sem blocos                        | devolver `{x: 5, y: 5}`                                                                                                                      |
| layout: abaixo do mais baixo              | usar o primeiro bloco em vez do maior `y`                                                                                                    |
| layout: mesma coluna                      | usar o `x` do bloco mais baixo                                                                                                               |
| origin: com trecho                        | não filtrar por `sourceExcerpt`                                                                                                              |
| origin: uma por item                      | agrupar todos numa pergunta                                                                                                                  |
| origin: fechamento                        | tirar `merge` do grupo                                                                                                                       |
| origin: fechamento com trecho             | agrupar antes de filtrar o trecho                                                                                                            |
| assembling: última parte (3)              | usar a primeira parte; `id` em vez de `nodeId`                                                                                               |
| assembling: sem operação                  | devolver `''`                                                                                                                                |
| stale: atual                              | comparar `levelPath` por referência                                                                                                          |
| stale: obsoleta (5)                       | tirar um dos três campos; comparar só o `length` do caminho                                                                                  |
| unknown: versão 1                         | comparar também os valores                                                                                                                   |
| unknown: vazios                           | não ignorar `[]`, `{}` ou `''`                                                                                                               |
| unknown: valor ajustado                   | comparar o texto inteiro                                                                                                                     |
| unknown: chave desconhecida (5)           | não descer em `edges`, `data`, `graph` ou na raiz                                                                                            |
| unknown: ilegível                         | devolver `[]`                                                                                                                                |
| inherit: tipo e nome                      | não normalizar o nome                                                                                                                        |
| inherit: outro tipo                       | casar só por nome                                                                                                                            |
| inherit: mesmo nome duas vezes            | não consumir o par usado                                                                                                                     |
| materialize: sem partes                   | devolver `{...document}`                                                                                                                     |
| materialize: tipos e nomes                | pular `merge`                                                                                                                                |
| materialize: portas                       | usar `out` na aprovação                                                                                                                      |
| materialize: formulário                   | não chamar `writeFieldRule`                                                                                                                  |
| materialize: decisão automática           | manter os ramos "Sim" e "Não" de `createBlock`                                                                                               |
| materialize: pendente                     | omitir `candidates`                                                                                                                          |
| materialize: nova sem `setAssignee` (2)   | só tratar quem tem `setAssignee`                                                                                                             |
| materialize: escolhidos                   | gravar `candidates: []` em `anyMember`                                                                                                       |
| materialize: trechos                      | não criar origem de ramo                                                                                                                     |
| materialize: revisão                      | gerar identificador novo na revisão                                                                                                          |
| materialize: posição não muda             | recalcular a posição ignorando `positions`                                                                                                   |
| materialize: sem sobrepor                 | devolver sempre a mesma posição                                                                                                              |
| materialize: prévia igual ao aplicar      | chamar `createId` ignorando `identities`                                                                                                     |
| materialize: sem bloco (2)                | apagar o bloco sem apagar as ligações                                                                                                        |
| materialize: sem o campo Valor            | manter a condição                                                                                                                            |
| materialize: bloco existente              | aplicar `[]` no existente                                                                                                                    |
| materialize: decisão existente            | marcar `automatic` em toda decisão                                                                                                           |
| materialize: subprocesso                  | ignorar `levelPath`                                                                                                                          |
| revisão: lida                             | devolver `0`                                                                                                                                 |
| revisão: gravada                          | não atualizar no `save`                                                                                                                      |
| histórico: zero                           | iniciar em `1`                                                                                                                               |
| histórico: mudar, desfazer, refazer       | não incrementar no `undo`                                                                                                                    |
| histórico: arrasto                        | não incrementar no arrasto                                                                                                                   |
| histórico: não conta                      | incrementar em todo `setHistory`                                                                                                             |
| desfecho: POST                            | omitir `idempotencyKey`                                                                                                                      |
| desfecho: falso                           | aceitar qualquer segundo desfecho                                                                                                            |
| desfecho: texto                           | tirar a entrada de `resolution_conflict`                                                                                                     |
| desfecho: rota                            | tirar `resolution` de `API_WORDS`                                                                                                            |
| lista vazia: gravar e reabrir             | descartar lista vazia em `savedNode`                                                                                                         |
| tela: chave e permissão                   | renderizar sem olhar `processes:create`                                                                                                      |
| tela: rascunho vazio                      | usar o documento de exemplo                                                                                                                  |
| tela: edição não salva                    | nunca enviar `document`                                                                                                                      |
| tela: 250 ms                              | revelar todas as partes de uma vez                                                                                                           |
| tela: pausar                              | parar também a leitura                                                                                                                       |
| tela: parar                               | chamar cancelar em vez de parar                                                                                                              |
| tela: cancelar                            | manter a prévia depois de cancelar                                                                                                           |
| tela: trecho e perguntas                  | uma pergunta por bloco de fechamento                                                                                                         |
| tela: perguntas                           | reusar a chave no segundo pedido                                                                                                             |
| tela: erro                                | reusar a chave no "Tentar de novo"                                                                                                           |
| tela: limite                              | repetir o pedido sozinho                                                                                                                     |
| tela: um passo                            | `changeDocument` com um passo por bloco                                                                                                      |
| tela: desfecho                            | enviar `validation: null` no `applied`                                                                                                       |
| tela: aceite em parte                     | ignorar a seleção                                                                                                                            |
| tela: `[]` e reabrir                      | omitir lista vazia na leitura                                                                                                                |
| tela: desfecho falha                      | esperar o sucesso do desfecho para aplicar                                                                                                   |
| tela: sem validação                       | aplicar mesmo com a validação recusada                                                                                                       |
| tela: chave desconhecida                  | não desativar o botão                                                                                                                        |
| tela: descartar                           | aplicar antes de limpar                                                                                                                      |
| tela: obsoleta por edição ou desfazer (2) | comparar só a revisão do servidor                                                                                                            |
| tela: revisão nova e duas instâncias (2)  | não reler o rascunho antes de aplicar                                                                                                        |
| tela: abandono                            | não usar `useAbandonReport` na prévia                                                                                                        |

## O que já passaria hoje

O teste `a lista vazia de candidatos > sobrevive a gravar e reabrir` passa hoje: `savedNode` grava `data` inteiro e o leitor mantém `[]`. É a prova pura pedida no desenho 4.5; `model/draft.ts` não precisa mudar. Sabotagem: descartar lista vazia em `savedNode`. Dentro dos demais, já valem hoje: `document` no corpo do pedido (`assistance-api.ts` manda `creation.request` inteiro, por isso não há teste só disso no cliente) e a ausência da opção sem chave ou permissão, que está presa à presença com os dois.

## Depende de outro papel

- **Arnês dos testes existentes (qa ou quem orquestra, antes do verde do P6):** `shared/process/process-providers-test-kit.tsx` entrega `assistance: {}`. Quando o `ProcessWorkspace` passar a ler a configuração, os specs de workspace que já existem quebram com `readSettings is not a function`. Trocar por `createFakeAssistanceApi()`. Não editei: está fora da lista.
- **P5:** `shared/api/assistance-errors.ts` não está na lista dele no desenho (8), e o teste do texto de `resolution_conflict` exige a entrada lá.
- **P5:** `assistance-api-fake.ts` precisa de `resolveSuggestion` com repetição igual aceita e outro desfecho em 409 (`problem.type` = `resolution_conflict`).
- **`typecheck` (quem orquestra):** esperados até o P5 só os erros de `editorChange`, `revisionNumber` e `resolveSuggestion` (no spec da tela, também em `vi.fn<FakeAssistanceApi['resolveSuggestion']>`), sem `@ts-expect-error`. Outro erro é defeito do teste. Não conferido por `tsc`.

## Não testado aqui

- **A posição de um bloco na tela:** provada só na função pura (`materialize.spec.ts`). O `react-flow-test-setup` não expõe posição; um gancho que não devolva `positions` a cada leitura passaria nos testes de tela. Conferir na revisão do P6 e no e2e.
- Tela do responsável: sugerir o nome igual, confirmar e "Qualquer membro" (controle e diretório não definidos); a regra de gravação está em `materialize.spec.ts`.
- Resposta às perguntas "Manter?" e resposta livre.
- Entrada pelo diálogo de "Novo processo" (só o botão do seletor).
- Foco no campo da pergunta, câmera, `prefers-reduced-motion`, borda tracejada, tempo decorrido e etapa.
- "Antes e depois" do que for alterado; lista do que sai junto antes de confirmar.
- Fornecedor fora do ar como caso próprio (mesmo caminho da falha testada).
- Obsoleta por arrasto e por troca de nível na tela (cobertas no histórico e em `stale-proposal`).
- Chave de retomada no `sessionStorage` e retomada de pedido aberto.

## Decisões

| Questão                             | Opções                                                   | Escolhida e porquê                                                                                                                                                                            |
| ----------------------------------- | -------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Tarefa nova sem `setAssignee`       | sem `candidates` (tabela do P0b); `[]` e pendência       | `[]`: o pedido do P4 muda o P0b (entrada 112)                                                                                                                                                 |
| Onde testar o ritmo                 | função pura; tela                                        | Tela, como o pedido manda                                                                                                                                                                     |
| Entrada da tela                     | importar componente inventado; `ProcessWorkspace`        | `ProcessWorkspace`: vermelho por papel ausente, sem nome de componente suposto                                                                                                                |
| `dropped` do `selectSteps`          | exigir o item desmarcado junto; exigir só os dependentes | Só os dependentes ("o que sai junto com o desmarcado"); o próprio item pode ou não vir. O exemplo do P0b ("saem o addStep...") sugere que vem                                                 |
| Regra que lê o campo retirado       | manter a regra; tirar                                    | Tirar, com o `setFieldRule` de outro campo: ela citaria um dado que não existe (desenho 4.2)                                                                                                  |
| `declarations` só com listas vazias | contar o objeto como valor não vazio; tratar como vazio  | Tratar como vazio: a gravação omite a chave inteira (conferido com `serializeDocument`) e o desenho diz que listas vazias não bloqueiam. O P5 precisa considerar vazio o objeto só com vazios |
| Arnês da tela                       | `*-test-kit` novo; dentro do spec                        | Dentro do spec: a lista exclusiva só cita specs                                                                                                                                               |
| Construtores de parte               | compartilhar; repetir por spec                           | Repetir: compartilhar exigiria arquivo fora da lista                                                                                                                                          |
| Desfecho e número da revisão        | estender specs existentes; specs novos                   | Novos (`assistance-resolution`, `draft-revision`): os existentes não estão na lista                                                                                                           |
| Lista vazia (desenho 4.5 x 4.6)     | contradição; assuntos distintos                          | Distintos: o que some na gravação são listas de `declarations` (`model/draft.ts:100-128`); `candidates: []` é testado                                                                         |
