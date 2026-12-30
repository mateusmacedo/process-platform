# Pedido ao backend: três correções da API (#276, passo 1.6)

Leia antes `regras-comuns.md`, `../retornos/backend-276-api.md` e a entrada 96 do relatório.

1. `SettingsStore.receiptOf` e `save(settings, receipt)` passam a abstratos, e o `save` sem recibo sai se ninguém mais o usa. Ajuste os dublês (`StubStore`, os do consumidor e os do núcleo) para guardarem e devolverem o recibo de verdade, sem mudar o que os testes afirmam.
2. Rota de permissões do `access`: para quem não é membro (ou tem convite pendente), confira se a pessoa administra a plataforma, pela porta que o `access` já tem para o grupo do provedor (`IdentityAdministration`/`PlatformAdmins`), e devolva o que `Grants` dá a ela. Membro não consulta o provedor. Provedor fora do ar: falha como nas outras rotas, nunca "sem permissão". Pessoa desativada continua sem nada. Testes no núcleo do `access` e em `MemberPermissionsResourceTest`: administra e não é membro; é membro e o provedor não é consultado; foi retirada do grupo; provedor fora.
3. `IdempotencyKey` do núcleo sai (com `trash`), e código e testes usam o da lib. O que o teste do tipo próprio provava e a lib não prova, acrescente na lib.
4. Testes que faltaram, no molde dos vizinhos: `PartTool`, `ListOpenSuggestions`, `ReadSuggestionParts` (cancelada), `ChangeSettings` (repetição, chave com outro corpo, disputa), o recibo no `DynamoSettings`, `ObservedSuggestionTools`, `TestConversations` e `MessageVisibility`.

Seus arquivos: `assistance`, `packages/assistance-persistence`, `packages/idempotency/src/test` e `access`, menos `build.gradle`, `serverless.yml`, `application.properties` e `openapi/`, que outro agente edita ao mesmo tempo. Retorno: `../retornos/backend-276-api-2.md`.
