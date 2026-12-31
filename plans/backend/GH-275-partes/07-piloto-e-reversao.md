# Operação assistida, parte 7 (#282): piloto e reversão (OA-05)

Issue: [#282](https://github.com/mateusmacedo/process-platform/issues/282) | Mãe: [#275](https://github.com/mateusmacedo/process-platform/issues/275) | Pontos: 5 | Prioridade: P2 | Depende de: partes 2, 5 e 6 | Plano geral: [GH-275-operacao-assistida.md](../GH-275-operacao-assistida.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026)

- A proposta pede o piloto com o fornecedor real em dados de avaliação autorizados, e a comparação com o uso manual em tarefas equivalentes.
- A chave `agent_operators` é da outra proposta. Nesta frente, ausente equivale a desligada, e a entrega isolada prova as duas primeiras linhas da tabela de convivência.
- O CI não tem Floci: o e2e simula os serviços no navegador. A conferência com o fornecedor real acontece no ambiente local, no fim.
- O espaço, o processo e as pessoas do piloto ainda não foram definidos pelo mantenedor.

## Passos

- [ ] 7.1 Receber do mantenedor o espaço, o processo, as pessoas, a autorização de envio de dados e o teto de gasto por espaço. Pronto quando cada item está no relatório.
- [ ] 7.2 Escrever o roteiro do piloto e a tarefa equivalente do uso manual, com as medidas e o critério de parada. Pronto quando o roteiro está em `GH-275-levantamento/` e o mantenedor o aceitou. **Registro (31/12/2026)**: escrito em [`roteiro-do-piloto.md`](../GH-275-levantamento/roteiro-do-piloto.md); falta o aceite do mantenedor.
- [x] 7.3 E2E das duas situações da chave (desligada e ligada) e da reversão com sugestão pendente. Pronto quando o e2e passa. **Registro (31/12/2026)**: chave desligada em `process-description-access`, `process-card-explanation` e `process-task-field-help`; ligada e a reversão com pedido pendente e com sugestão pronta em `process-task-field-help`, verdes no PR #371. Também conferido pela tela.
- [ ] 7.4 Conferência final no Floci, com o código de todas as partes na `main`: o roteiro pela tela, com o fornecedor real do espaço, e os sinais vistos na pilha de observabilidade. Pronto quando cada critério das oito issues tem a prova apontada.
- [ ] 7.5 Piloto com as duas pessoas, as medidas registradas e a revisão dos desenhos aceitos com a intenção errada. Pronto quando o resultado está no relatório, com o custo total.
- [ ] 7.6 Fechamento: prova de cada item na issue mãe, issues e milestone fechadas, datas reais e status update do Project. Pronto quando a milestone 35 fecha.

## Riscos e o que conferir

- **Pessoas**: o piloto depende da agenda de quem participa. O prazo das outras partes não conta essa espera.
- **Parada**: publicação indevida ou exposição de dado interrompe o piloto, e o registro diz o que houve.
- **Custo**: o gasto do piloto entra no teto por espaço, com o total registrado.
