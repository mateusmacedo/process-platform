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
- **29/12/2026, 22:31, o início**: executar a [Operação assistida](https://github.com/mateusmacedo/process-platform/milestone/35) e as issues desta milestone que a afetam, "a partir do primeiro passo desmarcado, um passo por vez, marcando o progresso e o Registro no próprio plano", com as decisões que bloqueiam trazidas antes, uma por vez. O trabalho é de um time de cinco: arquiteto, backend, frontend, testes e infraestrutura, cada um só nos arquivos do seu escopo, com a revisão dos contratos entre eles no fim.
- **29/12/2026, 22:34, o escopo**: entre as sete como planejado, só o que a Operação assistida usa e as sete com a #355 inteira, a resposta foi: "As sete, como planejado".
- **29/12/2026, 22:40, commit, push e PR**: entre commit, push e PR, só commit e push ou perguntar em cada um, a resposta foi: "Commit, push e PR", nas branches dos quatro pacotes e na da Operação assistida. O merge continua pedindo a autorização dele.
- **30/12/2026, 00:51, o espaço ativo**: "a seleção de workspace é global devendo restringir o escopo de dados do quadro aos processos, quando entro com admin sofro com isso o workspace ativo deve estar disponivel no menu do usuario pois workspace é o contexto e universo dos dados, hj não é assim precisa mudar, seguir o rito do projeto com issues e colocar em uma milestone adequada, executar junto pois fazer agora e menos impacto". O arquiteto foi avisado, a pedido dele; o escopo está em confirmação.
- **30/12/2026, 01:02, o escopo do espaço ativo**: além da troca no menu do usuário e dos dados restritos ao espaço ativo, a resposta foi: "Espaço no endereço, Busca e último usado, Último espaço por pessoa, nome sempre visivel no footer". A opção oferecida para o nome era ao lado do avatar; vale o rodapé. Issue [#365](https://github.com/mateusmacedo/process-platform/issues/365).
- **30/12/2026, 00:59, o que para num espaço excluído**: entre todas as automações do quadro, as automações mais a fila de vagas e só o que a #322 lista, a resposta foi: "Automações e fila de vagas". Entram `RunAutomations` e `ReconcileCapacityWaits`.
- **30/12/2026, 01:10, a limpeza do trace em Go**: entre criar a primeira lib Go em `packages/` e repetir o código nos dois serviços, a resposta foi: "Criar a lib Go".
- **30/12/2026, 01:23, git da #365**: entre commit, push e PR e só commit local, a resposta foi: "Commit, push e PR". O merge continua com ele.
- **30/12/2026, 01:23, o intervalo da automação por fato**: entre aceitar que um cartão do espaço excluído ainda mude até o aviso chegar e consultar o `access` a cada automação, a resposta foi: "Aceitar o intervalo" (entrada 17).

### Critério de escolha até o fim da entrega (30/12/2026, 02:11)

- **Decisão do mantenedor**: seguir até concluir a Operação assistida e o que ela precisa da Maturidade do produto, adotando sempre o caminho de maior maturidade, robustez, desempenho, qualidade e segurança. Velocidade de entrega, simplicidade e facilidade de manter não justificam a opção mais fraca. Cada escolha é registrada. O merge continua pedindo autorização.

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

### 11. Branch do pacote 1 (29/12/2026, 22:35)

- **Questão**: de onde nasce a branch do pacote 1 e como pô-la em dia com a `main`.
- **Opções**: 1) `fix/GH-322-deleted-workspace-and-trace`, a partir da `docs/GH-313-product-maturity`, com rebase na `main`: ganha os documentos da milestone no primeiro PR; perde, porque os dois commits de documento mudam de SHA. 2) a partir da `main`, com os documentos num PR à parte: perde, porque é uma esteira a mais só para texto.
- **Escolhida**: 1. O único conflito, no índice `plans/backend/README.md`, ficou com o arquivo da `main` mais a linha da #313. **Fonte**: a entrada 10, `git merge-tree` e `git diff origin/main` do arquivo, com uma linha acrescentada.

### 12. Situação das issues no Project (29/12/2026, 22:36)

- **Questão**: quais issues passam para `In Progress`.
- **Opções**: 1) a #322 e a #334 com as mães delas, #313 e #314: ganha a mãe coerente com a parte em andamento. 2) só as duas partes: perde, porque a mãe ficaria em `Todo` com parte começada.
- **Escolhida**: 1, com `Start date` em 29/12/2026. **Fonte**: rule `github-tracking`.

### 13. Acesso passa a ser o segundo pacote (29/12/2026, 22:33)

- **Questão**: a ordem dos pacotes, com a #331 e a #332 já na `main`.
- **Opções**: 1) o pacote 4 em segundo lugar, levando com ele a lib comum da chave (passo 2.3): ganha a liberação da #276, que espera a #322, a #326 e a #334; perde, porque o passo 2.3 muda de pacote. 2) a ordem numérica: perde, porque a base da Operação assistida esperaria os quatro.
- **Escolhida**: 1, apresentada ao mantenedor na pergunta do escopo. **Fonte**: o plano ("o pacote 4 passa para a frente assim que a #332 entrar") e as dependências gravadas na entrada 9.

### 14. Como o time trabalha (30/12/2026, 00:48)

- **Questão**: o pedido é de cinco agentes; a rule `agent-orchestration` limita a três ao mesmo tempo.
- **Opções**: 1) os cinco papéis, com até três ativos por vez e cada um aberto quando o passo dele chega: cumpre as duas; perde um pouco de paralelismo. 2) os cinco ao mesmo tempo: perde, porque passa do limite que existe por falta de memória na máquina.
- **Escolhida**: 1. O arquiteto desenha primeiro; o frontend entra no pacote de acesso, porque o primeiro não tem tela. As libs de `packages/` ficam com o backend, porque o pedido não as atribui e elas são código dos serviços. A validação pesada e os commits ficam com quem orquestra. **Fonte**: o pedido das 22:31 e a rule `agent-orchestration`.

### 15. Onde entra o espaço ativo (30/12/2026, 01:03)

- **Questão**: milestone, issue mãe e pacote da #365.
- **Opções**: 1) milestone "Maturidade do produto", sob a #320 (experiência do painel), num pacote próprio, o 5: ganha uma esteira só dela e pode andar com o pacote 1, que não tem tela; perde, porque a parte do `access` cruza com o pacote 4 e pede ordem combinada. 2) dentro de um dos quatro pacotes: perde, porque atrasa a correção que ele já trazia. 3) milestone própria: perde, porque a rule `scope-confirmation` pede uma milestone por recurso, e a #320 já trata do painel.
- **Escolhida**: 1, apresentada ao mantenedor na pergunta do escopo. Prioridade P1 e 13 pontos, pelo endereço em todas as telas e pela mudança em três projetos. **Fonte**: o pedido das 00:51, que manda executar junto, e a #320.

### 16. Pedido de início que chega depois da exclusão (30/12/2026, 01:11)

- **Questão**: o `run` aceita `run.start-requested.v1` depois de cancelar as execuções do espaço (`StartRequestedRoute` e `RecordRunStart.java:60-93` não conferem o espaço), e ninguém cancela a execução nova.
- **Opções**: 1) o `run` grava a própria marca ao consumir `workspace.deleted.v1`, antes de cancelar, e o início confere a marca e a situação no `access`: ganha a ordem invertida e o intervalo; perde uma leitura e uma consulta por início pedido. 2) conferir só em quem pede (`board`): perde, porque o pedido que já estava na fila passa. 3) issue à parte: perde, porque a #322 pede que o espaço excluído deixe de ter efeito em todos os serviços.
- **Escolhida**: 1. **Fonte**: `GH-313-levantamento/retornos/conferencia-pacote-1-2.md` e a #322.

### 17. O `access` fora do ar no caminho do stream do `board` (30/12/2026, 01:11)

- **Questão**: a consulta ao `access` dentro do `OutboxFacts` (stream do DynamoDB, 5 tentativas e depois a fila de falhas) seguraria o lote e perderia automações de espaços ativos.
- **Opções**: 1) automação por fato confere só a marca local; a admissão de ocorrência, sem resposta do `access`, deixa a espera para o reconciliador: ganha que uma queda do `access` não para o quadro de ninguém; perde que, entre a exclusão e a chegada do evento, uma automação ainda pode mexer num cartão do espaço excluído. O que sai do quadro continua barrado no próprio efeito: execução no `run`, webhook e entrada no `integration`. 2) consultar o `access` em cada fato e falhar o registro: ganha o intervalo inteiro; perde automações de espaços ativos quando o `access` cai. 3) consultar e seguir sem resposta: perde, porque age sem saber.
- **Escolhida**: 1, a relatar ao mantenedor. **Fonte**: `GH-313-levantamento/retornos/conferencia-pacote-1-2.md` (`OutboxFacts.java:96` e `:166-190`).

### 18. O desenho do espaço ativo (30/12/2026, 01:14)

As opções completas de cada item estão em `GH-313-levantamento/desenho-espaco-ativo.md`.

- **Questão**: o que o desenho da #365 deixou em aberto.
- **Nome no endereço**: 1) `espaco`, em português como o `processo` que já existe; 2) `workspace`, como o código. **Escolhida**: 1, porque é o que a pessoa vê.
- **Últimos usados**: 1) na conta, até 5, junto do último; 2) só o último na conta e os demais no navegador. **Escolhida**: 1, uma lista só, igual em qualquer navegador.
- **Chave de idempotência na rota que guarda a escolha**: 1) com chave, como o vizinho e a #325; 2) sem chave, como exceção. **Escolhida**: 1, porque a #325 pede a chave em toda rota que grava.
- **Ordem com o pacote 4 (acesso)**: 1) o backend do pacote 4 antes, e as telas da #365 em paralelo no que não depende dele; 2) a #365 inteira antes. **Escolhida**: 1, porque a chave da rota nova vem da lib que o pacote 4 cria.
- **Fonte**: o desenho do arquiteto, seções 3, 4 e 6.

### 19. O nome dos spans da AWS depois da limpeza na origem (30/12/2026, 01:25)

- **Questão**: a regra de nome do coletor preserva `DynamoDb.Query` quando existe `rpc.method`, e essa chave não está na lista das 25. Limpando na origem, ela some antes de chegar ao coletor, e o span vira `POST`.
- **Opções**: 1) `rpc.method` entra na lista única, a 26ª chave, e a regra de nome da origem ganha a mesma exceção do coletor: ganha que o nome da operação continua no trace; perde que mais uma chave passa a ser guardada, com o nome da operação do SDK, sem dado de pessoa. 2) mudar a condição nos dois lados, sem a chave: perde, porque sobra só o nome do span para distinguir a chamada da AWS de um pedido HTTP comum. 3) aceitar o nome `POST`: perde, porque o trace deixa de dizer qual operação foi feita.
- **Escolhida**: 1. **Fonte**: `GH-313-levantamento/retornos/conferencia-pacote-1-3.md` (`collector.yaml`, `transform/scrub`).

### 20. O que mais o `run` recusa num espaço excluído (30/12/2026, 01:32)

- **Questão**: além do início pedido (entrada 16), o `run` cria execução ou efeito por três caminhos: subprocesso (`RecordChildRun`), migração (`MigrationConductor`) e ativação de início por agenda ou evento (`ActivateStartSubscriptions`). É a D20 do desenho.
- **Opções**: 1) conferir nos quatro: ganha que nada nasce depois do cancelamento; perde três pontos a mais a mudar e testar. 2) só no início pedido: perde, porque um subprocesso ou uma ativação que chegue depois do cancelamento fica vivo, sem ninguém para cancelar.
- **Escolhida**: 1, porque a #322 pede que o espaço excluído deixe de ter efeito em todos os serviços. Condição: antes de recusar o subprocesso, conferir no workflow como a execução mãe reage; a recusa não pode virar repetição sem fim nem prender o cancelamento dela. **Fonte**: `desenho-pacote-1.md`, seção 1.8, e o pedido de aval do backend.

### 21. Decisões do desenho do pacote 1 adotadas (30/12/2026, 01:32)

As opções de cada uma estão em `GH-313-levantamento/desenho-pacote-1.md` (D1 a D21).

- **Adotadas**: D1 a D19 e D21, como o arquiteto recomendou. Os manifestos ficam com o devops (D16), menos os do passo 0, que foram com o backend para o código compilar, e as travas, que ficam com quem orquestra.
- **A consulta ao `access`** (D1) segue o critério da #322, que pede a conferência no momento do efeito. O mantenedor aceitou o intervalo só para a automação por fato, com processo novo, webhook e evento externo barrados mesmo nele (01:23).
- **Desvio do plano no passo 1.5** (D7): a checagem reconhece o serviço por três sinais e não infere "saída para fora". O limite vai escrito no ADR.
- **Escapam, a relatar ao mantenedor**: uma execução já aberta pode chamar atividades até o evento chegar, e um pedido de integração em voo no instante da exclusão pode deixar uma credencial de máquina órfã, cujas mensagens são recusadas.

### 22. A consulta ao `access` nos consumidores não repete na hora (30/12/2026, 01:33)

- **Questão**: o desenho mandava usar o `UnansweredQueries` nos consumidores, e ele mora na `rest-errors`, que traz o servidor REST e o validador para Lambdas sem HTTP.
- **Opções**: 1) tirar a repetição dos consumidores: ganha pacote menor e uma peça a menos; perde uma segunda tentativa imediata, e a mensagem espera a reentrega. 2) mover o `UnansweredQueries` para a `machine-client`: perde, porque cinco serviços HTTP o usam e a `machine-client` exige na partida um segredo que `board`, `run` e `process` não têm. 3) aceitar o servidor REST nos consumidores: perde, porque aumenta o pacote e a partida a frio.
- **Escolhida**: 1. A fila reentrega, a varredura e o reconciliador repetem na rodada seguinte, e a entrega de webhook volta sem gastar tentativa. Na API do `integration` a repetição continua. **Fonte**: `retornos/backend-1-0.md`, item 1, `packages/rest-errors/build.gradle` e a busca dos usos do `UnansweredQueries`.

### 23. Desenho do pacote do acesso (30/12/2026, 01:37)

- **Questão**: D1 a D9 e as dúvidas Q1, Q3 e Q4 do `GH-313-levantamento/desenho-acesso.md`. As opções de cada uma estão no desenho.
- **Validade do recibo (Q1)**: 24 horas, como `process` e `integration`. A alternativa, 30 dias, guardaria nome e e-mail por mais tempo sem reentrega de fila que a justifique.
- **Outros serviços na lib (Q3)**: ficam fora deste pacote, porque o escopo aprovado da #325 aqui é a parte do `access`; a checagem os lista como pendentes. Abrir ou não a issue é decisão do mantenedor.
- **BFF na checagem (Q4)**: fora, porque as cinco rotas são de login, senha e telemetria. A alternativa, marcá-las como dispensadas no contrato, só acrescentaria anotação.
- **D1 a D9**: adotadas como estão, sujeitas ao que o desenho marca como não conferido.
- **Em aberto com o mantenedor**: Q2 (conta criada no provedor e não registrada) e Q5 (o que o `run/worker` faz com o `access` fora). Nenhuma trava o pacote 1.
- **Fonte**: `desenho-acesso.md`, seções 1, 2, 4, 5 e 8.

### 24. Reação do `run` à recusa por espaço excluído (30/12/2026, 01:40)

- **Questão**: como está, a execução mãe repetiria sem fim o início de um filho recusado, e as filas do `run` levariam a recusa até a DLQ.
- **Opções**: 1) falha não repetível na atividade, tratada pela mãe sem criar o filho, e as filas confirmando a mensagem recusada. 2) deixar repetir até o cancelamento chegar, com ruído na DLQ e no log por um caso esperado.
- **Escolhida**: 1, no passo 1.3. **Fonte**: `retornos/backend-1-0.md`, "Leitura para o 1.3" (`InterpreterWorkflow.java:2863`, `RunActivityCalls.java:61-66`, `InboxPoller.java:247-251` e `320-326`).

### 25. Menu e rodapé durante a recusa de um endereço alheio, na #365 (30/12/2026, 01:40)

- **Questão**: na recusa, o menu e o rodapé continuam no espaço da aba ou no primeiro; o desenho dizia que o painel não cai no primeiro.
- **Opções**: 1) manter: a área de conteúdo mostra só a recusa, e a pessoa sai dela pelo menu. 2) esvaziar menu e rodapé: segue o desenho à letra, mas tira a saída da tela.
- **Escolhida**: 1. Nenhum dado aparece, e o que o desenho queria evitar, abrir outro espaço como se fosse o pedido, não acontece. **Fonte**: `retornos/frontend-365-1.md`.

### 26. Onde a perda de acesso é percebida, na #365 (30/12/2026, 01:43)

- **Questão**: a releitura da sessão num 403 cobre `/panel-api`, mas não a leitura do diretório em `/access/workspaces/{id}`.
- **Opções**: 1) só `/panel-api`, num ponto único do cliente. 2) incluir `/access`: cobre também o diretório, mas esse cliente atende a administração de outros espaços, em que o 403 é esperado.
- **Escolhida**: 1. Quadro, processos, execuções e tarefas passam por `/panel-api`. **Fonte**: `retornos/frontend-365-1.md`, "Releitura no 403".

### 27. Quem apaga o client do provedor na exclusão do espaço (30/12/2026, 02:00)

- **Questão**: a D15 do desenho movia o `CognitoMachineClients` da API para a `integration-persistence`, o que quebraria três classes de teste e levaria a extensão do Cognito para a lib.
- **Opções**: 1) um adaptador só de apagar no `integration-consumer`, que já declara o Cognito; perde: duas classes falam com o mesmo provedor. 2) mover para a lib, com mudança de testes e manifestos; perde: a API e o consumidor passam a levar as operações um do outro.
- **Escolhida**: 1. O consumidor fica só com a operação que a permissão dele concede (`cognito-idp:DeleteUserPoolClient`). **Fonte**: aviso do backend no passo 1.2 e `apps/backend/integration/consumer/serverless.yml`.

### 28. Convite interrompido no meio, no pacote do acesso (30/12/2026, 02:11)

- **Questão**: Q2 do desenho. A conta foi criada no provedor, e o registro no `access` falhou.
- **Opções**: 1) a repetição adota a conta que já existe, se o e-mail estiver confirmado; perde: mais um caminho a testar. 2) responder `409` e resolver à mão no provedor; perde: depende de uma pessoa com acesso ao provedor.
- **Escolhida**: 1, pelo critério de escolha acima. A adoção exige e-mail confirmado e conta sem pessoa registrada, e fica no log. **Fonte**: `GH-313-levantamento/desenho-acesso.md`, seção das questões.

### 29. O `run/worker` com o `access` fora do ar (30/12/2026, 02:11)

- **Questão**: Q5 do desenho. Hoje o worker desiste depois de 5 tentativas e abre a etapa sem candidatos.
- **Opções**: 1) distinguir a indisponibilidade e esperar só por ela, com as 5 tentativas para o resto; perde: a etapa demora enquanto o `access` não volta. 2) manter como está; perde: tarefa aberta sem ninguém para responder.
- **Escolhida**: 1, pelo critério de escolha acima. A espera precisa de intervalo crescente com teto, e de medida e alerta, para não ficar parada em silêncio. **Fonte**: a mesma seção e o critério de aceite da #326.

### 30. Como o Status das issues deixa de depender de lembrança (30/12/2026, 02:14)

- **Questão**: a #325, a #326 e a #320 estavam em trabalho e seguiam em `Todo`. O mantenedor apontou, e não era a primeira vez.
- **Opções**: 1) corrigir à mão e reforçar a rule; perde: é o que já falhou. 2) marcar por gancho do git, no commit; perde: não alcança o levantamento e o desenho, que foi o caso agora. 3) marcar na gravação da nota de continuidade, obrigatória a cada marco, com as issues declaradas e as das worktrees; perde: a gravação passa a depender do GitHub.
- **Escolhida**: 3, com a nota gravada antes de falar com o GitHub e a falha visível no fim. Issue #366, no PR do pacote 1. **Fonte**: `tools/ai/session-note.mjs` e a rule `github-tracking`.

### 31. Revisão do que o backend escreveu nos passos 1.2 e 1.3 (30/12/2026, 02:16)

- **Questão**: aceitar a correção do espaço excluído como veio ou devolver os pontos fracos dela.
- **Opções**: 1) aceitar, porque os testes do núcleo passam, e anotar os pontos; perde: credencial viva dada como apagada se o pool estiver errado, aviso sem o efeito, leitura repetida por fato, migração retomada para sempre. 2) devolver tudo numa lista só; perde: mais uma rodada.
- **Escolhida**: 2, pelo critério de escolha do mantenedor. Pontos: confirmar que o pool existe antes de dar o client por apagado; porta só de apagar no consumidor; `effect` no aviso de `access` sem resposta; recusa de automação sem leitura a mais; estado final para a migração recusada; prova de que a mãe sem filha termina no cancelamento.
- **Aceito como veio**: não marcar versão no `InterpreterWorkflow`, porque o caminho novo depende de um tipo de falha que nenhum histórico gravado tem.
- **Fonte**: `GH-313-levantamento/retornos/backend-1-2.md`, `CognitoClientRemoval` e `InterpreterWorkflow.startChild`.

### 32. O Status da própria issue, além do Project (30/12/2026, 02:22)

- **Questão**: a entrada 30 automatizou só o Status do Project; o da própria issue seguia em `Todo` nas nove issues em andamento da entrega, e o mantenedor apontou.
- **Opções**: 1) acertar as nove à mão; perde: volta a acontecer. 2) o programa gravar os dois; perde: divergência criada por outro caminho não aparece. 3) gravar os dois e, a cada gravação da nota, comparar todas as issues abertas, com erro quando divergem; perde: uma leitura a mais no GitHub por gravação.
- **Escolhida**: 3, pelo critério de escolha do mantenedor. A criação de issue também grava os dois.
- **Falha reconhecida**: o assistente disse que as issues estavam corrigidas tendo olhado só o Project. A rule passa a exigir a conferência dos dois antes de dizer que estão em dia.
- **Fonte**: `issue-progress.mjs --check` sem divergência nas issues abertas; campo `status` da issue na API do GitHub.

### 33. Voltar e avançar do navegador com rascunho não salvo, na #365 (30/12/2026, 02:25)

- **Questão**: voltar ou avançar para um endereço de outro espaço troca sem perguntar, e o rascunho se perde.
- **Opções**: 1) manter e documentar a limitação; perde: trabalho da pessoa. 2) a mesma pergunta da troca pelo diálogo (Cancelar, Salvar e trocar, Trocar sem salvar), com a tela atual montada até a resposta e o endereço devolvido no cancelamento; perde: mais código no tratamento do histórico.
- **Escolhida**: 2, pelo critério de escolha do mantenedor: perder trabalho em silêncio não é aceitável.
- **Fonte**: `GH-313-levantamento/retornos/frontend-365-1.md`, linha 56.

### 34. O que a sessão mostra quando o endereço pede um espaço sem acesso, na #365 (30/12/2026, 02:25)

- **Questão**: na recusa, o menu, o rodapé e a aba assumem outro espaço da pessoa.
- **Opções**: 1) manter; ganha: menu utilizável; perde: o rodapé diz um espaço que a pessoa não escolheu, e o próximo clique age nele. 2) sessão sem espaço ativo na recusa: a tela de recusa oferece a escolha, o menu do usuário e a saída continuam, e nada é gravado na aba; perde: um estado a mais na sessão.
- **Escolhida**: 2, contra a recomendação do frontend, pelo critério de escolha do mantenedor: o espaço é o contexto dos dados e nunca muda sem a pessoa escolher.
- **Fonte**: `GH-313-levantamento/retornos/frontend-365-1.md`, linha 47.

### 35. Ordem de implantação da chave de repetição no `access` (30/12/2026, 02:29)

- **Questão**: o `access` novo exige a chave, e o painel antigo não a manda; o desenho pede que os três subam juntos.
- **Opções**: 1) subir juntos; perde: toda gravação falha enquanto a troca não termina, e voltar um obriga a voltar os três. 2) painel e BFF primeiro, já com a chave, e depois o `access` que a exige; perde: um passo a mais. 3) `access` que aceita sem chave por um tempo; perde: caminho sem proteção em produção e mais um passo para retirá-lo.
- **Escolhida**: 2, pelo critério de escolha do mantenedor. O qa prova que o `access` atual aceita o pedido com a chave sem mudar de resultado. Voltar atrás é na ordem inversa: primeiro o `access`. A aba aberta com o painel antigo recebe a mensagem que pede para recarregar.
- **Fonte**: `GH-313-levantamento/desenho-acesso.md`, seção 7, "Implantação".

### 36. O pedido em voo na hora da exclusão do espaço (30/12/2026, 02:32)

- **Questão**: um pedido já autorizado quando o espaço é excluído pode gravar uma integração ligada, com uma credencial de máquina viva. O desenho propunha aceitar o resíduo e só registrá-lo no ADR 0046.
- **Opções**: 1) aceitar; perde: credencial ativa de um espaço que não existe, sem ninguém para apagar. 2) varredura que procura credenciais órfãs; perde: mais um agendamento, e a credencial vive até a rodada. 3) a gravação exige, na mesma transação, que a marca de encerramento não exista, e o encerramento lê com consistência forte depois de gravar a marca; perde: uma condição a mais por gravação.
- **Escolhida**: 3, pelo critério de escolha do mantenedor. Ou a gravação entra antes da marca, e o encerramento a encontra, ou é recusada, e a criação já apaga a credencial na falha.
- **Fonte**: `CreateInboundIntegration.create` e `deleteClientAndFail`; `GH-313-levantamento/desenho-pacote-1.md`, seção 1.5.

### 37. Desenho do pacote 2: exemplo da simulação, revisões, chave e medida (30/12/2026, 02:34)

- **Questão 1, validade do conjunto de exemplo**: 1) 90 dias desde a última gravação, com exclusão à mão; perde: o exemplo parado some. 2) sem validade; perde: dado pessoal de espaço excluído guardado para sempre. 3) sem validade, com consumidor da exclusão no `process`; perde: fila e função a mais, e ainda sem prazo para o espaço vivo. **Escolhida**: 1, porque dado que pode ser pessoal precisa de prazo; a tela avisa.
- **Questão 2, pedido repetido com o primeiro em andamento**: 1) sem reserva: uma transação ganha, e a outra devolve o mesmo resultado; perde: segredo e documento gravados duas vezes e desfeitos. 2) reserva com prazo; perde: chave presa depois de uma queda, e recibo fora da transação, contra o ADR 0032. **Escolhida**: 1, porque registro e recibo nunca se separam. Falha ao desfazer sai em nível de erro, com o id e sem o segredo.
- **Questão 3, restante da #355**: 1) fica na #355, aberta; 2) entra agora; perde: o escopo confirmado pelo mantenedor. **Escolhida**: 1.
- **Aceitas como vieram**: as decisões P1 a P8 do desenho, inclusive BFF antes do painel, e o painel antes do `process` que exige a chave.
- **Fonte**: `GH-313-levantamento/desenho-pacote-2.md`, seções 9 e 10.

### 38. Desenho do pacote 3: formulários (30/12/2026, 02:36)

- **Questão 1, teto da conferência por API no grupo**: 1) lote com até 50 valores distintos por decisão, e erro que diz quantos são; perde: 50 linhas com dois subcampos conferidos e tudo diferente não passam. 2) lote que aceita o veredito guardado; perde: conclui com veredito velho. 3) decisão assíncrona; perde: a resposta na hora. 4) subir os limites; perde: a proteção do sistema externo. **Escolhida**: 1. O editor avisa ao desenhar um grupo que pode passar do teto.
- **Questão 2, condição que lê campo da mesma linha**: 1) raiz nova `linha.<campo>`; 2) `formulario.<campo>` que procura na linha e depois no topo; perde: fica ambíguo com chaves iguais. **Escolhida**: 1.
- **Questão 3, tamanho do grupo**: 1) 100 KiB por grupo; perde: o grupo cheio de listas grandes. 2) menos linhas e itens; perde: encolhe limite já publicado. 3) grupo no S3; perde: muda leitura, gravação e expressões. **Escolhida**: 1, com erro claro antes de gravar.
- **Questão 4, exceção também na tarefa**: 1) só na resolução do incidente, como no passo 3.3 do plano aprovado; 2) também na tarefa, leitura que o texto da #352 admite; perde: mais um caminho que conclui com valor recusado. **Escolhida**: 1, por segurança. A leitura vai ao mantenedor no relato, porque o texto da issue admite as duas.
- **Questão 5, quem recebe `executions:override-check`**: 1) só a administração do espaço, e os demais por papel próprio; 2) quem já tem `executions:manage`; perde: a permissão deixa de separar. **Escolhida**: 1, no mesmo sentido do que o mantenedor definiu para as sugestões da IA.
- **Aceitas como vieram**: F1 a F5. A F3 troca o trecho do ADR 0054 que dizia que o incidente não confere, porque o critério da #352 manda conferir.
- **Volta atrás**: sem volta limpa depois de publicada uma versão com subcampo novo; antes de voltar, desativa-se a versão. Por isso o painel sobe por último.
- **Fonte**: `GH-313-levantamento/desenho-pacote-3.md`, seções 9 e 10.

### 39. Limpeza do trace na origem: decisões do backend (30/12/2026, 02:40)

- **Aceitas como vieram**, com as opções na tabela do retorno: span cuja limpeza falha é descartado, e os demais saem; lista ausente ou vazia derruba a partida; o que vem depois do `?` sai inteiro, mesmo com quebra de linha; o recurso do build nativo mora na lib; a lib não ganha dependência nova.
- **Em aberto até o teste**: a ligação da limpeza no Quarkus foi conferida só na leitura das fontes. Ela só conta como pronta quando o teste com o receptor OTLP falso passar em cada aplicação.
- **Fonte**: `GH-313-levantamento/retornos/backend-1-6.md`.

### 40. Teste antes do código em todo passo (30/12/2026, 02:45)

- **Questão**: o mantenedor perguntou se o fluxo é vermelho, verde e refatoração. Só o passo 1.2 tem rodada vermelha registrada antes da verde; 1.3, 1.6, a #365 e a gravação condicionada tiveram o código antes do teste.
- **Opções**: 1) teste primeiro daqui em diante, e prova por sabotagem do que já nasceu ao contrário (desligar a proteção e ver o teste falhar); perde: uma rodada a mais por passo. 2) só daqui em diante; perde: testes que nunca foram vistos falhar. 3) refazer os passos prontos; perde: joga fora código revisado.
- **Escolhida**: 1. A regra está em `pedidos/regras-comuns.md`.
- **Fonte**: `tmp/time/vermelho.log` (01:56) e `tmp/time/verde.log` (02:22), só nesta máquina, e o histórico de commits.

### 41. Retornos da gravação condicionada e do histórico do navegador (30/12/2026, 02:48)

- **Gravação condicionada**: aceitas as decisões do retorno (marca como último item da transação, repetição só na disputa, caminho próprio do encerramento sem a condição, porta para o client órfão). Fica um resíduo aceito: um quadro criado instantes antes da marca pode não ser listado, porque o índice não lê com consistência. A agenda confere a marca antes de agir, então não há efeito.
- **Evento fora do contrato**: 1) os três consumidores recusam o que o contrato recusa, inclusive origem e versão; perde: conferência a mais por mensagem. 2) confiar no filtro do barramento, que só olha o tipo; perde: mensagem mal formada apaga credencial. **Escolhida**: 1, com o teste antes do código.
- **Histórico do navegador**: aceitas as decisões do retorno. Numa aba nova, sair da recusa por uma tela sem espaço no endereço volta à resolução normal, porque o endereço deixou de pedir o espaço alheio, e o nome do espaço fica visível no rodapé. **Devolvido**: um segundo diálogo não pode abrir sobre o primeiro.
- **Fonte**: `retornos/backend-1-3b.md`, `retornos/frontend-365-1b.md`, `retornos/qa-1-3.md` e `infra/terraform/modules/event-bus/main.tf:26`.

### 42. Como a tela recebe a sugestão da IA (30/12/2026, 02:53)

- **Questão**, do mantenedor: que estratégia o painel usa para receber o retorno e mostrar que a IA trabalha. O ADR 0065 fixa o `202` e a leitura do estado, sem dizer como a tela fica sabendo, e o único estado de espera é `pending`.
- **Definição do mantenedor**: "o feedback visual não pode ser atômico"; na criação de fluxo, tudo aparecer de uma vez "como um coelho da cartola" é uma experiência "chocante". Ela derruba a recomendação dada minutos antes, de mostrar a proposta só depois de conferida inteira.
- **Opções para cumprir**: 1) partes reais, pelo canal de tempo real do ADR 0045: entendimento, esqueleto, bloco a bloco, cada parte conferida antes de sair e o conjunto no fim; perde: contrato em partes numeradas, retomada e ajuste tardio à vista. 2) animar no painel uma resposta já pronta; perde: a espera continua muda, e o movimento é falso. 3) texto corrido, como num chat, com o desenho no fim; perde: o susto continua.
- **Escolhida**: 1. Às 02:55 ele completou: os elementos, as ligações e a parametrização aparecem à medida que o agente devolve. Por isso a 2 não fica nem como reserva: fornecedor que não entrega em partes é chamado em etapas menores. Os detalhes estão em `pedidos/arquiteto-35-base.md`, seção 3.
- **Alcance**: muda a base (#276: contrato, canal e gravação das partes), os adaptadores (#277: resposta em partes) e as telas (#278, #279, #280 e #281). O ADR 0065 e os planos das partes mudam com o desenho, antes do código.
- **Não conferido**: se a LangChain4j e os fornecedores entregam em partes a resposta por esquema.
- **Fonte**: mensagens do mantenedor de 02:50, 02:53 e 02:55; ADR 0065, linha 27; ADR 0045; `SuggestionStatus.java` na worktree `GH-276`.

### 43. Contorno da regra de validação por agentes (30/12/2026, 03:05)

- **Questão**: `qa-334` e `backend-334`, proibidos de usar o Gradle, compilaram e rodaram Java com `javac`. O mantenedor percebeu, e definiu acompanhamento de perto e que contorno desse tipo não ocorra.
- **Opções**: 1) aceitar o resultado, já que foi declarado; perde: prova falsa, pois 1 dos 47 testes falha pelo Gradle. 2) invalidar e refazer pelo Gradle, com regra e conferência dos comandos; perde: tempo.
- **Escolhida**: 2. Seção "Acompanhamento" na rule `agent-orchestration`, regra em `pedidos/regras-comuns.md` e conferência por `tmp/time/auditar.py`, lido o registro de cada agente antes de aceitar o retorno.
- **Fonte**: registros das sessões dos agentes; `tmp/time/tracing2.log`; `retornos/qa-1-6.md` e `retornos/backend-1-6.md`, linha 45.

### 44. Refazer a conferência de todo o trabalho dos agentes (30/12/2026, 03:06)

- **Questão**: o mantenedor apontou que o contorno da entrada 43 põe em dúvida tudo o que os agentes fizeram.
- **Opções**: 1) refazer só o que passou por `javac`; perde: o resto segue aceito pela palavra do agente. 2) conferir tudo antes de qualquer envio: comandos de todos os agentes, testes de cada projeto alterado rodados por quem orquestra, sabotagem de cada proteção e revisor independente; perde: tempo e fila.
- **Escolhida**: 2. Nada foi enviado ao GitHub, e nada é enviado antes disso.
- **Resultado da primeira parte**: 19 agentes, dois com `javac` (`backend-334` e `qa-334`), nenhum com git que muda estado, gancho pulado ou exclusão. Limite: comando dentro de script pode escapar da leitura.
- **Fonte**: `tmp/time/auditoria.txt`.

### 45. Ninguém para numa pergunta na tela (30/12/2026, 03:18)

- **Questão**: um agente quase ficou preso numa caixa de escolha; o mantenedor não quer voltar e achar o trabalho parado, nem o dos agentes nem o de quem orquestra.
- **Opções**: 1) só instruir; perde: depende de o agente lembrar. 2) gancho que aprova tudo; perde: libera sem ver o que nenhum modo aprova sozinho. 3) gancho que nega a pergunta e o pedido de permissão, com a ordem de seguir pela opção recomendada e anotar; perde: uma ação indispensável negada espera o relato.
- **Escolhida**: 3, em `.claude/settings.local.json` do checkout principal e das três worktrees, fora do git e só nesta máquina, mais a regra nos pedidos e o vigia, que olha as telas. Conferido que as sessões já abertas o leem.
- **Fonte**: https://code.claude.com/docs/en/hooks.md, seções PreToolUse e PermissionRequest.

### 46. O que fazer com os achados do revisor independente (30/12/2026, 03:19)

- **Questão**: a revisão do pacote 1 trouxe 5 achados altos, 8 médios e 11 baixos (`retornos/revisor-pacote-1.md`).
- **Opções**: 1) corrigir só os altos e abrir issue para o resto; perde: a recusa some do log em alguns caminhos e a corrida do M4 fica aberta. 2) corrigir todos antes do push; perde: mais uma rodada de backend, qa e Gradle.
- **Escolhida**: 2, pela meta do mantenedor. No M4, a criação da execução e do cartão passa a ser gravada com a condição da marca, como a entrada 36 fez com integração, webhook e automação. O M5 também entra: a recusa depois do consumo é dita como espaço excluído no log e na medida, com a mesma resposta 403 a quem chamou.
- **Ordem**: A1, A3 e M7 já têm o vermelho; M1 a M5 e B1 recebem o teste antes do código.
- **Fonte**: `retornos/revisor-pacote-1.md`; `tmp/time/rodada3.log`; `tmp/time/prova1.log`.

### 47. As oito questões do desenho da base da assistência (#276) (30/12/2026, 03:23)

- **Questão e opções**, como o arquiteto as deixou:

1. **De onde a ferramenta lê.** a) retrato capturado no pedido, com a permissão conferida a cada chamada (recomendada); b) leitura ao vivo nos donos em nome da pessoa: dado mais novo, com mudança em quatro serviços e credencial mais poderosa.
2. **Gasto.** a) reservar o teto de cada chamada, e a não liquidada conta como gasta (recomendada; muda o ADR 0065); b) manter o ADR: conferir antes e somar depois, podendo passar do teto em até 5 chamadas.
3. **Parar no meio.** a) "ficar com o que existe", com o conjunto parcial conferido e marcado como parcial (recomendada; muda o ADR 0065, que recusa desenho pela metade); b) só cancelar.
4. **Pausar.** a) congela só a exibição (recomendada); b) pausa a geração entre turnos, com estado novo, fila de retomada e contexto reenviado e cobrado.
5. **Prazo do bloco.** a) operação nova `setDeadline` no contrato, proposta a partir do texto da pessoa e sem enviar o prazo atual ao fornecedor (recomendada: o pedido cita o prazo); b) fora da 35.
6. **Pacote dos decoradores de ferramenta**, que a rule `services-java` não lista. a) `adapters/in/tool` (recomendada: o modelo entra na aplicação, como a fila e o REST); b) `adapters/out/tool`.
7. **Onde entra a construção à vista.** a) contrato, canal e hook na #276, e a camada no editor, com câmera e anúncio, na #278, que é onde a descrição do processo ganha tela (recomendada); b) tudo na #276, contra o passo 1.8, que só tem o cartão do espaço.
8. **Filas.** Duas fontes: o Registro do plano diz que a fila da assistência segue a `integration-deliveries` (fila de trabalho do próprio serviço), e o ADR 0040 pede uma fila de entrada por aplicação consumidora. a) as duas filas, como o `integration` já faz (recomendada: visibilidade, concorrência e DLQ separadas); b) uma só, com pedidos e eventos roteados por tipo.

Também a confirmar, como propostas: 3 pedidos abertos por pessoa, 8 leituras, 60 partes e 70 turnos.

- **Escolhida**: a recomendada em todas, e os quatro limites como propostos, pela meta do mantenedor. As questões e a escolha foram mostradas a ele às 03:23, que pode mudar qualquer uma. As de número 2 e 3 mudam o ADR 0065.
- **Por quê**: em cada uma é a que mais protege: dado lido uma vez e permissão conferida a cada uso, teto de gasto que não estoura, resultado parcial conferido e dito como parcial, filas isoladas.
- **Destino**: levar ao relatório da GH-275 e ao ADR 0065 com o desenho.
- **Desvio**: o arquiteto abriu um subagente contra o pedido; foi notificado e confere de novo o que veio dele.
- **Fonte**: `desenho-base-api.md`, seção 10, na worktree `GH-276`.

### 48. Telemetria do SDK nos testes do `run-consumer` e do `access-consumer` (30/12/2026, 03:34)

- **Questão**: a lib de limpeza dos traces entrou nos testes por `testFixtures`, e o plugin do Quarkus deixou de resolver a instrumentação do SDK da AWS no classpath de teste. A aplicação de teste não subia (`ClassNotFoundException`).
- **Opções**: 1) desligar a telemetria no perfil de teste, como outros serviços fazem; perde: cala o `SdkTelemetryTest`, que protege o trace das chamadas. 2) declarar a instrumentação como dependência só dos testes; perde: uma linha a mais e o lockfile. 3) copiar a fixture para dentro do serviço; perde: código duplicado.
- **Escolhida**: 2. Eu tinha aplicado a 1 pouco antes, por engano, e a rodada seguinte a reprovou; desfiz.
- **Fonte**: `tmp/time/prova1.log`, `prova3.log` e o diff do `gradle.lockfile` do `run/consumer`, em que o `opentelemetry-aws-sdk-2.2` sai de `quarkusConditionalTestRuntimeClasspath`.

### 49. Achados da revisão independente da #365 (30/12/2026, 03:49)

- **Questão**: a revisão achou 1 alto, 6 médios e 4 baixos na parte de tela da #365, já com os testes verdes. O que fazer antes do push.
- **Opções**: 1) enviar a tela agora, sem fechar a issue, e corrigir depois; perde: põe na `main` um espaço de aba que passa de uma pessoa para outra. 2) corrigir tudo e enviar junto com a parte do `access` e do BFF; perde: o PR da #365 espera o pacote do acesso.
- **Escolhida**: 2. O alto (último espaço por pessoa, sinais e contrato) já era a segunda rodada, com `access` e BFF; os médios e baixos são corrigidos agora, com o teste antes.
- **Como corrigir o que tinha mais de um caminho**:
  - M1, espaço da aba: guardar a pessoa junto do espaço, e não só limpar na saída, porque a sessão que expira não passa pelo "Sair".
  - M2, "Sair" com rascunho: perguntar pelas mesmas guardas da troca antes de encerrar a sessão.
  - M3, "Trocar sem salvar" no quadro: o comando ainda não enviado é descartado, e o que já está em voo termina. Mudar só o texto deixaria a tela gravar no espaço que a pessoa acabou de abandonar.
  - M4, formulários sem aviso: todo formulário com preenchimento alcançável se inscreve na guarda, em vez de pedir ao mantenedor que aceite o limite.
- **Fonte**: `GH-313-levantamento/retornos/revisor-365.md`.

### 50. Como nasce a lib da chave (30/12/2026, 04:10)

- **Questão**: o `AGENTS.md` da raiz manda lib nova nascer do gerador, e o devops escreveu a `packages/idempotency` à mão, pelos modelos dele.
- **Opções**: 1) desfazer e rodar `./tools/serverless:lib-java`; ganha: segue a letra da regra; perde: gera classe de exemplo para apagar e exige o grafo do Nx numa worktree sem dependências instaladas. 2) manter os arquivos, iguais aos que o gerador produz.
- **Escolhida**: 2. O resultado foi conferido contra os modelos do gerador, e a diferença são só as classes de exemplo.
- **Junto**: a lib não depende da `outbox`. O desenho (1.1) diz que ela a usa, mas 1.2 e 1.3 a querem sem AWS: quem usa a `outbox` é o adaptador do `access`.
- **Fonte**: `GH-313-levantamento/retornos/acesso-devops-0.md`.

### 51. Lacunas do contrato da chave no `access` (30/12/2026, 04:30)

- **Corrida perdida numa regra de negócio**. Duas requisições com a mesma chave: a segunda pode falhar antes de gravar, por já ver o efeito da primeira (`404`, `already_member`, nome repetido, versão velha). **Opções**: 1) devolver o erro de negócio; perde: quem repetiu por queda de rede recebe erro de algo que deu certo. 2) reler o recibo em qualquer falha do comando antes de responder. **Escolhida**: 2.
- **O que o recibo guarda**. **Opções**: 1) o objeto do núcleo inteiro, que leva os ids de todos os membros de cada grupo; 2) só os campos que a resposta usa. **Escolhida**: 2, para o recibo não reter dado pessoal além do que já foi devolvido.
- **Pedido ainda em andamento**. O desenho não previa sinal. **Escolhida**: linha INFO e medida próprias (`RequestsInProgress`), porque sem elas a disputa some entre os conflitos comuns.
- **Andaime**. As sobrecargas `default` das portas existem só neste passo, para os testes compilarem. No passo 2 elas saem, e todo adaptador é obrigado a tratar o recibo.
- **Fonte**: `GH-313-levantamento/retornos/acesso-backend-1.md`.

### 52. Achado sobre a conferência dos agentes e a segunda rodada da #365 (30/12/2026, 04:31)

- **O que houve**: o `frontend-365c` rodou 95 arquivos de teste numa chamada, contra o limite de um, e contou isso no retorno. A conferência automática de comandos não acusou, porque não tinha essa checagem.
- **Feito**: o agente foi avisado; a checagem entrou no conferidor, e todos os agentes da sessão foram conferidos de novo com ela. Além dele, só o `qa-365c` tinha uma chamada com dois arquivos.
- **M1 da #365**. **Opções**: 1) sessão sem o id da pessoa aceita o espaço guardado sem dono, como o agente fez para não quebrar testes; perde: duas pessoas sem id na mesma aba herdam o espaço uma da outra. 2) sem id, nada é herdado nem gravado, e o endereço leva o espaço. **Escolhida**: 2, e os testes que semeavam só o espaço passam a semear a pessoa.
- **Fonte**: `GH-313-levantamento/retornos/frontend-365-3.md`.

### 53. A repetição respeita a permissão atual (30/12/2026, 05:07)

- **Questão**: no passo 2 do acesso, o recibo é lido antes da permissão. Quem perdeu o acesso ao espaço, repetindo o próprio pedido em até 24 h, receberia de novo a resposta guardada.
- **Opções**: 1) recibo antes de tudo (o que o backend fez); ganha: a exclusão repetida responde `204` mesmo com o recurso sumido; perde: devolve dado a quem não tem mais acesso, e diverge do `board`, que confere a permissão antes. 2) permissão sempre antes; perde: a exclusão repetida vira `404`, o defeito da #325. 3) o recibo com resposta só sai depois da permissão atual; o recibo sem resposta (as exclusões, `204`) sai direto; perde: uma leitura a mais na repetição com corpo.
- **Escolhida**: 3. Nenhum dado sai sem permissão, e a exclusão continua respondendo.
- **Fonte**: `retornos/acesso-backend-2.md`; `KeyedCommand.java` da GH-326; `Commands.java` do `board`.

### 54. Ações que faltam na política do `access` (30/12/2026, 05:07)

- **Questão**: a política da tarefa do `access` não tem `dynamodb:UpdateItem` nem `dynamodb:Scan`, e o `DynamoPeople` usa os dois (`updateItem` nas linhas 165, 185 e 199; `scan` na 276). O Floci não cobra a política; numa conta real, reativar, desativar e buscar pessoas falhariam. A falta é anterior a esta entrega.
- **Opções**: 1) corrigir neste pacote; 2) issue separada.
- **Escolhida**: 1, porque a ativação com recibo depende de uma delas. As duas entram só no recurso da tabela, com teste do Terraform que compara as ações da política com as que o código usa.
- **Demais escolhas do backend no passo 2**: adotadas, com as opções em `retornos/acesso-backend-2.md`. A remoção de um membro passa a aceitar 98 agrupamentos em vez de 99, porque o recibo ocupa uma das 100 ações.

### 55. A outra metade do B8 (30/12/2026, 05:07)

- **Questão**: a sabotagem do B8 passou com 972 testes verdes: a proteção existia sem prova. O qa escreveu 6 testes; a parte "uma linha só na falha da varredura" é do `board` e ficou fora do pedido dele.
- **Escolhida**: um teste no `ScheduleSweepHandlerTest`, depois da rodada de sabotagens do `board`, que altera os mesmos arquivos.

### 56. Repetição que refaz efeito exige a permissão atual (30/12/2026, 05:24)

- **Questão**: pela entrada 53, a repetição sem resposta sai direto. A desativação repetida, porém, refaz os passos no Cognito (desativar e encerrar sessões, D9), e quem perdeu a administração ainda os dispararia.
- **Opções**: 1) deixar; perde: efeito sem permissão. 2) recusar a repetição inteira; perde: a exclusão repetida volta a falhar para quem só repetiu o próprio pedido. 3) responder `204` sem refazer nada quando a pessoa não tem mais a permissão, e refazer só para quem ainda a tem.
- **Escolhida**: 3. Nenhum efeito e nenhum dado sem permissão atual. Se a primeira tentativa caiu no meio, quem ainda administra a completa.
- **Consequência aceita**: quem tira a própria permissão e repete o pedido recebe `403`, embora a primeira tentativa tenha valido.
- **Fonte**: `retornos/acesso-qa-2.md`, "Lacunas".

### 57. Teste do convite de conta que o provedor já tem (30/12/2026, 05:33)

- **Questão**: `WorkspaceInvitationsResourceTest` esperava `409 identity_exists` para qualquer conta já existente no provedor, e o convite passou a responder `201`.
- **Opções**: 1) voltar o código ao `409`; perde: o convite que caiu entre o Cognito e o registro nunca termina. 2) atualizar o teste para a regra do desenho: conta com e-mail confirmado é adotada, a não confirmada dá `409`.
- **Escolhida**: 2. O teste cobria a regra anterior; agora cobra os dois casos.
- **Fonte**: `desenho-acesso.md` §2.1; rodada de 05:32.

### 58. Como a repetição pede a permissão, e o passo pulado no log (30/12/2026, 05:41)

- **Questão 1**: qual permissão a repetição confere. **Opções**: 1) só a que o comando exige; 2) todas as pré-condições do comando; perde: `404`, `400` ou `409` a quem ainda tem a permissão, porque elas já veem o efeito da primeira tentativa. **Escolhida**: 1.
- **Questão 2**: como nenhum caso de uso novo esquece. **Opções**: 1) duas entradas em `KeyedCommand`: com resposta, a permissão é parâmetro obrigatório; sem resposta, não há leitor do recibo; 2) uma entrada com permissão opcional; perde: dá para esquecer. **Escolhida**: 1.
- **Questão 3**: a desativação repetida por quem não administra mais pula os passos no provedor, e o log a conta como repetição comum. **Opções**: 1) deixar; perde: decisão do código escondida; 2) uma linha própria, na entrada REST, que é onde o log do serviço mora. **Escolhida**: 2, com teste antes.
- **Fonte**: `retornos/acesso-backend-3.md`.

### 59. Falhas do acesso nos cinco serviços (30/12/2026, 05:44)

- **Questão 1**: `AccessPeople` (`board` e `task`), usado ao atribuir cartão e tarefa, também troca a falha do `access` por `500`, e o desenho não o citava. **Opções**: 1) só os `AccessGrants`; perde: a mesma indisponibilidade sai `503` numa rota e `500` na outra; 2) incluir, com a mesma tradução. **Escolhida**: 2.
- **Questão 2**: `403` com corpo ilegível. **Opções**: 1) `503`; perde: a recusa vira convite a tentar de novo; 2) `403 forbidden`, porque o status já diz a resposta. **Escolhida**: 2.
- **Questão 3**: os tipos da lib não existem, e um teste que os cite não compila. **Escolhida**: a assinatura proposta pelo qa (`AccessFailures.translated`, `AccessRefused`, `AccessFailureCounter`); os testes dos cinco serviços já cobram o comportamento em vermelho, a tabela inteira pelo `task`, e os testes da lib entram logo depois da assinatura.
- **Fonte**: `retornos/acesso-qa-3.md`.

### 60. Acesso e espaço ativo num PR só (30/12/2026, 06:14)

- **Questão**: a chave passa a ser obrigatória em 18 rotas do `access`. O painel que não a manda para de gravar, e o e2e confere cada pedido contra o contrato. A #365 mexe nas mesmas telas e espera uma rota do `access`.
- **Opções**: 1) dois PRs, o servidor primeiro; perde: a `main` fica com o painel quebrado entre os dois, e o e2e reprova o primeiro; 2) chave opcional por um tempo; perde: contrato que aceita o que não quer, e uma segunda mudança para apertar; 3) um PR com as duas issues, o painel da #365 por cima do servidor. **Escolhida**: 3, na branch da #326, com os commits das duas separados.

### 61. A linha e a medida da indisponibilidade saem na resposta (30/12/2026, 06:14)

- **Questão**: o desenho punha o log em `AccessFailures.translated`. Um comando com várias consultas registraria a mesma falha mais de uma vez.
- **Escolhida**: no mapper da resposta, uma vez por pedido e com o `requestId`. Também: `403` só repassa o código, e no formato de código; falha fora da tabela é `503`; o `503` do contrato é anotado na classe do recurso, para a rota nova já nascer com ele.
- **Pendência assumida neste pacote**: a espera do `run/worker` pela volta do `access` (entrada 29), que o pedido não incluía.
- **Fonte**: `retornos/acesso-backend-4.md`, com as opções de cada uma.

### 62. A espera do `run/worker` pelo acesso (30/12/2026, 06:17)

- **Questão 1**: onde sai a linha e a medida. O backend propôs na atividade; ela roda a cada tentativa, e a espera não tem limite de tentativas. **Escolhida**: no workflow, uma vez, ao começar a espera, pelos meios que não repetem no replay.
- **Questão 2**: `401` e `429` do `access` ao worker, que nenhum documento cobre. **Opções**: 1) como recusa, a etapa abre sem candidatos; 2) como "não consegui perguntar", a etapa espera e o alerta toca. **Escolhida**: 2, porque nenhum dos dois responde quem são os candidatos. `400`, `403` e `404` seguem como hoje.
- **Questão 3**: execução antiga. O histórico do caminho atual é gravado antes da mudança, e o teste de replay o lê.
- **Fonte**: `retornos/acesso-qa-5.md`.

### 63. A falha do navegador que se perdia antes de o relato ligar (30/12/2026, 06:49)

- **Questão**: o E2E do PR #367 reprovou num teste do painel, que este pacote não toca, nas três tentativas. A causa é do painel: o relato só liga quando a configuração e a sessão chegam, e o pedido que falha antes disso sumia sem rastro.
- **Opções**: 1) repetir o E2E até passar; perde: o defeito fica, e o teste volta a cair; 2) esperar o relato ligar dentro do teste; perde: cala o teste, e a pessoa com a rede ruim na entrada continua invisível a quem opera; 3) guardar o que falha antes, até dez, e relatar quando ele liga, só se a tela ainda é a mesma. **Escolhida**: 3, no próprio PR, porque achado de verificação do PR se corrige na causa. Teste vermelho antes da correção. **Fonte**: `client-events.ts`, `providers.tsx` e o log do E2E.

### 64. Os 102 achados do Sonar no pacote 1 (30/12/2026, 06:49)

- **Questão**: a nota de confiabilidade caiu para C por uma expressão regular ambígua numa checagem; os outros 101 são de estilo e não derrubam nota.
- **Opções**: 1) corrigir só o que derruba a nota; 2) corrigir todos. **Escolhida**: 2, porque a rule `local-ci-first` pede nenhum achado aberto. Código com o backend, testes com o qa, scripts comigo.

### 65. Uma suíte por Gradle na worktree do acesso (30/12/2026, 06:49)

- **Questão**: nove projetos numa chamada só passaram do teto de 4 GB, e o kernel encerrou a rodada (06:41).
- **Opções**: 1) subir o teto; proibido pela rule; 2) um projeto por chamada. **Escolhida**: 2.
- O teste do contrato do `process` provocava o erro inesperado pela falha do `access`, que agora responde `503`; passou a provocá-lo pelo banco.

### 66. A chave no painel (30/12/2026, 06:52)

- **Questão 1**: a recusa definitiva (4xx) libera a chave quando o conteúdo não muda? O desenho não diz. **Opções**: 1) troca a chave; perde: uma recusa seguida de resposta perdida poderia gravar duas vezes; 2) mantém. **Escolhida**: 2. O recibo é gravado na mesma transação do efeito, então a recusa não fica guardada, e a nova tentativa com a mesma chave é avaliada de novo. A chave troca só com sucesso ou conteúdo novo.
- **Questão 2**: forma das escritas do painel. **Escolhida** (qa, aceita): um objeto com `idempotencyKey`, pela rule `typescript` e pelo molde do `run-api.ts`; hook `useIntentKey(conteúdo)` com `current` e `renew`.
- **Questão 3**: os testes conferem a chave no cabeçalho enviado, e não nos argumentos do falso.
- **Fonte**: `desenho-acesso.md` §1, `retornos/acesso-qa-6.md`.

### 67. Os últimos espaços da pessoa (30/12/2026, 07:24)

- **Origem**: seis decisões do qa e seis do backend, aceitas; opções e porquês em `retornos/recentes-qa.md` e `recentes-backend.md` da worktree GH-326. As que mudam o comportamento: teto de 5 e ordem no modelo do domínio; item próprio da pessoa com retentativa (até 10 transações, pausa com sorteio) quando duas abas gravam juntas; espaço fora do alcance responde `404`, igual ao inexistente; a repetição depois de perder o acesso responde `204` sem efeito.
- **Questão**: nome do parâmetro. O desenho diz `{workspaceId}`; o `AGENTS.md` do `access` pede `{id}` em toda rota de um espaço. **Escolhida**: `{id}`, pela convenção.
- **Limite aceito**: a plataforma não apaga pessoa, só desativa; o item da lista fica, como o cadastro, e não é lido enquanto ela está inativa.

### 68. O painel com a chave e o último espaço usado (30/12/2026, 07:25)

- **Origem**: nove decisões do frontend; oito aceitas (`retornos/acesso-frontend.md` da GH-326). A 8 muda.
- **Questão**: quando gravar o último espaço. **Opções**: 1) só na escolha pelo diálogo; perde: quem trabalha o dia inteiro num espaço aberto por link volta, em outro navegador, ao de antes; 2) sempre que o espaço ativo muda, por diálogo, link, voltar ou avançar. **Escolhida**: 2, porque o mantenedor pediu o último **usado**. O aviso na tela sai só na escolha pelo diálogo; nos outros casos, a falha vai no relato do navegador, para não interromper quem só abriu um link.
- **Sem teste que prenda** (o frontend achou, com sabotagem): troca da chave depois do sucesso em cada tela, limite de releitura no 401, relato da recusa e texto do `503` no cliente do acesso. Voltam ao qa antes de seguir.
- **Limite aceito**: fechar e reabrir o diálogo é uma intenção nova e gera chave nova.
- `access-api.ts` com 418 linhas: dividir por recurso na refatoração deste pacote, com os testes verdes.

### 69. A checagem da chave, o alerta do acesso e a ordem das gravações (30/12/2026, 07:46)

- **Origem**: sete decisões do devops e sete do frontend, aceitas (`acesso-devops-2.md` e `acesso-frontend-2.md` da GH-326).
- **Questão 1**: a checagem achou sete rotas do `integration` que recusam o pedido sem a chave e não o dizem no contrato. **Opções**: 1) dispensa com motivo (proposta do devops); 2) declarar no contrato agora. **Escolhida**: 2; o serviço já cumpre, e o contrato passa a dizer a verdade a quem integra.
- **Questão 2**: cinco rotas de `board`, `run` e `task` sem chave. **Escolhida**: ficam na lista pendente com a #325, que já as cita, para a decisão rota a rota no pacote 2.
- **Questão 3**: duas trocas de espaço muito rápidas saíam em dois pedidos sem ordem garantida, e a conta podia guardar o espaço de antes. **Opções**: 1) aceitar como limite; 2) cancelar o pedido anterior; perde: o cancelado pode já ter chegado; 3) uma gravação por vez, na ordem. **Escolhida**: 3; teste escrito antes e visto vermelho.

### 70. A revisão independente do pacote do acesso (30/12/2026, 07:55)

- **Origem**: `retornos/acesso-revisor.md` da GH-326: nenhum achado grave, três médios e sete leves. **Corrigidos, com teste antes**: M1, M2, M3, L1, L4, L5, L6 e L7.
- **M1 e L4, leitura atrasada**. **Opções**: 1) leitura forte em toda leitura de pessoa; perde: custo dobrado em cada pedido; 2) leitura forte só onde a decisão depende dela (refazer os passos do provedor e a corrida do registro). **Escolhida**: 2.
- **M2 e L5, outra pessoa na mesma aba**. **Opções**: 1) recarregar a página; 2) remontar as telas e esquecer o último espaço anotado quando a pessoa da sessão muda. **Escolhida**: 2, no mesmo lugar que já remonta na troca de espaço.
- **M3, o alerta que se apaga com a etapa parada**. **Opções**: 1) alerta sem janela, fechado à mão; 2) o worker repete a linha enquanto espera, no máximo uma a cada 4 minutos por instância, com quantas execuções esperam, e o alerta olha 10 minutos; 3) uma linha por tentativa; perde: enche o log. **Escolhida**: 2. Revê a linha única da entrada 62.
- **L6, contrato atrasado**. **Escolhida**: a esteira reprova quando o `openapi.yaml` gerado no build difere do que está no git, no job que já compila, sem compilar de novo.
- **L2, limite aceito**: conceder a administração, cair antes do recibo, outra pessoa retirar e a primeira repetir concede de novo. Sem recibo, a repetição é um pedido novo de quem tem permissão, e o servidor não tem como saber a ordem das intenções. Fica escrito no código e no ADR 0032.
- **L3, limite aceito**: a criação que valeu, seguida do primeiro acesso da pessoa e da repetição, responde `409`. A pessoa existe e nada se duplica.
- A #325 não fecha com este PR: ficam 16 rotas do `process` e 5 de `board`, `run` e `task`, para o pacote 2.

### 71. O fim do caminho sem chave no `access` (30/12/2026, 08:41)

- **Origem**: `retornos/acesso-refatoracao.md` da GH-326. O `execute` sem chave saiu dos 18 casos de uso, com os métodos de porta e de adaptador que só ele usava. Nenhum teste saiu; dois mudaram de afirmação, pela adoção da conta e pelo "pendente até o primeiro acesso" (entrada 35).
- **Quando enviar**. **Opções**: 1) enviar logo que os testes passarem e desligar as proteções depois; 2) gravar os commits, desligar as 40 proteções uma a uma e só então enviar. **Escolhida**: 2, a promessa feita ao mantenedor em 30/12. O pacote 2 já começa por cima dos commits, sem esperar.

### 72. A prova das proteções do acesso (30/12/2026, 10:07)

- **Como**: cada uma das 40 proteções de `GH-313-levantamento/retornos/acesso-sabotagens.md` foi desligada no código, uma por vez, e os testes do projeto rodaram pelo Gradle.
- **Resultado**: nas 40, ao menos um teste falhou, inclusive nas três que o revisor tinha marcado como lacuna (14, 31 e 32), que ganharam teste. O código voltou ao que era depois de cada uma.
- **As entradas 72 a 85 escritas na branch do pacote 2** passaram a 78 a 91 quando ela recebeu esta.

### 74. A primeira esteira do PR do acesso (30/12/2026, 10:45)

- **O que reprovou**: só o E2E, com 656 testes verdes, 4 falhas e 2 oscilações.
- **O contrato do `run`** (2 falhas): declarar o `503` nas rotas de migração apagou o `200` que o Quarkus escrevia sozinho, em oito operações. **Opções**: 1) só declarar o sucesso nessas rotas; 2) declarar e criar uma checagem para todos os contratos. **Escolhida**: 2, com o status que a rota devolve de verdade (`201` e `202`, onde o contrato antigo dizia `200`) e o `tools/ai/check-openapi-success.mjs` no lint e no CI.
- **O último espaço** (2 falhas): erros do teste. O `access` simulado lia o parâmetro pelo nome errado, e os testes sem ele não tinham quem respondesse à gravação.
- **As duas oscilações**: tratadas como possível corrida do painel, e não repetidas até passar (`GH-313-levantamento/pedidos/acesso-oscilacoes.md`).

### 75. As duas oscilações e os 119 achados do Sonar (30/12/2026, 11:07)

- **O quadro preso no endereço**: defeito do painel, provado e corrigido (`GH-313-levantamento/retornos/acesso-oscilacoes.md`): a escrita do quadro repassava o estado do Next, o roteador não ficava sabendo e regravava o endereço antigo.
- **O voltar que não perguntou**: o log prova que o navegador carregou um documento inteiro, e não a causa. **Opções**: 1) mudar a guarda por hipótese; 2) tirar o recarregar do teste; 3) guardar a evidência: o e2e anota os documentos, os voltares e as saídas, e o CI guarda o que falhou mesmo quando o reenvio passa. **Escolhida**: 3. **Limite**: a causa segue em aberto; com alteração pendente, o painel arma o aviso nativo do navegador, conferido no código e não num navegador.
- **Sonar**: cobertura do código novo em 98,6%, mas confiabilidade e segurança fora de A. Os 119 achados (`pedidos/sonar-368-lista.md`) são corrigidos na causa. No `run`, o construtor com oito parâmetros virou a classe `CandidateLookups`, dona da consulta de candidatos e da espera pelo `access`.
- **O aviso de saída** (`S1874`, `returnValue` obsoleto). **Opções**: 1) manter, com o achado aberto; perde: o gate não passa, e a regra não admite marcar; 2) declarar o piso de Chrome e Edge 119 (outubro de 2023) e tirar a propriedade; perde: Chrome e Edge 111 a 118 deixam de ver o aviso nativo ao fechar a aba; 3) outra forma do mesmo legado; perde: só cala a ferramenta. **Escolhida**: 2, nos dois lugares que a usavam (a do quadro estava aceita como exceção no Sonar). **Pode ser mudada pelo mantenedor**: é a escolha de quais navegadores o painel atende.

### 76. A segunda esteira do PR do acesso (30/12/2026, 12:03)

- **Origem**: esteira 52772091416: `E2E` com 1 falha e 1 oscilação em 662; Sonar com 7 achados, contra 119 na anterior.
- **A oscilação "o voltar não perguntou" tem causa provada**, pela evidência que a esteira passou a guardar. Na tentativa que falhou, a página foi recarregada com o endereço ainda em `?espaco=ws-e2e`, antes de o painel recolocar o processo; o voltar então abriu um documento novo, sem `popstate`. Nesse caminho quem pergunta é o aviso nativo do navegador, que o Playwright aceita sozinho.
  - **Opções**: 1) repetir o teste até passar; 2) o teste esperar o endereço completo antes de recarregar, e um teste novo provar o aviso nativo no editor. **Escolhida**: 2: o caminho do documento novo existe para quem usa e não tinha prova.
- **O último espaço**: o painel grava também o espaço da abertura, de propósito; a expectativa do teste, que só listava o da troca, foi corrigida.
- **Recibo sem um campo** (`S2259`): **opções**: 1) devolver nulo; 2) erro que diz o campo. **Escolhida**: 2: um nulo viraria resposta errada na repetição. Com teste.

### 77. O nulo que sobrou no recibo (30/12/2026, 12:39)

- **Origem**: terceira análise do Sonar no PR #368: E2E e testes verdes, 2 achados. O conserto da entrada 76 tratava um campo ausente; o caminho apontado é o do resultado inteiro ausente num recibo que diz ter um.
- **Opções**: 1) devolver nulo, como no comando sem resposta; 2) recusar com erro que diz o formato. **Escolhida**: 2: a repetição não pode responder vazio como se nada houvesse a devolver.

### 78. A chave, as revisões e os conjuntos de exemplo do `process` (30/12/2026, 09:22)

- **Origem**: `GH-313-levantamento/retornos/simulacao-qa-1.md`, com as opções das sete escolhas, aceitas.
- **De onde vem o recibo**. **Opções**: 1) manter o `CommandContext` próprio do serviço, com um segundo resumo; perde: duas implementações da mesma regra; 2) a lib `packages/idempotency`, como o `access`. **Escolhida**: 2. O recibo gravado antes da troca continua sendo aceito.
- **O nome do conjunto com maiúsculas e minúsculas**. **Opções**: 1) diferenciar; 2) a mesma chave de nome do processo (`Names.key`). **Escolhida**: 2, a convenção do serviço.
- **A resposta de um campo que não existe mais**: a simulação a ignora em silêncio; a tela lista essas respostas, como o desenho pede.
- **O espaço excluído**: barrado pela permissão do `access`, com o resíduo já aceito no pacote 1.

### 79. A chave nas gravações do `process` (30/12/2026, 10:00)

- **Origem**: `GH-313-levantamento/retornos/simulacao-backend-1.md`, com as opções das treze escolhas, aceitas.
- **Provado**: `process-core` 1.203 testes sem falha; no `process`, os testes da chave passam nas 14 rotas. Das 47 falhas, 33 são das rotas de revisão e de conjunto de exemplo, ainda não escritas, e 14 são contagens de ações que mudam porque o recibo entrou na transação.
- **O risco do `ClientRequestToken`**: fechado. O `TransactWriteItemsRequest` do SDK 2.54.13 declara o campo com `DefaultValueTrait.idempotencyToken`, e o SDK o preenche.
- **A disputa nos itens do agregado**. **Opções**: 1) `409`, como o desenho; 2) `412`, como os testes atuais fixam; o painel já sabe recarregar. **Escolhida**: 2. O `409` fica para a disputa no recibo.
- **Os dois tipos sem uso no núcleo** (`IdempotencyKey` e `Receipt` do serviço): saem, com os casos de teste deles; a lib já os cobre.

### 80. As revisões e os conjuntos de exemplo no `process` (30/12/2026, 10:26)

- **Origem**: `GH-313-levantamento/retornos/simulacao-backend-2.md` e `simulacao-qa-2.md`, com as opções de cada escolha, aceitas.
- **O limite de 20 conjuntos**. **Opções**: 1) contador com a condição `< 20`, como o desenho; perde: o vencimento apaga o conjunto sem baixar o contador, e o processo travaria depois de 20 criações; 2) contar os conjuntos vivos, com o contador só como trava entre criações simultâneas. **Escolhida**: 2.
- **O texto de quem perde a disputa**: `409` com "Tente de novo", sem gravar.
- **Provado**: `process-core` 1.219 testes e `process` 992, sem falha além das duas do espelho de rotas, que esperavam as sete rotas no `serverless.yml`, já escritas. A role ganhou `s3:DeleteObject`, para apagar o documento que sobra de uma disputa.
- **As gravações do `process`** saíram da lista de pendências do `check-idempotency`: todas têm chave ou dispensa escrita no contrato.

### 81. As cinco gravações sem chave, os avisos do navegador e a tela dos exemplos (30/12/2026, 10:41)

- **Origem**: `GH-313-levantamento/retornos/simulacao-qa-3.md`, com as opções das seis escolhas, aceitas, inclusive os textos de tela que o desenho não trazia.
- **As cinco gravações**: o ensaio de automação do `board` só calcula (`TestAutomation.java:69-87`) e leva a dispensa escrita no contrato. As três do `run` gravam, e a conferência de campo do `task` chama um serviço de fora: as quatro passam a exigir a chave.
- **Medida repetida**. **Opções**: 1) descartar a igual, como no erro de script; 2) contar todas. **Escolhida**: 2. Cada abertura de tela é uma observação, e descartar a igual distorceria o tempo do percentil 75. A cota própria limita o volume.
- **A medida de tela pronta**: um gancho por tela, no ponto em que ela já decide entre carregar e mostrar. O frontend lista as cobertas, e a que ficar de fora é dita no guia.
- **O histórico do rascunho** abre por um botão na barra do editor: a barra não tem menu, e um botão com nome é achado pelo teclado e pelo leitor de tela.

### 82. O BFF e as chaves de `run`, `task` e `board` (30/12/2026, 10:57)

- **Origem**: `GH-313-levantamento/retornos/simulacao-backend-3.md`, com as opções das treze escolhas, aceitas.
- **O recibo da conferência de campo**. Ele não guarda o valor, mas o SHA-256 do pedido inclui o valor: um CPF sairia por tentativa enquanto o recibo existisse. **Opções**: 1) aceitar; 2) prazo de 10 minutos; perde: encurta a proteção e só reduz a janela; 3) HMAC com um segredo novo; perde: mais um segredo para guardar e trocar; 4) HMAC com a própria chave de repetição, que é aleatória, e o item guardado sob o hash da chave. **Escolhida**: 4. A tabela não tem a chave, então não há como testar valores, e o prazo segue o da lib.
- **Falta no painel**: a chave em criar plano, trocar mapa, cancelar lote e conferir campo.

### 83. O que os testes das chaves acharam (30/12/2026, 11:24)

- **Origem**: `GH-313-levantamento/retornos/simulacao-qa-4.md`, com as decisões dele aceitas.
- **Repetição contada sem haver repetição**: o pedido que falhava depois de gravar o recibo e se recuperava sozinho contava em `ReplayedRequests`. Agora só o conflito com outro pedido conta.
- **A reserva vencida da conferência de campo**: o erro do banco subia cru. **Opções**: 1) responder `409`, como na migração; perde: joga fora um veredito já obtido; 2) devolver o veredito e deixar valer o recibo do outro. **Escolhida**: 2.

### 84. A infraestrutura e as medidas do pacote 2 (30/12/2026, 11:37)

- **Origem**: `GH-313-levantamento/retornos/simulacao-devops-1.md`, com as opções de cada escolha, aceitas.
- **Diverge do desenho**: as medidas do navegador ficam no painel "Tempo real e BFF", que já mostra os erros dele, e não num painel "Navegador" novo.
- **Alertas**: só os dois tempos que a pessoa sente e que têm limite publicado, LCP acima de 4 s e INP acima de 500 ms.
- **Sem prova ainda**: os roteiros e as consultas, que dependem do Floci (conferência única do fim).

### 85. O painel do pacote 2 (30/12/2026, 11:45)

- **Origem**: `GH-313-levantamento/retornos/simulacao-frontend-1.md`, com as opções das doze escolhas, aceitas. 17 mutações, todas derrubaram o teste esperado.
- **Fica no pacote**: a chave nas quatro gravações de `run` e `task`, a tela pronta no início e no diagrama da execução, e a divisão dos quatro arquivos que passaram de 300 linhas. **Opções**: 1) deixar para depois; 2) fechar agora. **Escolhida**: 2: sem a chave, as quatro gravações respondem `400`.
- **Limite aceito**: a recusa do conjunto de exemplo diz a resposta e a etapa; o campo só aparece quando a mensagem do serviço o cita.

### 86. A documentação do pacote 2 e a primeira rodada das chaves (30/12/2026, 11:47)

- **Documentação**: `GH-313-levantamento/retornos/simulacao-arquiteto-docs.md`, com as opções das sete escolhas, aceitas: adendo no ADR 0032 (a chave) e no ADR 0039 (rascunho e conjuntos de exemplo), sem ADR novo.
- **Testes**: 2.199 rodados; 2 falhas no `run`, as duas do cenário montado pelo teste, e não do código.

### 87. O fecho do painel e os testes da simulação (30/12/2026, 12:34)

- **Origem**: `retornos/simulacao-frontend-2.md` e `simulacao-qa-5.md`, com as opções das escolhas, aceitas.
- **Defeito achado pelo teste**: depois de um `412`, atualizar um conjunto de exemplo repetia a revisão velha para sempre. Corrigido relendo a lista.
- **Texto do `412` e tipos dos specs**: fechados numa rodada final, com as sabotagens da tabela do qa rodadas de fato, e não só descritas.

### 88. A revisão independente do pacote da simulação (30/12/2026, 12:42)

- **Origem**: `retornos/simulacao-revisor.md`: nenhum achado grave, 2 médios, 5 baixos e 31 sabotagens. **Opções**: 1) só os médios; 2) todos. **Escolhida**: 2, menos o B3, que fica como limite registrado.
- **M1**: criar conjunto sob disputa responde `409`, como a entrada 80 decidiu. **M2**: os alertas de tela lenta exigem um mínimo de amostras.
- **B1 (chave previsível na conferência de campo)**. **Opções**: 1) exigir UUID; 2) exigir pelo menos 22 caracteres (128 bits em base64). **Escolhida**: 2: o resumo guardado só é seguro com chave imprevisível, e o formato fica livre.
- **B2**: a falha ao guardar o veredito devolve o veredito, e não um `500`. **B4**: recibo de tipo desconhecido falha com erro que o nomeia. **B5**: o CLS ganha teto próprio.
- **B3 (`If-Match` fora do resumo)**. **Opções**: 1) incluir; 2) deixar e registrar no ADR 0032. **Escolhida**: 2: quando a resposta de uma gravação se perde, a pessoa recarrega, a revisão já é a nova, e a mesma intenção com a mesma chave tem de receber o próprio resultado; incluir responderia "chave usada em outro pedido".

### 89. Acabamento do painel da simulação (30/12/2026, 12:52)

- **Origem**: `retornos/simulacao-painel-final.md`, com as opções das seis escolhas, aceitas. O `typecheck` achou um defeito real: a última página do histórico ainda oferecia "Carregar mais". Corrigido no leitor do contrato, com teste.
- **Provado**: 25 sabotagens de tela, todas derrubaram o teste delas. **Sem prova até a esteira**: o e2e no navegador.
- **Os dois specs do espaço ativo**: ficam na versão da branch do acesso, que é a dona deles.

### 90. As correções da revisão (30/12/2026, 12:55)

- **Origem**: `retornos/simulacao-backend-4.md`, com as opções das sete escolhas, aceitas. A disputa numa criação responde `409` também em conexão, parceiro, processo, cópia e desativação de versão, que tinham o mesmo defeito.
- **Exclusão do espaço**: os conjuntos de exemplo seguem o ADR 0046 (exclusão lógica) e ainda vencem em 90 dias. Nada a mudar.
- **CLS no painel**: o envio passa a limitar o valor ao teto do BFF, para um valor absurdo não derrubar as outras medidas do mesmo envio.

### 91. As sabotagens do pacote 2 e dois testes que faltavam (30/12/2026, 14:17)

- **O que foi feito**: cada uma das 31 proteções centrais foi desligada, uma por vez, com os testes do projeto rodando.
- **Achado**: duas não derrubavam teste nenhum: a disputa no recibo ao gravar o rascunho e a segunda conferência com a mesma chave que chega entre a leitura e a reserva. **Opções**: 1) escrever os testes; 2) aceitar, porque o código está certo. **Escolhida**: 1: sem o teste, uma mudança futura reabre a falha em silêncio.
- **Correção do próprio roteiro**: sete sabotagens rodaram primeiro no projeto errado (o núcleo, e não a aplicação, onde os testes moram) e foram repetidas.

### 92. O PR do pacote 2 antes do merge do pacote do acesso (30/12/2026, 14:36)

- **Questão**: o pacote 2 está pronto e nasce por cima da branch do acesso, cujo PR (#368) espera a autorização do merge.
- **Opções**: 1) esperar o merge do #368 para abrir o PR: diferença limpa desde o início; perde: a esteira e o Sonar só começam depois. 2) abrir já em rascunho para a `main`, com os commits do acesso dentro: a esteira prova as duas partes juntas; perde: até o merge do #368 a diferença mostra as duas, e depois dele o rebase pede mais uma rodada da esteira.
- **Escolhida**: 2: adianta a leitura do que a esteira e o Sonar reprovam. O PR só vai para o merge depois do #368, e o texto dele diz isso.
- **Checagens locais**: formatação, Go, instruções, Floci, chaves, contrato, `sync:check`, lint, tipos e a compilação do Java tocado, depois do rebase. A compilação de todos os projetos de uma vez passou dos 4 GB do `heavy-run` e foi dividida, sem mudar o limite.

### 93. Correções da primeira esteira do pacote 2 (#369) (30/12/2026, 15:12)

- **E2e, conclusão com a API de conferência fora do ar**: 1) o simulado solta a chave quando o veredito é indisponível, como o `task` de verdade; 2) afrouxar o teste. **Escolhida**: 1: o defeito era do simulado, que repetia a primeira resposta. O segundo e2e tinha um seletor que casava com dois elementos, e ficou preciso.
- **Achados do Sonar**: corrigidos na causa, sem marcar nem suprimir. Origem: `GH-313-levantamento/retornos/sonar-369-backend.md`, com as opções de cada um. O recibo de conferência sem a imagem do recurso falhava com `NullPointerException`; agora usa o `keptResult`, como os outros recibos. O recurso de processos, com 8 dependências, passou a receber dois grupos de casos de uso, no molde do `board` (`AutomationUseCases`).
- **Cobertura do código novo em 89,8%**: 1) testes do núcleo para o histórico e os conjuntos de exemplo, que só tinham teste pela API; 2) só o mínimo para passar de 90%. **Escolhida**: 1: a regra desses casos de uso (posse, limite, revisão velha, repetição) mora no núcleo.

### 94. A opção citada na expressão (passos A e B do pacote 3, #352) (30/12/2026, 15:21)

- **Origem**: `GH-313-levantamento/retornos/formularios-backend-1.md` e `formularios-qa-1.md`, com as opções de cada escolha.
- **Onde a comparação é lida**: na mesma caminhada da árvore do CEL que já lê as referências, e exposta em `ExpressionEngine.Checked.comparisons`; a alternativa, uma segunda leitura por texto, erraria com macros e nomes locais.
- **Observabilidade**: a publicação recusada ganha uma linha por código (`Publication refused code= count=`) e a medida `PublicationRefusals`, sem a expressão nem o valor.
- **Dublê do motor no núcleo**: um novo, com comparações registradas, e não o falso comum, para não mudar os testes antigos.
- **Fica para o passo 3.2**: a condição de um subcampo que lê `linha.<campo>`, porque esse caminho ainda não existe.

### 95. A conferência em lote no worker (passo C2 do pacote 3, #352) (30/12/2026, 15:49)

- **Origem**: `GH-313-levantamento/retornos/formularios-lote-1.md`, com o contrato de `POST /v1/workspaces/{workspaceId}/field-check-batches` e as opções de cada escolha.
- **Limite por pessoa e por conexão**: 1) a pessoa gasta 1 por lote, e a conexão gasta 1 por valor distinto; 2) a pessoa também gasta 1 por valor; perde: com 20 por minuto, um lote de 50 nunca passaria. **Escolhida**: 1, como no desenho. O meu pedido dizia "conta valores" para os dois; o agente apontou a diferença.
- **Uma linha de log por lote**, com as contagens por veredito, e não uma por valor, como dizia o desenho: 50 linhas por decisão seriam ruído.
- **Limite conhecido**: conexão com taxa por minuto menor que os valores distintos do lote responde sempre `429`. A mensagem ao usuário e o aviso no editor entram no passo das telas (E).
- **Testes reforçados na conferência**: a ordem dos resultados e o pedido inválido fora da medida não tinham teste que os segurasse; agora têm. As sete sabotagens da rota caem.

### 96. Grupo com todos os tipos, condição e conferência na célula (passo C1 do pacote 3, #352) (30/12/2026, 16:13)

- **Origem**: `GH-313-levantamento/retornos/formularios-grupo-1.md`, com as onze decisões e as opções de cada uma, aceitas como vieram.
- **A regra da linha existe num lugar só** (`RowRules`, em `process-graph`), usada por `task`, `run` e simulação.
- **Lote só quando há célula a conferir**: a decisão sem grupo age como antes. Com célula, os campos do topo entram no mesmo lote e contam nos 50 valores distintos.
- **Histórico antigo do Temporal**: sem mudança no interpretador. O teto de 100 KiB fica nas bordas do pedido, e nenhuma versão publicada antes tem os atributos novos, porque a publicação os recusava.

### 97. Infraestrutura do lote, testes do grupo e duas divergências (passos C3 e D1 do pacote 3, #352) (30/12/2026, 16:30)

- **Origem**: `retornos/formularios-infra-1.md` (seis decisões) e `retornos/formularios-grupo-qa.md` (seis decisões), aceitas como vieram. O teste novo do alerta foi visto falhar com a regra trocada.
- **Linha em que tudo que foi preenchido ficou oculto. Opções**: 1) recusar como linha vazia, com o endereço da linha; perde: a pessoa precisa tirar a linha; 2) descartar a linha em silêncio; perde: os números das linhas seguintes mudam, e os erros apontam para a linha errada. **Escolhida**: a 1. O painel passa a aceitar o endereço só com o grupo e a linha.
- **Tamanho do grupo**: quebra de linha e tabulação contam 2 bytes, como o JSON as escreve. Contavam 6, e um texto longo com muitas quebras era recusado antes dos 100 KiB.
- **Compatibilidade**: o qa não escreveu o caso de definição, versão e execução no formato antigo, porque os mapeadores não mudaram. A tarefa tem o caso. Aceito, com a prova real na conferência do Floci.

### 98. Exceção no incidente: o que foi aceito e o que muda (passo D2 do pacote 3, #352) (30/12/2026, 16:36)

- **Origem**: `retornos/formularios-excecao-backend.md`, com nove decisões. Sete aceitas como vieram, duas mudadas abaixo.
- **Reuso com o `task`. Opções**: 1) duplicar o cliente e a regra dos 50 valores em cada serviço (a do agente); perde: a rule `services-java` manda para uma lib o código que dois serviços usam, e as cópias se afastam; 2) regra comum no `process-graph` e adaptador na lib nova `field-check-client`; perde: mais um projeto. **Escolhida**: a 2.
- **Marca no dado da execução. Opções**: 1) só no histórico (a do agente); perde: o valor que passou sem conferência aparece na etapa como conferido; 2) levar a marca ao dado, em campo opcional que o histórico antigo lê como vazio. **Escolhida**: a 2.
- **Espaço que já existe**: o papel `Administrador` não ganha sozinho a `executions:override-check`; a administração da plataforma a inclui. É o mesmo limite do ADR 0049, e vai ao mantenedor no relato.
- **Volta atrás**: depois do primeiro incidente resolvido com exceção, a versão anterior do `run` não lê aquele registro. A correção é para a frente, e o texto do PR diz isso.

### 99. Lib da conferência, marca no incidente e telas (passos D2b e E do pacote 3, #352) (30/12/2026, 17:17)

- **Origem**: `GH-313-levantamento/retornos/formularios-lib-backend.md` e `formularios-telas.md`, com as opções de cada decisão, aceitas como vieram, salvo o que está abaixo.
- **Célula sem conferência na decisão da tarefa**: 1) aceitar o endereço da célula na marca, também na tarefa; 2) manter o filtro por campo do topo; perde: a célula sumia do dado sem aviso. **Escolhida**: 1.
- **Nome acessível da célula**: 1) o grupo e a linha no `fieldset`, com o rótulo do subcampo no controle; 2) o caminho inteiro em `aria-label`, como o desenho dizia; perde: o nome falado deixa de ser igual ao rótulo visível. **Escolhida**: 1, com teste por papel e nome.
- **Foco ao remover uma linha**: 1) a linha seguinte ou, sem ela, o botão de acrescentar, como já era; 2) o botão da linha anterior, como o desenho dizia; perde: muda um comportamento já testado, sem ganho para quem usa teclado. **Escolhida**: 1.
- **Telas sem medida nova no navegador**: 1) a recusa e a exceção ficam no log e na medida do servidor, e a base já registra erro e lentidão de tela; 2) um evento próprio do grupo; perde: repete o que o servidor já diz. **Escolhida**: 1.
- **Um PR com cinco issues** (definição do mantenedor, 30/12/2026, 17:12): a #352 sai no mesmo PR da #353, da #325, da #276 e da #277. Registro completo na entrada 107 do `GH-275-relatorio-de-decisoes.md`.

### 100. Marcas do "para cada" quando o incidente termina sem conclusão (passo D3 do pacote 3, #352) (30/12/2026, 17:34)

- **Origem**: `GH-313-levantamento/retornos/formularios-excecao-qa.md`, seção "Defeito achado". O `skip` da última volta gravava o dado das voltas anteriores sem dizer quais campos passaram sem conferência.
- **Opções**: 1) o `skip` conclui a etapa com as marcas já juntadas, sem aceitar marca nova da própria mensagem, e o `fail` descarta as marcas que sobram; 2) tratar só o `skip`; perde: a marca que sobra do `fail` poderia aparecer numa passada seguinte da mesma etapa, dentro de um Laço. 3) deixar como estava e documentar; perde: o dado parece conferido sem ter sido.
- **Escolhida**: 1, no `UncheckedMarks`, o mesmo lugar que já trata a decisão da tarefa.
- **Texto do Laço**: o nó Laço não junta as voltas, porque o dado de uma volta substitui o da anterior. O comentário dizia o contrário e foi corrigido; o código já estava certo.
- **Aceitos como estão**: a justificativa é medida no REST com os espaços das pontas e no núcleo sem eles (o REST pode recusar um texto de 500 caracteres mais espaços, e nunca aceita um inválido).

### 101. Fechamento das telas e do contrato dos formulários (passo F do pacote 3, #352) (30/12/2026, 19:15)

- **Condição do subcampo quando a chave citada muda**: a verificação de tipos acusou a chamada, e a leitura mostrou o defeito: no topo a regra do menu acompanhava a chave nova, e na linha do grupo não. **Opções**: 1) a regra da linha acompanha a chave do subcampo e a do campo do topo; 2) só acertar o tipo e deixar a regra quebrada, com o aviso da tela; perde: a pessoa refaz cada condição à mão. **Escolhida**: 1, com teste que falhou antes da correção (`field-visibility.spec.ts`).
- **Tipos do subcampo no contrato do `task`**: o `DataSubfield` não dizia `long-text`, `list` nem `file`, que a resposta já traz. **Opções**: 1) completar a lista; 2) tirar a lista e deixar texto livre; perde: o cliente não sabe o que esperar. **Escolhida**: 1.
- **Exceção no incidente sem painel**: **Opções**: 1) painel próprio no quadro das integrações, com o teste do Terraform; 2) só a medida. **Escolhida**: 1, pela rule `observability-delivery`.
- **Provas das telas**: 13 sabotagens de uma linha, e as 13 derrubaram o teste. A de número 8 rodou primeiro contra o arquivo de teste errado e não caiu; refeita contra `group-records.spec.ts`, caiu.
- **Montagem do grafo do Nx travada**: em 30/12, das 18:15 às 18:38, o leitor de Java do `@nx/gradle` ficou parado num arquivo de teste do `integration`; o mesmo arquivo, lido à parte com a mesma biblioteca, levou menos de meio segundo, e a repetição passou. A causa não foi achada. **Opções**: 1) prazo de 15 minutos nas chamadas do Nx dos roteiros locais; 2) desligar a leitura dos testes no plugin; perde: muda a esteira por uma falha vista uma vez. **Escolhida**: 1.

### 102. Nome do arquivo na célula de um grupo, lido pela regra de exibição (30/12/2026, 20:20)

A conferência de tipos do painel apontou que a linha de um grupo pode trazer arquivo e a regra o recebia cru, enquanto a definição (ADR 0053) é ler o nome. O caso comum novo falhou também no Java: a resposta de um grupo não passava pelo `FileReference.asRead`. O defeito estava dos dois lados.

- **Correção**: 1) calar o tipo com uma conversão; 2) trocar o arquivo pelo nome também dentro da linha. **Escolhida**: 2, com dois casos novos no arquivo comum aos dois lados (`form-visibility-cases.json`); o primeiro falhou no painel e no Java antes das correções.
- **Sabotagem 45**: a primeira versão não compilava, porque o `switch` cobra todos os códigos. Refeita trocando a resposta, e o teste caiu.
