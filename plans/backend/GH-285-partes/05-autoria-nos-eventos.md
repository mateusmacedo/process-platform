# Agentes operadores, parte 5 (#290): autoria nos eventos e no histórico

Issue: [#290](https://github.com/mateusmacedo/process-platform/issues/290) | Mãe: [#285](https://github.com/mateusmacedo/process-platform/issues/285) | Pontos: 13 | Prioridade: P1 | Depende de: parte 3 | Libera: parte 6 | Plano geral: [GH-285-agentes-operadores.md](../GH-285-agentes-operadores.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026)

- O envelope de todo evento tem `actor` como texto obrigatório (ADR 0032). No esquema da decisão, a descrição dele é "o ID interno da pessoa no access" (`packages/contracts/schemas/task.decided.v1.json`).
- O `run` transforma em pessoa qualquer `actor` diferente de `system` (`InboxMessage.actorOf`, em `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/`), e a decisão leva esse autor ao workflow (`TaskDecidedRoute`).
- A decisão da tarefa tem regra no barramento para três filas: `run`, `board` e `integration` (`infra/terraform/envs/local/data/main.tf`).
- No `board`, a decisão é gatilho de automação (`AutomationTrigger.KNOWN_EVENTS`) só para a tarefa delegada a um cartão filho, que ele acha pela delegação (`RunAutomations.delegatedCard`), e fecha o elo do filho (`FinishDelegatedCard`).
- No `integration`, a decisão é evento assinável de webhook (`WebhookEventName.java`), e o corpo do webhook não leva o autor (`integration.webhook-event.v1`).
- Não existe esquema na versão 2 em `packages/contracts/schemas`. Versão incompatível é arquivo novo, e as duas convivem enquanto houver produtor ou consumidor da antiga (ADR 0031).
- No código lido, as expressões do processo enxergam quem iniciou a execução (`iniciadaPor`), e não quem decidiu uma etapa. A conferir antes de mudar o autor.

## Passos

- [ ] 5.1 Levantar todo leitor do `actor` em `task`, `run`, `board`, `integration` e no painel, e todo lugar que supõe pessoa. Pronto quando a lista está em `GH-285-levantamento/`.
- [ ] 5.2 Contratos: a versão 2 da decisão, com o tipo e o identificador de quem decidiu, a concessão e a versão do perfil, e o evento assinável da decisão de agente. Pronto quando o `validate` do `contracts` passa com exemplos válidos e inválidos.
- [ ] 5.3 Leitores: `run`, `board` e `integration` leem as duas versões, e o autor passa a ter três tipos nos três serviços. Pronto quando nenhum deles lê o agente como pessoa, com teste, e as mensagens antigas dão o mesmo efeito.
- [ ] 5.4 Infraestrutura: as regras do barramento da versão 2 e do evento novo, com as filas de destino. Pronto quando o `validate` e os testes do Terraform passam.
- [ ] 5.5 Painel: o agente com o indicador "IA" nos históricos da tarefa, do cartão e da execução. Pronto quando os testes de unidade e o e2e passam.
- [ ] 5.6 Produtor: o `task` passa a emitir a versão 2 só para decisão de agente, com um fato só por decisão. Pronto quando o teste prova que a decisão de pessoa segue na versão 1.
- [ ] 5.7 Observabilidade: o tipo de autor nas medidas de mensagens e o elo do trace. Pronto quando cada sinal tem teste.
- [ ] 5.8 Checagens locais, PR em rascunho, esteira verde e merge, com os leitores na `main` antes do produtor. Pronto quando a #290 fecha com a prova de cada critério.

## Riscos e o que conferir

- **Ordem**: produtor antes do leitor quebra o consumidor. Os leitores vão num PR, e o produtor, em outro, depois.
- **Um fato por decisão**: a decisão do agente não pode sair nas duas versões.
- **Webhook**: quem assina a decisão hoje não espera a de um agente. O evento novo é assinado à parte.
