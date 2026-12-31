# Pedido P8: painel e alerta de "Descrever processo" (#278, devops)

Leia inteiros: `regras-comuns.md`, `../desenho-descrever-processo.md`, `../retornos/descrever-p2-backend.md` e o módulo `infra/terraform/modules/observability-stack`.

## Entregar

- Painéis do desfecho das sugestões e do tempo até a primeira parte, no quadro da operação assistida, com o teste em `tests/observability_stack.tftest.hcl` que falha sem eles.
- Confira se a role da API precisa de permissão nova para gravar o desfecho no mesmo item; diga o arquivo e a linha.
- Só `infra/**`. Pode rodar `terraform fmt`, `validate` e `test` do módulo. Nada de `apply`, Floci, commit, `git add` ou subagente.
- Retorno em `../retornos/descrever-p8-devops.md`, gravado antes de encerrar.
