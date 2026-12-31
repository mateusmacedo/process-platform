# Pedido P9: ligar os fornecedores no serviço (#277, backend)

Pasta de trabalho: a worktree `GH-276`. Leia inteiros: `regras-comuns.md`, `../desenho-adaptadores.md`, `../retornos/adaptadores-p8-qa.md`, os testes que ele cita e a lib `packages/inference-langchain4j`.

## Arquivos exclusivos

`apps/backend/assistance/consumer/src/main/**` e `apps/backend/assistance/consumer/build.gradle`.

## Entregar

1. O modo por configuração (`deterministic`, o padrão, ou `providers`), com modelos, preços e endereços validados na partida. Sem chave não há chamada: o modo `providers` com segredo ausente responde `MISCONFIGURED`.
2. `SecretsManagerProviderKeys` atrás da porta `ProviderKey`, sem `synchronized`, com prazo de guarda, leitura única e `invalidate`.
3. `CircuitBreakingTurnInference`, um por fornecedor, com a SmallRye Fault Tolerance (extensão do BOM do Quarkus).
4. A ordem dos decoradores: prazo por fora, depois a observação, o disjuntor e o adaptador. O prazo continua cobrindo todos (`withDeadline`).
5. As medidas, linhas e atributos da seção 6 do desenho.
6. `quarkus.log.category."dev.langchain4j".level=OFF`.

## Regras

- Não mude teste. Teste que pareça errado vai ao retorno, com o motivo.
- Não rode Gradle, `nx` nem `javac`: quem orquestra roda. Os locks e os checksums são de quem orquestra.
- Nada de chave, conteúdo do pedido ou da resposta em log, medida, trace, exceção ou `toString`.
- Retorno em `../retornos/adaptadores-p9-backend.md`, com as decisões, gravado antes de encerrar.

## Definido depois do P8 (vale sobre o retorno dele e sobre o pedido P8)

- O disjuntor conta como falha: `UNAVAILABLE`, `LIMITED` (desenho A8), volta que termina sem `TurnEnded`, volta que falha e volta cancelada pelo prazo. Não conta: o que o fornecedor respondeu (`COMPLETED`, `REFUSED`, `TRUNCATED`, `OUT_OF_SHAPE`), `MISCONFIGURED` e o cancelamento de quem pediu.
- O prazo cancela a origem, e o disjuntor fica por dentro dele: distinga os dois cancelamentos pelo tempo decorrido em relação a `request.timeout()` (a partir de 90% conta como prazo), com relógio monotônico.
- `ProviderTurns` da volta sem fim leva `Status` `UNFINISHED`.
- Se o disjuntor da SmallRye não aceitar contar um fluxo dessa forma pela API pública, use a guarda programática dela só para decidir abrir, meio abrir e fechar, e diga no retorno como ficou. Não escreva um disjuntor próprio.
- Também são seus: `apps/backend/assistance/consumer/src/main/resources/application.properties` e `packages/contracts/telemetry/span-attributes.json`. O Collector, o `serverless.yml`, o painel e os alertas são do devops.
- Variáveis (o devops põe as mesmas no `serverless.yml`): `ASSISTANCE_OPENAI_KEY_SECRET_ARN` e `ASSISTANCE_ANTHROPIC_KEY_SECRET_ARN`, lidas por `processplatform.assistance.openai.key-secret-arn` e `...anthropic.key-secret-arn` no `application.properties`. O modo, os modelos e os preços usam o nome de ambiente que o MicroProfile Config deriva da propriedade (`PROCESSPLATFORM_ASSISTANCE_INFERENCE`, `PROCESSPLATFORM_ASSISTANCE_OPENAI_MODEL`, `PROCESSPLATFORM_ASSISTANCE_OPENAI_PRICE_CACHE_WRITE` e os demais).
