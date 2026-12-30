# Pedido ao devops: a política e os smokes do `access`

Leia antes `acesso-regras.md`, `regras-comuns.md`, `../retornos/acesso-devops-0.md`, a seção "IAM" de `../retornos/acesso-backend-2.md` e a entrada 54 de `.claude/worktrees/GH-322/plans/backend/GH-313-relatorio-de-decisoes.md`.

## O que entregar

1. As ações que faltam na política da tarefa do `access`, cada uma só no recurso que usa. Confira todas as chamadas do serviço à AWS contra a política, e não só as duas que achei (`dynamodb:UpdateItem` e `dynamodb:Scan`); lembre que os itens de uma transação pedem a ação de cada um. Diga também o que a política dá e o código não usa.
2. Um teste do Terraform que falha sem elas, no padrão dos que o repositório tem.
3. Nos outros serviços, só leitura: algum tem a mesma falta? Liste arquivo, linha e ação. Não corrija: a lista vem a mim.
4. A chave de repetição em cada gravação dos smokes que você listou, uma por pedido novo e a mesma no caso que prova a repetição.
5. A linha do `idempotency` na árvore do `README.md` da raiz.

## Limites, e por quê

- Só `infra/terraform/envs/local/access` (e o teste dele), os `scripts/` dos serviços e o `README.md` da raiz.
- `terraform fmt`, `validate` e `test` são leves e você pode rodar. Nada de `apply`, container ou deploy: os smokes rodam uma vez, no fim da entrega.

Retorno: `../retornos/acesso-devops-1.md`, com o que rodou, a saída e o que ficou sem prova.
