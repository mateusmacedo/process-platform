# Retorno P5b (#278, qa): testes que faltavam em "Descrever processo"

## Estado

- **Vermelho esperado:** `unknown-properties-legacy.spec.ts`, 3 falham e 5 passam. Falta o código de produção (entrada 115).
- **Verde:** `materialize-gaps.spec.ts` (14), `assistance-part-content.spec.ts` (2) e `assistance-api-fake-resolution.spec.ts` (1).
- Biome sem pendência nos 4 specs.
- **Java escrito e não rodado** (nem compilado, nem `spotlessApply`).
- Nenhum arquivo de produção mudou. Sem `git add` nem commit.

## Arquivos (todos novos)

Painel, base `apps/frontend/backoffice/src`:

- `app/(painel)/processos/description/model/unknown-properties-legacy.spec.ts`
- `app/(painel)/processos/description/model/materialize-gaps.spec.ts`
- `shared/api/assistance-part-content.spec.ts`
- `shared/api/assistance-api-fake-resolution.spec.ts`

Serviço, base `apps/backend/assistance`:

- `core/src/test/java/dev/processplatform/assistance/core/domain/model/ProposalRepeatedDefaultBranchTest.java`
- `core/src/test/java/dev/processplatform/assistance/core/application/service/ResolveVanishedSuggestionTest.java`
- `src/test/java/dev/processplatform/assistance/adapters/in/rest/SuggestionNullDocumentResourceTest.java`

## O que falta no código (frontend)

`description/model/unknown-properties.ts` não pode contar `timerMode`, `duration` e `until` em bloco `timer`, nem `exceptionTrigger` e `timeout` em bloco `exception` (entrada 115). Falha de hoje: os 3 casos "não acusa ..., que o leitor converte" devolvem, em vez de `[]`, os caminhos `$.graph.nodes[0].data.` + `timerMode` e `duration`; `timerMode` e `until`; `exceptionTrigger` e `timeout`.

**Risco para quem corrigir:** ignorar as chaves só pelo tipo do bloco também cala um valor inválido que o leitor descarta (por exemplo, `duration: 'logo'` num Esperar). A entrada 115 não trata o caso, e não há teste dele.

## O que rodar (quem orquestra)

1. Testes de `assistance-core` e `assistance`, e `spotlessApply` nos dois.
2. Falha esperada no Java: nenhuma; a proteção já existe no código. Em `ProposalRepeatedDefaultBranchTest`, `acceptsTheDefaultBranchSetOnce` é o controle: se ele falhar, o erro é do desenho de teste, e não da proteção.

## Sabotagens (uma por vez, um arquivo do Vitest cada)

Os arquivos voltaram iguais nas 17 (`cmp`). Cópias em `/tmp/claude-backups/20261230_201521` e `/tmp/claude-backups/20261230_201936`.

- **Derrubaram 1 teste cada (16):** tipo desconhecido, ligação repetida, porta pedida, ligação `origem/porta`, `insertStep` sem ligação, nível inexistente, `filled`, `empty`, operador desconhecido (regra e ramo), bloco de origem inexistente, opções vazias, ramo desmarcado, revisão de revisão, item fora do contrato em `toPartContent` e 404 do falso.
- **Correção ingênua em `unknown-properties.ts`** (ignorar as cinco chaves em qualquer bloco): os 5 "continua acusando" caem e os 3 "não acusa" passam. Os guardas distinguem a correção certa da errada.

As proteções do Java não foram sabotadas.

O `409`/`202` da repetição e a recusa do segundo `setDefaultBranch` foram conferidos por leitura (`SuggestionsResourceTest.java:71-78`; `ProposedDesign.java:144-154`).

## Decisões

| Questão                                                       | Opções                                                       | Escolhida e porquê                                                                                                                                                                     |
| ------------------------------------------------------------- | ------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| "As mesmas chaves num bloco de outro tipo continuam acusadas" | valor válido; valor que o leitor descarta                    | Valor que o leitor descarta. Com valor válido, a regravação mantém a chave em qualquer bloco (`model/draft-fields.ts:104-113`), não há perda e o teste não passaria: conferido rodando |
| Testes novos do `materialize`                                 | somar ao `materialize.spec.ts`; arquivo novo                 | Arquivo novo, como o pedido manda                                                                                                                                                      |
| Repetição com `document: null`                                | intenção `describeProcess`; o pedido padrão de `ApiTestBase` | O padrão: a troca do nulo está no construtor de `SuggestionBody`, que não depende da intenção                                                                                          |
| Envio do `null`                                               | mapa pelo REST Assured; texto gerado com `ObjectMapper`      | `ObjectMapper`, para o `null` ir escrito no corpo                                                                                                                                      |
| Sugestão que some                                             | tabela em memória; porta `SuggestionResolutions` de teste    | A porta: `resolve` falso e `resolutionOf` nulo é o que o caso de uso lê (`ResolveSuggestion.java:91-95`)                                                                               |

## Não testado

- Todo o Java.
- `tsc`, `nx`, build, e2e, suíte e cobertura do painel: a meta de mais de 90% de ramos não foi medida.
