# Retorno do frontend: pacote 2, passos C1 e C2

Concluído no Vitest: os itens 1 a 5 do pedido. `typecheck`, Biome, `lint`, build, e2e e conferência no navegador **não** foram rodados.

## O que foi entregue

### 1. Chave de repetição

- `Idempotency-Key` em toda gravação de processo, conexão, parceiro, conjunto de exemplo e volta do rascunho. O acesso já mandava.
- `createIntentKeys()` é a forma sem React do `useIntentKey`. Na gravação automática do rascunho, a intenção é (revisão esperada, documento).
- O `409 idempotency_key_reused` já existia em `process-errors.ts`.

### 2. Conjuntos de exemplo

- `processos/simulation-samples.tsx` e `use-sample-sets.ts`, acima do formulário de partida e do andamento: escolher, carregar, guardar (nome na própria janela), atualizar e excluir (confirmação na própria janela).
- Estados: carregando, vazio, erro com nova tentativa; sem `processes:update` o bloco não aparece e nenhum pedido sai.
- Resposta recusada: diz o número da resposta, a etapa e a mensagem do serviço. Respostas sem campo no desenho são listadas. Nada é apagado sozinho.
- Cliente em `shared/api/sample-set-{contract,requests,fake}.ts`. Códigos novos com texto: `sample_set_name_taken`, `sample_set_limit_reached`, `sample_set_too_large`.

### 3. Histórico do rascunho

- Botão "Histórico do rascunho" na barra; `draft-history-dialog.tsx`, `draft-history-table.tsx`, `use-revision-history.ts`, `shared/api/draft-history-requests.ts`.
- Lista paginada, marca "atual", "voltada da revisão N", comparar com o rascunho salvo (lado `r<n>`), voltar com confirmação e aviso de alteração não gravada, anúncio, editor relido, foco no título e de volta ao botão.
- `412`: explica, relê a lista e oferece "Recarregar o rascunho" (avisa quando há alteração que se perde).

### 4. Medidas

- `web_vital` (LCP, INP, CLS), `screen_ready` e `action_abandoned`, com fila própria (`client-event-queue.ts`), 60 por aba, sem texto digitado, endereço completo nem identificador.
- Telas com `screen_ready`: quadro, automações, editor de processos, execuções (lista), tarefas, intervenções, migrações, espaços, espaço, conexões, parceiros, webhooks, pessoas, perfil.
- Sem `screen_ready`: início (`/`), diagrama de uma execução, aba de entrada das integrações, quadro sem nenhum quadro, `/sem-acesso`, `/entrar`.
- Ações com abandono: criar processo, publicar versão, criar conexão, criar parceiro, iniciar execução, decidir tarefa, resolver intervenção, convidar pessoa, criar espaço, criar papel, criar card.
- Sem abandono: guardar conjunto de exemplo, voltar revisão e as edições (renomear, alterar).

### 5. Testes novos

`processos/write-keys.spec.ts` (4), `processos/simulation-samples.spec.tsx` (6), `processos/draft-history-dialog.spec.tsx` (7), `processos/process-workspace-history.spec.tsx` (2), `shared/hooks/browser-measures.spec.tsx` (8), `app/web-vitals-reporter.spec.tsx` (1).

## Vermelho e sabotagens

- Vermelho antes do código: chave (2 falhas de 3), medidas do navegador (5 de 7), `client-events-measures.spec.ts` do qa (3 de 3) e o botão de recarregar no `412` (1 de 7).
- Conjuntos e histórico: os specs foram escritos **depois** do código. Para provar que pegam o defeito, rodei 17 mutações, uma por comportamento, restaurando o arquivo depois de cada uma. Todas derrubaram o teste esperado.

| Mutação                               | Teste que caiu                                      |
| ------------------------------------- | --------------------------------------------------- |
| vazio dos conjuntos escondido         | vazio (e mais dois)                                 |
| "Tentar de novo" sem ação (conjuntos) | nova tentativa                                      |
| carregar sem chamar o `replay`        | ciclo guardar, carregar, atualizar, excluir         |
| erro da ação escondido                | nome repetido                                       |
| número da resposta sem `+1`           | resposta recusada                                   |
| bloco sem conferir a permissão        | sem permissão                                       |
| marca "atual" removida                | lista e marca                                       |
| regra de "só a revisão 1" trocada     | só revisão 1                                        |
| erro da lista escondido               | nova tentativa do histórico                         |
| aviso de perda removido               | alteração não gravada                               |
| texto do `412` trocado                | `412`                                               |
| "Recarregar o rascunho" sem reler     | `412`                                               |
| lado da comparação trocado            | comparar                                            |
| foco não devolvido                    | foco da janela                                      |
| busca do botão da barra quebrada      | foco depois da volta (tela)                         |
| `replay` sem o conteúdo               | simulador recebe início, entrada e respostas (tela) |
| volta sem chave                       | chaves das rotas novas                              |

- Nos testes das medidas e da chave do primeiro grupo, a prova é o vermelho acima; não houve mutação adicional.
- O spec de tela achou um defeito real, corrigido: o foco não voltava ao botão depois da volta, porque o botão da barra não tem `aria-label`.
- Última rodada dos 46 specs do editor, simulação, publicação e API, um por vez: todos passaram. Depois dela só mudaram a janela do histórico (textos, botão do `412`, tabela em arquivo próprio), com os dois specs dela rodados de novo. O `publication.spec.ts` estourou o tempo uma vez num lote; sozinho passou (13 de 13, 2,29 s, carga 4,2).

## Para o qa

Falham no Vitest, por comparar o pedido inteiro (falta `idempotencyKey: expect.any(String)`):

- `administracao/conexoes/connections-screen.spec.tsx`: "remove a conexão com a revisão lida e tira a linha da lista".
- `administracao/parceiros/partners-screen.spec.tsx`: "remove o parceiro com a revisão lida e tira a linha da lista".
- `administracao/parceiros/partner-form-dialog.spec.tsx`: três testes de criação e edição.

Devem falhar no `typecheck` (não rodado), por não passar o campo: `processos/process-workspace-conflict.spec.tsx`, `shared/api/partner-api-fake.spec.ts`, `shared/api/connection-api-fake.spec.ts`, `shared/api/process-api.spec.ts`. Não editei nenhum spec que já existia.

E2E: não rodado. Os rótulos seguem o `process-simulation-history.spec.ts`, lido por busca. No `412`, a mensagem não repete "Outra pessoa", para o `getByText('Outra pessoa')` achar só o autor.

## Decisões

| Questão                        | Opções                                           | Escolhida             | Porquê                                                                          |
| ------------------------------ | ------------------------------------------------ | --------------------- | ------------------------------------------------------------------------------- |
| Chave nos parâmetros           | obrigatória; opcional                            | obrigatória           | é a convenção do acesso, e o compilador cobra quem esquecer; custo: specs do qa |
| Onde pôr conjuntos e histórico | `ProcessApi`; chave nova na `PanelApi`           | `ProcessApi`          | chave nova quebraria os kits de teste que montam a `PanelApi`                   |
| Fila das medidas               | a mesma dos erros; outra da mesma fábrica        | outra                 | cota própria, sem deduplicar                                                    |
| Abandono                       | dentro do `useFormGuard`; gancho próprio         | gancho próprio        | o `useFormGuard` não sabe a ação nem o desfecho                                 |
| Duração do abandono            | desde a montagem; desde o primeiro toque         | primeiro toque        | há formulário sempre montado                                                    |
| Publicar abandonado            | toda edição sem publicar; só depois de falha     | só depois de falha    | editar sem publicar é o uso normal                                              |
| `screen_ready` com erro        | conta; não conta                                 | conta como não pronta | pronto é conteúdo na tela                                                       |
| Web vitals                     | rota do momento; rota de abertura do documento   | abertura              | LCP e CLS são do documento                                                      |
| Resposta sem campo             | pelo campo do bloco da etapa; por qualquer bloco | qualquer bloco        | a resposta guarda a instância da etapa, e não o bloco                           |
| Janela do histórico            | dentro do editor; nos diálogos da página         | nos diálogos          | sobrevive ao editor remontado depois da volta                                   |
| Foco inicial                   | `onShow`; `onFocus` da janela                    | `onFocus`             | a armadilha de foco do CoreUI foca a janela depois da animação                  |
| Confirmações                   | modal sobre modal; na própria janela             | na própria janela     | evita duas armadilhas de foco                                                   |

## Limites conhecidos

- "Diz a etapa e o campo": o contrato da recusa não traz o campo (`code`, `step`, `nodeId`, `answer`, `message`); o nome dele aparece só se a mensagem do serviço o citar.
- Depois de "Recomeçar", as notas do conjunto carregado continuam, e uma recusa de resposta manual de índice menor que o total do conjunto pode ser atribuída a ele.
- Falha na criação de card não é detectada pelo abandono (só o fechamento sem envio).
- Tamanho: `process-editor.tsx` (356), `client-events.ts` (351), `process-workspace.tsx` (306) e `process-api.ts` (311) passam de ~300 linhas; `useSampleSets`, `SamplesBlock` e `DraftHistoryDialog` passam de ~80 linhas. Proposta: separar as ações do `useSampleSets` e a volta da janela do histórico num gancho.

## Não testado

- `typecheck`, Biome, `lint`, `nx`, build e e2e. O Biome não rodou porque um gancho recusou o comando fora do `heavy-run`, e parei ali, como o pedido manda; a ordem de imports e a quebra de linhas podem precisar de ajuste.
- Navegador real: foco inicial da janela, leitura por leitor de tela, medidas saindo até o BFF.
- Nos conjuntos: `412` ao atualizar ou excluir, limite de 20 e tamanho máximo.
- No histórico: falha ao carregar mais e sem `processes:update` (sem o botão de voltar).

## Dependências de outros papéis

- qa: os specs acima e o e2e.
- arquiteto: registrar no guia de observabilidade as três medidas, as telas e as ações cobertas.
- Divergência de instrução: `regras-comuns.md` dá ao frontend `apps/frontend/backoffice/**` "menos os testes", e o item 5 do pedido pede testes do Vitest. Segui o pedido, só com arquivos de teste novos.
