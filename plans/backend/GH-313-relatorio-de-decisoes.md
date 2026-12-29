# GH-313: relatório de decisões

Milestone "Maturidade do produto": correções da revisão do projeto inteiro de 29/12/2026.

## O que o mantenedor decidiu

- **29/12/2026, 18:10, o pedido**: "com o resultado do relatorio criar um milestone e o conjunto de issues corretivas para antender o principio de: "adotar os caminhos que levem o produto sempre para um grau de maturidade, robustez, performance, qualidade, segurança e outros aspectos enterprise sob velocidade de entrega, simplicidade, facilidade de manter ou qualquer outra justificativa que não esteja de acordo com principios de tornar um produto de alto nivel"".
- **29/12/2026, 18:38, a lista**: com as 39 issues à vista, e as opções criar as 39, criar só P0 e P1 (29) ou esperar a conferência dos 801 critérios, a resposta foi: "1, mas sem issue mãe, melhor issues e sub-issues por proposito/contexto".
- **29/12/2026, 18:57, a prioridade**: "preciso identificar nessas issues o que vai afetar o milestone de operação assistida e agentes operadores, estes são prioridade."
- **29/12/2026, 19:04, a ordem**: diante das opções fazer as sete correções que afetam a Operação assistida antes dela, juntar cada correção à parte que precisa dela ou esperar a conferência dos 801 critérios, a resposta foi: "3, quando concluir executar opção 1". As sete: #322, #325, #326, #334, #352, #353 e a medida de lentidão e desistência da #355. O plano delas é apresentado antes do código.
- **29/12/2026, 19:18, o aviso**: "quando for começar a execução das issues prioridade me avisar".
- **29/12/2026, 19:21, o plano**: à pergunta de aprovação do plano das sete correções (aprovar como está, só o que a Operação assistida usa ou incluir a #355 inteira), a resposta foi: "parar por aqui, salvar nota de continuidade, vou trabalhar depois em outra sessão." O plano continua sem aprovação, e nenhum código começou.
- **29/12/2026, 19:22, o envio**: "enviar para o gh o que esta pendente".

## O que foi escolhido pelo caminho recomendado

### 1. Divisão por propósito (29/12/2026, 18:39)

- **Questão**: como agrupar as 39 sem uma issue mãe única.
- **Opções**: 1) uma issue por propósito de quem usa ou opera a plataforma, com as 39 como sub-issues: ganha uma entrega que faz sentido sozinha em cada grupo; perde a leitura por gravidade, que continua no campo de prioridade. 2) os quatro temas da lista (dado e segurança, funções perdidas, escopo menor, prova e esteira): ganha nada mudar; perde, porque são a origem do achado, e não o propósito do trabalho. 3) uma issue por serviço: ganha arquivos bem separados; perde, porque a maior parte das correções atravessa serviços.
- **Escolhida**: 1, com nove issues. **Por quê**: é o que a resposta pede, por propósito e por contexto. **Fonte**: a resposta das 18:38.

### 2. Tempo por etapa fica nesta milestone (29/12/2026, 18:39)

- **Questão**: a descrição da milestone "BPMN: próximas etapas" atribui o tempo por etapa à #174, e a lista mostrada ao mantenedor não dizia isso.
- **Opções**: 1) manter a issue nova, com a referência à #174 no texto: ganha critérios próprios; perde, porque a descrição da outra milestone fica desatualizada. 2) tirar daqui e acrescentar o critério na #174: ganha um dono só; perde, porque a #174 trata de artefatos e notação do desenho, e o tempo por etapa é gestão.
- **Escolhida**: 1. **Por quê**: a lista foi confirmada com ele, e nem o texto nem os critérios da #174 o citam. **Fonte**: `gh issue view 174`, com os comentários, e a descrição da milestone 32.

### 3. Prioridade e estimativa das issues de propósito (29/12/2026, 18:39)

- **Opções**: 1) prioridade da parte mais grave e estimativa 0, como na #275 e na #285: ganha a soma certa dos pontos; perde nada que se veja. 2) somar os pontos na issue de propósito: perde, porque conta duas vezes no Project.
- **Escolhida**: 1. **Fonte**: campos da #275 e da #285 no Project 6.

### 4. Nome do plano e do relatório (29/12/2026, 18:45)

- **Questão**: a rule `decision-report` pede o nome pela issue, e esta milestone tem nove issues de propósito.
- **Opções**: 1) um plano e um relatório só, com o número da primeira (#313): ganha um lugar só para as decisões; perde, porque o nome cita uma das nove. 2) um par por issue de propósito: ganha o nome exato; perde, porque a mesma decisão teria de ser escrita em vários.
- **Escolhida**: 1. **Fonte**: a rule e o padrão da #254, que reúne oito issues num par só.

### 5. Repetição da consulta ao `access` fica na #332 (29/12/2026, 18:47)

- **Questão**: a #332, aberta na mesma hora na milestone "Access no ECS", pede repetir uma vez a consulta que falhar, e a #326 pedia a mesma nova tentativa.
- **Opções**: 1) tirar a nova tentativa da #326 e citar a #332: ganha um dono só para cada mudança; perde, porque as duas mexem nos mesmos arquivos e precisam de ordem. 2) juntar tudo na #326: ganha uma entrega só; perde, porque atrasa a frente do `access`, que já está em andamento.
- **Escolhida**: 1, com a #332 antes da #326. **Fonte**: o texto das duas issues.

### 6. Textos corrigidos depois de criar as issues (29/12/2026, 18:52)

- **Questão**: as 39 partes diziam "Conferido na `main`", e parte do que citam vem de relatório, e não de leitura do código.
- **Opções**: 1) corrigir as 39, separando o que foi lido no código do que vem de relatório, e pedir a reprodução como primeiro critério de cada defeito: ganha o grau certo de certeza; perde só a edição. 2) corrigir só as que tinham erro: perde, porque a frase continuaria larga demais nas outras.
- **Escolhida**: 1. Mudaram também a #355 (o que foi medido no contraste e o que se sabe das janelas) e a #318 (a divisão do motor é a exceção da ordem por prioridade). As 77 citações de arquivo existem na `main`, conferidas por programa. **Fonte**: `plans/backend/13-relatorio-de-decisoes.md`, linhas 3150 e 3247 a 3251.

### 7. O que afeta a Operação assistida e os Agentes operadores (29/12/2026, 19:01)

- **Questão**: quais das 39 correções entram antes das milestones 35 e 36.
- **Opções**: 1) só as que mudam o que uma parte entrega ou que fariam o serviço novo nascer com o defeito: ganha uma lista curta; perde, porque as que mexem nos mesmos arquivos pedem ordem combinada. 2) também as que mexem nos mesmos arquivos ou telas: ganha menos conflito; perde, porque quase dobra o que se faz antes (nove issues, 99 pontos).
- **Escolhida**: 1. Antes da 35, sete issues (53 pontos). Antes da 36, mais seis: #323, #324, #327, #329, #344 e #348 (55 pontos). **Por quê**: as outras nove não mudam o resultado das duas milestones. **Limite**: a #326 espera a #332. **Fonte**: escopo das issues #276 a #282 e #286 a #294, planos em `GH-275-partes/` e `GH-285-partes/`, e os contratos do `access`, do `process` e do `task` na `main`.

### 8. Quatro pacotes, com o recorte confirmado (29/12/2026, 19:19)

- **Questão**: como agrupar as sete correções em PRs.
- **Opções**: 1) quatro pacotes por parte do sistema, com a #322, a #326, a #334, a #352 e a #353 inteiras, a #325 em duas partes e só a medida da #355: ganha uma esteira por pacote, e só um deles espera a outra sessão; perde, porque a #325 e a #355 fecham em mais de um PR. 2) a #355 inteira: perde, porque passa do que foi confirmado; fica como opção para o mantenedor. 3) sete PRs, um por issue: perde, porque são sete esteiras, contra a rule `local-ci-first`.
- **Escolhida**: 1. **Fonte**: a resposta das 19:04, que cita "a parte de medida da #355", as mensagens da outra sessão às 18:58 e às 19:12, e `GH-313-antes-da-operacao-assistida.md`.

### 9. Dependências no GitHub (29/12/2026, 19:16)

- **Questão**: quais "bloqueada por" gravar.
- **Opções**: 1) só as das sete correções com as partes da 35 e com a #331 e a #332: ganha o que a ordem aprovada pede. 2) também as da 36: ganha o quadro inteiro; perde, porque a ordem dela não foi pedida ainda.
- **Escolhida**: 1. Doze dependências gravadas e relidas. As duas da #325 com a #331 e a #332 saíram às 19:20, porque só a parte do `access` espera, e a do `process` pode começar. **Fonte**: a resposta das 19:04 e a rule `github-tracking`.

### 10. Duas branches para o que estava só na máquina (29/12/2026, 19:25)

- **Questão**: como enviar o que estava pendente, que mistura a Operação assistida, parada, com os documentos desta milestone.
- **Opções**: 1) duas branches: a `feat/GH-276-assistance-base` com o que é da 35 e a `docs/GH-313-product-maturity`, a partir da `main`, com estes documentos e a regra do idioma: ganha, porque o primeiro pacote nasce da segunda sem carregar a 35; perde um pouco de tempo na separação. 2) tudo na branch da 35: ganha um envio só; perde, porque os documentos ficariam presos a uma entrega que volta por último. 3) deixar de fora os moldes do serviço, que ainda não compilam: perde, porque o pedido foi enviar o que está pendente.
- **Escolhida**: 1, com os moldes num commit próprio, que diz que eles ainda não compilam e é refeito antes do PR da 35. Sem PR, a esteira não roda. Os arquivos da revisão continuam só na máquina: o git os ignora, eles trazem as falas do mantenedor, e o repositório é público. **Fonte**: `git status`, a visibilidade do repositório no GitHub e a rule `session-continuity`.
