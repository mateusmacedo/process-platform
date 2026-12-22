# GH-106: relatório de decisões

Relatório da issue [#106](https://github.com/mateusmacedo/process-platform/issues/106), "Registrar o pós-merge da #100 e o fechamento da #38", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-106-registro-final.md](./GH-106-registro-final.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                                                | Escolha                                                                                                                             |
| ---------------- | ------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir                                            | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto          |
| 22/12/2026 09:13 | Aprovações manuais e espera pela decisão do mantenedor | Nenhuma pergunta nem espera por aprovação até a entrega de todas as issues abertas: seguir sempre o caminho recomendado e registrar |

## Escolhidas pelo caminho recomendado

### Uma issue nova para o registro (22/12/2026, 12:21)

- **Questão**: o `pr-create` recusou ligar o PR de registro à #100, que já estava fechada.
- **Opções**: 1) abrir esta issue para o registro; ganha: o PR nasce de uma issue aberta, como manda a rule `github-tracking`; 2) reabrir a #100; perde: mexe no estado e nas datas de uma issue entregue.
- **Escolhida**: 1.
- **Por quê**: mantém a #100 fechada com as datas da execução e segue a regra do PR com issue aberta.
- **Fonte**: a saída do `pr-create` ("a issue #100 está fechada").

### O pós-merge desta issue (22/12/2026, 12:21)

- **Questão**: o registro do merge de um PR só cabe no PR seguinte, e este é o último da entrega.
- **Opções**: 1) deixar o pós-merge desta issue no próprio PR e no fechamento da issue, que dizem o commit e os checks; ganha: o registro termina aqui, sem pedir outro registro; 2) abrir outra issue de registro; perde: um registro sem fim.
- **Escolhida**: 1.
- **Por quê**: o PR e a issue fechada já guardam o merge, e um registro do registro não traz informação nova.
- **Fonte**: o relatório da GH-84 ("Registro pós-merge em lote") e o da GH-103.

### O registro do pós-merge pela #108 (22/12/2026, 12:38)

- **Questão**: a entrada de 12:21 deixou o pós-merge desta issue no PR e na issue fechada, e o mantenedor pede tudo registrado no repositório na própria entrega.
- **Opções**: 1) registrar este pós-merge pela [#108](https://github.com/mateusmacedo/process-platform/issues/108), e o fim da #108 no comentário de fechamento dela, como a rule `github-tracking` manda ("relate na issue o que foi entregue e a validação que passou"); ganha: tudo registrado, e o registro termina na issue; 2) manter a decisão de 12:21; perde: o plano seguiria "em andamento".
- **Escolhida**: 1, no lugar da decisão de 12:21.
- **Por quê**: o registro no repositório fica completo, e o último passo vai para a issue, onde a rule o põe.
- **Fonte**: a rule `github-tracking` ("Fim do trabalho") e o pedido do mantenedor de 22/12/2026, 09:13.

### Pós-merge (22/12/2026, 12:33)

- O PR #107 entrou na `main` por rebase às 12:33 (`41b839bcf`), com 2 commits. O job `Análise` falhou na primeira vez por um HTTP 502 do SonarCloud ao carregar os perfis de qualidade; repetido só esse job, os 7 checks passaram, e o PR ficou `CLEAN`.
- A #106 fechou com o `Target date` de 22/12/2026. Na `main`, depois do merge: nenhuma issue aberta e nenhum alerta do Dependabot aberto.
- A worktree foi para a lixeira, e a branch local foi apagada.
