# Pedido P5: assinaturas dos adaptadores da OpenAI e da Anthropic (#277, backend)

Leia inteiros: `regras-comuns.md`, `../desenho-adaptadores.md` (seções 1 a 3, 5, 6 e 7.1), `../retornos/porta-277-backend.md`, o código de `packages/inference/src/{main,testFixtures}` e as rules de `apps/backend/.agents/rules`.

## Entregar

- `packages/inference-langchain4j/src/main/**`: as classes da seção 2.5, com construtores, portas, tipos e assinaturas. Corpo de método que fala com o fornecedor: `throw new UnsupportedOperationException("#277")`. O que é puro e sem dúvida (configuração validada, tabela de preços, tipos) já pode vir pronto.
- O `Greeter` do gerador e o teste dele saem com `trash`.
- Confira **cada classe e método** do LangChain4j 1.26.0 que o desenho cita, no jar do cache do Gradle (`find ~/.gradle/caches -name 'langchain4j-*-1.26.0*.jar'`, com `javap -cp <jar> <classe>` ou `unzip -l`). O que não existir ou for diferente vai no retorno, com a saída que alternativa daria.
- O projeto já resolve `jackson-databind` 2.21.8 (o BOM do Quarkus manda), e a biblioteca pede 2.23.1. Procure na API usada pelos dois módulos o que só existe depois da 2.21 e diga o que achou.

## Regras

- Só `packages/inference-langchain4j/src/**` e o `README.md` dele.
- Nenhuma chave, nem fictícia com cara de real. Chamada a fornecedor de verdade é proibida.
- Nada de Gradle, `nx`, `javac`, JUnit, commit, `git add` ou subagente. Comentário só acima da declaração.
- Retorno em `../retornos/adaptadores-p5-backend.md` (classes, assinaturas, exemplos para o qa, divergências e decisões com opções), gravado antes de encerrar.
