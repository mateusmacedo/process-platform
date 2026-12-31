# Pedido P7: e2e de "Descrever processo" (#278, qa)

Leia inteiros: `regras-comuns.md`, `../desenho-descrever-processo.md`, os retornos `descrever-*`, o `AGENTS.md` do `backoffice-e2e` e o simulador do `assistance` que já existir em `apps/frontend/backoffice-e2e/src/support`.

## Entregar

- `apps/frontend/backoffice-e2e/**`: o `assistance` simulado em memória, um estado por teste, com cada pedido e resposta conferidos contra o OpenAPI do serviço dono, e as partes entregues aos poucos.
- O caso D-01 inteiro: descrever, responder a lacuna, ver blocos e ligações chegarem um a um (a prova olha a quantidade crescer, e não só o fim), aplicar, desfazer com um comando, publicar barrado pelo responsável pendente.
- Mais: parar e ficar com o que existe; recusar; resposta obsoleta depois de editar; sem permissão; teclado do começo ao fim; axe sem violação.
- Sem `waitForTimeout`.

## Regras

- Não rode o e2e, `tsc`, `nx` nem build: quem orquestra roda. Biome pelo `heavy-run`.
- Retorno em `../retornos/descrever-p7-e2e.md`, gravado antes de encerrar.
