# Retorno do qa: pacote 2, rodada 5 (painel e e2e)

Os 25 specs do painel alterados ou novos da árvore (meus, do `frontend-353b` e da rodada anterior) foram rodados um por vez. 24 passaram de primeira; o `process-workspace-history.spec.tsx` estourou o limite de 5 s uma vez (5186 ms) e, rodado sozinho logo depois, passou (3 de 3, o teste em 2954 ms, load 10). `biome check` dos meus arquivos sem erro. **Não rodados:** e2e, `typecheck`, `lint`, suíte inteira.

## Entregue

### 1. Specs que falhavam pela chave

`idempotencyKey: expect.any(String)` na comparação ou a chave no pedido:

- `conexoes/connections-screen.spec.tsx`, `connection-form-create.spec.tsx`, `connection-form-edit.spec.tsx` (os dois últimos vieram do retorno do `frontend-353b`);
- `parceiros/partners-screen.spec.tsx`, `partner-form-dialog.spec.tsx`;
- os quatro do `typecheck`: `process-workspace-conflict.spec.tsx`, `partner-api-fake.spec.ts`, `connection-api-fake.spec.ts`, `process-api.spec.ts` (com o cabeçalho `idempotency-key` conferido);
- migração e tarefa: `migration-api.spec.ts` (plano, mapa, cancelamento, com o cabeçalho), `task-api.spec.ts` (conferência), `field-check-dialog.spec.tsx`.

Provas da mesma chave na nova tentativa, acrescentadas: criar parceiro (com troca quando o conteúdo muda), remover parceiro, remover conexão, criar conexão.

### 2. O que faltava provar

- Conjuntos (`simulation-samples.spec.tsx`): `412` ao atualizar, `412` ao excluir, `409 sample_set_limit_reached`, `413 sample_set_too_large`, chave repetida.
- Histórico: falha ao carregar mais (`draft-history-dialog.spec.tsx`) e tela sem `processes:update` (`process-workspace-history.spec.tsx`).
- Chave do rascunho: "Manter a minha versão" repetido e "Tentar novamente" depois de falha de rede (`process-workspace-conflict.spec.tsx`).

### 3. e2e

- `run-service/migration-service.ts` e `task-service/task-handlers.ts`: criar plano, trocar mapa, cancelar lote e conferir campo recusam sem a chave (`requiringKey`, em `service-refusal.ts`).
- `client-errors.spec.ts`: as três medidas novas (`web_vital`, `screen_ready`, `action_abandoned`) ficam fora da comparação dos relatos de erro.
- `process-simulation-history.spec.ts`: rótulos e percursos conferidos **por leitura** dos componentes (inclusive depois da divisão dos arquivos); só mudou `Excluir` para `exact: true`.

## Defeito achado

- **`412` ao atualizar um conjunto não relia a lista**: a nova tentativa mandava a mesma revisão velha. O teste "relê a lista depois do 412 e a nova atualização grava" falhou (vermelho visto) e o `frontend-353b` corrigiu; agora passa.

## Para outros papéis

- **orquestrador (contrato):** `run/openapi/openapi.yaml` e `task/openapi/openapi.yaml` ainda não declaram `Idempotency-Key` em criar plano, trocar mapa, cancelar lote e conferência de campo (o código Java já exige). Regenerar pelo Gradle; depois disso o motor do e2e cobra pelo contrato, e o `requiringKey` passa a ser redundante.
- **frontend (texto, conferido antes da correção do `412`):** o `412` de um conjunto mostrava "Este processo mudou em outro lugar depois que você o abriu.", que fala do processo, e não do conjunto. Não conferi se a correção mudou o texto.
- **frontend:** `shared/api/sample-set-fake.ts` (não é spec, não editei) apaga o conjunto mesmo quando recusa e não confere a revisão na exclusão. O teste do `412` na exclusão troca o `remove` do serviço.
- **pedido, item 2:** não há gravação automática por tempo no editor. Gravam o botão, a troca com "Salvar e trocar" e a publicação, todos pela mesma loja; provei a chave no botão e no conflito.

## Decisões

| Questão                                                    | Opções                                                          | Escolhida        | Porquê                                                                   |
| ---------------------------------------------------------- | --------------------------------------------------------------- | ---------------- | ------------------------------------------------------------------------ |
| Onde provar a chave do rascunho                            | só na loja (já existia em `write-keys.spec.ts`); também na tela | também na tela   | o pedido fala da nova tentativa da gravação, que a pessoa faz pela barra |
| Limite de 20 e tamanho                                     | impor o limite no falso; simular a recusa                       | simular a recusa | o limite é do serviço; a tela só mostra a resposta                       |
| Defeito do `412`                                           | spec vermelho na árvore; só descrever                           | spec vermelho    | o pedido manda o teste que mostra o defeito                              |
| Chave nas fakes de plano, mapa, cancelamento e conferência | esperar o contrato; recusar na fake                             | recusar na fake  | o contrato não declara o cabeçalho, e a fake do `access` já recusa assim |
| Medidas no `client-errors.spec.ts`                         | listar as medidas esperadas; filtrar                            | filtrar          | o teste é do relato de erro, e a hora das medidas varia                  |
| Seletor de `Excluir` no e2e                                | manter; `exact: true`                                           | `exact: true`    | evita casar com "Excluir conjunto"                                       |

## Sabotagem que derruba cada prova

Só o `412` da atualização foi visto vermelho. As demais **não foram executadas**, porque pedem editar código de produção.

| Prova                                                                     | Sabotagem                                                            |
| ------------------------------------------------------------------------- | -------------------------------------------------------------------- |
| chave igual (parceiro e conexão: criar, remover)                          | trocar `intent.current()` por `crypto.randomUUID()`                  |
| chave troca com outro conteúdo                                            | `useIntentKey` devolver chave fixa                                   |
| chave nos pedidos HTTP (plano, mapa, cancelamento, conferência, processo) | tirar `idempotencyKey` do pedido no cliente                          |
| `412` ao atualizar                                                        | esconder o `problem`; não reler a lista                              |
| `412` ao excluir                                                          | tirar o conjunto da lista mesmo com a recusa                         |
| limite e tamanho                                                          | fechar o formulário e limpar o nome na falha; texto trocado          |
| carregar mais                                                             | esconder `moreFailure` ou perder os itens na falha                   |
| sem `processes:update`                                                    | `canRestore` fixo em `true`                                          |
| chave do rascunho na tela                                                 | `keys.renew()` antes de conferir o resultado em `api-draft-store.ts` |
| fakes do e2e                                                              | o painel deixar de mandar o cabeçalho                                |

## Não testado

- e2e (é da esteira), `typecheck` (as chaves que faltavam foram achadas por busca; pode haver outra), `lint`, `nx`.
- Suíte inteira: rodei só os specs alterados ou novos.
