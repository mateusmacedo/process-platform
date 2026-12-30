# Pedido ao backend: a chave no `access` (passo 2 do pacote do acesso)

Leia antes `acesso-regras.md`, `regras-comuns.md`, o `../desenho-acesso.md` inteiro, `../retornos/acesso-backend-1.md`, `../retornos/acesso-qa-1.md` e, em `.claude/worktrees/GH-322/plans/backend/GH-313-relatorio-de-decisoes.md`, as entradas 35, 50 e 51.

## Onde estamos

Os 53 testes do qa falham na asserção, exatamente os que ele listou (`:idempotency:test`, `:access-core:test` e `:access:test`, mais um do `board`, que é do passo 3). O que já existia segue verde.

## O que entregar

- A lib, os casos de uso, os adaptadores do DynamoDB, as rotas e o contrato OpenAPI, até os testes de `idempotency`, `access-core` e `access` ficarem verdes.
- O recibo e o efeito na mesma transação. Onde o efeito é no Cognito, o que o desenho define para cada rota (2.1, D9), com a adoção só da conta de e-mail confirmado.
- Corrida perdida relê o recibo antes de responder qualquer erro de negócio (entrada 51).
- O recibo guarda só os campos da resposta, por 24 h, com a validade conferida na leitura.
- As formas `default` das portas saem: adaptador que esquecer o recibo não pode compilar.
- Log e medida da repetição reconhecida, da recusada e da que ainda está em andamento, sem a chave e sem o corpo. `MetricLines.java` entra na sua lista.
- Os dois `execute` por caso de uso: mantenha o antigo só se um teste existente o usa, e liste esses testes. Ele sai num passo de refatoração, depois do verde.

## O que preciso saber no retorno

- A conta de itens de cada transação contra o limite de 100, e a permissão de IAM que cada chamada nova usa, com o arquivo onde ela está ou falta. O que faltar em `infra/` é do devops.
- Cada `Dynamo*Test` que quebra porque a escrita virou transação, com o que passa a valer: quem ajusta é o qa.
- O que acontece com um recibo gravado por esta versão se ela for desfeita, e com um pedido sem chave de um painel antigo.

## Limites, e por quê

- Só `packages/idempotency/src/main`, `apps/backend/access` (menos testes e `scripts`), o `openapi` dele e `packages/outbox/.../MetricLines.java`.
- Você não altera teste: quem precisa que ele passe não pode ser quem o muda. Teste que parece errado vai para o retorno.
- Gradle quem roda é quem orquestra, porque só essa rodada prova algo e a máquina aguenta uma validação pesada por vez.

Retorno: `../retornos/acesso-backend-2.md`.
