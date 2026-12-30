# Pedido ao backend: refatoração do aviso de `access` sem resposta (#322)

Leia antes `regras-comuns.md` e `../retornos/backend-322-achados.md`. Worktree `GH-322`. Os testes estão verdes: esta é a fase de refatoração, e o comportamento não muda.

## O problema

`RunScheduledAutomations`, `ReconcileCapacityWaits` e `ReconcileWaitingOccurrences` recebem quem avisa por `warnUnansweredAt`, chamado depois da construção. O caso de uso fica com estado mutável, e com dois modos: com ouvinte, avisa na hora; sem ele, guarda no relatório. Quem esquecer de registrar perde o aviso na hora sem nenhum erro.

## O que fazer

- Uma porta de saída do núcleo, na língua do domínio, que recebe a falta de resposta na hora em que acontece. Os três casos de uso a recebem no construtor, obrigatória.
- O `WorkspaceRound` fica com um modo só, e o que servia ao segundo sai: ouvinte nulo, `untold` e a lista do relatório. Se alguém ainda lê a falta de resposta no relatório, diga quem e mantenha só o que tem leitor.
- A implementação da porta é a borda que já registra e mede (`WorkspaceRefusals`), ligada em `UseCases`.
- Aqui, e só para esta mudança, você adapta também os testes que chamam os construtores e o `warnUnansweredAt`: nenhuma afirmação sai nem afrouxa. Diga cada uma que mudou de lugar.

## Limites, e por quê

Só `board/core` e `board/consumer`. Gradle quem roda é quem orquestra, porque só essa rodada prova algo e a máquina aguenta uma por vez.

## Retorno

`../retornos/backend-322-refatoracao.md`: arquivos, a porta, o que saiu, cada teste adaptado e o que não foi rodado.
