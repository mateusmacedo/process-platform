# Relatório de decisões das recomendações adotadas

Definição do mantenedor (09/12/2026): nunca mais ficar sem o relatório de decisões das recomendações adotadas, nem deixar o registro para o final. O registro é incremental, no exato momento da escolha do caminho.

Esta rule não tem `paths:`: vale em toda sessão e para qualquer tarefa, em qualquer escopo do repositório, sempre que o assistente escolher no lugar do mantenedor (seguir "pelo caminho recomendado", "adotando as recomendações", "sem parar a cada passo" ou pedido equivalente).

## A regra

- **OBRIGATÓRIO**: o relatório de decisões existe antes da primeira escolha. É um arquivo por entrega, ao lado do plano da entrega, com o nome `NN-relatorio-de-decisoes.md` (NN é o número da entrega), no formato do relatório da entrega 01: título "Entrega NN: relatório de decisões", a seção do que o mantenedor decidiu e a seção do que o assistente escolheu pelo caminho recomendado, cada entrada com **Opções**, **Escolhida** e **Por quê**. O plano e o índice do programa citam o relatório com link.
- **OBRIGATÓRIO** (definição do mantenedor, 20/12/2026): trabalho transversal, sem entrega numerada (milestone `Transversal`, rule `github-tracking`), tem plano e relatório próprios em `plans/backend/`, com o nome pela issue: `GH-<n>-<tema>.md` e `GH-<n>-relatorio-de-decisoes.md`, no mesmo formato, com o título "GH-<n>: relatório de decisões". O índice do programa os cita na seção "Trabalho transversal".
- **OBRIGATÓRIO**: o registro é incremental. Cada escolha vira uma entrada no relatório **no exato momento em que o caminho é escolhido**, antes de qualquer ação que dependa dela, com o passo, a questão, as opções com o que cada uma ganha e perde, a escolhida, o porquê e a fonte (arquivo, retorno de agente, saída de comando).
- **OBRIGATÓRIO**: também são decisões e também entram, no momento em que acontecem, a troca de abordagem depois de uma falha, a correção feita no trabalho de um agente, o escopo cortado ou adiado, a divergência aceita e a escolha de como validar.
- **OBRIGATÓRIO**: a decisão de um subagente entra no relatório assim que o retorno dele é lido, antes do passo seguinte, com a origem citada. O briefing pede que o retorno liste cada decisão com as opções, a escolhida e o porquê.
- **OBRIGATÓRIO**: antes de dar a entrega por concluída, e antes do commit e do PR, o relatório é conferido contra as decisões da sessão e dos retornos dos agentes. Entrega sem relatório completo não está concluída.
- [PROIBIÇÃO]: juntar as decisões para registrar no fim do passo, no fim da entrega ou num resumo posterior; registrar as decisões de uma entrega no relatório de outra; deixar decisão só na conversa.
- [PROIBIÇÃO]: reconstruir opções depois do fato sem fonte. Quando a fonte da época não traz as alternativas, a entrada diz "opções não registradas na fonte", em vez de inventá-las.
- **MOTIVO**: em 09/12/2026, na entrega 02, o mantenedor pediu o registro "como foi feito em" `01-relatorio-de-decisoes.md`. O assistente leu o arquivo citado como destino, e não como modelo, anexou as decisões da 02 ao fim do relatório da 01 e gravou as entradas em lotes, por passo, depois das escolhas. O mantenedor não encontrou o relatório da entrega e precisou exigir a auditoria de todas as decisões e das opções de cada uma.

## Como ler o pedido

- Um arquivo de outra entrega citado como referência ("como foi feito em X", "igual a X", "no formato de X") é o **modelo**. O destino é o relatório da entrega atual.
- Se o pedido deixar dúvida entre modelo e destino, pergunte antes de escrever a primeira entrada.
