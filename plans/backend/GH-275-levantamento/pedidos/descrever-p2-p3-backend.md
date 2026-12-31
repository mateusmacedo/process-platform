# Pedido P2 e P3: serviço e BFF de "Descrever processo" (#278, backend)

Leia inteiros: `regras-comuns.md`, `../desenho-descrever-processo.md`, `../retornos/descrever-p0a-backend.md`, `../retornos/descrever-p1-qa.md`, e as rules de `apps/backend/.agents/rules`.

## Entregar (fazer os testes do qa passarem)

- P2: `apps/backend/assistance/**/src/main/**`, `packages/assistance-persistence/src/main/**`, `packages/inference/src/main/**` só se o desenho pedir, `apps/backend/assistance/{openapi/**,README.md}`. Nenhum `#278` pode sobrar.
- P3: `apps/backend/backoffice-bff/cmd/backoffice-bff/assistance_routes.go`, a rota `resolution`.
- Observabilidade da seção 6: linha `suggestion_resolved`, medida `SuggestionResolutions` e atributos de trace. Nada do texto da pessoa nem do nome do responsável em log, medida ou trace.
- O desfecho é uma escrita condicional única: duas gravações simultâneas não passam juntas.
- Confira que o `requestHash` de um pedido sem `document` é o de antes, com o `ObjectMapper` injetado, e diga como conferiu.

## Regras

- Não mude teste. Teste que lhe pareça errado vai no retorno, com o motivo.
- Nada de Gradle, `nx`, `javac`, JUnit, commit, `git add` ou subagente. O `go test ./cmd/backoffice-bff/` pode rodar pelo `heavy-run`, uma chamada por vez.
- Retorno em `../retornos/descrever-p2-backend.md`, gravado antes de encerrar.
- Cumpra também a seção "Contratos que os testes fixam para o P2" do retorno do qa. Escreva os roteiros do `TestConversations` a partir do `D-01.json`, sem mudar o que ele espera.
