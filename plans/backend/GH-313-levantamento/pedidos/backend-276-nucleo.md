# Pedido ao backend: núcleo da operação assistida, passos 1.4.1, 1.4.2 e 1.4.4 (#276)

Objetivo: o núcleo do `assistance` seguir três decisões do mantenedor que mudaram o que já está escrito.

Pasta de trabalho: `/home/mateus/work/Projects/estudos/playground/.claude/worktrees/GH-276`, branch `feat/GH-276-assistance-base`. Valem as `regras-comuns.md`, trocando a pasta. Escrita: `apps/backend/assistance/core/src/**`, inclusive os testes, que neste pedido são seus, e o arquivo de retorno.

## Ler antes

`plans/backend/GH-275-partes/01-base.md` (passos 1.4.1, 1.4.2 e 1.4.4), as entradas 31, 48, 50, 68, 69 e 71 de `plans/backend/GH-275-relatorio-de-decisoes.md` e o ADR 0065, todos nessa pasta.

## Fazer

1. **1.4.1**: as instruções das tarefas e as descrições dos ramos passam a sair no pedido ao fornecedor. Responsável, candidatos, prazo, valor inicial, conferência por API, raias e declarações continuam fora. O teste prova, por intenção, o que sai e o que nunca sai.
2. **1.4.2**: contornar uma aprovação que continua no desenho deixa de ser recusa e vira aviso, com o identificador da aprovação contornada. Remover a aprovação, ou deixá-la sem caminho até ela, continua recusado. O aviso acompanha a proposta pronta até quem a lê e sobrevive à gravação. A `GuardedApprovals` de hoje trata os dois casos juntos.
3. **1.4.4**: sem seleção, a proposta pode mudar um bloco que já existe e devolve, para cada um, o antes e o depois. Com seleção, a mudança fora dela continua recusada. O antes vem do desenho guardado, e não da resposta da IA.

## Fora

A persistência (`packages/assistance-persistence`), a permissão nova (1.4.3), as ferramentas (1.4.5) e os moldes da API e do consumidor. Se a gravação precisar mudar para guardar o aviso ou a diferença, descreva no retorno o campo e o formato.

## Conferência e retorno

Não rode Gradle: diga o comando no retorno. Retorno em `/home/mateus/work/Projects/estudos/playground/.claude/worktrees/GH-322/plans/backend/GH-313-levantamento/retornos/backend-276-nucleo.md`.
