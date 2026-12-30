# Pedido ao backend: a API, o consumidor e a rota de permissões (#276, passo 1.6)

Leia antes `regras-comuns.md`, `api-276.md` (pontos fechados e estado da árvore), as seções 2 a 6 de `../desenho-base-api.md`, `../retornos/qa-276-api.md` (o contrato dos testes) e a entrada 95 do relatório. Vizinhos: `integration` (API, fila de trabalho e fila de entrada), `access` (chave e rota de máquina) e `task` (mudanças).

## Fazer

1. **Núcleo**: `ListOpenSuggestions`; `ReadSuggestionParts` não entrega partes de sugestão cancelada; a gravação da configuração com chave e recibo.
2. **Persistência**: o recibo da configuração na mesma transação, pela lib.
3. **API** (`apps/backend/assistance/src/main`): as oito rotas, o mapeador de erros, a raiz de composição e o adaptador da fila. O esqueleto (`HelloResource`) sai com `trash`.
4. **Consumidor** (`apps/backend/assistance/consumer/src/main`): os handlers `suggestions` e `inbox`, a visibilidade de 60 s renovada a cada 20 s, a pergunta ao `access` a cada volta com a credencial de máquina, e as linhas e medidas da seção 6. O gatilho de stream gerado sai, com `trash`.
5. **`access`**: a rota de permissões de uma pessoa num espaço, só para o escopo `permissions.read`.
6. `testAnswer` na leitura da sugestão.

Seus arquivos: `src/main` de `assistance`, `assistance/consumer`, `assistance/core`, `packages/assistance-persistence` e `access`, com os `application.properties` (inclusive os valores `%test`). `build.gradle`, `serverless.yml` e `infra` são do devops: liste no retorno o que cada um precisa, com o nome exato da extensão e da permissão. Teste que pareça errado não se muda: vai ao retorno.

Retorno: `../retornos/backend-276-api.md`.
