# ADR 0024: Consulta entre serviços e operações por mensagem

- **Status**: Aceito
- **Data**: 2026-12-01

## Contexto

O [ADR 0009](./0009-camadas-e-ordem-de-implantacao.md) fixou que serviços não dependem de serviços: o que é compartilhado mora em L2, e a conversa entre serviços é por evento nesse recurso. A única exceção era o BFF, que chama as APIs de domínio do frontend que serve ([ADR 0021](./0021-identidade-com-cognito-e-servico-access.md)).

A regra juntava duas coisas diferentes: **ler** um dado que outro serviço mantém e **mudar o estado** de outro serviço. Para ler, ela obrigava cada serviço a manter uma cópia local do que precisa do outro, alimentada por eventos. O backend de quadros e processos precisa saber, a cada comando, quem é a pessoa e quais permissões ela tem no workspace, e essa fonte é o serviço `access`. Manter essa cópia custa um consumidor de eventos, uma tabela, a reconciliação de lacunas e a convivência com dado defasado, só para ler o que o `access` já responde.

## Decisão

Um serviço **pode consultar** outro serviço. Toda **operação** que muda o estado de outro serviço passa **só por mensagem**.

- **Consulta** é uma chamada síncrona de leitura à API de domínio do outro serviço: não grava, não dispara efeito e pode ser repetida sem mudar nada. O endereço vem do SSM canônico, publicado por quem é consultado, como o BFF já faz.
- **Operação** é qualquer pedido que muda estado em outro serviço. Ela vai como comando para a fila do destinatário ou como evento no barramento, gravada na mesma transação da mudança local (outbox). Nenhum serviço chama `POST`, `PUT`, `PATCH` ou `DELETE` de outro. A única exceção é o `POST` da conferência de campo do `activity-worker`, que é uma consulta: não grava nem dispara efeito, e usa o corpo só para o valor não ir na URL ([ADR 0054](./0054-conferencia-de-campo-por-api-externa.md)).
- Toda consulta tem **prazo explícito** e trata a indisponibilidade do outro lado: falha controlada com erro claro, ou resposta degradada quando o caso de uso permite. Retentativa só para erro transitório, com limite (rule `error-handling` e `senior-engineering`).
- Consulta entra no núcleo como **porta**, na língua do domínio de quem consulta; o cliente HTTP mora no adaptador.
- As consultas **não formam ciclo**: se A consulta B, B não consulta A, nem por intermédio de outro serviço. Quem consulta é implantado depois de quem é consultado, como já acontece com o BFF.
- Continua proibido **importar código** de outro serviço. O que dois serviços compartilham como código vira lib em `packages/`; como recurso, vira Terraform em L2 ([ADR 0004](./0004-serverless-e-terraform.md)).
- A **identidade** com que a consulta é feita (o token da pessoa que originou o pedido ou uma credencial do próprio serviço, para o que roda sem pessoa) é decidida na fundação do backend de quadros e processos, num ADR próprio.

Alternativas que ficaram de fora:

- Manter a regra do ADR 0009 e exigir cópia local por eventos para toda leitura: custo de consumidor, tabela e reconciliação para cada dado lido, e dado defasado em decisões de permissão.
- Liberar também as operações síncronas entre serviços: acopla a disponibilidade de um serviço à do outro em toda escrita e perde a garantia da outbox de que a mudança e o pedido ao outro lado saem juntos.

## Consequências

- **Ganhos**: o serviço lê o dado na fonte, sem cópia nem defasagem; decisões de permissão usam o estado atual; menos infraestrutura por integração.
- **Custos e riscos**: quem consulta passa a depender, em tempo de execução, da disponibilidade de quem é consultado, e a latência dele soma à sua. A ordem de implantação ganha uma aresta por consulta. Um ciclo de consultas é um erro de desenho que só o review pega até haver uma checagem automática.
- **Gatilho de revisão**: uma consulta que precise de volume ou latência que o serviço consultado não sustenta (aí volta a cópia local por eventos, só para aquele dado), ou o primeiro ciclo de consultas que apareça.

Substitui em parte o [ADR 0009](./0009-camadas-e-ordem-de-implantacao.md): o item "Serviços não dependem de serviços" passa a valer como descrito acima.
