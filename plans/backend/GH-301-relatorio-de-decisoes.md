# GH-301: relatório de decisões

Plano: [GH-301-testes-java-no-sonar.md](./GH-301-testes-java-no-sonar.md).

## O que o mantenedor decidiu

### Corrigir a #301 antes do `access` no ECS (29/12/2026)

- **Opções**: 1) a #301 agora, num PR só; 2) o escopo do `access` primeiro.
- **Escolhida**: 1.

## O que foi escolhido pelo caminho recomendado

### Medir antes de ligar os tipos na esteira (29/12/2026)

- **Questão**: a correção da esteira é de uma linha, mas pode mostrar achados antigos, e o Sonar do PR só mostra os das linhas alteradas.
- **Opções**: 1) medir na máquina, com a mesma configuração, antes do PR; ganha: a lista completa antes do merge; perde: 8 minutos de análise local; 2) ligar e corrigir o que a `main` mostrar; ganha: começa na hora; perde: a `main` vermelha outra vez, como na #299.
- **Escolhida**: 1. A medição achou 283 achados em 140 arquivos de teste.

### Medição sem enviar nada ao Sonar (29/12/2026)

- **Questão**: a análise completa só existe para a `main`, e uma análise local enviada mudaria o resultado dela.
- **Opções**: 1) o scanner fala com uma passagem local que só repassa leituras e recusa envios; ganha: nenhum efeito no projeto; perde: um programa temporário de cerca de 80 linhas, fora do repositório; 2) enviar como outra branch; perde: cria uma branch no Sonar; 3) analisar como PR; perde: o analisador pula os arquivos sem mudança.
- **Escolhida**: 1.
- **Fonte**: o log da passagem mostra só dois envios, os dois recusados (`/analysis/analyses` e `/analysis/scanner-status`).
- **Limite**: a análise parou depois de achar tudo, na etapa de autoria das linhas, porque falta um objeto no git local. O nome de cada arquivo saiu da ordem de indexação do log, conferida contra a análise do PR #300.

### Classes principais nas bibliotecas dos testes (29/12/2026)

- **Questão**: em qual propriedade informar as classes principais aos testes.
- **Opções**: 1) `sonar.java.test.libraries`, como faz o plugin oficial para Gradle; 2) `sonar.java.test.binaries`; perde: essa propriedade é das classes de teste, e o analisador passaria a tratar as principais como teste.
- **Escolhida**: 1.
- **Fonte**: `SonarTask.resolveSonarJavaTestLibraries` do `sonar-scanner-gradle`; na medição, o aviso de tipos não resolvidos sumiu.

### Forma da correção do `S5778` nos testes (29/12/2026)

- **Questão**: a regra quer uma só chamada dentro do `assertThrows`, para o teste dizer qual delas lança. São 241 casos em 113 arquivos, de dois tipos: a espera de um `Uni` e a chamada síncrona.
- **Opções**: 1) deixar no lambda só a chamada que deve lançar, com o `Uni` ou os argumentos montados antes; ganha: um argumento que falhe deixa de passar por acerto; perde: mais uma linha em parte dos testes; 2) um auxiliar que recebe a ação inteira (`Supplier`); perde: cala a regra sem dizer qual chamada lança; 3) desligar a regra nos testes; perde: esconde o problema.
- **Escolhida**: 1.
  - Espera de um `Uni`: o `assertFails` do apoio de testes do módulo. Os núcleos de `access`, `board`, `run` e `task` já tinham um que confere também o código do erro, e ele é usado onde o teste sabe o código. Os apoios do `board` e do `process` (núcleo) e os das persistências ganham a forma que só devolve o erro. No `integration`, o apoio comum fica em `testFixtures`, que não tem o JUnit; ali o teste guarda o `Uni` e usa o `awaitResult` que já existe.
  - Chamada síncrona: os argumentos viram variáveis locais com nome.
  - Método que lança já na chamada, antes de devolver o `Uni` (listagens com cursor inválido): a chamada fica no lambda, sem a espera.
- **Fonte**: a implementação da regra no `sonar-java` e os métodos de produção, lidos um a um nos casos com cursor.

### O que os testes sem verificação passam a verificar (`S2699`, 29/12/2026)

- **Questão**: 16 testes só chamavam o código, e qualquer resultado sem exceção passava.
- **Opções**: 1) verificar o efeito que o nome do teste promete, e usar `assertDoesNotThrow` só onde o efeito é justamente aceitar; ganha: o teste falha se a gravação mudar; perde: mais linhas; 2) `assertDoesNotThrow` em todos; perde: cala a regra e continua sem conferir a gravação.
- **Escolhida**: 1.
  - Gravações do `integration` no DynamoDB (9 testes): o apoio `MockedDynamo` devolve o pedido enviado, e o teste confere a chave, o item, a revisão esperada, o contador e o recibo.
  - `TaskFormTest`: a decisão aceita volta igual à enviada.
  - `FlociExternalSignalTest`: o sinal recusado devolve a linha vazia de quem já registrou a recusa (`InboxRoute.OWN_LINE`).
  - Permissões do `access`, fim das sessões no Cognito e a fila de exclusão sem execuções: aceitar sem erro é o próprio efeito, e o teste o diz com `assertDoesNotThrow`.

### Constante de produção conferida contra o valor esperado (`S3415`, 29/12/2026)

- **Questão**: a regra acusa argumentos trocados quando o valor obtido é uma constante e o esperado não é. Nos 4 casos, a ordem está certa: a constante é o que se testa.
- **Opções**: 1) dar nome de constante ao valor esperado (ou comparar o número, na versão da semântica); ganha: a ordem continua dizendo a verdade; 2) trocar os argumentos; perde: a mensagem de falha chamaria de esperado o valor que está errado.
- **Escolhida**: 1.

### Conferir os testes com uma segunda medição, uma vez, no fim (29/12/2026)

- **Questão**: o Sonar do PR só mostra as linhas alteradas, e um achado que a correção pulasse só apareceria na `main`.
- **Opções**: 1) repetir a medição local uma vez, com tudo corrigido; ganha: prova os 283 e mostra achado novo; perde: cerca de 10 minutos; 2) deixar a `main` mostrar; perde: a `main` vermelha outra vez.
- **Escolhida**: 1.
- **Resultado**: nenhum dos 283 achados e nenhum aviso de tipos não resolvidos. A correção tinha criado 3 achados de `S1612` (um lambda que virou uma chamada só), trocados por referência de método; o Sonar do PR confere essas linhas, sem uma terceira medição. Sobram os 2 `S1168` de produção, já aceitos no Sonar.

### Testes que só rodam no Floci (29/12/2026)

- **Questão**: 11 arquivos `Floci*` mudaram, e a esteira só os compila.
- **Opções**: 1) conferir pela leitura do código de produção que a falha vem pelo `Uni`, e não na chamada, e deixar a execução para a próxima conferência no Floci; ganha: não sobe o ambiente por uma mudança de forma; perde: a prova de execução fica para depois; 2) subir o Floci agora; perde: o ambiente inteiro no ar para uma mudança que não toca produção.
- **Escolhida**: 1, dita no corpo do PR.
- **Fonte**: `DynamoWorkspaces.delete`, `DynamoInboundAcceptances.accept`, `CardLinkWrites.relate` e `ResolveGrants.execute`.
