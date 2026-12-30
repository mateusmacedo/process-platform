# Pedido ao backend: pacote 1, passo 1.6 (limpeza do trace na origem, #334)

Objetivo: nenhum span sair de um serviço com endereço, query, identificador ou texto livre, com a lista de atributos permitidos num arquivo só.

Valem as `regras-comuns.md`. Leia a seção 4 do `../desenho-pacote-1.md` inteira, a issue #334, o ADR 0052 e as entradas do `../../GH-313-relatorio-de-decisoes.md` sobre a lib Go e o `rpc.method` (26ª chave).

## Fazer

1. A fonte única em `packages/contracts/telemetry/span-attributes.json` e os casos de `packages/contracts/conformance/span-cleaning-cases.json`, que Java e Go leem.
2. A limpeza em `packages/tracing`, antes dos dois exportadores, com as regras da seção 4.2: atributos de span, evento, link, recurso e escopo, status, `tracestate`, nome do span e exceção.
3. A lib `packages/go-tracing`, com a mesma limpeza e a carga da lista, e o uso dela no `backoffice-bff` e no `activity-worker`, tirando o que ficou duplicado neles.

A lista exclusiva está nas linhas 1.6 da seção 7. `go.mod`, `project.json`, Dockerfile, coletor e esteira são do devops, e os testes, do qa. Se a lib Go ainda não tiver `go.mod`, pare nesse item e avise.

## Cuidados

- Falha da limpeza não derruba o pedido nem deixa sair o span sem limpeza. O desenho não diz o que fazer com esse span: proponha no retorno e siga a opção mais simples que cumpra as duas condições.
- Nenhuma segunda lista de chaves em código, nem em teste.
- Biblioteca nova não entra: use o SDK do OpenTelemetry que cada linguagem já tem, conferindo a API na versão instalada.

## Conferência e retorno

`go vet` e `go test` das pastas Go tocadas, pelo `heavy-run`. O Gradle é de quem orquestra. Retorno em `../retornos/backend-1-6.md`.

## Onde está a lista (do devops)

- A fonte é `packages/contracts/telemetry/span-attributes.json`.
- Java: o `processResources` da lib `tracing` a copia para o recurso `dev/processplatform/tracing/span-attributes.json`.
- Go: `//go:embed span-attributes.json` na raiz de `packages/go-tracing`, cópia ignorada pelo git e feita pelo `contracts:sync-go`.
