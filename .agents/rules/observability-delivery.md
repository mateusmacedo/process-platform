# Recurso novo nasce com a observabilidade dele

Definição do mantenedor (24/12/2026): a observabilidade faz parte do planejamento de todo recurso novo. Nas palavras dele: "o projeto conta com uma solida base já implementada que já pega alguma coisa, porem com os novos recursos isso devia ter sido considerado".

Esta rule não tem `paths:`: vale em toda sessão e para qualquer tarefa, em qualquer escopo do repositório.

## A regra

- **OBRIGATÓRIO**: todo recurso novo ou alterado (rota, comando, fato, evento, mensagem, workflow, atividade, sinal, efeito do worker, tela, recurso de infraestrutura) é planejado e entregue **com a observabilidade dele, na mesma entrega**: o que a base já registra sozinha é conferido, e o que ela não registra é escrito, com teste, junto do código.
- **OBRIGATÓRIO**: quem opera a plataforma consegue ver, pelos logs, pelas medidas e pelos traces, que o recurso novo funcionou, que foi recusado e que falhou, sem abrir o código.
- [O QUE FAZER]: usar a base que o repositório já tem ([ADR 0051](../../docs/adr/0051-pilha-local-de-observabilidade.md), [0052](../../docs/adr/0052-traces-http-com-opentelemetry-nos-servicos.md), [0055](../../docs/adr/0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md) e [0056](../../docs/adr/0056-traces-no-temporal.md)) e seguir o [guia da observabilidade de recurso novo](../../docs/guides/observabilidade-de-recurso-novo.md), que diz, por tipo de mudança, o que vem sozinho e o que tem de ser escrito, com o exemplo a copiar.
- [PROIBIÇÃO]: planejar, abrir a issue ou dar por concluído um recurso sem dizer o que ele registra; deixar a observabilidade para depois, para outra fatia ou para outra entrega; descartar em silêncio o que o código recusa, ignora ou repete.
- **MOTIVO**: em 24/12/2026, na entrega 13, os desenhos de seis partes e os dois primeiros pacotes de código foram feitos sem nenhuma seção, critério de aceite ou conferência de observabilidade, embora a base existisse. O mantenedor precisou apontar a falha de planejamento.

Biblioteca ou ferramenta nova de observabilidade não entra por esta rule: é apresentada ao mantenedor antes, como manda a rule `process-enforcement`.

## Como aplicar

1. **Plano e desenho**: toda proposta de recurso tem a parte de observabilidade, por camada: o que a base registra sozinha (com a fonte) e o que o recurso escreve (log, medida, trace, painel ou alerta). Plano sem ela está incompleto e não vai para aprovação.
2. **Issue**: os critérios de aceite dizem o que o recurso registra e como isso é provado.
3. **Construção**: o sinal nasce junto do código, no padrão do vizinho do mesmo tipo (mesmos nomes, mesmas dimensões, mesmo nível de log), com o teste que o vizinho tem. As decisões do código (retentativa, alternativa, etapa ignorada, recusa) ficam visíveis em log, medida ou trace.
4. **Conclusão**: a conferência final da entrega no ambiente local (rule `local-ci-first`) inclui ver os sinais novos na pilha de observabilidade, e o relato diz onde cada um aparece.
5. **Recurso que já existe sem observabilidade**: avise e trate como pendência obrigatória, e não como melhoria opcional.

## Onde cada parte mora

- O que vale para todo log (uma vez, onde o erro é tratado, sem dado sensível): rule `error-handling`.
- Como subir e consultar a pilha local: [guia da observabilidade local](../../docs/guides/observabilidade-local.md).
- O que cada tipo de mudança pede: [guia da observabilidade de recurso novo](../../docs/guides/observabilidade-de-recurso-novo.md).
