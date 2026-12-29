# GH-297: relatório de decisões

Plano: [GH-297-classes-java-no-sonar.md](./GH-297-classes-java-no-sonar.md).

## O que o mantenedor decidiu

### Pergunta respondida primeiro (29/12/2026, 12:09)

- **Questão**: a senha da conta de administração local, pedida no meio do merge do PR #296, demorou a sair.
- **Opções**: não registradas; foi uma ordem.
- **Escolhida**: "regra das perguntas deve ser seguida sempre a partir de agora" e "nunca mais isso deve acontecer". Virou a rule `answer-first`.

### Os três itens num PR só (29/12/2026)

- **Questão**: como entregar a regra, a correção do Sonar e a do alerta do CodeQL.
- **Opções**: 1) os três num PR; ganha: uma esteira só; perde: achados novos do Sonar entram no mesmo PR; 2) só a regra e o Sonar; 3) só a regra.
- **Escolhida**: 1.

## O que o assistente escolheu pelo caminho recomendado

### Manter a action do Sonar em vez do plugin do Gradle (29/12/2026)

- **Questão**: a action avisa "Gradle project detected. Sonar recommends using the SonarQube plugin for Gradle".
- **Opções**: 1) entregar as classes que faltam à action; ganha: a `Análise` continua sem compilar; perde: o aviso da action continua no log; 2) trocar pelo plugin; ganha: as classes e as bibliotecas chegam sozinhas; perde: ele roda junto com a compilação, e a `Análise` compilaria o Java de novo, contra a rule `local-ci-first`.
- **Escolhida**: 1.
- **Fonte**: log do job `Análise` da `main` (execução 52540181055, "Unresolved imports/types have been detected during analysis") e `ci.yml`, que buscava as classes só em `apps/`. A busca já era assim no `sonar.yml` antes da #283.

### Lista das classes num script só (29/12/2026)

- **Questão**: a busca estava copiada em três arquivos.
- **Opções**: 1) acrescentar `packages` nas três cópias; ganha: mudança menor; perde: a próxima pasta nova é esquecida em alguma delas; 2) um script usado pelos três.
- **Escolhida**: 2, porque a cópia escondia a falha em três lugares.

### Corrigir o alerta mesmo sem desvio possível hoje (29/12/2026)

- **Questão**: o BFF põe o próprio prefixo na frente do `Location` (`relay_routes.go`), então `/\outro-site` não leva a outro site.
- **Opções**: 1) corrigir a checagem; 2) descartar o alerta como falso positivo.
- **Escolhida**: 1. A rule `security` proíbe descartar, e a proteção não deve depender de quem usa a função. A correção cobre também o `//` que sobra depois de tirar o endereço do serviço.

### Milestone da issue (29/12/2026)

- **Questão**: a milestone de tema `Security and Quality` estava fechada, e as abertas são de outros recursos.
- **Opções**: 1) reabrir a `Security and Quality`; 2) usar a de outro recurso.
- **Escolhida**: 1. Ela fecha de novo quando a issue fechar.

### Memória da máquina ocupada pelo ambiente em uso (29/12/2026, 12:24)

- **Questão**: havia 1,7 GB livres, e o `heavy-run` só começa com 3,5 GB. As Lambdas do Floci tinham subido minutos antes, com o painel provavelmente em uso pelo mantenedor.
- **Opções**: 1) esperar a memória em segundo plano; perde: os testes locais e o push demoram; 2) parar containers; perde: derruba o painel em uso; 3) mudar o limite do `heavy-run`: proibido pela rule `agent-orchestration`.
- **Escolhida**: 1. Às 12:24 o mantenedor avisou que tinha parado de usar o painel, e os 66 containers do projeto foram parados com `docker stop`, sem remover nenhum (rule `local-ci-first`).
