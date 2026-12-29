# GH-299: relatório de decisões

Plano: [GH-299-achados-do-java.md](./GH-299-achados-do-java.md).

## O que o mantenedor decidiu

### Achados da `main` corrigidos num PR próprio (29/12/2026)

- **Questão**: o merge do PR #298 podia fazer aparecer achados antigos no Java inteiro.
- **Opções**: 1) fazer o merge e corrigir o que aparecer, como prioridade, num PR próprio; 2) deixar o PR aberto.
- **Escolhida**: 1.

## O que o assistente escolheu pelo caminho recomendado

### Issue própria na milestone `Security and Quality` (29/12/2026)

- **Questão**: onde registrar a correção.
- **Opções**: 1) issue nova na milestone de qualidade, reaberta; ganha: segue a rule `github-tracking`, e a #297 fica como foi entregue; perde: a milestone abre de novo; 2) reabrir a #297; ganha: uma issue a menos; perde: mistura a causa (classes que faltavam) com o que ela revelou.
- **Escolhida**: 1.

### Ponteiro nulo tratado onde o valor nasce (29/12/2026)

- **Questão**: os seis `javabugs:S2259` vêm de três origens: o recibo de idempotência sem imagem (`RunItem`, `TaskItem`, `RunStatusItem`), a etapa que não está no desenho (`CandidateLookups`, `InterpreterWorkflow`) e o resultado da expressão (`TestAutomation`).
- **Opções**: 1) corrigir a origem: uma leitura do recibo que exige a imagem, uma busca de etapa que não supõe a raiz nula e o `switch` sobre o tipo selado do resultado; ganha: vale para todos que chamam, e a falha diz o que faltou; perde: mexe em três classes de base; 2) um `if` de nulo em cada linha apontada; ganha: mudança menor; perde: devolveria vazio em silêncio num estado que não deveria existir, e o próximo uso traria o mesmo achado.
- **Escolhida**: 1.
- **Por quê**: só o `board` grava recibo sem imagem (o comando que apaga o cartão), e ele já trata o caso; no `run` e no `task`, recibo sem imagem é dado corrompido, e calar seria pior do que falhar.

### `RunCompiler` e `RunParts` divididas por assunto (29/12/2026)

- **Questão**: as duas passam do limite de 20 dependências (24 e 21).
- **Opções**: 1) dividir por assunto, com nomes no padrão dos vizinhos (`RunMessageCompiler`, `CorrelationEntries`); ganha: classes menores, cada uma com um motivo para mudar; perde: diff maior; 2) tirar só o record interno, o que faria a regra tratar a classe como utilitária e não a contar; ganha: diff mínimo; perde: cala a ferramenta sem reduzir o acoplamento.
- **Escolhida**: 1.
- **Fonte**: `ClassImportCouplingCheck` do `sonar-java`, que ignora classe utilitária e conta os tipos do mesmo pacote.

### Conferência pelo relatório do analisador na máquina (29/12/2026)

- **Questão**: como provar a correção antes do merge, se o Sonar do PR só mostra achado em linha alterada.
- **Opções**: 1) rodar a análise local e ler os achados no relatório que o analisador grava, que traz os arquivos inteiros; ganha: o PR entra uma vez; perde: uma análise na máquina; 2) confiar no PR e ver a `main` depois; ganha: nada a rodar; perde: outra rodada de PR se sobrar achado.
- **Escolhida**: 1.
- **Por quê**: a rule `local-ci-first` permite a análise local para investigar achado do CI, e é a dúvida que a esteira do PR não tira.

### Compilação em três partes na máquina (29/12/2026)

- **Questão**: compilar o Java inteiro numa chamada, para a análise local, passou do teto de 4 GB do `heavy-run`, e o kernel encerrou o Gradle.
- **Opções**: 1) dividir por serviço, com um worker; ganha: cabe no teto; perde: alguns segundos a mais; 2) subir o teto; contra a rule `agent-orchestration`.
- **Escolhida**: 1.

### Tipos não resolvidos que restam: outra entrega (29/12/2026)

- **Questão**: a análise da `main` ainda avisa de tipos não resolvidos. O log detalhado mostra que são os dos testes: o `sonar.java.test.binaries` leva só as classes de teste, e a análise deles não conhece as classes principais do próprio projeto.
- **Opções**: 1) corrigir em issue própria, depois deste PR; ganha: a `main` volta a verde sem esperar, e os achados que surgirem nos testes são levantados antes do merge; perde: mais um PR; 2) corrigir aqui; ganha: um PR a menos; perde: a `main` segue vermelha enquanto se corrige um número ainda desconhecido de achados em testes.
- **Escolhida**: 1.
- **Fonte**: análise local do Java com `sonar.verbose`, que lista os tipos por arquivo, todos em `src/test`.
- **Resultado da conferência**: o relatório do analisador não traz achado nos 35 arquivos alterados, com o detector de ponteiro nulo sobre 12.201 funções. O filtro por linha alterada é do servidor (o relatório leva as linhas alteradas à parte), e a prova final é a análise da `main`.
