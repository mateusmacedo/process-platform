# Retorno do qa: as sabotagens do pacote do acesso (passo 6)

Lista em `acesso-sabotagens.json`, neste diretório: **40 itens, 37 com teste que deve cair e 3 lacunas** (`cai` vazio).

Nada foi aplicado, compilado nem rodado. O que foi conferido por programa, no estado atual da worktree: cada `de` ocorre uma vez só no arquivo, cada `projeto` está no `settings.gradle`, cada `testes` casa uma classe só e cada nome de `cai` existe nela. Que `para` compila e que o teste cai saiu **da leitura do código**: só a rodada confirma.

Para reconferir o `de` antes de rodar (o `spotlessApply` pode mudar quebras de linha):

```bash
python3 -I -c 'import json,pathlib; [print(i["nome"]) for i in json.loads(pathlib.Path("plans/backend/GH-313-levantamento/retornos/acesso-sabotagens.json").read_text()) if pathlib.Path(i["arquivo"]).read_text().count(i["de"]) != 1]'
```

## Lacunas

Nas três, a rodada deve ficar **verde com a sabotagem**.

1. **Marcador de versão do histórico (`access-wait`).** O histórico `candidate-directory-unreachable.json` traz a falha como `java.lang.IllegalStateException` (linha 232) e não tem o marcador. Com esse tipo, `DirectoryFailures.unavailability` sai vazio, o `filter` de `DirectoryConsultation.resolve` não chama `waitsForAccess()`, e o replay passa com ou sem o `getVersion`. O marcador só importa para um histórico com falha do tipo `AccessUnavailable` gravado sem ele (atividade nova com workflow antigo, numa troca de worker). Teste que falta: replay de um histórico assim.
2. **Recusa definitiva durante a espera.** Sem o `setDoNotRetry(ANSWERED)` do `patient`, um `400`, `403` ou `404` que chegue depois da queda seria repetido sem fim. `aRefusalStillOpensTheTask…` recusa desde a primeira pergunta e só usa o `bounded`. Teste que falta: `503` por algumas tentativas e depois `403`, exigindo a etapa aberta.
3. **Recibo sem efeito em `GrantPlatformAdmin`.** O recibo é gravado depois do provedor, fora de transação. Nenhum teste com chave faz o provedor falhar na concessão (a busca por `unavailableOn.add("addTo…")` nos testes do `access` e do `access-core` não achou nada). Teste que falta: falha em `addToPlatformGroup` com chave, exigindo `receipts.written()` vazio.

## O que mais cai, fora do `cai`

Cada item aponta uma classe só. Pela leitura, também devem cair:

- tradução no `task`: `AccessRefusedConnectionTest` e `AccessGrantsTest` de cada serviço podem acompanhar;
- `401`, `403` e `503` na lib: os `AccessFailureRoutesTest` dos cinco serviços;
- hash do corpo: `logsAndMeasuresTheRefusedKeyReuse`;
- passos do Cognito e últimos espaços: os testes REST do `:access` sobre a mesma regra.

## Itens que podem demorar

- "Worker: recusa definitiva (400, 403, 404)": com a sabotagem, o workflow passa a esperar o `access`, e o `nextProjection()` pode só falhar no prazo do ambiente de teste.
- "LACUNA: recusa definitiva durante a espera": não deve demorar, porque nenhum teste chega lá.

## Proteções com teste que ficaram fora (teto de 40)

| Proteção                                                                                          | Teste que a cobre                                                            |
| ------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------- |
| Recibo vencido conta como ausente                                                                 | `DynamoReceiptsTest.ignoresTheExpiredReceiptThatTheTableStillHolds`          |
| Caminho no hash do pedido                                                                         | `RecentWorkspacesResourceTest.refusesTheSameKeyForAnotherWorkspace`          |
| Pessoa reativada não é barrada pela repetição                                                     | `PlatformCommandReplayTest.leavesTheProviderAloneWhenThePersonIsActiveAgain` |
| Convite repetido não refaz o provedor                                                             | `InterruptedInvitationTest.repeatsTheInvitationInsteadOfAlreadyMember`       |
| `404` do `access` sai como `403`                                                                  | `AccessFailuresTest.aPersonTheAccessDoesNotKnowIsForbidden`                  |
| Medida de indisponibilidade de cada serviço (`UseCases.accessFailures`)                           | `AccessFailureRoutesTest` de cada um                                         |
| Disputa de transação, gravação condicionada de `DynamoReceipts.save`, formatos de `ReceiptImages` | tabelas de `acesso-qa-2.md`                                                  |

Não conferido: se há teste para o `RevokePlatformAdmin` que não guarda recibo quando não retira nada (o de "não muda nada" usa só a desativação).

## Decisões

| Questão                                   | Opções                                                                                                     | Escolhida                  | Por quê                                                                                                                                |
| ----------------------------------------- | ---------------------------------------------------------------------------------------------------------- | -------------------------- | -------------------------------------------------------------------------------------------------------------------------------------- |
| `401`, `403` e `503` nos cinco serviços   | (a) 15 itens, um por serviço e status; (b) um por serviço, na linha da tradução, mais um por status na lib | b                          | por serviço o código é uma linha só (`AccessGrants`), e o status se decide em `AccessFailures`; (a) repetiria a troca e passaria de 40 |
| "Recibo gravado sem o efeito"             | (a) reordenar um caso de uso; (b) tirar o item do efeito da transação                                      | b, com a lacuna 3 para (a) | o `putsTheReceiptInTheSameTransaction` conta as ações (`DynamoReceiptWritesTest.java:142-144`)                                         |
| Gravação sem condição dos últimos espaços | (a) apagar o bloco de várias linhas; (b) ternário que devolve `null` numa linha                            | b                          | `de` de uma linha resiste à formatação; o teste exige `assertNotNull` da condição                                                      |
| Marcador de versão                        | (a) `return true`; (b) comparar com `DEFAULT_VERSION`                                                      | b                          | continua chamando o `getVersion` e desliga só o ramo antigo                                                                            |
| O que cortar para caber em 40             | (a) medidas por serviço e proteções de borda; (b) juntar trocas num item                                   | a                          | item com duas trocas não diz qual proteção caiu                                                                                        |
