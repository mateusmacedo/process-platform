# Pedido: o que faltou na observabilidade da base da IA

Leia antes: `regras-comuns.md`, o retorno `observabilidade-276.md` inteiro e a entrada 102 do relatório.

1. **A etapa em que a sugestão parou** na linha `Suggestion answered`: o núcleo leva a `SuggestionStage` (e a ferramenta, quando estava consultando) ao relatório que o consumidor escreve, em todo desfecho, inclusive falha, cancelamento e perda do lugar. Prefira o que o laço já sabe em memória a uma leitura nova na tabela; se só a tabela souber, diga o custo.
2. **`Spend not measured`** ganha teste.
3. **Mensagens à espera**: gráfico com as mensagens visíveis e a idade da mais antiga nas duas filas do consumidor, e um alerta de fila parada, pelas medidas do CloudWatch da própria fila, como as regras das filas de falha já fazem no módulo. Confira no código e na documentação o que o Floci publica; se ele não publicar a idade, use só as visíveis e diga. O alerta espera tempo bastante para não tocar com uma geração longa em andamento, e a descrição diz o que fazer.
4. **`AGENTS.md`** da raiz (tabela "Instruções de IA", sem passar de 200 linhas) e de `apps/backend`: o `assistance` entra onde os outros serviços estão. Rode `node tools/ai/check-instructions.mjs`.

Fluxo vermelho, verde, refatoração; cada `@Test` afirma no próprio corpo; diga a sabotagem de cada teste. Terraform com `TF_DATA_DIR` fora do repositório; o Gradle é de quem orquestra. Retorno: `../retornos/observabilidade-276-2.md`.
