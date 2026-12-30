# Pedido ao backend: pacote 1, passos 1.2 e 1.3 (parar os efeitos do espaço excluído)

Objetivo: depois da exclusão de um espaço, `integration`, `board` e `run` não aceitam, não disparam e não enviam mais nada dele. Os testes do passo 1.1 deixam de falhar sem mudar nenhum deles.

Valem as `regras-comuns.md`. Leia o `../desenho-pacote-1.md` inteiro, os retornos `backend-1-0.md`, `qa-1-1.md` e `devops-1-4.md` em `../retornos/`, as entradas 15 a 24 do `../../GH-313-relatorio-de-decisoes.md` e a issue #322. A lista exclusiva de arquivos está nas linhas 1.2 e 1.3 da seção 7 do desenho.

## Fazer, nesta ordem

1. **`integration`**: os adaptadores da marca e da consulta, o consumo da exclusão, o desligamento das integrações e assinaturas, a remoção da credencial de máquina, a recusa na entrada externa e na entrega de webhook, e a ligação no `UseCases`.
2. **`board`**: a marca e a consulta, o consumo da exclusão, as automações agendadas, a chegada e a espera de cartão. Automação por fato e fila de vagas conferem só a marca.
3. **`run`**: a marca própria e a recusa nos quatro pontos da decisão 20. A recusa na atividade é uma falha não repetível, que a execução mãe trata sem criar o filho; as filas confirmam a mensagem recusada, sem DLQ. O `run/worker` ganha o endereço e o escopo da consulta.

## Cuidados

- A marca é gravada **antes** de desligar, para a queda no meio continuar de onde parou.
- Sem resposta do `access`, nada é aceito nem perdido: 503 na entrada, mensagem de volta na fila, tentativa de webhook não gasta, ocorrência que fica para o reconciliador.
- O 403 da entrada externa não revela que o espaço foi excluído.
- Nos consumidores não há `UnansweredQueries` (entrada 22).
- Toda recusa, espera e desligamento aparece em log e medida, com os nomes do desenho, sem dado sensível.
- Não mexa em `build.gradle`, travas, `infra/` nem testes. Defeito num teste vai no retorno, com o motivo.
- Os testes do `run` provam a confirmação da mensagem recusada na rota (`deliver`), e não no `InboxPoller`: trate-a na rota.
- `WorkspaceDeletedRoute`, `InboxHandler` e `InboxCommands` ganham assinatura neste passo. Liste-as no retorno assim que existirem: o qa escreve depois os testes de handler, de adaptador, de ligação e de log e medida.
- Construtor antigo que ficou sem uso sai; o que ainda tem uso em teste fica e é listado.

## Conferência e retorno

O Gradle é de quem orquestra: diga os comandos por projeto. Grave o retorno a cada serviço terminado, para a compilação dele começar sem esperar os outros, e avise por mensagem curta. Retorno em `../retornos/backend-1-2.md`.
