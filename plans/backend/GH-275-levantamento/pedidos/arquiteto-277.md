# Pedido ao arquiteto: desenho dos adaptadores da OpenAI e da Anthropic (#277)

Leia a parte `plans/backend/GH-275-partes/02-adaptadores.md`, a issue #277, o ADR 0065, o `desenho-base-api.md`, as entradas 25 e 78 em diante do `GH-275-relatorio-de-decisoes.md`, a lib `packages/inference` inteira e quem a usa no consumidor da `assistance`.

## Entregar

O desenho em `plans/backend/GH-275-levantamento/desenho-adaptadores.md`, com até 400 linhas:

1. **Biblioteca**: o que o LangChain4j do BOM do repositório (1.19.3) e o mais novo publicado oferecem para a nossa porta, em volta por volta com ferramentas, conferido na documentação e no código-fonte da versão: chamada em fluxo, cancelamento de verdade, prazo por chamada, retentativa desligável, tokens (inclusive cache), motivo de parada, recusa, esquema estrito das ferramentas, `store: false` da OpenAI e a `temperature` recusada pelos modelos atuais da Anthropic. Extensão do Quarkus ou módulos puros, com o efeito no build nativo e no cliente HTTP. Diga o que falta em cada versão e a fonte de cada afirmação.
2. **Mapa da porta** para cada fornecedor: definição de ferramenta, volta, resultado, erro, uso e motivo de parada. O que não cabe na biblioteca vira configuração, subida de versão ou questão ao mantenedor; nenhum adaptador fala direto com a API ou com o SDK.
3. **Suíte de contrato única**, que roda no determinístico e nos dois adaptadores contra um servidor HTTP de teste que o próprio teste abre e fecha: a lista dos casos, inclusive recusa, resposta cortada, saída fora do esquema, limite do fornecedor, queda no meio do fluxo e pedido de parar.
4. **Casos de avaliação** com dados sintéticos: as intenções das partes 3 a 6 e as falhas (instrução embutida, pedido ambíguo, dado inexistente), com a saída esperada, o formato do arquivo e como a rodada paga fica separada dos testes e respeita o teto de US$ 20.
5. **Segurança**: segredo lido do Secrets Manager e nunca em log, saída de rede só para os dois destinos, nada de conteúdo em span, log ou medida, e o que cada fornecedor retém. A regra de treino da Anthropic não foi apurada: apure na fonte oficial.
6. **Observabilidade**: cada sinal, onde nasce e o teste.
7. **Passos por papel** (vermelho, verde, refatoração), com a lista exclusiva de arquivos e a parte que só anda com as chaves, bem separada da que anda sem elas.
8. **Decisões**: opções, escolhida, porquê e fonte. Critério: a mais robusta, segura e completa.

Só leitura no código. Uma rodada de sabotagens troca uma linha por vez no código desta worktree e a restaura: linha estranha isolada se confere com `git show HEAD:<arquivo>`. Sem Gradle, `nx`, container ou chamada paga. O que não conferir, diga "não conferido".
