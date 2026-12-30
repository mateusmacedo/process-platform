# Pedido P0a: contrato e assinaturas de "Descrever processo" (#278, backend)

Leia inteiros: `regras-comuns.md`, `../desenho-descrever-processo.md` (seções 2, 5, 6 e 8), o plano `../../GH-275-partes/03-descrever-processo.md`, as rules de `apps/backend/.agents/rules` e o `AGENTS.md` do `assistance`.

## Entregar

Só o que o qa precisa para escrever testes que compilam e falham pelo motivo certo:

1. `apps/backend/assistance/openapi/**`: `document` no pedido, `setDefaultBranch`, `merge`, a rota `resolution` com `Idempotency-Key`, `204`, `403`, `404` e `409`. Siga a forma das rotas vizinhas.
2. `apps/backend/assistance/{core,consumer,src}/src/main/**` e `packages/assistance-persistence/src/main/**`: tipos, portas, construtores e assinaturas. Onde faltar comportamento, `throw new UnsupportedOperationException("#278")`, e só em método novo. O que já existe continua funcionando igual, e os testes atuais seguem verdes.
3. No retorno, a lista exata do que o qa e o frontend usam: classe, método, assinatura, formato JSON com exemplo de cada operação e de cada erro.

## Regras

- Arquivos só os citados acima. Outro agente não edita estes.
- Nada de Gradle, `nx`, `javac`, JUnit, commit, `git add` ou subagente. Compilação e testes são de quem orquestra.
- Comentário só acima da declaração. Mensagem ao usuário em PT-BR; código em inglês.
- Decisão que o desenho não cobre: a mais robusta, com as opções no retorno.
- Retorno em `../retornos/descrever-p0a-backend.md`, gravado antes de encerrar.
