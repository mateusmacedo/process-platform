# Pedido P1: testes do serviço de "Descrever processo" (#278, qa)

Leia inteiros: `regras-comuns.md`, `../desenho-descrever-processo.md` (seções 2, 5, 6 e 7), `../retornos/descrever-p0a-backend.md` e os testes vizinhos do `assistance`.

## Entregar (vermelho primeiro)

- `apps/backend/assistance/{core,consumer,src}/src/test/**`, `apps/backend/assistance/core/src/testFixtures/**`, `packages/assistance-persistence/src/test/**`: os casos da tabela 7.2 que são do serviço e o caso D-01 com as quatro rodadas, inclusive o roteiro em JSON.
- `apps/backend/backoffice-bff/cmd/backoffice-bff/assistance_routes_test.go`: a rota `resolution`.
- Para cada teste: a sabotagem de uma linha que o derruba (arquivo, antes, depois), em tabela.

## Regras

- Um comportamento por teste, nome em inglês, sem `sleep`. Escritas simultâneas do mesmo desfecho têm teste.
- Teste que procura o texto da pessoa e o nome do responsável em log, medida e trace, e falha se achar.
- Nada de Gradle, `nx`, `javac`, JUnit, commit, `git add` ou subagente. O `go test ./cmd/backoffice-bff/` pode rodar, pelo `heavy-run`, uma chamada por vez.
- Não toque em `src/main`. Defeito de produção vai no retorno.
- Retorno em `../retornos/descrever-p1-qa.md`, gravado antes de encerrar.
