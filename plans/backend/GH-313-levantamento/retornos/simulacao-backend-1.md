# Retorno do backend: chave em toda gravação do `process` (pacote 2, passo A2, parte 1)

## Situação

A parte 1 está escrita nas 14 rotas que já gravam. **Nada foi compilado nem testado** (Gradle é de quem orquestra). A conferência
foi por leitura, por um script de imports e por `node tools/ai/check-idempotency.mjs`, que passou sobre os contratos ainda não
regravados.

Rodar: `:process-core:testClasses`, `:process:testClasses`, `spotlessApply` e os testes dos dois projetos.

## Antes de rodar os testes: falhas esperadas (QA)

O recibo entra na transação de cada gravação, então testes do adaptador que contam ações vão falhar. Só troquei as chamadas.

| Teste                                                  | O que muda                                                                                                                              |
| ------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------- |
| `DynamoDefinitionsTest`                                | create 3 → 4; save 1 → 2 e 3 → 4; saveDraft 2 → 3                                                                                       |
| `DynamoConnectionsTest`                                | add 2 → 3; replace 1 → 2 e 3 → 4; remove 2 → 3                                                                                          |
| `DynamoPartnersTest`                                   | add 2 → 3; replace 1 → 2 e 3 → 4; remove 2 → 3                                                                                          |
| `DynamoVersionsTest` (desativação, perto da linha 316) | `updateItem` virou transação com 2 ações; a recusa simulada por `ConditionalCheckFailedException` passa a ser cancelamento de transação |

Os números vêm das contagens lidas nos testes antes da mudança. Pode haver outro ponto que só o teste mostra.

## Depende de outro papel

1. **devops, `apps/backend/process/serverless.yml:100-101`:** acrescentar `s3:DeleteObject`. A função só tem `PutObject` e
   `GetObject`; sem isso a limpeza do documento perdedor sempre falha e sai a linha `WARN`.
2. **devops, `tools/ai/check-idempotency.mjs`:** depois de o build regravar o `openapi.yaml`, tirar de `PENDING.process` as
   entradas (o próprio script acusa as que sobram).
3. **Quem chama as rotas de gravação** (painel, `smoke-local.sh` do `process`) precisa mandar `Idempotency-Key`, ou passa a
   receber 400. **Não conferi** quais já mandam; o `smoke-local.sh` cita o cabeçalho, mas não olhei em quais chamadas.
4. **QA:** retirar de `ProcessModelTest` os casos do `IdempotencyKey` e do `Receipt` do serviço, para eu apagar os dois arquivos,
   que ficaram sem uso em produção.
5. **QA:** as linhas `WARN` de limpeza (`Orphan draft document kept`, `Orphan connection secret kept`) não têm teste; a rule de
   observabilidade pede um. Também não há teste da repetição que tira o segredo, nem da corrida na duplicação.

## Decisões

1. **`CommandContext`.** Opções: tirar; manter. Escolhida: manter, com a chave da lib e dois resumos (`requestHash`, com corpo;
   `pathHash`, o antigo). Por quê: é ele que leva os dois resumos pela porta até o item do recibo.
2. **`IdempotencyKey` e `Receipt` do serviço.** Opções: apagar e mexer no `ProcessModelTest`; manter sem uso. Escolhida: manter.
   Por quê: apagar muda o que um teste confere. `Receipts` e `IdempotentReplay` do serviço saíram (com `trash`).
3. **Onde fica a chave no comando.** Opções: `Replayable` no retorno, como o `access`; `CommandKey` no `Command` com aviso de
   repetição (`replayed`). Escolhida: a segunda. Por quê: os retornos dos casos de uso não mudam e os testes não mudam de asserção.
4. **Comando que não muda nada** (edição igual, arquivar o arquivado, desativar a desativada). Opções: não gravar recibo; gravar
   só o recibo. Escolhida: gravar, pela porta `CommandReceipts.save`, como o `access`. Por quê: a repetição responde igual mesmo
   depois de o alvo mudar.
5. **Formato do recibo.** Opções: trocar o `requestHash`; acrescentar `bodyHash`. Escolhida: `requestHash` segue com método e
   caminho (o código anterior lê), `bodyHash` leva o resumo com corpo, e `kind` diz o tipo da imagem. O recibo antigo é
   reconhecido pelo resumo antigo. O recibo de conexão guarda a imagem do item, sem o segredo.
6. **Quem perde a corrida.** Opções: o adaptador devolver sempre a vencedora; falhar com `conflict` e o núcleo reler o recibo.
   Escolhida: `conflict` e releitura, menos em duplicar e publicar, que já devolviam a vencedora (testes existentes).
7. **Disputa em curso.** Escolhida: `conflict` (409) só quando o `TransactionConflict` é no item do recibo; nos itens do
   agregado segue `precondition_failed` (412). Por quê: os testes atuais fixam o 412. **Diverge do desenho, se ele pede 409 nos
   dois.**
8. **Limpeza do documento.** Escolhida: apagar só em recusa (`ProcessError`) ou quando a gravação devolve a cópia de outro; em
   desfecho desconhecido, nada. A falha da limpeza não troca a resposta.
9. **Segredo na criação.** Mudou em relação ao código anterior: só é apagado em `ProcessError`, e não em qualquer falha. Por quê:
   o pedido manda não apagar em desfecho desconhecido. Na troca, o segredo novo de conexão sem segredo também fica quando o erro
   é `conflict` ou a conexão relida já tem segredo, porque o nome no cofre é o mesmo de quem pode estar gravando.
10. **Repetição de operação com cofre.** Escolhida: a repetição da remoção tira o segredo de novo; a da troca com
    `removeSecret` tira só se a conexão atual não ganhou outro segredo.
11. **Métodos sem chave nos adaptadores.** Opções: deixar métodos de pacote para os testes não mudarem; apagar. Escolhida:
    apagar (com `Changes.toRequest`, que ficou sem uso). Por quê: "nada de caminho sem chave". Custo: a tabela de falhas acima.
12. **Classes da entrada REST.** Seguem o `access` (`IncomingRequest`, `BodyCapture`, `RequestRecording`, `KeyedRequests`).
    `RequestHash` do serviço virou `PathHash`. Não há mapper de `IdempotencyRefusal`: o `@Pattern` recusa a chave antes, e a
    chave reusada já vira `ProcessError`.
13. **Rotas sem gravação** (leitura de contrato, validação, simulação, conversão de esquema): anotadas com
    `x-idempotency-exempt`.

## Riscos não conferidos

- `create` e `saveDraft` contam com o `ClientRequestToken` que o SDK da AWS preenche sozinho no `TransactWriteItems`: sem ele,
  uma retentativa do SDK veria o próprio recibo como o de outro e apagaria o documento citado. **Não conferido** na
  documentação.
- O recibo achado depois de uma falha pode ser o da própria tentativa: a resposta sai certa, mas conta como repetição na medida.
- A repetição da criação de conexão compara o resumo de um corpo que tem o segredo (é o desenho).

## Observabilidade

- Linha `Request replayed operation=<operação>` com as chaves de log da rota, e medida `ReplayedRequests` por operação.
- Linhas `WARN` para documento e segredo órfãos, sem segredo, chave ou nome.

## Arquivos

**Produção, `core`:** novos `CommandKey`, `KeyedCommand`, `Leftovers`, `CommandReceipts`; `CommandContext`; portas
`Definitions`, `Versions`, `Connections`, `Partners`, `DraftDocuments`; os 14 casos de uso; removidos `Receipts` e
`IdempotentReplay`.

**Produção, aplicação:** `ReceiptItems`, `DynamoReceipts`, `DynamoTransactions`, `DynamoDefinitions`, `DynamoVersions`,
`DynamoConnections`, `DynamoPartners`, `ProcessTable`, `Changes`, `S3DraftDocuments`, `SecretsManagerConnectionSecrets`;
`UseCases`; REST: novos `IncomingRequest`, `BodyCapture`, `RequestRecording`, `KeyedRequests`, `PathHash` (no lugar de
`RequestHash`), e as rotas `Processes`, `Versions`, `Connections`, `Partners`, `Draft`, `ContractReadings`, `Analysis`,
`Simulation`, `SchemaConversions` (`*Resource`).

**Testes, só chamada:** fixtures `InMemory{Receipts,Definitions,Connections,Partners,Versions,DraftDocuments}` (só as anotações
`@Override`, menos `InMemoryReceipts`, que passou à porta e aos tipos da lib); `Scenario` (auxiliar `key()`); os testes do núcleo
que constroem casos de uso ou comandos; `MockedDynamo`, `Dynamo{Definitions,Versions,Connections,Partners,Receipts}Test`,
`FlociPartnerUsageTest`, `KeyedRequestsTest` (import).

`build.gradle`, `core/build.gradle` e `src/test/resources/META-INF/` aparecem alterados na worktree, mas não são meus.
