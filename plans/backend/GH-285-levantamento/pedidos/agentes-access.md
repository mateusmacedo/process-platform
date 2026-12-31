# Segunda rodada do `access`: agente do espaço (#286, passos 1.3, 1.4 e 1.7)

Leia `construcao-comum.md`, `contrato-revisao.md`, `contrato-agentes.md`, o ADR 0067, o passo a passo em `GH-285-partes/01-cadastro-do-agente.md` e o retorno `construcao-access.md`, porque o seu trabalho vem por cima dele.

**Seus arquivos**: `apps/backend/access/**` (menos `scripts/`), `packages/agent-profiles/**`, e o painel e a permissão do `access` no Terraform local, se o recurso pedir.

1. **Lib `agent-profiles`** (Java puro na API): os tipos do perfil e a leitura do catálogo de `packages/contracts/agent-profiles` pelo classpath, com o índice montado no build, no molde do `process/build.gradle` (`activityCatalogIndex`) e do `ClasspathActivityCatalog`. O Jackson fica como `implementation`, para o núcleo que usa a lib não o alcançar. `agent-profile.schema.json` e `published.json` ficam fora do classpath. Catálogo quebrado impede a partida. O esqueleto da lib já vem do gerador; `process` e `agent-worker` a usarão depois.
2. **Núcleo**: modelo do agente e da chave, portas, um caso de uso por classe, `KeyedCommand` nos comandos. Os vizinhos são `CreateGroup` e `UpdateGroup`; a chave segue `AssistanceSettings` (sem registro, revisão 0).
3. **Persistência**: um item por agente e o de nome único, na tabela que existe, no molde dos grupos.
4. **Rotas e OpenAPI**, com a `PermissionMatrixTest` e as checagens `check-idempotency`, `check-if-match`, `check-openapi-success` e `check-gateway-routes`.
5. **Observabilidade**: linha de criação, alteração e troca da chave no molde do `DirectoryLog`, sem nome de pessoa nem do agente; a recusa já sai em `RequestRefusals` pelo código: prove com teste, e leve o código novo ao painel do acesso se ele lista códigos.
6. **Documentação**: `README.md` e `AGENTS.md` do `access`.

Testes obrigatórios no núcleo: agente de outro espaço, supervisora que não é membro ativo, conta desativada, perfil ou versão que não existe, cada recorte inválido, nome repetido, revisão velha, remoção da supervisora e a disputa entre remover e cadastrar.

Retorno em `retornos/agentes-access.md`.
