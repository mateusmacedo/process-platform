# Pedido ao backend: fecho do 1.6 e passo 1.7 (BFF)

Leia antes: `regras-comuns.md` desta pasta (se houver), `01-base.md` das partes (1.6, 1.7 e 1.9), os retornos `backend-276-api-2.md` e `devops-276-api.md`, a entrada 97 do relatório, a rule `services-bff` de `apps/backend` e o guia de observabilidade de recurso novo.

## A. Fecho do 1.6 (`apps/backend/assistance`, `packages/assistance-persistence`)

1. No consumidor (`AccessMemberPermissions`, perto da linha 62): quando o `access` não responde, a medida `AccessUnavailable` e a linha no padrão `Access unavailable service=…` que os outros serviços escrevem (procure o vizinho mais parecido e siga igual). O alerta que já existe depende desse texto.
2. O gasto acumulado do mês vira medida, para o alerta "perto do teto" avisar **antes** da recusa. Escolha onde ela é emitida e diga por quê; o devops troca o alerta depois, com o nome e as dimensões que você deixar no retorno.
3. Duas gravações simultâneas da configuração com a mesma chave: a que perde relê o recibo e responde o mesmo resultado, em vez de `409`/`412`. Siga o `KeyedCommand` do `access`.
4. `README.md` do `assistance` e do consumidor, no molde dos vizinhos, e a linha do runbook novo no `docs/README.md`.

## B. BFF (`apps/backend/backoffice-bff`)

1. Rotas da operação assistida num arquivo próprio, no molde de `process_routes.go`: sugestões (criar, ler, listar, cancelar, mudanças) e configuração do espaço (ler e trocar), pelo contrato em `apps/backend/assistance/openapi/openapi.yaml`.
2. Cliente do serviço, com a URL base pelo SSM canônico, como os outros serviços; prazo por chamada igual ao dos vizinhos (a medição na partida a frio é na conferência do Floci, no fim).
3. O BFF só traduz e repassa: `Idempotency-Key`, `If-Match` e `ETag` passam; nenhum campo do pedido ou da sugestão vai para o log.
4. Com a base do serviço ausente, as rotas respondem indisponível, sem derrubar o BFF, se é isso que os vizinhos fazem; confira e siga.
5. A conferência das rotas contra o OpenAPI, como já se faz com os outros serviços, e os testes em Go, primeiro vermelhos.

O devops grava `assistance/api/base-url` em `envs/local/backoffice/main.tf`: diga no retorno o nome exato do parâmetro e da variável.

Você roda `gofmt`, `go vet` e `go test` do BFF pelo `heavy-run` (copie `packages/contracts/telemetry/span-attributes.json` para `packages/go-tracing/` se faltar: é o arquivo que o alvo `sync-go` gera, ignorado pelo git). Java, não. Retorno: `../retornos/backend-276-bff.md`.
