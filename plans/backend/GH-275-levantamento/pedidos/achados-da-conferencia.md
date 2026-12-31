# Pedido: causa e desenho da correção dos achados da conferência (31/12/2026)

Três agentes de leitura (A, B e C), cada um seguido de um conferente que tenta derrubar a conclusão. Ninguém escreve em arquivo, abre subagente, usa Docker, AWS, Gradle, Nx, testes ou rede.

## Regras comuns

- Raiz: a worktree `.claude/worktrees/GH-275`, igual à `main` em `d53da60bb`, fora os planos. Só leitura com `rg`, `cat`, `git log` e `git show`.
- WHY: outra tarefa pesada roda na máquina (a subida do ambiente), e só quem orquestra valida.
- Restrição que atrapalhar é relatada no retorno, e não contornada. O que não deu para conferir é dito como "não conferido". Nada suposto: cada afirmação leva `arquivo:linha`.
- Retorno: causa provada, opções com o que cada uma ganha e perde, a recomendada pelo caminho de maior robustez, os arquivos exatos a mudar, os testes que falham antes da correção (arquivo, nome e asserção) e os riscos.

## A. Prévia do desenho (painel, `processos/description/`)

1. Quando a geração termina, a câmera fica parada nos dois últimos blocos, e na coluna única a ligação da recusa passa por trás de "Fim" e parece sair dele. Caminho pensado: com a proposta pronta, organizar a prévia uma vez (`arrangeLevel`, só com o nível vazio, como em `described-level.ts`) e enquadrar o desenho inteiro.
2. Entre duas rodadas de perguntas o desenho some e recomeça do zero, cerca de 7 s de canvas vazio. Avaliar manter o desenho anterior até a primeira parte nova, sem deixar aplicar a proposta velha.

## B. Explicar caminho com fonte fora do ar

Quando o `run` não respondeu, a tela disse "Este cartão ainda não tem execução" junto de "Uma das fontes não respondeu". A tela já trata `unreadable` com `source: execution` (`path-explanation-result.tsx`); falta achar por que o caso não chegou assim: painel, contrato e `assistance`.

## C. Interfaces de rede órfãs no Floci

O emulador guarda em disco as interfaces das tarefas do ECS, mas não as tarefas; a cada religada elas ficam órfãs, e com 251 a sub-rede `10.20.0.0/24` acabou. Desenhar a limpeza no `infra-local:up`, com o Floci parado, sem apagar interface de recurso vivo, com cópia antes, registro do que saiu e teste. Avaliar também só avisar.
