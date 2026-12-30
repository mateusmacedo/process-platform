# Pedido ao backend: o contrato do `assistance-core` sobre o laço (#276, passo 1.4.5, segunda parte)

Leia antes `regras-comuns.md` (com a worktree `GH-276` no lugar da `GH-322`), as seções 2, 3.2, 3.3, 4.4, 4.5, 4.6, 5 e 6 do `../desenho-base-api.md`, a tabela "O que muda no `assistance-core`" de `../retornos/backend-276-ferramentas.md`, o ADR 0065 e as entradas 74 e 78 a 86 de `../../GH-275-relatorio-de-decisoes.md`. A lib `packages/inference` está pronta e verde: leia o `README.md`, o `ToolLoop` e o `TurnGate` dela.

## O que entregar

- No `apps/backend/assistance/core/src/main`: as portas, os valores e as assinaturas da tabela citada, com o corpo mínimo para os testes do qa compilarem e falharem na asserção. O comportamento vem no passo seguinte.
- O serviço monta o laço, e não um atalho: permissão da pessoa conferida em cada consulta, gasto reservado antes de cada volta e liquidado depois, parte gravada na mesma transação da posse da sugestão, parada e cancelamento lidos durante a volta.
- A sugestão que o laço devolve continua sendo conferida pelo núcleo inteira; a recusada volta uma vez ao laço com o motivo como dado (entrada 82).
- O contrato, em prosa, para: teto do espaço atingido no meio; queda entre a parte gravada e a liquidação; entrega repetida pela fila com partes já gravadas; permissão retirada; parar (fica o parcial) e cancelar (não fica); espaço excluído.
- O que sai em log e medida em cada desfecho.

## Limites, e por quê

- Só `apps/backend/assistance/core/src/main`. A `packages/inference` está sob prova agora (há trocas propositais de código em andamento nela): não edite, e o que faltar nela vai para o retorno.
- O que os testes atuais cobrem continua valendo. Se uma assinatura precisar quebrar, diga qual e por quê, em vez de esconder com sobrecarga; os testes quebrados são do qa.
- Lacuna ou contradição no desenho: diga as opções, a que usou e o porquê.
- Gradle quem roda é quem orquestra.

## Retorno

`../retornos/backend-276-nucleo.md`: arquivos, contrato, corpos mínimos e o que devolvem hoje, decisões (opções, escolhida, porquê, fonte), testes atuais que deixam de compilar, com o porquê, e o que o qa deve cobrir.
