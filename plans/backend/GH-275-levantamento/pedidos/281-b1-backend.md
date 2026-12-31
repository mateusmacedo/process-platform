# B1 e B1b (#281, backend): "Explicar caminho"

Leia `../desenho-ajuda-e-piloto.md` inteiro (a parte 6 manda), `regras-comuns.md`, a entrada 125 do relatório `../../GH-275-relatorio-de-decisoes.md` (decisões M1 e seguintes da parte 6) e, no `apps/backend`, as rules `services-java` e `services-errors`. A worktree é a GH-279.

Leia também `../retornos/backend-281b1a.md` e `../retornos/qa-281q1.md`.

**Arquivos**: os de B1a, `apps/backend/assistance/src/main/**` (recurso, clientes do `board`, do `run`, do `task` e da versão, montagem) e `apps/backend/backoffice-bff/cmd/backoffice-bff/assistance_routes.go` (com o OpenAPI e o README do BFF, se a rota aparece neles). Nada de teste nem de `serverless.yml`.

**Fazer**: deixar verdes os testes da Q1. Leituras independentes em paralelo, com prazo; o token da pessoa em cada chamada, sem credencial própria; falta de permissão e recurso de outro espaço não revelam que existe; o que não se demonstra é dito, nunca deduzido. Observabilidade da seção correspondente do desenho, sem conteúdo.

`go test` e `go vet` do BFF pelo `heavy-run`; Java, não.

**Retorno**: `../retornos/backend-281b1.md`.

**Acréscimo (entradas 129 e 130)**: `proposeAdjustment` só sai para quem tem `processes:update`: o `ExplainPath` filtra a ação (o teste está no `ExplainPathTest`). Use em `ContractFields`/OpenAPI só o que a rota exige; o `qa` da #280 escreve testes no mesmo serviço ao mesmo tempo, e você não toca em nenhum. O OpenAPI do `assistance` é regravado por quem orquestra.
