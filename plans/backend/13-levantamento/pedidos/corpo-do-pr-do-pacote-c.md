## Resumo

Terceira parte da entrega 13: os eventos no meio do fluxo e no Fim do processo.

- **Marco no meio do fluxo (#208)**: o bloco "Lançar evento" sem gatilho é um marco. Ele publica sem aviso, move o cartão pelo "Marco do quadro" e segue no mesmo passo. A espera sem evento nenhum é recusada, porque esperaria para sempre.
- **Mensagem e sinal no meio do fluxo (#209 e #210)**: a captura e o lançamento dentro de uma volta recebem e enviam uma vez por passagem. A espera com prazo aparece com a marca de notação adaptada, porque o prazo é da plataforma.
- **Tempo no meio do fluxo (#211)**: o temporizador e a espera aceitam a mesma definição de tempo da borda (data, duração ou repetição, em ISO 8601 ou por expressão), calculada uma vez, quando o caminho chega. A repetição vence na próxima ocorrência. O tempo que não se calcula deixa a etapa para uma pessoa, com o motivo na trilha. O formato antigo continua lido e executado.
- **Fim com término (#216)**: o Fim que encerra o nível em que está. Na raiz, a execução termina com o desfecho dele; dentro de um subprocesso, o nível de fora segue. Saem na hora as etapas, os itens do "para cada", os subprocessos, os caminhos a caminho e as execuções filhas. O término da execução inteira retira também a tarefa avulsa aberta, que pertence à execução. Nada é compensado, e nenhuma borda captura o término.
- **Resultados do Fim (#217 e #218)**: mensagem com dados, erro, escalação e sinal, a qualquer nível, provados do desenho à execução.
- **Conclusão da execução (#215, #220 e #221)**: a execução acaba quando não resta caminho, com o desfecho do último Fim alcançado, na raiz e em cada nível.
- **Compatibilidade**: catálogo de nós na versão 12 e semântica 6. A versão publicada antes mantém o comportamento e o hash, e a execução aberta continua no caminho em que começou. A causa do encerramento por término continua `completed`, com o membro opcional `termination`.
- **Telas**: as três formas de tempo no temporizador e na espera; o "Lançar evento" que se apresenta como marco; o bloco pronto "Fim com término"; na execução, o vencimento e o motivo de cada espera, o que o término cancelou e o desfecho; na simulação, os mesmos caminhos.
- **Observabilidade**: a medida `ScopeTerminated` (por nível: raiz ou subprocesso), com o gráfico "Términos por nível" no painel "Execução"; `TimerFireDelay` com o tempo do meio do fluxo; as linhas do worker para o término, o tempo não calculado e a atividade cancelada cujo efeito pode ter ocorrido. Nenhum valor de mensagem ou de expressão vai para log ou medida.
- **Documentação**: ADR 0062 novo; adendos nos ADRs 0039, 0040, 0044 e 0060; guia da observabilidade; lista de requisitos das partes 1, 2, 4 e 5 com a prova de cada item; plano e relatório de decisões.

## Ordem de implantação

Quem lê entra antes de quem escreve: `task-consumer` e `task`; `run-consumer` e `run`; `run-worker`, com `promote`; `process`; e, por último, o painel. O `run-consumer` antigo recusa de vez o aviso com o motivo `terminated`, e o `run` antigo não lê a execução encerrada por término.

Para voltar atrás, a ordem é a inversa. Não há migração de dado, e a versão do processo que usa o recurso novo só existe depois de o `process` novo publicar.

## Plano de teste

- [x] `packages/process-graph`, `packages/process-document`, `process-core` e `process`: testes do núcleo e da API
- [x] `run`, `run-core`, `run-persistence`, `run-worker`, `run-consumer`, `task`, `task-core`, `task-consumer`, `outbox` e `contracts`, com quatro históricos novos na conferência de repetição e a equivalência entre a simulação e a execução
- [x] Painel: testes de `processos`, `shared/process` e `shared/api`; tipos do painel e do e2e
- [x] `terraform test` do módulo da pilha de observabilidade
- [x] Specs novos do e2e escritos; rodam na esteira
- [ ] Esteira do GitHub e análise do Sonar no último commit
- [ ] Conferência no ambiente local (Floci), uma vez, no fim da entrega

Closes #208
Closes #209
Closes #210
Closes #211
Closes #215
Closes #216
Closes #217
Closes #218
Closes #221
