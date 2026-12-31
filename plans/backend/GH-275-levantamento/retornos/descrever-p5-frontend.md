# Retorno P5 (#278, frontend): modelo do painel de "Descrever processo"

## Estado

- Os 13 specs do P5 passam, um arquivo por chamada, pelo `heavy-run`: 71 testes.
- Regressão verde nos specs vizinhos: `assistance-api`, `assistance-api-fake`, `assistance-errors`, `client-event-routes`, `api-draft-store`, `use-process-editor`, `process-editor`, `process-editor-draft`, `process-workspace`, `process-workspace-conflict` e `processos/page`: 140 testes.
- Biome sem pendência nos arquivos tocados.
- **Não rodei** `tsc`, `nx`, build, e2e nem o `description-screen.spec.tsx` (P6). Nenhum spec alterado. Sem `git add` nem commit.
- Nenhuma função do `model` lança mais `#278`.

## O que rodar (quem orquestra)

1. `typecheck` do `backoffice`. No `description-screen.spec.tsx` não são mais esperados erros de `resolveSuggestion`, `editorChange` ou `revisionNumber`; não conferido.
2. `lint` e a suíte com cobertura na esteira (ver "Sem teste").

## Arquivos (base `apps/frontend/backoffice/src`; `proc/` = `app/(painel)/processos/`)

- `shared/api/`: `assistance-api.ts` (`resolveSuggestion`, `ResolutionCommand`), `assistance-api-fake.ts`, `assistance-contract-readers.ts` (`toPartContent`), `assistance-errors.ts`, `client-event-routes.ts` (`resolution`).
- `shared/process/process-providers-test-kit.tsx`: `createFakeAssistanceApi()` no lugar de `{}`.
- `proc/use-document-history.ts` (`editorChange`) e `proc/api-draft-store.ts` (`revisionNumber()`).
- `proc/description/model/`: preenchidos `item-ref`, `proposal-steps`, `proposal-selection`, `preview-layout`, `origin-questions`, `inherit-identities`, `unknown-properties`, `stale-proposal`, `assembling-block`, `materialize`.
- **Novos**, para o `materialize` caber nos limites de tamanho: `materialize-{state,blocks,fields,conditions,assignees,values}.ts`.
- `use-draft.ts`: sem mudança. `assistance-contract.ts`: só o P0b.

## Decisões

Fontes: "desenho" é `desenho-descrever-processo.md`; `asst-core` é `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/domain/model/`.

| Questão                                                                           | Opções                                                                         | Escolhida, porquê e fonte                                                                                                                                                                                         |
| --------------------------------------------------------------------------------- | ------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Fim criado pela proposta                                                          | `outcome: 'completed'`, como o editor (`model/block-factory.ts`); sem desfecho | Sem desfecho: a proposta não o diz, e o desenho 7.1 espera o aviso "Fim sem desfecho"                                                                                                                             |
| `editorChange`                                                                    | comparar o objeto do documento; comparar o texto gravável                      | Texto (`serializeDocument`), só quando o objeto muda: seleção e medidas trocam o objeto e não contam (desenho 4.3; `use-document-history.spec.tsx`). Perde: duas serializações por quadro de arrasto, não medidas |
| Identificador de ligação                                                          | derivar de origem, porta e destino; `createId` guardado em `identities`        | `createId`, chave `edge:...`: igual ao do editor (`model/clipboard.ts:186`), e o aplicar não pede outro (`materialize.spec.ts`, "o aplicar monta o mesmo que a prévia")                                           |
| Chave do bloco nas condições                                                      | gravar `data.key`; usar `stepKeys`                                             | `stepKeys`, sem gravar (desenho 3.2; `model/data-catalog.ts:112`)                                                                                                                                                 |
| `required` de `setFieldRule`                                                      | somar ao do campo; substituir                                                  | Substituir pelo da regra (`materialize.spec.ts`, "cria o formulário"). Semântica do serviço não conferida                                                                                                         |
| Saída do bloco de `insertStep`                                                    | primeira porta; `port` da operação                                             | `port` (`asst-core/ProposedDesign.java:157-167`); vazio usa a primeira                                                                                                                                            |
| `edgeId` do `insertStep` numa ligação da própria proposta                         | só o id do documento; também `origem/porta`                                    | Também `origem/porta`, que é o id que o serviço dá à ligação proposta (`asst-core/ProposedDesign.java:176-177`)                                                                                                   |
| `kind` que o painel não desenha                                                   | recusar na leitura; ignorar o passo no `materialize`                           | No `materialize`: a leitura recusaria o `addStep` sem `kind` que `assembling-block.spec.ts` usa. Sem isso, `specOf` devolve `undefined` (`model/block-specs.ts:260`)                                              |
| Comparação que não dá para escrever (dado fora do nível ou operador desconhecido) | omitir em silêncio; pendência `condition`                                      | Pendência, como no ramo sem o campo (desenho 4.2)                                                                                                                                                                 |
| Responsável escolhido em bloco que já existia                                     | ignorar; aplicar                                                               | Aplicar, por ser escolha explícita; sem escolha, o bloco não muda (relatório, entrada 112)                                                                                                                        |
| Item fora do contrato em `content`                                                | derrubar a leitura; ignorar o item                                             | Ignorar, como o progresso em `assistance-contract-readers.ts` (`toProgress`); campo ausente vira vazio                                                                                                            |
| Revisão sem operação                                                              | retirar o passo substituído; manter                                            | Manter; nenhuma fonte trata o caso                                                                                                                                                                                |
| `typeLanguage` em `unknownProperties`                                             | contar como valor; tratar como vazio                                           | Vazio: é escrito pelo editor (`model/draft.ts`, `savedDeclarations`; retorno do P4, `declarations` vazio)                                                                                                         |
| Posição (`nextFreePosition`)                                                      | coluna zero; a mais à esquerda do nível                                        | A mais à esquerda, na grade, com folga de 64 (desenho 3.3; `preview-layout.spec.ts`)                                                                                                                              |

## Divergência do desenho, para quem orquestra decidir

O desenho 4.6 diz que rascunho da versão 1 não bloqueia o aplicar e que só nomes de chave contam. Duas conversões do leitor **trocam** o nome de chaves, e um rascunho antigo com elas é acusado como perda:

- `model/flow-timer.ts:44-57`: `timerMode`, `duration` e `until` do bloco Esperar viram `eventDefinitions`;
- `model/boundary.ts:39-56`: `exceptionTrigger` e `timeout` do evento de borda viram `eventDefinitions` (o `timeout`) ou saem.

Opções: a) manter o bloqueio (falha fechada, e salvar uma vez no editor converte o rascunho); b) `unknownProperties` ignorar essas cinco chaves. **Mantive a)**, a regra literal; recomendo b) se o "versão 1 não bloqueia" valer para rascunhos com Esperar ou borda antigos. Não testado.

## Limites conhecidos

- `unknownProperties` compara nomes na raiz, grafo, bloco, `data`, ligação e subprocesso; não desce em `declarations`, `fields` ou `branches`.
- `selectSteps` ignora `excluded` com `branchId` (o ramo acompanha a decisão).
- Regra ou comparação com campo sem `key` usa o id do campo na expressão.
- `proc/use-document-history.ts` está com 276 linhas, perto da referência de 300: proponho extrair o contador (`useCountedHistory`) para um arquivo próprio se o P6 mexer nele.

## Conferido sem `tsc`

- Nenhum spec alterado: comparados por `cmp` com a cópia feita antes das edições.
- Os usos de `ApiDraftStore` e `AssistanceApi` vistos por `grep` vêm das fábricas (real ou falsa); não achei simulação à mão sem os membros novos.

## Sem teste (para o qa; meta de mais de 90% de ramos)

`insertStep` (inclusive em ligação proposta); `kind` desconhecido; operadores `filled` e `empty` (regra e ramo); campo de escolha com opções; nível inexistente em `materialize`; revisão de uma revisão; item fora do contrato em `toPartContent`; `port` vazio; `resolveSuggestion` falso com sugestão desconhecida (404); `excluded` com `branchId`.

## Depende de outro papel

- **P6:** passar ao `materialize` as `identities` e `positions` devolvidas a cada leitura, e as de `inheritIdentities` entre rodadas; `revisionNumber()` e `editorChange` alimentam `isStaleProposal`; a falha de `resolveSuggestion` não trava o aplicar.
- **P6:** `editorChange` e `revisionNumber` ainda não têm consumidor na tela.
