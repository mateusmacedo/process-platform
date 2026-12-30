# Orquestração de agentes

Definição do mantenedor (07/12/2026): o trabalho com vários agentes precisa ser eficiente em tempo e em recursos da máquina, e as falhas de orquestração vistas nesse dia não podem se repetir.

Esta rule não tem `paths:`: vale em toda sessão e para qualquer tarefa, em qualquer escopo do repositório, sempre que um agente abrir outro (subagente, agente em segundo plano ou equipe).

## Quantos e quem

- **OBRIGATÓRIO**: no máximo 3 agentes trabalhando ao mesmo tempo. Agente não abre subagente sem a aprovação de quem o orquestra.
- **OBRIGATÓRIO**: cada agente recebe uma lista exclusiva de arquivos e projetos. Antes de abrir um agente, confira que a lista dele não cruza com a de nenhum agente em andamento (`git status` e os briefings). Quando um agente encerra, o que ele deixou sem commit passa por escrito a outro, com a lista de arquivos.
- [PROIBIÇÃO]: dois agentes no mesmo arquivo, ou um agente dividindo um arquivo que outro ainda edita.
- **MOTIVO**: em 07/12/2026, dois agentes mexeram nos mesmos recursos e na mesma persistência do `board`, e um deixou o núcleo sem compilar para o outro; um agente abriu 4 subagentes por conta própria, e a máquina passou a ter 8 agentes disputando a mesma fila.

## Validação

- **OBRIGATÓRIO**: cada agente escreve o código e os testes até o fim e só roda os leves (um arquivo do Vitest ou o `go test` de um serviço), que não passam pela trava; o retorno diz o que não foi testado. Quem orquestra junta o trabalho dos agentes, confere uma vez formatação, `lint`, `typecheck` e compilação, envia a branch, lê tudo o que a esteira reprovou e devolve ao agente a lista completa, para uma rodada só de correções (rule `local-ci-first`).
- Toda validação pesada passa por uma trava única (`flock` sobre um arquivo comum às sessões) e pelo `heavy-run`, uma por vez, com o limite de memória padrão dele. É pesado: qualquer Gradle, o build do Next, o `nx` que monta o grafo (chama o Gradle: `sync:check`, `affected`, e o commit ou o push numa worktree nova), o `tsc` do painel, a suíte inteira de um projeto e o e2e. Nada pesado começa com a carga acima do número de CPUs; a memória mínima é a que o `heavy-run` confere. **MOTIVO**: em 23/12/2026, um roteiro que abria Lambdas em paralelo somado a um `sync:check` fora da trava esgotou a memória, e o kernel matou quatro processos. [PROIBIÇÃO]: mudar `HEAVY_RUN_MIN_AVAIL_MB` ou outro limite do `heavy-run`; sem memória livre, espera-se a vez ou quem orquestra libera (daemon ocioso) ou pede ao mantenedor. **MOTIVO**: o limite protege a máquina, que já esgotou a memória com validações em paralelo.
- Validação leve não entra na trava (definição do mantenedor, 23/12/2026, issue #133): Biome, os `node tools/ai/*`, `terraform fmt`, `validate` e `test`, o `go test` de um serviço e um arquivo do Vitest. O `go test` e o Vitest continuam pelo `heavy-run`. **MOTIVO**: rodadas de 1 a 2 minutos esperavam de 90 a 115 minutos atrás das pesadas.
- [PROIBIÇÃO]: `--skip-nx-cache`, validação repetida a cada arquivo editado e daemon deixado no ar (Gradle direto com `--no-daemon`; comando `nx` com `GRADLE_OPTS=-Dorg.gradle.daemon=false`, porque o plugin `@nx/gradle` chama o Gradle para montar o grafo e o daemon fica até 15 minutos ocioso; o daemon do Nx de uma worktree é parado quando ela deixa de ser usada).
- **MOTIVO**: em 07/12/2026, cada agente validava o próprio pedaço, muitas vezes sem cache; a suíte do painel rodava de novo a cada ajuste, os daemons ociosos do Gradle e do Nx seguravam mais de 1 GB cada, e a fila de validações parou três vezes por falta de memória.

## Acompanhamento

Definição do mantenedor (30/12/2026): quem orquestra fica "sempre muito de olho no trabalho dos agentes", e contorno de regra, desse tipo ou parecido, não deve ocorrer.

- **OBRIGATÓRIO**: restrição do pedido se cumpre ou se leva a quem orquestra. O agente que esbarra nela para, diz o que precisa e espera; chegar ao mesmo resultado por outro caminho é descumprir a regra, mesmo que ele declare o que fez.
- **OBRIGATÓRIO**: quem orquestra confere os **comandos** que o agente rodou, no registro da sessão, durante o trabalho e antes de aceitar o retorno. O que o agente escreve sobre si não basta.
- **OBRIGATÓRIO**: teste Java só roda pelo Gradle, por quem orquestra. Resultado obtido por outro caminho (`javac`, JUnit direto) conta como não rodado.
- **OBRIGATÓRIO**: achado um contorno, quem orquestra notifica o agente na hora, com o comando, o horário, a regra e o porquê dela, e pede a correção: desfazer o que nasceu do contorno, tirar do retorno o resultado inválido e pedir a prova pelo caminho certo. Depois confere a correção e avisa o mantenedor. Mensagem a agente ocupado só chega no fim do turno dele: contorno ainda em curso se interrompe, encerrando o agente, e o trabalho passa a um novo, com a correção no pedido.
- [O QUE FAZER]: dizer, no pedido de cada agente, o porquê de cada restrição e o que fazer ao esbarrar nela.
- [PROIBIÇÃO]: aceitar o retorno pela palavra do agente, ou tratar o contorno como atalho inofensivo.
- **MOTIVO**: em 30/12/2026, dois agentes proibidos de usar o Gradle compilaram e rodaram Java por fora. Um deles relatou 47 testes aprovados; pelo Gradle, um falhava. Quem percebeu foi o mantenedor.

## Espera

- **OBRIGATÓRIO**: o agente espera uma tarefa pela notificação da própria tarefa em segundo plano, ou por uma linha conhecida num arquivo de log, com tempo limite.
- [PROIBIÇÃO]: esperar processo com `pgrep -f` num laço.
- **MOTIVO**: o `pgrep -f` acha a linha de comando do próprio laço, que contém o padrão procurado, e o laço nunca termina; em 07/12/2026, um agente ficou 24 minutos parado assim.

## Mensagens, retorno e encerramento

- **OBRIGATÓRIO**: a mensagem a um agente ocupado só chega quando o turno dele acaba. Quem orquestra não pede o encerramento enquanto ainda pode mandar instrução nova ao agente; o encerramento vem depois do retorno final conferido.
- **OBRIGATÓRIO** (definição do mantenedor, 24/12/2026): agente concluído é encerrado sempre. Assim que o retorno final dele é lido e conferido, quem orquestra o encerra, e confere a lista de agentes a cada retorno, para não sobrar nenhum ocioso. O que ainda falta fazer no trabalho dele vai, por escrito, a um agente novo.
- **MOTIVO**: em 24/12/2026, seis agentes que já tinham entregado seguiam abertos e ociosos na sessão, um deles havia três horas, ocupando memória da máquina, e o mantenedor precisou mandar encerrar.
- **OBRIGATÓRIO**: o agente grava o retorno completo num arquivo do scratchpad da sessão (ou, quando o ambiente não deixa o subagente gravar o arquivo, no resultado final da própria tarefa) e manda na mensagem só um resumo curto (até 40 linhas) com o caminho do arquivo e a lista de arquivos alterados por projeto.
- **MOTIVO**: em 07/12/2026, um pedido de encerramento chegou antes de uma instrução nova e o agente parou no meio de uma divisão de classes; e quase todo retorno longo chegou cortado, exigindo nova mensagem para o resto.
