# Agentes operadores, parte 6 (#291): executor com respostas determinísticas

Issue: [#291](https://github.com/mateusmacedo/process-platform/issues/291) | Mãe: [#285](https://github.com/mateusmacedo/process-platform/issues/285) | Pontos: 13 | Prioridade: P1 | Depende de: partes 4 e 5 | Libera: parte 7 | Plano geral: [GH-285-agentes-operadores.md](../GH-285-agentes-operadores.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026)

- O motor é o Temporal, e quem conduz cada execução é o interpretador do `run-worker`, em Java (`InterpreterWorkflow.java`, ADR 0029). O `activity-worker`, em Go, só executa as atividades do catálogo (HTTP, SOAP e e-mail, ADR 0044). O executor do agente não entra em nenhum dos dois.
- ADR 0027: Java em todo o domínio, e "Go só nos workers de atividades automáticas e nos conectores". O gatilho de revisão dele é "um conector ou worker que só exista no ecossistema Java", que é o caso do LangChain4j. O adendo de 17/12/2026, do webhook de saída em Java, é o modelo.
- O gerador `service-java` tem os tipos `http`, `dynamodb-stream` e `worker`, e os dois últimos pedem um serviço com API (`tools/serverless/src/generators/service-java`). O `service-go` tem o tipo `sqs`.
- As filas de entrada só aceitam mensagens das regras do barramento, pela `aws:SourceArn` (`infra/terraform/modules/sqs-queue/main.tf`), e a role que publica no barramento não restringe a origem (`apps/backend/task/consumer/serverless.yml`). Por isso a resposta do executor precisa de uma fila em que só ele escreve.
- Os clientes de máquina e os escopos ficam em `infra/terraform/envs/local/platform/identity.tf` (hoje: `run`, `task` e `activity-worker`). Cliente novo e rota de leitura com credencial de máquina pedem adendo ao ADR 0033.
- O `task-consumer` já consome uma fila de comandos (`task/inbox-queue`), com DLQ.
- O recibo de um comando vale 30 dias e é gravado na mesma transação da mudança (`CommandRecords`, em `packages/task-persistence`).
- A porta de inferência e os adaptadores ficam numa lib só, em `packages/`, criada na operação assistida (#276 e #277). O executor a usa e não tem porta nem adaptador próprio de fornecedor.

## Passos

- [ ] 6.1 Adendos aos ADRs 0027 e 0033, e a decisão de onde nasce o executor (entrada 12 do relatório). Pronto quando os adendos estão no índice dos ADRs.
- [ ] 6.2 Gerador: o tipo de consumidor de fila no `service-java`, com os moldes e os testes do plugin. Pronto quando o gerador cria um serviço que compila e os testes do `nx-serverless` passam.
- [ ] 6.3 Contratos: o pedido de trabalho e a resposta do executor em `packages/contracts`, com exemplos. Pronto quando o `validate` passa.
- [ ] 6.4 Terraform: a fila do pedido de trabalho, a fila da resposta com a política que só aceita o executor, as DLQs, a tabela do executor, o cliente de máquina e os parâmetros no SSM. Pronto quando o `validate` e os testes dos módulos passam.
- [ ] 6.5 `task`: a rota de leitura dos campos permitidos, só para o cliente de máquina do executor. Pronto quando outro cliente e o token de pessoa são recusados, com teste.
- [ ] 6.6 `agent-worker`: o núcleo sobre a porta e o adaptador determinístico da lib de inferência, com a leitura mínima e o envio da resposta. Pronto quando os testes do núcleo passam sem dependência de fornecedor nem do LangChain4j.
- [ ] 6.7 `task-consumer`: o comando da resposta, com a conferência da origem, da concessão, da geração, da revisão dos dados, do modo, do prazo e da citação literal, e o recibo. Pronto quando cada recusa tem teste e a mensagem repetida devolve o mesmo recibo.
- [ ] 6.8 Os três pedidos da proposta no Floci, com o avanço confirmado pelo `run`. Pronto quando o roteiro passa e a evidência de quem detinha a tarefa está no PR.
- [ ] 6.9 Observabilidade: a linha por concessão, o trace do pedido à decisão e o alerta das filas e das DLQs. Pronto quando cada sinal tem teste e aparece na pilha local.
- [ ] 6.10 Label `area:agent-worker`, documentação, PR em rascunho, esteira verde e merge. Pronto quando a #291 fecha com a prova de cada critério.

## Riscos e o que conferir

- **Política de fila por role no Floci**: a origem autenticada depende de a fila recusar quem não é o executor. Conferir no Floci antes de fechar o desenho.
- **Citação literal**: comparar o texto exato do campo autorizado, na revisão dos dados que o agente usou.
- **Memória e partida**: a função tem 256 MB por padrão. Medir com o Quarkus e, na parte 8, com o LangChain4j.
- **Sem cliente próprio**: nesta parte não há chamada a modelo. Nada aqui antecipa o que o LangChain4j faz.
