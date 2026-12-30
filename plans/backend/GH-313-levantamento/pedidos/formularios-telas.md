# Pedido ao frontend: telas do grupo, da opção citada e da exceção no incidente (passo E do pacote 3), #352

Valem as `regras-comuns.md`, com a worktree `GH-352`. Leia o `desenho-pacote-3.md` (seção 4 inteira, 3.1, 3.2 e 3.3), as entradas 94 a 98 do `GH-313-relatorio-de-decisoes.md`, os retornos `formularios-grupo-1.md`, `formularios-grupo-qa.md` e `formularios-excecao-backend.md` (contrato e permissão), e o `AGENTS.md` de `apps/frontend` e do backoffice.

## Arquivos exclusivos

`apps/frontend/backoffice/src/**`, menos os `*.spec.ts(x)`, que são do qa. Nada de backend, infraestrutura ou e2e.

## O que entregar

Tudo o que a seção 4 do desenho lista, com estas precisões:

1. O endereço de célula é `<grupo>/<linha>/<subcampo>`, com a linha a partir de 1 (`CellAddress`). O de uma linha recusada por inteiro tem só `<grupo>/<linha>`: mostre o erro na linha. O texto do retorno que usa ponto está errado.
2. Tarefa, simulação e resolução de incidente usam o mesmo componente de grupo, sem cópia. A condição de linha usa a mesma função que já avalia a do topo.
3. O arquivo em célula leva `groupId` no pedido de envio, e a conferência de um valor digitado também.
4. Resolução de incidente: `422 field_check_refused` mostra o erro em cada campo. Com `executions:override-check`, aparece "Concluir mesmo assim", com justificativa de 10 a 500 caracteres e confirmação; sem a permissão, o texto diz a quem pedir. O histórico mostra a exceção, com quem, quando, os campos e a justificativa. A repetição usa a mesma chave.
5. A permissão nova aparece na tela de papéis, com o nome do desenho ("Concluir sem a conferência por API").
6. Os códigos de problema do editor acompanham os do servidor: `field-check-in-group` deixou de existir, e `choice-option` leva ao item.
7. Teclado, foco, rótulos e anúncio como no desenho. Com 50 linhas e 20 colunas, digitar numa célula não pode redesenhar a tabela inteira.
8. A observabilidade que a base já registra no navegador é conferida, e o que faltar é dito no retorno.

Pode rodar, pelo `~/.claude/bin/heavy-run`, o Biome e um arquivo do Vitest por vez. O `typecheck` do painel é pesado: fica para quem orquestra.

Retorno: `../retornos/formularios-telas.md`, com as decisões e as opções, os componentes novos com as props, os casos a provar (unitários e e2e) e o que o simulado do e2e precisa ganhar.
