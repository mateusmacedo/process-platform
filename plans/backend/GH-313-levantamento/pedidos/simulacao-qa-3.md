# Pedido ao qa: BFF, cinco rotas e painel (pacote 2, passos B3 e C3)

Leia antes `regras-comuns.md`, `../desenho-pacote-2.md` (seções 2, 4, 5, 6 e 8), `../retornos/simulacao-backend-2.md` (contrato real das rotas), a entrada 80 do relatório e o `openapi.yaml` do `process`, já regravado.

Escreva os testes **antes** do código, no molde dos vizinhos. Um símbolo que não existe derruba o arquivo inteiro: prefira provar pela tela, pela rota ou pelo contrato.

1. **BFF** (`apps/backend/backoffice-bff`): as sete rotas novas em `/panel-api`, com `If-Match`, `Idempotency-Key` e `ETag` passando; os três avisos novos (`web_vital`, `screen_ready`, `action_abandoned`), com lista fechada de rotas e ações, limites, cota própria, medida sem linha de log, sem id de pessoa nem do espaço como dimensão.
2. **Cinco gravações sem chave** (`tools/ai/check-idempotency.mjs`, `PENDING`): leia o código de cada uma e diga, com a linha, se ela grava, chama fora ou só calcula. Gravou ou chamou fora: teste da repetição com a mesma chave (um efeito só, a mesma resposta), com outro corpo (recusa) e sem chave (`400`). Só calcula: o teste prova que nada é gravado, e o contrato leva `x-idempotency-exempt` com o motivo. Naturalmente repetível não basta quando a repetição muda a resposta ou registra de novo.
3. **Painel**: a janela da simulação com os conjuntos (guardar, carregar, atualizar, excluir, sem permissão, vazio, erro, resposta sem campo, vencimento no aviso); o histórico do rascunho (página, comparação, volta com alteração local não gravada, `412`, foco e anúncio); a chave por intenção nas gravações do `process`, inclusive a gravação automática; as medidas de tela e de abandono, com a cota por aba.
4. **e2e** (`apps/frontend/backoffice-e2e`): o `process` simulado conhece as rotas novas e exige a chave; um percurso por conjunto de exemplo e um por volta de revisão. Sem `window` dentro de `page.evaluate`: o `typecheck` reprova.

O que só o levantamento do frontend responde (o ponto único da medida de tela pronta), você deixa escrito no retorno com a proposta, sem teste que presuma um nome.

Seus arquivos: só testes, fakes e fixtures de `backoffice-bff`, `board`, `run`, `task`, `apps/frontend/backoffice` e `backoffice-e2e`. Nada de `src/main` nem de componente. Os `go test` de um serviço e um arquivo do Vitest por vez você pode rodar, pelo `~/.claude/bin/heavy-run`. Retorno: `../retornos/simulacao-qa-3.md`, com a falha esperada e a sabotagem de cada teste.
