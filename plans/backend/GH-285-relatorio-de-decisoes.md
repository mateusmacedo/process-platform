# GH-285: relatório de decisões

Relatório da milestone `Agentes operadores` (issue mãe [#285](https://github.com/mateusmacedo/process-platform/issues/285) e as nove partes), no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-285-agentes-operadores.md](./GH-285-agentes-operadores.md), e a origem é a [proposta de agentes operadores](./ai-operator/proposta-agentes-operadores.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                  | Escolha                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                  |
| ---------------- | ------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 29/12/2026 10:40 | Pedido                   | "projetar e planejar um milestone, issues e planos para a proposta contida em:" a proposta de agentes operadores (o caminho citado era o da pasta `ai-assistant`; ela está em `ai-operator`)                                                                                                                                                                                                                                                                                                                                             |
| 29/12/2026 10:48 | Fornecedores             | "deve inicialmente suportar os modelos as openai e anthropic, isso que dizer que novos providers entram evolutivamente em cima da mesma abstração, especializando para o provider concreto."                                                                                                                                                                                                                                                                                                                                             |
| 29/12/2026 10:56 | Plano e escopo           | "aprovado, implementação vai ser feita depois; criar milestone, issues e escrever os plans"                                                                                                                                                                                                                                                                                                                                                                                                                                              |
| 29/12/2026 10:58 | LangChain4j              | "um segundo, não entendi o ponto que dis que o langchain4j fica fora da entrega" e "de forma alguma vamos criar algo proprio para o papel do langchain4j"                                                                                                                                                                                                                                                                                                                                                                                |
| 29/12/2026 11:05 | Arquitetura              | "sem a solução em go, como vai ser feito agora?" e "não deve mudar a arquitetura de execução"                                                                                                                                                                                                                                                                                                                                                                                                                                            |
| 29/12/2026 11:22 | Executor do agente       | "Java com LangChain4j": consumidor de fila em Java e Quarkus, fora do motor, com adendo ao ADR 0027, entre as três opções apresentadas                                                                                                                                                                                                                                                                                                                                                                                                   |
| 29/12/2026 11:32 | Abstração                | "TEMOS A DEFINIÇÃO DE ABSTRAÇÃO EM CIMA DO LANGCHAIN ISSO NÃO MUDA" e, às 11:34, "PEGUEI QUE PELA SUA DEFINIÇÃO NÃO VAMOS TER PORTAS DE ADAPTADORES"                                                                                                                                                                                                                                                                                                                                                                                     |
| 29/12/2026 11:47 | Lib de inferência        | "Uma lib só": a porta e os adaptadores ficam em `packages/`, usados pelos dois recursos, entre as duas opções apresentadas                                                                                                                                                                                                                                                                                                                                                                                                               |
| 31/12/2026 11:03 | Início                   | Executar esta milestone e as issues da [Maturidade do produto](https://github.com/mateusmacedo/process-platform/milestone/38) que afetam a operação assistida, "a partir do primeiro passo desmarcado, um passo por vez, marcando o progresso e o Registro no próprio plano", com as decisões que bloqueiam trazidas antes, uma por vez. A sessão jarvis termina a operação assistida e depois ajuda aqui                                                                                                                                |
| 31/12/2026 11:04 | Chaves                   | As chaves dos fornecedores ficam para depois (dita à sessão jarvis, que a repassou às 11:06). A #293 e a #294 esperam por elas                                                                                                                                                                                                                                                                                                                                                                                                           |
| 31/12/2026 11:05 | Correções da 38          | "1": as sete correções entram (#355, #323, #324, #327, #329, #344 e #348), cada uma antes da parte que depende dela, entre as três opções da entrada 23                                                                                                                                                                                                                                                                                                                                                                                  |
| 31/12/2026 11:09 | Git                      | "1": commit, push, PR e merge autorizados nas branches desta milestone e das sete correções; o merge só com todos os checks verdes no último commit e o Sonar em A, entre as três opções apresentadas                                                                                                                                                                                                                                                                                                                                    |
| 31/12/2026 11:22 | Chaves                   | O mantenedor gravou as chaves dos dois fornecedores no ambiente (repassado pela sessão jarvis). A #277 voltou a andar, e a #293 espera só por ela e pela #292. O teto de US$ 20 é da avaliação da #277: nenhuma chamada paga sai desta frente                                                                                                                                                                                                                                                                                            |
| 31/12/2026 11:25 | Cadastro do agente       | "1": a administradora escolhe um recorte do que o perfil permite (entrada 31)                                                                                                                                                                                                                                                                                                                                                                                                                                                            |
| 31/12/2026 11:26 | Supervisora que sai      | "1": a remoção é recusada até outra pessoa assumir a supervisão (entrada 32)                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 31/12/2026 11:26 | Supervisora que reassume | "1": interrompe o agente, e a tarefa volta livre à equipe; se ela responde pela etapa, a tarefa fica com ela (entrada 33)                                                                                                                                                                                                                                                                                                                                                                                                                |
| 31/12/2026 11:27 | Tarefa reatribuída       | "1": quem distribui tarefas pode reatribuir a que está com o agente, com aviso (entrada 34)                                                                                                                                                                                                                                                                                                                                                                                                                                              |
| 31/12/2026 11:27 | Critério de escolha      | Meta fixada na sessão: "seguir ate finalizar a entrega adotando os caminhos que levem o produto sempre para um grau de maturidade, robustez, performance, qualidade, segurança e outros aspectos enterprise sob velocidade de entrega, simplicidade, facilidade de manter ou qualquer outra justificativa que não esteja de acordo com principios de tornar um produto de alto nivel; registrando como manda a regra do projeto." Daqui em diante, a escolha reversível segue esse critério e fica registrada como escolha do assistente |

O plano aprovado às 10:56 é o que estava em revisão naquela hora: uma milestone sem número, a issue mãe e nove partes, com 97 pontos, o que fica fora e as recomendações abaixo. As definições de 10:58 a 11:34 trocaram a recomendação 6, tiraram do "fora" a linha do LangChain4j e fixaram a porta com um adaptador por fornecedor, em cima da biblioteca. A implementação não começa antes de o mantenedor mandar.

O que só o mantenedor fornece (chaves, teto de gasto, amostra revisada, tolerância de erro, autorização de envio de dados e o piloto) não foi decidido pela aprovação: está no plano, com o momento de cada item.

### Recomendações do plano, aprovadas em 29/12/2026 às 10:56

#### 1. Ordem

- **Opções**: 1) depois da operação assistida, uma por vez, com a segunda etapa do BPMN depois das duas; 2) as duas frentes ao mesmo tempo; 3) esta antes.
- **Escolhida**: 1.
- **Por quê**: uma entrega por vez (rule `scope-confirmation`), e a proposta permite as duas isoladas.

#### 2. Autonomia

- **Opções**: 1) os cinco itens da proposta numa milestone só, com a parte 9 travada até o mantenedor aceitar a avaliação; 2) parar no modo supervisionado.
- **Escolhida**: 1.
- **Por quê**: o piloto da proposta vai até a autonomia delimitada e a reversão.

#### 3. Efeitos indiretos da decisão do agente

- **Opções**: 1) evento próprio para a decisão do agente no webhook, que o assinante liga se quiser; 2) a decisão do agente sai pelo mesmo evento da decisão de pessoas.
- **Escolhida**: 1.
- **Por quê**: hoje qualquer decisão de tarefa pode sair por webhook, e a proposta manda conferir os efeitos externos antes de habilitar a etapa. As automações do quadro só reagem à tarefa delegada a um cartão filho e seguem iguais.
- **Fonte**: `apps/backend/integration/src/main/java/dev/processplatform/integration/adapters/in/rest/WebhookEventName.java` e `apps/backend/board/core/src/main/java/dev/processplatform/board/core/application/service/RunAutomations.java`.

#### 4. Avaliação sem tela

- **Opções**: 1) rodar a amostra por roteiro, com o resultado em relatório; 2) tela de avaliação no painel.
- **Escolhida**: 1, com o aval que a rule `frontend-delivery` pede.
- **Por quê**: a avaliação roda fora da fila operacional, poucas vezes, por quem implanta.

#### 5. Os dois recursos ligados

- **Opções**: 1) fazer o teste de convivência na parte 9, sem mudar as issues #275 a #282; 2) deixar para uma entrega futura, como a proposta permite.
- **Escolhida**: 1.
- **Por quê**: as duas propostas deixam esse teste sem dono, e a parte 9 é a última a fechar.

#### 6. Executor (substituída)

- **Opções**: 1) serviço Go novo, com porta e adaptadores próprios, como a proposta pede; 2) biblioteca Java comum às duas frentes.
- **Escolhida às 10:56**: 1.
- **Substituída às 10:58 e às 11:22**: o mantenedor vetou qualquer coisa própria no papel do LangChain4j e escolheu o consumidor de fila em Java com Quarkus e LangChain4j. A opção 1 deixava cada adaptador falando direto com o fornecedor, em Go, sem a biblioteca. Às 11:32, ele reafirmou que a porta e os adaptadores, um por fornecedor, continuam, em cima do LangChain4j.
- **O que a troca muda**: o gerador `service-go` deixa de servir, e a peça em Java pede um adendo ao ADR 0027, cujo gatilho de revisão é "um conector ou worker que só exista no ecossistema Java".

#### 7. Perfil

- **Opções**: 1) catálogo versionado no código, escolhido no cadastro; 2) perfil editável pela tela.
- **Escolhida**: 1.
- **Por quê**: versão publicada não pode mudar, e a ampliação de um perfil não amplia versões antigas.

#### 8. Chave e permissões

- **Opções**: 1) a chave `agent_operators` no `access`, junto do cadastro, e nenhuma permissão nova; 2) permissões novas para administrar, encaminhar e retomar.
- **Escolhida**: 1. `workspace:manage` cadastra e suspende, `processes:publish` autoriza a etapa, e quem responde pela tarefa encaminha e reassume. A supervisora também suspende o agente dela e reassume a tarefa.
- **Por quê**: as permissões que existem já separam quem administra, quem publica e quem responde pela tarefa.

#### 9. Mensagens

- **Opções**: 1) versão 2 só na decisão, campo opcional no despacho e uma fila em que só o executor escreve; 2) versão 2 no despacho e na decisão, como a proposta pede.
- **Escolhida**: 1.
- **Por quê**: na decisão, a versão 1 leria o agente como pessoa; no despacho, o campo opcional é compatível (ADR 0031). As filas de hoje só aceitam mensagens do barramento, e a role que publica nele não restringe a origem.
- **Fonte**: `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/InboxMessage.java`, `infra/terraform/modules/sqs-queue/main.tf` e `apps/backend/task/consumer/serverless.yml`.

#### 10. Fornecedor do agente

- **Opções**: 1) escolhido no cadastro, sem troca automática; 2) passar para o outro fornecedor quando um cai.
- **Escolhida**: 1.
- **Por quê**: mandar dados a uma empresa é escolha de quem administra o espaço.

#### 11. O que vale do plano anterior

- **Escolhida**: milestone sem número, issue mãe com as partes como sub-issues, e arquivos com o número da issue mãe, um por parte.
- **Por quê**: foi o que o mantenedor definiu para a operação assistida, no mesmo dia.

## Escolhidas pelo caminho recomendado

### 12. Onde nasce o executor em Java

- **Opções**: 1) tipo novo de consumidor de fila no gerador `service-java`, que hoje só tem `http`, `dynamodb-stream` e `worker`, os dois últimos presos a um serviço com API; 2) serviço com API e consumidor, como o `integration`, com uma API sem uso; 3) aplicação do próprio `task`; perde: a credencial separada e a leitura mínima.
- **Escolhida**: 1, a confirmar no ADR.
- **Por quê**: projeto novo nasce de gerador, e o `service-go` já tem o tipo equivalente.
- **Fonte**: `tools/serverless/src/generators/service-java/files` e o `schema.json` dos dois geradores.

### 13. Catálogo de perfis no projeto `contracts`

- **Opções**: 1) uma entrada imutável por versão em `packages/contracts`, lida como recurso pelo `access`, pelo `process` e pelo executor, no molde do catálogo de atividades (ADR 0044); 2) catálogo dentro do `access`; perde: o executor não o lê sem consulta.
- **Escolhida**: 1, a confirmar no ADR.
- **Por quê**: o `access` não pode consultar outro serviço sem criar ciclo (ADR 0024), e o projeto `contracts` é a fonte única do que as linguagens compartilham (ADR 0031).

### 14. Empacotamento do LangChain4j

- **Opções**: 1) a extensão do Quarkus que está no BOM da plataforma (`quarkus-langchain4j` 1.13.4, com `langchain4j` 1.19.3); 2) os módulos puros, na última versão (1.25.1).
- **Escolhida**: decidir na parte 8, com a mesma resposta da #277.
- **Por quê**: a extensão do BOM usa `temperature` 0.7 por padrão, que os modelos atuais da Anthropic recusam, e a versão do BOM pode não conhecer os modelos atuais.

### 15. Issue mãe bloqueada pela #275

- **Opções**: 1) gravar a ordem aprovada como "bloqueada por"; 2) deixar só no texto.
- **Escolhida**: 1.
- **Por quê**: a dependência entre frentes vira relação entre issues (rule `github-tracking`).

### 16. Pontos mantidos depois da troca de Go por Java

- **Opções**: 1) manter os 13 pontos das partes 6 e 8; 2) refazer a estimativa.
- **Escolhida**: 1.
- **Por quê**: a troca tira trabalho da parte 8 (cada adaptador fica fino, em cima do LangChain4j) e põe na parte 6 (o tipo novo do gerador). A estimativa é por comparação com issues feitas (#228, #124 e #10), e não por medida.

### 17. Milestone sem prazo, sem status update e índice no primeiro commit

- **Escolhida**: como nas entradas 14, 15 e 18 do [relatório da operação assistida](./GH-275-relatorio-de-decisoes.md).
- **Por quê**: os motivos são os mesmos: o trabalho espera, e outra sessão usa o checkout principal.

### 18. Nome e área do executor

- **Opções**: 1) `agent-worker`, com a label `area:agent-worker` criada na parte 6; 2) pôr o executor dentro de uma área que existe.
- **Escolhida**: 1.
- **Por quê**: segue o nome do `activity-worker`, e a área de serviço novo entra na tabela da rule `github-tracking` e no `.github/labeler.yml`.

### 19. A mesma definição corrige a operação assistida

- **Opções**: 1) aplicar a definição do LangChain4j também à #277 e aos planos da milestone 35; 2) corrigir só esta milestone.
- **Escolhida**: 1.
- **Por quê**: a #277 previa comparar o LangChain4j com os SDKs dos fornecedores e podia terminar em adaptadores sem a biblioteca, que é o que o mantenedor vetou. O que mudou lá está no relatório dela.

### 20. Correção de 11:32: um adaptador por fornecedor, e não um só

- **Opções**: 1) a porta do domínio com um adaptador por fornecedor, cada um em cima do LangChain4j, que é a definição do mantenedor; 2) um adaptador só, com os fornecedores por configuração da biblioteca, que foi o que o texto criado entre 11:23 e 11:32 dizia.
- **Escolhida**: 1, pela definição do mantenedor.
- **O que foi corrigido**: a #285 e a #293 (título e texto), o plano geral e a parte 8 desta milestone; e, na operação assistida, o plano geral, a parte 2 e a #277.
- **Por quê**: a definição de 10:58, "nada próprio no papel do LangChain4j", foi lida como se a biblioteca substituísse a abstração. A definição de 10:48 já dizia que cada fornecedor especializa a mesma abstração, e ela continua valendo: a abstração é nossa e fica em cima da biblioteca.

### 21. A #293 nasceu incompleta, e os campos foram completados à parte

- **Opções**: 1) completar a prioridade, os pontos e a dependência pelas funções `setProjectFields` e `addBlockedBy` do `tools/ai/github/gh.mjs`, as mesmas que o `issue-create.mjs` usa; 2) fechar a #293 e criá-la de novo pelo script.
- **Escolhida**: 1.
- **Por quê**: a issue já existia, com tipo, labels, milestone, mãe e item no Project, e criar outra deixaria uma duplicada. A causa da falha do script não foi apurada: a saída de erro foi descartada pelo filtro do comando que o rodou.
- **Fonte**: leitura da #293 no GitHub antes e depois, em 29/12/2026.

### 22. Uma abstração para os dois recursos, numa lib só

- **Opções**: 1) uma lib em `packages/`, com a porta de inferência e os adaptadores da OpenAI e da Anthropic em cima do LangChain4j, usada pelo `assistance` e pelo `agent-worker`; ganha: fornecedor novo entra uma vez só; perde: as duas frentes passam a depender do mesmo código; 2) cada serviço com a porta e os adaptadores dele; ganha: frentes independentes; perde: cada adaptador é escrito duas vezes.
- **Escolhida**: 1, pelo mantenedor, em 29/12/2026, às 11:47.
- **Por que a decisão é dele**: as fontes divergem. A seção 7 das duas propostas pede que uma frente não dependa de biblioteca da outra, e o ADR 0024 manda o código que dois serviços compartilham ir para `packages/`.
- **O que mudou**: a #276 e a #277 passaram a criar a lib, e a #291 e a #293, a usá-la. A #291 ficou bloqueada também pela #276, e a #293, pela #277. A #293 caiu de 13 para 8 pontos, porque os adaptadores já vêm prontos da #277, e o total da milestone foi a 92.

### 23. Quais correções da Maturidade do produto entram, e quando

- **Opções**: 1) as sete, cada uma antes da parte que depende dela; ganha: nenhuma parte nasce sobre defeito conhecido, e o agente começa logo; perde: soma 63 pontos aos 92 e mistura correção e recurso novo no mesmo PR; 2) as sete primeiro, e só depois esta milestone; ganha: base corrigida e PRs separados; perde: o primeiro código de agente espera os 63 pontos; 3) só a #355, a única aberta das que afetam a operação assistida; ganha: o menor escopo; perde: as outras seis ficam para depois, e o agente herda edição sobrescrita e evento perdido.
- **Escolhida**: 1, pelo mantenedor, em 31/12/2026, às 11:05.
- **Encaixe apresentado e aceito**: #323 antes da parte 1; #324 e #327 antes da parte 3; #329 antes da parte 6; #348 antes da parte 7; #344 antes da parte 9; #355 em paralelo, sem cruzar com os arquivos da sessão jarvis.
- **Fonte**: entrada 7 do [relatório da Maturidade do produto](./GH-313-relatorio-de-decisoes.md) e os campos das issues no Project 6, lidos em 31/12/2026.

### 24. Como refazer a conferência da base (passo 1.1)

- **Opções**: 1) três leituras ao mesmo tempo, por área (identidade; política e posse; eventos e execução), só de leitura, com os pedidos e os retornos gravados em `GH-285-levantamento/`; ganha: as nove partes e as sete correções são vistas antes da primeira decisão do ADR; perde: três retornos para conferir; 2) conferir só a parte 1; perde: decisão das partes seguintes apareceria com o ADR já escrito.
- **Escolhida**: 1.
- **Por quê**: a `main` recebeu 285 commits desde 29/12/2026, e o mantenedor pediu todas as decisões que bloqueiam antes de começar. O limite é de três agentes (rule `agent-orchestration`). O que sustentar uma decisão é conferido no código por quem orquestra.

### 25. Dependências das correções gravadas no GitHub

- **Opções**: 1) gravar o encaixe da entrada 23 como "bloqueada por"; 2) deixar só no plano.
- **Escolhida**: 1: #286 espera a #323; #288, a #324 e a #327; #291, a #329; #292, a #348; #294, a #344.
- **Por quê**: a dependência fica em dia no GitHub quando o plano muda (rule `github-tracking`).

### 26. Rotas da #323 sem revisão a exigir

- **Opções**: 1) dispensar `PUT` e `DELETE /platform-admins/{personId}` e `PUT /me/recent-workspaces/{id}`, com o motivo no contrato e na issue; ganha: sem item novo na tabela, e a checagem cobra toda rota nova; perde: três exceções ao critério "toda rota"; 2) criar uma revisão para o conjunto de administradores; perde: item, rota e tela sem perda que evitem, e a mudança feita direto no provedor não é vista.
- **Escolhida**: 1.
- **Por quê**: as três põem ou tiram um elemento de um conjunto e não sobrescrevem a mudança de ninguém. O primeiro critério da #323 manda registrar na issue o que não se reproduz.
- **Fonte**: [retorno da identidade](./GH-285-levantamento/retornos/identidade.md), seções 6.2 e 9; `GrantPlatformAdmin.java`, conferido.

### 27. Equipe de retorno entre quem responde pela etapa

- **Opções**: 1) a equipe de retorno está entre os candidatos da etapa, e a publicação recusa a de fora; perde: não há fila de exceção separada; 2) a devolução acrescenta ou troca os candidatos pela equipe; ganha: outro time cuida das exceções; perde: muda quem vê e quem decide no meio da tarefa.
- **Escolhida**: 1.
- **Por quê**: a proposta exige "uma equipe humana elegível" (seção 3) e diz que o perfil não concede permissão. Elegível, no `task`, é quem está entre os candidatos (`HumanTask.isEligible`).
- **Fonte**: [retorno da posse](./GH-285-levantamento/retornos/posse.md), D1; issue #287.

### 28. Tipos de campo que o agente lê e escreve

- **Opções**: 1) só texto, número, data, escolha e marcação; a publicação recusa arquivo, grupo repetido e campo com conferência por API, e recusa a autonomia delimitada quando há campo obrigatório fora do que o agente escreve; perde: etapas com esses campos ficam supervisionadas ou só de pessoas; 2) qualquer tipo do desenho; perde: anexo iria ao fornecedor e a decisão do agente dispararia chamada externa.
- **Escolhida**: 1.
- **Por quê**: anexo ao modelo e chamada externa feita pelo agente estão fora do escopo aprovado (issue #285 e proposta, seção 3).
- **Fonte**: retorno da posse, D2.

### 29. Autorização de envio da justificativa pedida junto das chaves

- **Opções**: 1) pedi-la no passo 8.1, com as chaves, e até lá usar só caso sintético; 2) só no 9.1, como o plano dizia; perde: os passos 8.4 e 8.6 mandariam justificativa ao fornecedor antes dela; 3) tratar a entrega das chaves como autorização; perde: consentimento implícito.
- **Escolhida**: 1.
- **Por quê**: nenhum dado sai sem autorização expressa, e ela continua sendo do mantenedor. O plano tinha a contradição.
- **Fonte**: [retorno da execução](./GH-285-levantamento/retornos/execucao.md), Decisão 4.

### 30. Escolhas técnicas dos três retornos

A coluna do meio traz a alternativa que o retorno cita; onde ele não cita nenhuma, está escrito.

| Escolha                                                                                                    | Alternativa                                         | Por quê                                                                                              |
| ---------------------------------------------------------------------------------------------------------- | --------------------------------------------------- | ---------------------------------------------------------------------------------------------------- |
| #323: `428` sem cabeçalho, `412` com revisão velha, `ETag` entre aspas e `revision` no corpo               | padrão do `board` (`400`, sem aspas)                | é o padrão de quatro dos cinco serviços                                                              |
| #323: checagem nova no molde da `check-idempotency.mjs`, com dispensa declarada no contrato                | não registrada na fonte                             | a esteira precisa recusar a rota nova sem revisão                                                    |
| #323: o diálogo do painel guarda o identificador, e a revisão vem da lista relida                          | guardar a cópia do item, como hoje                  | a cópia repetiria a revisão velha para sempre                                                        |
| Perfis em `packages/contracts/agent-profiles/`, uma lib Java para ler e a recusa de mudar versão publicada | repetir o bloco do `build.gradle` nos três leitores | hoje a imutabilidade do catálogo é só convenção                                                      |
| Fornecedor do agente pelo `InferenceProvider` de `packages/inference`                                      | não registrada na fonte                             | reusar o que existe                                                                                  |
| Um item por agente, com nome único no espaço, e fora da resolução do diretório                             | item único com todos; agente como candidato         | o limite de 400 KB some, e o agente não vira candidato de tarefa de pessoa                           |
| Suspensão confirmada por uma fila `access-inbox`, com função no `access-consumer`                          | consulta do `access` ao `task`                      | operação entre serviços é por mensagem (ADR 0024); a fila não estava no plano nem nos pontos da #292 |
| Política como campo novo da tarefa humana, com a sétima semântica do desenho                               | não registrada na fonte                             | segue o caminho dos candidatos (ADR 0058)                                                            |
| Entrega em ordem: `task`, `run`, `process` e painel                                                        | outra ordem                                         | um `run-worker` antigo abriria a tarefa sem agente, em silêncio                                      |
| Titular por tipo, com `claim` preservado e prefixo no identificador do agente                              | só atributos novos                                  | um binário anterior leria a tarefa como livre                                                        |
| Pausa e migração encerram a posse do agente                                                                | guardar a posse com a concessão inválida            | a tarefa ficaria presa em análise                                                                    |
| #324: filtro por página com `isVisibleTo`                                                                  | gravar os candidatos no registro                    | a regra de leitura fica num lugar só; `board` e `run` não têm visibilidade por registro              |
| Executor para em espaço excluído                                                                           | não registrada na fonte                             | todos os serviços já param, e o plano não dizia                                                      |
| Disjuntor, chaves e orçamento da assistência vão para `packages/` quando o executor precisar               | copiar para o `agent-worker`                        | rule `reuse-before-build`                                                                            |
| Fila de resposta com recusa explícita na policy, e o `task` confere concessão e geração                    | ligar a aplicação de IAM no Floci                   | mudaria o ambiente inteiro; a recusa pela AWS fica como não provada                                  |
| Parte 5 em dois PRs: leitores e regras primeiro, produtor depois                                           | um PR                                               | o `run` de hoje leria o agente como pessoa                                                           |
| #329 no módulo `event-bus`; #344 dentro do `CardMoving`                                                    | corrigir regra a regra, chamada a chamada           | cobre também as regras e os caminhos futuros                                                         |

A entrada 14 fica resolvida: a operação assistida já trouxe os módulos puros do LangChain4j, na 1.26.0 (ADR 0065).

### 31. O que a administradora escolhe em "campos e ações"

- **Opções**: 1) um recorte do que o perfil declara (ler a justificativa; escrever a finalidade e a evidência; contribuir, pedir revisão ou concluir), e a etapa liga cada dado a um campo do processo; ganha: dois agentes com o mesmo perfil podem ter limites diferentes; perde: uma escolha a mais no cadastro; 2) nada no cadastro; ganha: cadastro mais simples; perde: não há restrição por agente, e a #286 mudaria; 3) os campos do processo digitados no cadastro; ganha: segue a linha 28 da proposta ao pé da letra; perde: sem conferência ao digitar, e o agente serve a um processo só.
- **Escolhida**: 1, pelo mantenedor, em 31/12/2026, às 11:25.
- **Por que a decisão é dele**: a proposta diz as duas coisas (linha 28 e linhas 40 a 42), e o `access` não pode consultar os campos de um processo (ADR 0024).
- **Fonte**: [retorno da identidade](./GH-285-levantamento/retornos/identidade.md), Decisão 3.

### 32. A supervisora sai do espaço ou é desativada

- **Opções**: 1) recusar a remoção enquanto ela supervisiona um agente, dizendo quais; a desativação da conta segue possível, e o agente sem supervisora ativa não recebe tarefa nova até a troca; ganha: todo agente em atividade tem responsável; perde: um passo a mais para remover a pessoa; 2) suspender o agente automaticamente; ganha: a remoção não trava; perde: o trabalho para sem pedido de ninguém, e a suspensão só existe a partir da parte 7; 3) manter o agente ativo, só com um aviso; ganha: nada trava; perde: o agente trabalha sem responsável.
- **Escolhida**: 1, pelo mantenedor, em 31/12/2026, às 11:26.
- **Por quê**: a #286 exige que a supervisora seja membro ativo, e o `access` já recusa apagar papel em uso.
- **Fonte**: [retorno da identidade](./GH-285-levantamento/retornos/identidade.md), Decisão 4; `RemoveMember.java`, conferido.

### 33. A supervisora reassume sem responder pela etapa

- **Opções**: 1) a concessão do agente cai e a tarefa volta livre a quem responde por ela; a supervisora vê a tarefa e tem só essa ação; se ela responde pela etapa, fica com a tarefa; ganha: nenhuma tarefa presa e nenhum poder novo; perde: fora da equipe, ela não conclui; 2) fica com ela, que pode decidir; ganha: resolve na hora; perde: supervisionar passa a dar poder de decisão; 3) fica com ela, que só pode soltar; ganha: nenhum poder novo; perde: dois passos, e a tarefa parada no nome de quem não conclui.
- **Escolhida**: 1, pelo mantenedor, em 31/12/2026, às 11:26.
- **Por quê**: a entrada 8 aprovou suspender e reassumir sem permissão nova, e hoje só decide quem está entre os candidatos (`HumanTask.requireDecidableBy`, conferido).
- **Fonte**: [retorno da posse](./GH-285-levantamento/retornos/posse.md), D5.

### 34. Quem distribui tarefas reatribui a que está com o agente

- **Opções**: 1) pode, a mesma gravação invalida a concessão, e a tela avisa que a análise será interrompida; ganha: sempre há quem destrave a tarefa; perde: um terceiro caminho de retomada além dos dois da #289; 2) recusar enquanto o agente for o titular; ganha: a #289 ao pé da letra; perde: sem a equipe e sem a supervisora, a tarefa espera a concessão expirar.
- **Escolhida**: 1, pelo mantenedor, em 31/12/2026, às 11:27.
- **Por quê**: `tasks:assign` já tira a tarefa de qualquer pessoa (`HumanTask.reassign`, conferido), e tarefa sem saída é pior do que análise interrompida.
- **Fonte**: [retorno da posse](./GH-285-levantamento/retornos/posse.md), D3.

### 35. O cartão filho concluído decide a tarefa que está com o agente

- **Opções**: 1) conclui em nome de quem moveu o filho e invalida a concessão na mesma gravação; ganha: a delegação segue como hoje, e a resposta tardia do agente cai pela geração; perde: é uma decisão sem o "Assumir agora"; 2) ignorar o pedido enquanto o agente for o titular; perde: o filho fica concluído e a tarefa aberta, sem aviso; 3) recusar que os dois caminhos se cruzem; perde: o `board` precisaria conhecer o titular, e o `task`, a delegação.
- **Escolhida**: 1, pelo assistente, pelo critério de 11:27.
- **Por quê**: é a única que não deixa estado divergente nem cria dependência entre serviços. O critério da #288 ("não aceita decisão de outra pessoa sem retomada") passa a dizer que a conclusão do filho é uma retomada, com teste.
- **Fonte**: retorno da posse, D4; `HumanTask.completeForChild`, conferido.

### 36. A reatribuição da tarefa entra na #323, com a revisão obrigatória

- **Opções**: 1) fica fora, registrada na issue; perde: dois gestores se sobrescrevem, e a posse de alguém cai sem aviso; 2) entra, com `If-Match` opcional, como os comandos do `board`; perde: quem chama sem o cabeçalho segue sem proteção; 3) entra, com `If-Match` obrigatório, como as rotas de prioridade e de devolução.
- **Escolhida**: 3, pelo assistente, pelo critério de 11:27. O retorno recomendava a 2.
- **Por quê**: é a mesma perda silenciosa que a #323 corrige, e a posse é a base das partes 3 e 4. O retorno não achou outro serviço que chame a rota, só o painel e os roteiros, que mudam na mesma entrega.
- **Fonte**: retorno da identidade, Decisão 2 e seção 6.5; `AssignTask.java`, conferido.

### 37. Pacotes da entrega

- **Opções**: 1) pacote 1 com #323, #324, #327 e #286, que mexem no `access`, no `task`, no `board` e no motor antes da posse; ganha: uma esteira para as correções de base e o cadastro; perde: PR grande; 2) um PR por issue; perde: quatro esteiras; 3) só as correções no pacote 1; perde: o cadastro, que usa as mesmas rotas, espera outra esteira.
- **Escolhida**: 1, na branch `fix/GH-323-concurrent-edits`.
- **Por quê**: a rule `local-ci-first` agrupa as issues de uma frente, e estas quatro liberam as partes 2 e 3 de uma vez.

### 38. Divisão do pacote 1 entre os agentes

- **Opções**: 1) um agente por issue; perde: #323, #327 e #286 mexem nos mesmos arquivos do `access`; 2) um agente por serviço (`access`; `task` e `board`; painel, simulado e roteiros), com o contrato da revisão escrito antes; ganha: listas de arquivos que não se cruzam; perde: uma issue fica pronta só com a soma dos três.
- **Escolhida**: 2. O cadastro (#286) vem numa segunda rodada, sobre o `access` já corrigido.
- **Por quê**: a rule `agent-orchestration` proíbe dois agentes no mesmo arquivo.
- **Fonte**: revisão da abordagem de 31/12/2026; [pedidos](./GH-285-levantamento/pedidos/).

### 39. Repetição depois de 1.000 mensagens (#327, caso e)

- **Opções**: 1) corrigir junto dos outros casos; perde: mexe no que o workflow guarda, sem desenho; 2) desenho próprio antes do código, por quem orquestra; ganha: a compatibilidade do histórico do Temporal é pensada antes; perde: a #327 só fecha depois dele.
- **Escolhida**: 2.
- **Por quê**: o critério "não depende da contagem" pede armazenamento por execução ([retorno da posse](./GH-285-levantamento/retornos/posse.md), seção 7).

### 40. Prova de que o teste falha antes da correção

- **Opções**: 1) teste e correção juntos; perde: não prova o primeiro critério das três issues; 2) os testes de reprodução escritos antes e guardados num patch, rodados uma vez sobre a `main`; ganha: a falha fica provada; perde: uma rodada a mais por serviço.
- **Escolhida**: 2.
- **Por quê**: o critério pede "teste que falha antes da correção", e os agentes não rodam o Gradle.

### 41. Como o workflow reconhece a repetição sem depender da contagem (#327, caso e)

- **Opções**: 1) aumentar o limite de 1.000; perde: continua dependendo da contagem, e a entrada do histórico seguinte tem teto de 1,5 MB; 2) guardar os ids por tempo; perde: uma rajada ainda passa do tamanho; 3) recibo gravado por quem entrega, fora do workflow; perde: a queda entre aplicar e gravar deixa a repetição passar; 4) o workflow arquiva no DynamoDB o que vai tirar da memória, antes de recomeçar, e consulta esse registro quando não reconhece a entrega; ganha: nenhuma janela; perde: uma atividade a mais por entrega nova, só na execução que já arquivou.
- **Escolhida**: 4.
- **Por quê**: é a única em que o id nunca fica fora dos dois lugares. O ADR 0029 já leva os ids no recomeço, e o desenho estende isso.
- **Fonte**: `ContinuationDraft.java:18-25`, `InterpreterWorkflow.java:660-683` e ADR 0029, "Limite assumido", conferidos.

### 42. Como a checagem recusa mudar uma versão publicada do perfil (#286, passo 1.2)

- **Opções**: 1) comparar com a `main` pelo git; perde: o `validate` passa a depender do histórico, que a esteira baixa raso, e deixa de valer fora do git; 2) um arquivo com o resumo de cada versão, conferido pelo `validate`; perde: quem trocar o perfil e o resumo juntos passa na checagem, e só a revisão do PR vê; 3) só a convenção, como no catálogo de atividades.
- **Escolhida**: 2, com o resumo tirado do valor, e não do texto do arquivo.
- **Por quê**: a mudança por engano é recusada, e a proposital fica visível no PR, numa linha que só existe para isso.
- **Fonte**: `packages/contracts/src/check-contracts.ts` e entrada 30.

### 43. O que o perfil de triagem declara (#286, passo 1.2)

- **Opções**: 1) a finalidade como texto livre; 2) a finalidade como escolha de uma lista; perde: o exemplo da proposta traz uma frase, e a lista seria de cada empresa.
- **Escolhida**: 1. O perfil lê `justification`, escreve `purpose` e `evidence` (citação literal de `justification`) e devolve com `purpose_not_identified` ou `purpose_ambiguous`.
- **Por quê**: segue a proposta (linhas 24 e 54). O motivo da ambiguidade é acréscimo meu, porque a avaliação da parte 8 testa frase ambígua e contraditória. Valor, solicitante e anexo ficam fora do que ele lê.
- **Consequência**: a parte comum aos dois catálogos saiu do `activity-check.ts` para o `catalog-check.ts`, sem mudar as mensagens.

### 44. A chave desligada e o cadastro do agente (#286)

- **Opções**: 1) a chave decide só o uso; quem administra cadastra e altera com ela desligada; 2) a chave trava também o cadastro; perde: para corrigir um agente seria preciso ligar o recurso no espaço inteiro.
- **Escolhida**: 1.
- **Por quê**: a #286 pede que o cadastro fique guardado e que nenhuma etapa aceite o agente. O uso é conferido no servidor pela etapa, pelo encaminhamento e pelo executor.
- **Fonte**: issue #286, critério 5. O retorno da identidade sugeria conferir também no cadastro.

### 45. Duas leituras do agente (#286)

- **Opções**: 1) a lista com o resumo, para qualquer membro, e o cadastro completo em rota própria, só para `workspace:manage`; perde: a edição faz uma leitura a mais; 2) uma rota só, com campos que somem conforme a permissão; perde: o contrato não diz quando o campo vem.
- **Escolhida**: 1. A rota do catálogo não devolve as instruções ao modelo.
- **Por quê**: a issue separa as duas leituras, e o contrato fica sem campo condicional.
- **Fonte**: issue #286, "Permissões"; retorno da identidade, seção 8.

### 46. A segunda rodada em paralelo, com o contrato escrito antes

- **Opções**: 1) `access` e depois painel; perde: o tempo de um inteiro espera o outro; 2) os dois ao mesmo tempo, sobre o contrato gravado em `pedidos/contrato-agentes.md`.
- **Escolhida**: 2.
- **Por quê**: as listas de arquivos não se cruzam, e o e2e confere o painel contra o OpenAPI que o `access` gerar.

### 47. Escolhas da construção do `access` (#323 e #327, caso c)

Feitas pelo agente `access-revisao` e conferidas no código por quem orquestra.

| Questão                                 | Opções                                                                                                  | Escolhida e porquê                                                                                                                                                                   |
| --------------------------------------- | ------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Papel dado a alguém enquanto é excluído | conferir os membros antes de excluir, como hoje; marca de atribuição no papel, gravada junto do vínculo | a marca: a exclusão exige a versão e a marca lidas, e a disputa não passa. A marca não sobe a versão do papel, para dar o papel a alguém não invalidar a edição aberta em outra tela |
| Disputa perdida na gravação             | `409` em tudo; `412` no item com revisão e `409` nos demais                                             | a segunda: quem edita recebe a mesma resposta de revisão velha, e a criação disputada segue como conflito                                                                            |
| `ETag` nas respostas                    | escrito em cada recurso; filtro único sobre a resposta com revisão                                      | o filtro: rota nova com revisão já sai com o cabeçalho                                                                                                                               |

**Limites aceitos**: leitura eventual pode dar `412` sem outra edição, e reler resolve; recibo de antes da mudança responde revisão 0 por até 24 horas.

**Fonte**: [retorno da construção do `access`](./GH-285-levantamento/retornos/construcao-access.md).

### 48. Escolhas da construção do `task` e do `board` (#323, #324 e #327)

Feitas pelo agente `task-board-revisao`. O retorno traz a tabela inteira, com as opções de cada uma.

| Questão                                         | Opções                                                                     | Escolhida e porquê                                                                                                              |
| ----------------------------------------------- | -------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------- |
| Onde conferir a revisão da tarefa               | antes do laço de tentativas; em cada tentativa                             | em cada tentativa: a repetição relê a tarefa e confere sempre a revisão que a pessoa leu                                        |
| Quem tem `tasks:assign` no registro de mudanças | filtrar pelas tarefas que existem; página inteira                          | página inteira: quem distribui já vê todas                                                                                      |
| Ciclo de pai ou de bloqueio                     | conferir só o atributo lido; conferir a revisão de cada cartão do caminho  | a revisão, a mesma técnica do movimento do cartão; custa uma tentativa a mais quando um cartão do caminho muda por outro motivo |
| Caminho maior que a transação                   | conferir em parte; recusar                                                 | recusar com `409` acima de 80 cartões: conferir em parte deixaria o ciclo passar                                                |
| Vínculo ativado enquanto a coluna é removida    | só conferir a coluna; subir a revisão dela; geração dos vínculos no quadro | coluna conferida na ativação e geração na remoção: cobre as duas ordens sem mudar a revisão que as pessoas leem                 |
| Execução encerrada antes de a decisão chegar    | apagar o elo, como hoje; campo novo no cartão; marcar o elo como encerrado | marcar: as telas usam só o elo em execução, e a decisão atrasada ainda o encontra                                               |
| Comentário removido por duas pessoas            | condicionar o `DELETE` à revisão; manter a condição de existência          | manter: o comentário não é editado, e a revisão lida é conferida no caso de uso                                                 |

**Limite aceito**: cartão que perdeu o elo antes desta mudança não se recupera.

**Fonte**: [retorno da construção do `task` e do `board`](./GH-285-levantamento/retornos/construcao-task-board.md).

### 49. Comentários dentro do corpo, corrigidos por quem orquestra

- **Opções**: não há; é regra do projeto.
- **Feito**: o comentário de `CardLinkWrites` virou o método `unchangedOnPath`, e o de `DynamoMemberships.in` subiu para a declaração.

### 50. Quem perde o acesso à tarefa com a tela aberta (#324)

- **Opções**: 1) o filtro cala também a reatribuição; perde: a tela de quem perdeu a tarefa fica com ela até a próxima leitura, e a issue pede que o tempo real siga sem lacuna para quem perde o acesso; 2) avisar todo mundo para reler quando algo foi escondido; perde: uma releitura geral do espaço a cada reatribuição; 3) gravar os candidatos anteriores no índice do registro; perde: recriar o índice nas quatro tabelas; 4) o fato `task.assigned.v1` leva também `formerCandidates`, e quem estava entre eles recebe a reatribuição, e nada depois dela.
- **Escolhida**: 4.
- **Por quê**: avisa exatamente quem precisa, sem índice novo, e o histórico passa a dizer de quem para quem a tarefa foi, o que a posse por agente também usa. O aviso leva só o identificador e a revisão de uma tarefa que a pessoa via até aquele instante.
- **Limite aceito**: a reatribuição gravada antes desta mudança não diz quem respondia, e fica calada. A perda por mudança de papel no diretório não passa por este registro.
- **Fonte**: issue #324, escopo; `HumanTask.reassign`, `ChangeLog` e `DynamoTaskActivities`, lidos. Correção de quem orquestra sobre o trabalho do agente, que também usava um campo inexistente (`change.id()`).

### 51. A linha de log da mudança escondida (#324)

- **Opções**: 1) linha em `INFO` a cada leitura, como veio do agente; 2) linha em `DEBUG`, com a medida `HiddenChanges` para acompanhar.
- **Escolhida**: 2.
- **Por quê**: o registro é lido a cada poucos segundos por conexão, e a linha viraria ruído. A medida responde quanto e quando.

### 52. Escolhas da construção do `run` (#327, caso e)

Cada uma veio do agente, com as opções no retorno dele; quem orquestra as leu e manteve.

- **Gravação do que foi esquecido**: 1) um `PutItem` por entrega, até 16 ao mesmo tempo; 2) `BatchWriteItem`, com menos chamadas e uma permissão nova. **Escolhida**: 1. **Por quê**: a permissão atual basta, e gravar de novo não tem efeito.
- **Vida do registro**: 1) sem prazo; 2) prazo gravado no encerramento; 3) prazo fixo desde a gravação. **Escolhida**: 1. **Por quê**: a execução pode durar mais que qualquer prazo fixo, e o prazo no encerramento só faz sentido com uma política de retenção, que ainda não existe.
- **Chave**: 1) tipo e hash do identificador; 2) identificador cru. **Escolhida**: 1. **Por quê**: o identificador vem de fora, e um acima de 1.024 bytes faria a gravação falhar para sempre.
- **Medidas**: 1) as de hoje, mais `ArchivedDeliveryRepeated` e `AppliedDeliveriesArchived`; 2) só as de hoje. **Escolhida**: 1. **Por quê**: sem as novas, não se sabe se o registro está sendo usado.
- **Consulta e cancelamento**: 1) o cancelamento espera a consulta em curso; 2) o cancelamento a interrompe. **Escolhida**: 1. **Por quê**: interromper deixaria o pedido sem resposta.
- **Validação do pedido**: 1) o validador não confere quando há registro, e o tratador confere depois da consulta; 2) o tratador repete o validador, que sairia cedo. **Escolhida**: 1. **Por quê**: a segunda aplicaria sem conferir.
- **O que chega durante a gravação**: 1) repetir o ciclo até o ponto seguro; 2) recomeçar direto. **Escolhida**: 1. **Por quê**: a segunda perde identificadores no corte do rascunho.

**Limites aceitos**: o identificador descartado antes desta mudança não volta; a entrega que espera o registro pode ser aplicada depois de outra mais nova.

**Fonte**: [retorno da construção do `run`](./GH-285-levantamento/retornos/construcao-run.md).

### 53. Trechos cortados nos recursos REST do `access`, corrigidos por quem orquestra

- **Opções**: 1) devolver ao agente, já encerrado; 2) corrigir aqui, comparando cada recurso com a `main`.
- **Escolhida**: 2.
- **Por quê**: o estrago era regular (cinco métodos com o fim cortado e um trecho repetido por arquivo), e a comparação com a `main` mostra o texto certo. A descrição trocada do `200` e do `409` em `WorkspaceGroupsResource` foi acertada junto.
- **Fonte**: `git diff` dos cinco recursos e a saída da compilação de 31/12/2026, 12:14.

### 54. O recorte do agente no resumo que todo membro lê (#286 e #287)

- **Opções**: 1) o resumo fica só com nome, situação e perfil; perde: quem publica o processo não administra o espaço, e a publicação não teria como recusar uma política maior que o recorte do agente; 2) o resumo traz também o recorte de dados e ações; ganha: a publicação e o editor conferem; perde: todo membro vê o que o agente pode ler e escrever.
- **Escolhida**: 2.
- **Por quê**: o recorte não é segredo: diz às pessoas do espaço o limite do agente. Supervisora e fornecedor continuam só para quem administra.
- **Fonte**: [contrato dos agentes](./GH-285-levantamento/pedidos/contrato-agentes.md); issue #287, critérios de publicação.

### 55. O formato da política e o que cada momento confere (#287, passo 2.1)

- **Opções para o campo lido**: 1) etapa e chave do campo; 2) só a chave; perde: duas etapas com a mesma chave ficam ambíguas. **Escolhida**: 1.
- **Opções para o perfil na política**: 1) só o agente; perde: trocar o perfil do cadastro mudaria uma versão publicada; 2) o agente com o perfil e a versão, conferidos na publicação. **Escolhida**: 2.
- **Opções para o que se recusa**: 1) tudo na publicação; perde: o erro aparece tarde; 2) a forma na validação do rascunho, e só o que depende do `access` na publicação. **Escolhida**: 2.
- **Modo supervisionado com a ação de concluir**: recusado na validação, em vez de ignorado, para o desenho dizer exatamente o que acontece.
- **Fonte**: [contrato do pacote 2](./GH-285-levantamento/pedidos/contrato-politica-e-posse.md), que traz as regras; retorno da posse, seção 3.

### 56. A resposta do `task` diz o que cada pessoa pode fazer (#288)

- **Opções**: 1) o painel deduz as ações do titular e das permissões, como hoje; perde: a regra repetida em dois lugares, com três caminhos novos a acertar; 2) o servidor devolve `allowedActions`, e a tela as mostra. **Escolhida**: 2, com o servidor conferindo cada comando do mesmo jeito.
- **Pessoa que age sobre a tarefa de um agente**: `409 task_held_by_agent`, um código próprio, para a tela oferecer a retomada em vez de dizer que alguém a assumiu.
- **Fonte**: issue #288, escopo da API; `task-handling.ts`, no painel.

### 57. O fim da exceção de erro fora do contrato no simulado (#323)

- **Opções**: 1) manter a exceção, como o agente do painel devolveu; perde: a issue pede o fim dela; 2) declarar o corpo do erro nas três rotas do `access` que saíam sem ele (`content: {}`), pondo o tipo da resposta na classe, como nos outros recursos, e tirar a exceção.
- **Escolhida**: 2.
- **Por quê**: a causa está no contrato: `openWorkspace`, desativar e reativar não diziam o tipo da resposta. O serviço já responde o erro em JSON.
- **Fonte**: `apps/backend/access/openapi/openapi.yaml`, conferido nos sete contratos em 31/12/2026: só o `access` tem `content: {}`.

### 58. Escolhas da construção do painel, do simulado e dos roteiros (#323)

Vieram do agente, com as opções no retorno dele; quem orquestra as leu e manteve.

- **Diálogo aberto quando outra pessoa grava**: 1) guardar a cópia do registro; 2) reler pelo identificador. **Escolhida**: 2, com o digitado mantido e o valor atual na recusa.
- **Releitura ao excluir papel**: 1) em qualquer recusa; 2) só no `412`. **Escolhida**: 2, para a recusa de papel em uso seguir como está.
- **Membro removido enquanto o diálogo está aberto**: 1) recusar; 2) gravar como quem ainda não participa, com aviso. **Escolhida**: 2.
- **Revisão na lista de espaços**: não entra, porque o painel não grava a partir dela.
- **Roteiros**: revisão `"0"` fixa no espaço recém-criado, porque quem o cria não vira membro; o `smoke-local` do `access` lê a revisão.
- **Dois testes antigos do `task` mudaram**: um proibia `revision` no corpo da tarefa, e o outro repetia a atribuição com a revisão velha. Os dois contrariavam o contrato da #323.
- **Fonte**: [retorno da construção do painel](./GH-285-levantamento/retornos/construcao-painel.md); saída dos testes de 31/12/2026, 12:41.

### 59. Dispensa da revisão declarada na operação, e não no método (#323)

- **Questão**: a anotação `@Extension` no método punha o `x-revision-exempt` também em cada resposta do contrato gerado.
- **Opções**: 1) aceitar a repetição, que a checagem ignora; 2) limpar o contrato com um filtro próprio; 3) declarar a extensão dentro do `@Operation`.
- **Escolhida**: 3.
- **Por quê**: o motivo aparece uma vez, na rota que ele explica, e não há filtro para manter.
- **Fonte**: `apps/backend/access/openapi/openapi.yaml` gerado em 31/12/2026; `Operation.extensions` da `microprofile-openapi-api` 4.1.1.

### 60. Commits montados a partir de um retrato da worktree

- **Questão**: os agentes da #286 já escreviam na mesma worktree quando os testes das correções passaram.
- **Opções**: 1) esperar os agentes e juntar tudo; 2) fazer o commit na própria worktree, com o gancho escondendo o que está pela metade; 3) gravar a árvore das correções e montar os commits na worktree da prova.
- **Escolhida**: 3.
- **Por quê**: cada correção sai num commit próprio, sem parar os agentes nem mexer nos arquivos que eles editam.
- **Fonte**: `lefthook.yml` (`stage_fixed`).

### 61. Situação da supervisora no resumo do agente (#286)

- **Questão**: a tela precisa avisar da supervisora que já não pode responder, e nada do que ela lê diz se a conta está desativada.
- **Opções**: 1) avisar só na edição; 2) a tela ler o detalhe de cada agente, que não resolve a conta desativada e custa um pedido por agente; 3) o `access` calcular a situação e devolvê-la no resumo.
- **Escolhida**: 3, em `supervisorStatus`, sem o nome da pessoa.
- **Por quê**: a regra de quem pode supervisionar fica num lugar só, a lista custa um pedido e quem desenha o processo também vê que o agente está parado.
- **Fonte**: [retorno do painel](./GH-285-levantamento/retornos/agentes-painel.md), "Lacuna do contrato".

### 62. Código próprio para o nome de agente repetido (#286)

- **Questão**: o contrato mandava usar o erro do agrupamento.
- **Opções**: 1) `group_name_taken`; 2) `agent_name_taken`.
- **Escolhida**: 2, e o contrato mudou.
- **Por quê**: as recusas são contadas por código; com o do agrupamento, as de agente ficariam escondidas, e a tela precisaria de exceção.
- **Fonte**: `rest-errors` (`RequestRefusals`); [retorno do `access`](./GH-285-levantamento/retornos/agentes-access.md).

### 63. Escolhas da construção do cadastro de agentes (#286)

Vieram dos agentes, com as opções nos retornos; quem orquestra as leu e manteve.

- **Corrida entre cadastrar o agente e remover a supervisora**: marca no vínculo do membro, sem mudar a revisão dele; quem perde recebe `412`.
- **Recorte**: guardado na ordem do perfil, com no máximo 30 itens por lista na borda.
- **Conferência comum do cadastro e da edição**: classe `AgentAdmissions`, compartilhada pelos dois casos de uso.
- **Catálogo de perfis**: lido na partida; arquivo quebrado impede o serviço de subir.
- **Tela**: aba "Agentes" no espaço, com formulário em janela; o digitado fica separado do que foi lido, e nada se perde numa recusa; a edição mantém a versão gravada do perfil.
- **Simulado do e2e**: lê o catálogo publicado e confere a permissão de administrar.
- **Fonte**: os dois retornos citados acima.

### 64. Da Maturidade do produto, só o que afeta os agentes

- **Decisão do mantenedor**, em 31/12/2026, às 13:19: "os itens de maturidade devem ser implementados somente se causam impacto no milestone de agentes de operação, caso contrario priorizar o milestone de agentes de operação". Muda a entrada 23.
- **Aplicação, feita pelo assistente issue por issue**:
  - #323, #324 e #327: ficam. A pessoa e o agente disputam a mesma tarefa. Já estavam escritas.
  - #329: fica só a parte do barramento (fila de falha, nova tentativa, idade da mensagem com o consumidor parado, alerta e reenvio), porque o executor recebe o trabalho por evento. Sai o lote de migração, o arquivo da decisão e a gravação repetida.
  - #344: fica só a barreira da etapa delegada no movimento feito por automação, porque a automação poderia concluir o cartão com a etapa do agente aberta. Sai a contagem e a conclusão pela hierarquia.
  - #348: sai. A parte 7 já trata a tarefa migrada, que nasce sem concessão.
  - #355: sai. É acabamento do painel e só bloqueia a #282, da operação assistida.
- **Consequência**: a #329 e a #344 seguem abertas na milestone 38 com o restante, e as duas partes que ficam são entregues dentro da #291 e da #294.
- **Fonte**: corpo das issues, lido em 31/12/2026; partes 6, 7 e 9 do plano.

### 65. Entrega primeiro, e teste pago só no fim

- **Decisão do mantenedor**, em 31/12/2026, às 13:31: "priorizar entrega da milestone da feature, com esteira de ci ok, ferramentas de verificação ok como testes e demais itens. não precisa ficar revisando sem necessidade, muito menos executando teste que gastam recursos de creditos de token das keys, tentar deixar para o mais tarde possivel, combinar com jarvis a possibilidade de fazer os dela juntos".
- **Aplicação**: a prova de cada parte é a esteira verde e os testes; nenhuma revisão a mais. Até a parte 8, o executor é provado com o fornecedor simulado. A avaliação com as chaves é uma rodada só, no fim, junto com a da #277 se a outra sessão puder esperar. A sessão jarvis aceitou às 13:36: nenhuma chamada paga foi feita até agora, e a rodada sai de uma cópia só do repositório, com o livro-caixa `apps/backend/assistance/consumer/evaluation/spend.json`.
