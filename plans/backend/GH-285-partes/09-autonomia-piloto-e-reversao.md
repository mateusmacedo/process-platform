# Agentes operadores, parte 9 (#294): autonomia delimitada, piloto e reversão

Issue: [#294](https://github.com/mateusmacedo/process-platform/issues/294) | Mãe: [#285](https://github.com/mateusmacedo/process-platform/issues/285) | Pontos: 8 | Prioridade: P2 | Depende de: parte 8 | Plano geral: [GH-285-agentes-operadores.md](../GH-285-agentes-operadores.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026)

- A proposta só libera a autonomia depois de a equipe responsável definir a tolerância de qualidade com a amostra, e pede a aprovação humana antes de qualquer compromisso externo.
- A decisão de uma tarefa pode disparar webhook de quem a assina e, na tarefa delegada a um cartão filho, automações do quadro (parte 5). É isso que a conferência antes de habilitar a etapa olha.
- A chave `assisted_operations` é da operação assistida (#275). Nesta frente, ausente equivale a desligada, e a entrega isolada prova as linhas da tabela de convivência com a assistência desligada.
- O CI não tem Floci: o e2e simula os serviços no navegador. A conferência com o fornecedor real acontece no ambiente local, no fim.
- O espaço, a supervisora, as pessoas do piloto e a tolerância de erro ainda não foram definidos pelo mantenedor.

## Passos

- [ ] 9.1 Receber do mantenedor o aceite da avaliação, a tolerância de erro, a autorização de envio da justificativa e o espaço, a supervisora e as pessoas do piloto. Pronto quando cada item está no relatório.
- [ ] 9.2 Autonomia delimitada: a conclusão pelo agente só no espaço que a ligou e na versão cuja política a permite. Pronto quando cada recusa tem teste.
- [ ] 9.3 A conferência dos vínculos de quadro, das automações e dos webhooks da etapa, como lista de verificação do piloto. Pronto quando a lista está em `GH-285-levantamento/` e foi cumprida.
- [ ] 9.4 Reversão: desligar a chave com trabalho em curso, com a volta de cada tarefa confirmada. Pronto quando o teste prova que o prazo, as decisões aceitas e o histórico seguem iguais.
- [ ] 9.5 E2E das linhas de convivência com a assistência desligada e, com a operação assistida na `main`, das linhas com ela ligada. Pronto quando o e2e passa.
- [ ] 9.6 Conferência final no Floci, com o código de todas as partes na `main`, e o piloto com as pessoas, as medidas e a comparação com os casos manuais. Pronto quando o resultado está no relatório, com o custo total.
- [ ] 9.7 Fechamento: prova de cada item na issue mãe, issues e milestone fechadas, datas reais e status update do Project. Pronto quando a milestone 36 fecha.

## Riscos e o que conferir

- **Aceite antes da autonomia**: sem o aceite da avaliação, esta parte não começa.
- **Convivência**: as linhas com a assistência ligada dependem de a operação assistida estar na `main`. Se ela atrasar, essas linhas ficam abertas, e a issue não fecha.
- **Parada**: decisão duplicada, acesso indevido ou perda de autoria interrompem o piloto, e o registro diz o que houve.
- **Pessoas**: o piloto depende da agenda de quem participa.
