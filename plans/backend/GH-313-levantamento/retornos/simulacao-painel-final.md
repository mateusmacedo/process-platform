# Retorno: pacote 2, acabamento do painel

Última conferência: Biome sem erro nos arquivos alterados de `apps/frontend`, `typecheck` do painel verde e `tsc --noEmit` do e2e verde (pela trava); os specs alterados verdes, um por vez.

## 1. Tipos

- **Defeito real achado pelo `typecheck`:** `toRevisionPage` (`shared/api/process-contract-readers.ts`) omitia `nextCursor` na última página. Como o `use-paged-list` testa `nextCursor !== null`, o histórico do rascunho oferecia "Carregar mais" depois da última página. Agora devolve `null`, e o `draft-history-dialog.spec.tsx` confere que o botão some.
- `process-api-fake.ts`: `listRevisionPage` devolve `nextCursor: null`.
- Specs: chave de idempotência nos pedidos (`connection-api`, `partner-api`, `process-api-fake`, `revision-compare`, `use-process-catalog`); `download`, `capacity`, `ratePerMinute` e a revisão completa em `write-keys.spec.ts`; dublês por espalhamento em vez de atribuição a campo só de leitura em `process-workspace-history.spec.tsx`.
- Sem `any` nem `as unknown as` novos. Tirei os `as never` de `write-keys`, `process-workspace-history`, do `restoreRevision` de `draft-history-dialog` e de um `service.change` em `simulation-samples`; os demais que já existiam ficaram.

## 2. Texto do `412` de um conjunto de exemplo

`use-sample-sets.ts`: "Este conjunto de exemplo mudou em outro lugar depois que você o abriu. A lista foi relida: confira e tente de novo." Se a releitura falhar, a segunda frase não aparece. O texto é definido depois da releitura, e os botões só voltam então. Testes em `simulation-samples.spec.tsx`.

## 3. `sample-set-fake.ts`

A exclusão confere a revisão (`412`), recusa o conjunto que não existe (`404`, como o `SampleSetLookup` do serviço) e só apaga quando aceita. Teste novo: exclusão sobre revisão velha não apaga e, relida a lista, exclui.

## 4. Sabotagens

Uma por vez, com cópia, mudança, spec da linha, restauração e `cmp` (**todos iguais**). Script em `/tmp/claude-1000/s/009790937393/scratchpad/sab/run.py`.

| Linha da tabela                  | Sabotagens rodadas                                                                                          | Resultado     |
| -------------------------------- | ----------------------------------------------------------------------------------------------------------- | ------------- |
| chave igual (parceiro e conexão) | criar e remover de cada um (4)                                                                              | caiu nas 4    |
| chave troca com outro conteúdo   | chave fixa no `useIntentKey`                                                                                | caiu          |
| chave nos pedidos HTTP           | plano, mapa, cancelamento, conferência, processo criar, arquivar, renomear, rascunho e desativar versão (9) | caiu nas 9    |
| `412` ao atualizar               | esconder o problema; não reler                                                                              | caiu nas 2    |
| `412` ao excluir                 | tirar da lista com a recusa                                                                                 | caiu          |
| limite e tamanho                 | fechar o formulário na falha; trocar o texto                                                                | caiu nas 2    |
| carregar mais                    | esconder `moreFailure`; perder os itens                                                                     | caiu nas 2    |
| sem `processes:update`           | `canRestore` sempre verdadeiro                                                                              | caiu          |
| chave do rascunho na tela        | `keys.renew()` antes de conferir o resultado                                                                | caiu          |
| fakes do e2e                     | **não rodada**: pede o e2e, com navegador e servidor                                                        | não conferida |

Nenhum teste precisou ser reforçado. A sabotagem da linha "fakes do e2e" no cliente HTTP é a mesma das 9 linhas acima, que caem nos specs unitários; isso não prova o fake do e2e.

## 5. e2e

- `tsc` acusava 8 erros em `workspace-recent.spec.ts` e `workspace-switch.spec.ts` (importação errada de `expect` e `E2E_PERSON`; `window` sem a lib `dom`). Corrigidos no padrão do projeto: `expect` de `@playwright/test`, `E2E_PERSON` de `board-service/baseline`, `localStorage`/`sessionStorage` diretos e `history` por texto no `evaluate`.
- `requiringKey` removido (`service-refusal.ts`, `migration-service.ts`, `task-handlers.ts`): os contratos declaram o cabeçalho obrigatório e o motor o cobra (`openapi-contract.ts`, `missingParameters`).

## Decisões

| Questão                                | Opções                                                 | Escolhida         | Porquê                                                                                                           |
| -------------------------------------- | ------------------------------------------------------ | ----------------- | ---------------------------------------------------------------------------------------------------------------- |
| `nextCursor` ausente                   | afrouxar `Page<T>`; dublê nos specs; corrigir o leitor | corrigir o leitor | o tipo de produção está certo, e a omissão deixava "Carregar mais" sobrando                                      |
| Onde fica o texto do `412` do conjunto | código novo em `process-errors`; na loja dos conjuntos | na loja           | o `code` `precondition_failed` é o mesmo do processo; só a loja sabe que é um conjunto                           |
| Releitura que falha depois do `412`    | dizer sempre que foi relida; só quando foi             | só quando foi     | o texto não afirma o que não houve                                                                               |
| Dublês do histórico                    | mudar o tipo do fake; espalhar o fake                  | espalhar          | mantém os campos só de leitura, como o `draft-history-dialog.spec.tsx` já faz                                    |
| `requiringKey`                         | manter; remover                                        | remover           | o contrato já cobra: o teste cai pela violação (`openapi-service.ts:180-188`)                                    |
| Diferença que a remoção traz           | responder `400` ao painel; só registrar a violação     | só registrar      | sem a chave o fake agora responde sucesso, mas o teste falha no `requireContract`; é o que o resto das rotas faz |

## Observabilidade

Nada novo: são texto de tela, tipos e testes; a recusa `412` já é a mesma do serviço.

## Não testado

- e2e em navegador (nenhum spec do Playwright rodou), inclusive os dois `workspace-*.spec.ts` alterados e a remoção do `requiringKey`.
- Suíte inteira do painel, `lint` do Nx (fronteiras), build.
- O `use-paged-list` não tem spec próprio; é coberto pelo `draft-history-dialog.spec.tsx`.
