# Pedido ao qa: a repetição sem permissão e os adaptadores do recibo (acesso)

Leia antes `acesso-regras.md`, `regras-comuns.md`, `../retornos/acesso-backend-2.md`, `../retornos/acesso-qa-1.md` e a entrada 53 de `.claude/worktrees/GH-322/plans/backend/GH-313-relatorio-de-decisoes.md`.

## 1. A entrada 53 (deve falhar hoje)

Quem perdeu a permissão entre o pedido e a repetição não recebe a resposta guardada: recebe a recusa de hoje. A repetição sem resposta (as exclusões, `204`) continua respondendo, mesmo com o recurso sumido. Cubra os três donos de permissão: espaço, plataforma e o próprio membro que saiu. Cubra também a corrida perdida, em que o recibo é relido depois da falha: a falha de permissão não pode virar resposta.

## 2. Os adaptadores (devem passar hoje)

O que o backend lista em "Falta cobrir": as formas com recibo dos cinco adaptadores (a posição do recibo na transação e o que cada item recusado vira), `DynamoReceipts` (a validade conferida na leitura), `ReceiptImages` (ida e volta de cada formato; imagem de versão desconhecida) e o `findByEmail`. Para cada um, a sabotagem exata que o deixa vermelho.

## Limites, e por quê

- Só os testes de `apps/backend/access` e de `packages/idempotency`. Teste que mostrar defeito fica vermelho e vai para o retorno.
- Separe no retorno: os que devem falhar, com a asserção, e os que devem passar. Confiro nome a nome.
- Gradle quem roda é quem orquestra.

Retorno: `../retornos/acesso-qa-2.md`.
