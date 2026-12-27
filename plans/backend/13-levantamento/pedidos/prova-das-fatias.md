# Pedido: a prova de ponta a ponta das fatias da jarvis

Data: 27/12/2026. Agente de leitura: não altera código, não comenta em issue, não marca caixa e não abre outro agente.

## Objetivo

Vinte e sete issues da entrega 13 têm um critério aberto igual: "Cada elemento da fatia é montado pela tela, validado, simulado, publicado e executado pelo motor". Ele se prova por elemento, em cinco partes. As quatro primeiras são testes que já estão na `main`; a quinta é a rodada de hoje no ambiente local. O trabalho é escrever o arquivo de dados que liga cada elemento aos testes dele.

Issues: #162, #167, #179, #180, #181, #182, #183, #184, #185, #189, #190, #191, #192, #193, #198, #199, #200, #201, #208, #209, #210, #211, #215, #216, #217, #218 e #221.

## O que escrever

O arquivo `.claude/worktrees/GH-185/tmp/bpmn-13/fatias-jarvis.py`, no formato do modelo da outra sessão (`.claude/worktrees/GH-234/tmp/friday-13/roteiros/prova-dos-criterios.py`, só leitura):

- `FATIAS = {<issue>: [(<nome do elemento>, <tela>, <validação>, <simulação>, <motor>, <ambiente local>), ...]}`
- `<tela>`, `<validação>`, `<simulação>` e `<motor>` são listas de `(caminho, trecho)`. Em TypeScript, o trecho é parte do título do teste; em Java, o nome do método.
- `<ambiente local>` é uma lista de trechos de títulos dos casos das rodadas (a lista está abaixo).
- `SEM = {(<issue>, <nome>, 'tel'|'val'|'sim'|'mot'): 'não se aplica: <motivo, com caminho:linha>'}` só quando a parte de verdade não existe para o elemento.

O programa que confere: da raiz da GH-185, `python3 -I tmp/bpmn-13/conferencia/prova-das-fatias.py tmp/bpmn-13/fatias-jarvis.py tmp/bpmn-13/prova-das-fatias.md tmp/bpmn-13/provas-fatias.json`. Ele lê cada teste na `main` e para na citação que não existe. O trabalho acaba quando ele roda até o fim e as faltas impressas são só as do ambiente local que ainda vai rodar.

## De onde tirar

- O texto de cada issue: `/tmp/claude-1000/s/256151452195/scratchpad/issues23.json`. Os elementos são os do escopo da issue: de um a quatro por fatia, sem repetir o que é de outra.
- O código: a worktree GH-234, que está na `main` (`f3888b023`), só leitura.
- Tela: `apps/frontend/backoffice-e2e/src/process-*.spec.ts` e, quando o e2e não monta o elemento, o teste do componente em `apps/frontend/backoffice/src/app/(painel)/`. Montar pela tela é a pessoa criar ou configurar o elemento, e não só o ver desenhado.
- Validação: `apps/backend/process/core/src/test` (regras), ou o e2e que mostra o problema.
- Simulação: `SimulationTest` e vizinhos no `process`, ou o e2e da simulação.
- Motor: `packages/process-graph/src/test/.../conformance/` e `apps/backend/run/worker/src/test/.../adapters/in/engine/`. Para os Inícios (#198 a #201), também `adapters/in/queue`, o `run-core` e o `board`.

Abra cada teste e confira que ele prova mesmo aquela parte daquele elemento. Parte sem teste não ganha uma citação parecida: fica na lista "sem prova" do retorno, com o que falta.

## Casos do ambiente local

- mensagens e sinais: "a mensagem de fora chega só à execução do pedido dela, com o objeto e a lista"; "a mensagem que chega antes da espera fica guardada e é entregue depois"; "a mensagem guardada fora do prazo do processo não solta a espera, e o log avisa"; "uma execução manda a mensagem e o sinal, e as outras recebem"; "o sinal de fora solta a execução que espera por ele"; "a primeira mensagem preenche a chave, e a segunda chega só a quem tem o mesmo número"
- erros, tempo e fins: "o erro e-stock do subprocesso vai à borda dele"; "o erro e-other do subprocesso vai à borda dele"; "a escalação que não interrompe abre um caminho a mais"; "o erro sem captura encerra a execução, e a tela diz a origem"; "a borda por tempo repetido avisa sem interromper e para com a atividade"; "o temporizador segura o fluxo pelo tempo dito"; "o término na raiz fecha a execução e retira as tarefas abertas"; "o término dentro do subprocesso deixa o nível de fora seguir"; "a borda por data interrompe a etapa na hora"; "a borda por duração interrompe a etapa na hora"; "a data que ainda vem segura o fluxo, e a que já passou o deixa seguir"; "a repetição no meio do fluxo segue na primeira vez"; "o tempo que não se calcula deixa a etapa para uma pessoa, e o log diz qual, sem o valor"
- inícios, decisão e chamada: "o tempo, o sinal e a mensagem criam o cartão e a execução, uma vez por ocorrência"; "a coluna cheia guarda a ocorrência, e o cartão nasce quando abre vaga"; "a coluna cheia recebe o cartão acima do limite quando a pessoa escolheu assim"; "a mensagem que já inicia outro processo é recusada, com o nome do quadro"; "dois processos que se iniciam por sinal param no limite da cadeia"; "a decisão por evento segue pela mensagem que chega antes do tempo"; "a mensagem atrasada não reabre a decisão que o tempo já tomou"; "o processo chamado lê as entradas, e a saída volta para quem chamou"
- marco e conjunto: "o marco no meio do fluxo leva o cartão para a coluna dele"; "a mãe que espera a filha atravessa o recomeço do histórico dela"; "o processo com todos os eventos do meio do fluxo roda, sem valor em log e sem mensagem nas filas de falha"; "o Fim com escalação e o Fim com sinal avisam quem espera"; "a execução com vários caminhos só termina no último"; "o término retira os itens do \"para cada\" e a tarefa avulsa, e a tela conta o que saiu"

O código desses casos está em `.claude/worktrees/GH-165/tmp/conferencia/jarvis/`: abra para ver o que cada um exercita. Nem todo elemento tem caso no ambiente local; o que não tem vai na lista "sem rodada" do retorno, com o elemento e a forma mais curta de incluí-lo num caso que já existe.

## Limites

- Não rode Gradle, Nx, Vitest, Playwright, build nem lint: a conferência usa a máquina. Só `rg`, `sed`, `git show` e o programa acima.
- Não use o Serena. Escreva só o arquivo de dados, as saídas do programa e o retorno.

## Retorno

Grave em `.claude/worktrees/GH-185/plans/backend/13-levantamento/retornos/retorno-prova-das-fatias.md`: a lista "sem prova" (issue, elemento, parte, o que falta), a lista "sem rodada" e as dúvidas. Na mensagem final, até 30 linhas com as duas listas.

Grave o arquivo de dados a cada poucas issues, para nada se perder. Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.
