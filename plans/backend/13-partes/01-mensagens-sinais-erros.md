# Entrega 13, parte 1 (#156): mensagens, sinais, erros e escalações, definições e correlação

Primeiro passo da parte: conferência dos requisitos na `main` (commit `b1bde5205`), decisões, desenho e divisão em fatias. Nenhum arquivo versionado foi alterado.

Parte da [entrega 13](../13-catalogo-de-nos-bpmn.md). As fatias são as issues #179 (F1) a #187 (F9), sub-issues da #156. **Decisões**: em 24/12/2026 foi adotada a opção recomendada em todos os pontos da seção 3, inclusive nos marcados como "precisa da resposta do mantenedor", pela meta que o mantenedor gravou às 11:10 (seguir pelo caminho recomendado, registrando tudo); o registro está no [relatório de decisões](../13-relatorio-de-decisoes.md).

## 1. Resumo

- Requisitos da parte: 199. Ausentes: 148. Parciais: 51. Atendidos: 0. Nenhum estado mudou em relação à lista de 24/12.
- A plataforma não tem, no código, os elementos do metamodelo desta parte: a busca na `main` por `correlationKey`, `CorrelationProperty`, `correlationSubscription`, `messageRef`, `signalRef`, `errorRef`, `escalation`, `ItemDefinition`, `itemRef`, `operationRef`, `inMessageRef` e `WSDL` não acha ocorrência em código de produção.
- O que existe: nome de evento em texto (`PG/NodeField.java`), sinal entregue a uma ativação ou por `runId` e nome (`RC/application/service/DeliverExternalSignal.java`), borda de exceção escolhida por uma pessoa (`PG/RunActions.java`), falha de atividade que abre incidente (`RW/adapters/in/engine/InterpreterWorkflow.java`).
- Divisão: nove fatias, soma de 128 pontos, contra os 34 registrados para a parte (D34).
- Há decisões que só o mantenedor pode fechar: estão marcadas na seção 3.

| Fatia | Título                                                              | Requisitos | Execução (suíte) | Pontos | Depende de                                                          |
| ----- | ------------------------------------------------------------------- | ---------: | ---------------: | -----: | ------------------------------------------------------------------- |
| F1    | Erros: definição, lançamento, captura e falha de atividade          |         36 |               11 |     21 | nenhuma fatia                                                       |
| F2    | Escalações e propagação entre escopos                               |         15 |                6 |      8 | F1                                                                  |
| F3    | Sinais: difusão entre instâncias e entrada externa                  |          8 |                4 |     13 | F1 (e F2 para o bloco de lançamento intermediário)                  |
| F4    | Mensagens: definição, envio, recebimento e dados                    |         29 |                4 |     21 | F1                                                                  |
| F5    | Correlação por chave                                                |         46 |               23 |     21 | F4                                                                  |
| F6    | Correlação por contexto e por predicado                             |         24 |               12 |     13 | F5; o caso de 11:11-153 depende do subprocesso de evento (parte 11) |
| F7    | Interface e Operation                                               |         28 |                0 |     13 | F1 (errorRefs) e F4 (inMessageRef e outMessageRef)                  |
| F8    | WSDL e EndPoint                                                     |          6 |                0 |     13 | F7; a escolha da biblioteca e a decisão de XSD da parte 14          |
| F9    | Colaboração definicional: chaves e mensagens nos fluxos de mensagem |          7 |                2 |      5 | F4 e F5; o desenho de pools é da parte 16                           |
| Total |                                                                     |        199 |               62 |    128 |                                                                     |

Abreviações de caminho usadas neste documento:

| Sigla | Caminho                                                                               |
| ----- | ------------------------------------------------------------------------------------- |
| PG    | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model` |
| PD    | `packages/process-document/src/main/java/dev/processplatform/process/document`        |
| PC    | `apps/backend/process/core/src/main/java/dev/processplatform/process/core`            |
| PA    | `apps/backend/process/src/main/java/dev/processplatform/process/adapters`             |
| RC    | `apps/backend/run/core/src/main/java/dev/processplatform/run/core`                    |
| RA    | `apps/backend/run/src/main/java/dev/processplatform/run/adapters`                     |
| RW    | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker`                |
| RP    | `packages/run-persistence/src/main/java/dev/processplatform/run/persistence`          |
| IC    | `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core`    |
| AW    | `apps/backend/activity-worker`                                                        |
| CT    | `packages/contracts`                                                                  |
| FE    | `apps/frontend/backoffice/src/app/(painel)/processos`                                 |
| E2E   | `apps/frontend/backoffice-e2e/src`                                                    |
| TF    | `infra/terraform/envs/local/data/main.tf`                                             |

## 2. Conferência do estado na `main`

Como foi feita:

1. As 461 citações de código da matriz para os 199 requisitos foram conferidas, arquivo, linha e trecho, contra a `main` em `b1bde5205`: nenhuma diverge.
2. Os termos do metamodelo foram buscados em `src/main` dos serviços e das libs, no painel, nos OpenAPI, no `activity-worker` e em `packages/contracts`. As ocorrências de `errorCode` em código de produção são chamadas ao SDK da AWS (`packages/outbox`, `OutboxPublisher.java:123`, e `activity-worker`, `internal/email/connector.go:154`), e as de `EndPoint` são endereços de serviço e de configuração, sem relação com o elemento do BPMN.
3. Os caminhos de execução foram lidos: `PG/Interpreter.java`, `PG/RunSignals.java`, `PG/RunActions.java`, `PG/RunCompiler.java`, `RW/adapters/in/engine/InterpreterWorkflow.java`, `ActivityFailures.java`, `DeliverExternalSignal.java`, `ExternalSignalRequestedRoute.java`, `InboundKind.java`, `InboundPayload.java` e o documento (`PD/DocumentReader.java`).

Resultado: os 148 ausentes e os 51 parciais se confirmam. O detalhe de cada requisito, com a citação, está no anexo. Nos ausentes, a citação é o ponto do código mais próximo do requisito; a ausência vem da busca e da leitura, e não da citação.

O que sustenta os parciais, por grupo:

| Grupo                 | O que existe                                      | Citação                                                        | O que falta                                   |
| --------------------- | ------------------------------------------------- | -------------------------------------------------------------- | --------------------------------------------- |
| Operation e Interface | atividade do catálogo com entrada, saída e versão | `PG/ActivityType.java:20-22`                                   | o elemento, os `errorRefs`, a `Interface`     |
| Espera por evento     | bloco `wait-event` com nome em texto              | `PG/NodeField.java:50`, `PG/RunSignals.java:55-58`             | `Message`, dados, correlação                  |
| Entrega externa       | `runId` e `eventName`, sem dados                  | `RW/adapters/in/queue/ExternalSignalRequestedRoute.java:42-47` | chave de correlação, carga                    |
| Erro                  | borda `error` acionada por pessoa                 | `PG/RunActions.java:210-219`, `PG/RunCompiler.java:179`        | `Error` nomeado, lançamento, falha automática |
| Falha de atividade    | incidente `activity-failed` ou `uncertain-effect` | `InterpreterWorkflow.java:1601-1663`                           | estado Failed com Error capturável            |
| Envio                 | bloco `send-message` com atividade de mensagem    | `PG/NodeTypes.java:177-179`                                    | `messageRef`, `operationRef`                  |

Achado fora desta parte, para a parte 2: o prazo da borda de exceção não é armado pelo worker. `RunOpenStep.Times` leva só `dueIn`, `deadline`, `duration` e `until` da etapa (`PG/RunOpenStep.java:57`), e o workflow arma o temporizador só com eles (`InterpreterWorkflow.java:1497`, `1504` e `1879`); a escolha da borda de menor prazo (`PG/RunSignals.java:35-52`) só roda quando vence um prazo da própria etapa, e no instante dele, e não no prazo da borda.

## 3. Decisões

Cada decisão traz as opções, a recomendada, o porquê e a fonte. As linhas `L` são do texto da especificação (`tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt`). Nenhuma está tomada: a recomendação vale depois de registrada no relatório de decisões da entrega.

### 3.1 Pontos em que o texto da especificação pede decisão (6)

#### D01. 02:02-101: CorrelationKey sem correlationPropertyRef é válida?

- **Opções:**
  - A. Aceitar no rascunho e recusar na publicação quando um evento, uma tarefa ou uma assinatura a usa. Ganha: documento válido pelo XSD continua legível e a execução não recebe chave vazia. Perde: publicação mais estrita que o XSD.
  - B. Publicar e tratar a chave vazia como nunca casada. Ganha: aceita tudo. Perde: mensagem que nunca chega, sem erro visível.
  - C. Recusar já na leitura do documento. Ganha: regra única. Perde: rascunho e futura importação de XML válido falham.
- **Recomendada:** A.
- **Por quê:** A tabela admite zero e o texto fala em uma ou mais; a validação é o lugar em que a plataforma já recusa o que não executa.
- **Fonte:** L4578-4580 e L4599-4600 da especificação; FieldRules.java:236-248 (recusas na validação).

#### D02. 02:02-110: CorrelationProperty.type é string ou QName?

- **Opções:**
  - A. Gravar como texto com o id de um ItemDefinition declarado ou um tipo simples (text, number, date, boolean). Ganha: serve às duas formas e é conferível. Perde: o QName de um XML importado vira texto.
  - B. Exigir QName. Ganha: fiel ao XSD. Perde: a plataforma não tem espaços de nomes.
- **Recomendada:** A.
- **Por quê:** O documento da plataforma é JSON sem namespaces.
- **Fonte:** L4632 (Table 8.32) e L4740 (XSD).

#### D03. 02:02-126: valores iniciais na criação da instância e preenchimento pelo primeiro envio ou recebimento

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Chave ligada a dados do processo é calculada na criação; chave sem vínculo fica como coringa até o primeiro envio ou recebimento a preencher; chave preenchida que casa tem preferência sobre coringa; mais de uma candidata na correlação por chave recusa com message_ambiguous. Ganha: atende as duas passagens. Perde: há uma regra de preferência que o texto não escreve.
  - B. Chave não preenchida nunca casa. Ganha: sem ambiguidade. Perde: contraria L4703-4705.
  - C. Só o coringa, sem preferência. Ganha: literal. Perde: com duas instâncias em aberto, toda mensagem é ambígua.
- **Recomendada:** A.
- **Por quê:** O próprio texto diz que o preenchimento pelo primeiro Send ou Receive continua valendo como alternativa.
- **Fonte:** L4703-4711 e a passagem de Key-based Correlation ("At runtime the first Send Task or Receive Task").

#### D04. 02:02-127: o que é SubscriptionProperty?

- **Opções:**
  - A. É o valor, por instância, produzido por um CorrelationPropertyBinding. Ganha: não cria elemento fora do metamodelo. Perde: interpretação de um nome que o texto só usa nesse parágrafo.
  - B. Um elemento novo, com atributos próprios. Perde: não há tabela nem XSD para ele.
- **Recomendada:** A.
- **Por quê:** O termo aparece só no parágrafo de execução, ligado ao FormalExpression do vínculo.
- **Fonte:** L4703-4711; duas ocorrências do termo no texto inteiro.

#### D05. 02:02-128: mudança posterior dos dados altera o critério de uma espera já aberta?

- **Opções:**
  - A. Recalcular e regravar a inscrição na mesma transação que grava os dados. Ganha: atende "can, again, change". Perde: uma escrita a mais por mudança.
  - B. Congelar os valores quando a espera abre. Ganha: simples. Perde: contraria o texto.
- **Recomendada:** A.
- **Por quê:** O texto diz que o critério muda implicitamente.
- **Fonte:** L4706-4709.

#### D06. 03:03-149: outMessageRef diz "at most one input Message"

- **Opções:**
  - A. Seguir o XSD: outMessageRef 0..1, mensagem de saída. Ganha: coerente com o nome e com o XSD.
  - B. Seguir a frase ao pé da letra. Perde: a saída da operação ficaria sem regra.
- **Recomendada:** A.
- **Por quê:** Erro de redação da própria tabela.
- **Fonte:** L5698-5699.

### 3.2 Perguntas em aberto e escolhas de desenho

#### D07. Table 2.4 cita structureRef em Message, e o metamodelo tem itemRef

- **Opções:**
  - A. Message.itemRef aponta o ItemDefinition, e structureRef é o ItemDefinition.structureRef. Ganha: um só modelo. Perde: o nome da tabela não vira atributo de Message.
  - B. Criar também Message.structureRef. Perde: dois caminhos para o mesmo dado.
- **Recomendada:** A.
- **Por quê:** O atributo do elemento é itemRef (03:03-072).
- **Fonte:** Table 2.4 (01:01-458); 8.3.11 Message, L5168-5265.

#### D08. Onde moram Message, Signal, Error, Escalation, ItemDefinition, Interface e correlação

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. No documento do processo (membro declarations), versionado, com hash e imutável na versão. Ganha: a versão publicada é autossuficiente e o modelo de raias já existe. Perde: a mesma definição se repete entre processos, casada por nome ou código.
  - B. Catálogo do workspace (agregado novo no process), com cópia na publicação. Ganha: uma fonte e uma tela de administração. Perde: agregado, permissões, rotas e regra de cópia novos.
  - C. Sinais e mensagens no workspace, o resto no processo. Ganha: reuso onde há comunicação. Perde: dois modelos.
- **Recomendada:** A.
- **Por quê:** ADR 0039 define a versão como o grafo exato; o Definitions do BPMN é o contêiner do arquivo do diagrama, que aqui é o documento do processo.
- **Fonte:** PG/Graph.java; FE/properties/lanes-editor.tsx; ADR 0039; L12149-12163.

#### D09. Como casar lançamento e captura entre processos diferentes

- **Opções:**
  - A. Message e Signal pelo name; Error pelo errorCode e Escalation pelo escalationCode; captura sem referência ou sem código pega qualquer um. Ganha: regra escrita na especificação para códigos e igual ao eventName de hoje. Perde: nomes iguais por engano se cruzam.
  - B. Identificador global gerado. Ganha: sem colisão. Perde: dois processos precisam copiar o id um do outro.
- **Recomendada:** A.
- **Por quê:** Os documentos são independentes e só o nome ou o código é comum.
- **Fonte:** 8.3.3 L4795-4835 e 8.3.4 L4838-4877; Activation.java:242.

#### D10. Linguagem de tipos do ItemDefinition.structureRef

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Recorte de JSON Schema 2020-12, com typeLanguage gravado; XSD decidido na parte 14. Ganha: reaproveita validador, formulário e contratos. Perde: a subclasse Common Executable exige XSD até a parte 14 fechar.
  - B. XSD já nesta parte. Ganha: atende a subclasse. Perde: antecipa a parte 14 sem os requisitos dela.
  - C. Os dois. Perde: dois validadores desde o início.
- **Recomendada:** A.
- **Por quê:** O ADR 0035 é o formato de dados tipados do repositório.
- **Fonte:** ADR 0035; 8.3.10 L5101-5163; 01:01-286 e 01:01-475 (lista de dados).

#### D11. Linguagem de messagePath e dataPath

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. CEL, com o atributo language em cada FormalExpression. Ganha: uma linguagem só, já avaliada no interpretador. Perde: XPath da subclasse Common Executable fica para a parte 14.
  - B. CEL e XPath já. Perde: dois motores de expressão.
- **Recomendada:** A.
- **Por quê:** ADR 0019; FormalExpression.language sobrescreve a linguagem das definições (03:03-013).
- **Fonte:** ADR 0019; packages/process-cel.

#### D12. 01:01-287: a linguagem de definição de interface deve ser WSDL

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Importar WSDL 1.1 e chamar SOAP (conector novo). Ganha: atende o requisito de ponta a ponta. Perde: parser e conector novos e dependência a escolher.
  - B. Só JSON Schema do catálogo, com o requisito não atendido. Ganha: nada novo. Perde: poda um requisito, o que a definição do mantenedor não permite.
  - C. WSDL só como fonte de nomes, chamada pelo conector HTTP. Perde: atendimento pela metade.
- **Recomendada:** A.
- **Por quê:** O mantenedor definiu que nada fica conceitual nem podado.
- **Fonte:** L1455-1459; plano da entrega, "O que o mantenedor definiu".

#### D13. Atividades do catálogo como Operations

- **Opções:**
  - A. Cada atividade é uma Operation de uma Interface embutida: entrada é a inMessage, saída a outMessage, códigos de falha os errorRefs, e a conexão é o EndPoint. Ganha: nada se duplica. Perde: as linhas parciais dependem dessa equivalência.
  - B. Interface só a declarada por quem modela. Perde: o catálogo fica fora do BPMN e as 51 parciais de serviço viram ausentes.
- **Recomendada:** A.
- **Por quê:** ADR 0044 já dá a cada atividade entrada, saída, tipo de conexão e versão imutável.
- **Fonte:** PG/ActivityType.java:20-22; CT/activities/http.request.v1.json.

#### D14. Que falhas viram Error BPMN e o que fica como falha técnica

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Falha definitiva (failed, depois das retentativas) vira Error com o código do conector e pode ser capturada; efeito incerto continua incidente, com a resolução nova "registrar como falha", que lança o Error; transitória segue repetindo; sem captura, incidente como hoje. Ganha: atende o fault interruptivo sem adivinhar efeito. Perde: o incerto pede uma pessoa.
  - B. Só as falhas que o autor mapear. Perde: o texto diz que o fault é erro interruptivo, sem mapeamento.
  - C. Tudo, inclusive o incerto, automaticamente. Perde: o fluxo seguiria como se o efeito não tivesse ocorrido.
- **Recomendada:** A.
- **Por quê:** O texto trata como erro o fault devolvido e a operação que falhou; o resultado incerto ainda não é nenhum dos dois.
- **Fonte:** L20016-20022; 8.3.3 L4798; AW/internal/core/errors.go:10-18; run/core Incident.java:27-37.

#### D15. Error e Escalation sem captura

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Error abre incidente unhandled-error (resoluções confirmar, que encerra o caminho, e cancelar a execução); Escalation é registrada na linha do tempo e o caminho segue. Ganha: nada some em silêncio. Perde: o texto só diz "unresolved".
  - B. Error encerra a execução como falha. Perde: derruba caminhos paralelos sem pessoa decidir.
  - C. Ignorar os dois. Perde: erro crítico invisível.
- **Recomendada:** A.
- **Por quê:** Erro é crítico e suspende no local; escalação não é crítica e continua.
- **Fonte:** L10906-10910.

#### D16. Precedência entre subprocesso de evento e evento de borda

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Do escopo mais interno para o externo: primeiro o subprocesso de evento do escopo, depois a borda desse escopo; no mesmo nível, o código específico antes do genérico. Ganha: segue o "innermost". Perde: a ordem entre os dois do mesmo escopo é leitura do texto.
  - B. Borda primeiro. Perde: o tratamento interno nunca roda quando há borda.
- **Recomendada:** A.
- **Por quê:** O subprocesso de evento está dentro do escopo; a borda, fora.
- **Fonte:** L10904-10906.

#### D17. Alcance do sinal e sinal sem ninguém à escuta

- **Opções:**
  - A. Todas as capturas inscritas no workspace naquele momento, inclusive a instância que lançou; sem inscritos, descarta e registra. Ganha: é a difusão descrita. Perde: quem se inscreve depois não recebe.
  - B. Guardar o sinal para inscritos futuros. Perde: o texto compara a um sinalizador, sem retenção.
- **Recomendada:** A.
- **Por quê:** Sinal é difusão sem alvo; o isolamento por workspace vem do ADR 0033.
- **Fonte:** L10898-10900 e L11741-11745; ADR 0033.

#### D18. Mensagem que chega antes de a espera existir

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Guardar pelo prazo declarado na Message e entregar quando a inscrição aparecer. Ganha: cobre a resposta que chega entre o envio e o recebimento. Perde: extensão que o texto não descreve e um prazo a escolher.
  - B. Recusar, como hoje (activation_not_waiting). Ganha: simples. Perde: com barramento assíncrono, a resposta rápida se perde.
- **Recomendada:** A.
- **Por quê:** O texto não fala em retenção nem em descarte, e a entrega por outbox não garante a ordem entre enviar e passar a esperar.
- **Fonte:** Busca por buffer, queued e discarded no texto sem ocorrência sobre mensagens; ADR 0032.

#### D19. O sinal de hoje, endereçado a uma ativação

- **Opções:**
  - A. Manter a rota como resolução direta de mensagem para versões publicadas e para esperas sem messageRef; definições novas usam correlação ou difusão. Ganha: versões publicadas iguais. Perde: dois caminhos convivem.
  - B. Remover a rota. Perde: quebra o ADR 0043 e o ADR 0048.
- **Recomendada:** A.
- **Por quê:** Endereçar a uma ativação é resolução direta, sem messageRef nem correlação.
- **Fonte:** ADR 0043, decisão dos sinais; DeliverExternalSignal.java:68.

#### D20. A Message de uma SendTask precisa de chave para chegar a uma ReceiveTask?

- **Opções:**
  - A. Casa por name e pelas CorrelationKeys; sem chave, entrega só se houver exatamente uma espera, e recusa como ambígua se houver várias. Ganha: caso simples sem configuração e nunca entrega à instância errada. Perde: recusa em carga.
  - B. Exigir chave em toda captura. Perde: processo simples não publica.
  - C. Entregar a todas. Perde: correlação por chave permite no máximo uma instância.
- **Recomendada:** A.
- **Por quê:** Na correlação por chave a mensagem casa com no máximo uma instância.
- **Fonte:** L20024-20030; DeliverExternalSignal.java:73.

#### D21. operationRef e messageRef na mesma SendTask ou ReceiveTask

- **Opções:**
  - A. Coexistem só se o inMessageRef (envio) ou o outMessageRef ou inMessageRef (recebimento) da operação for o messageRef; sem operationRef, a mensagem é publicada pela plataforma; com operationRef, a operação é chamada com a mensagem. Ganha: sem contradição possível. Perde: regra de validação que o texto não enuncia.
  - B. operationRef vence em silêncio. Perde: o messageRef vira enfeite.
- **Recomendada:** A.
- **Por quê:** A SendTask admite no máximo um DataInput, com ItemDefinition equivalente ao da Message.
- **Fonte:** L7853-7908 e L7910-7969; L5698.

#### D22. SendTask e evento intermediário de lançamento de mensagem; ReceiveTask e evento de captura

- **Opções:**
  - A. Mesmo envio e mesma correlação; a diferença é que a tarefa é Activity (borda, laço, entradas e saídas). Ganha: um só caminho de execução.
  - B. Semânticas separadas. Perde: nada no texto as separa no envio.
- **Recomendada:** A.
- **Por quê:** O texto manda o evento intermediário correlacionar como a Receive Task.
- **Fonte:** L20024-20030 e L20501.

#### D23. A mensagem de borda interrompe a atividade em qualquer estado?

- **Opções:**
  - A. Sim, inclusive atividade automática em andamento: o worker pede o cancelamento e registra que o efeito pode ter ocorrido. Ganha: segue o texto. Perde: efeito externo pode ter saído.
  - B. Esperar a atividade terminar. Perde: deixa de ser interrupção.
- **Recomendada:** A.
- **Por quê:** O texto cancela a Activity sem distinguir estado.
- **Fonte:** L20504-20511.

#### D24. Erro lançado em processo chamado ou em subprocesso sem borda

- **Opções:**
  - A. Sobe nível a nível, inclusive para a atividade de chamada da execução pai, que recebe o código no fim da filha; só o topo sem captura abre incidente. Ganha: é a propagação descrita. Perde: ChildFinished passa a levar o código.
  - B. A filha abre o próprio incidente. Perde: a borda da CallActivity nunca captura.
- **Recomendada:** A.
- **Por quê:** O gatilho vai ao escopo envolvente mais interno capaz de capturá-lo.
- **Fonte:** L10904-10906; PG/RunEvent.java (ChildFinished).

#### D25. supportedInterfaceRefs tem efeito na execução?

- **Opções:**
  - A. Não: gravado, conferido na validação e exibido. Ganha: não inventa comportamento. Perde: nada executável.
  - B. Restringir as mensagens aceitas pelo processo às das interfaces. Perde: o texto não pede.
- **Recomendada:** A.
- **Por quê:** O texto só diz que as interfaces definem o comportamento externo.
- **Fonte:** 04:04-122 e 08:08-072.

#### D26. Onde declarar CorrelationKey antes de existir colaboração desenhada

- **Opções:**
  - A. Nas definições do processo, como a colaboração definicional dele; a parte 16 desenha os pools e a 17 liga as chaves às conversas. Ganha: a correlação sai agora. Perde: o contêiner muda de tela depois.
  - B. Esperar as partes 16 e 17. Perde: as dependências ficam em círculo, porque a 16 depende da 1.
- **Recomendada:** A.
- **Por quê:** CorrelationKey pertence à colaboração ou ao nó de conversa, e o processo referencia a colaboração definicional.
- **Fonte:** L5805, L6653 e L7401-7408.

#### D27. Entrega de sinal e mensagem entre instâncias

- **Opções:**
  - A. Outbox, barramento, run-inbox e run-worker, com itens de inscrição na tabela do run (WS#<w>#SUB#<tipo>#<nome>). Ganha: segue os ADRs 0024, 0032 e 0040 e não pede índice novo. Perde: latência do barramento.
  - B. Um workflow sinaliza o outro direto. Perde: não há como achar os inscritos.
  - C. Atributos de busca do Temporal. Perde: consulta eventual dentro da regra de entrega.
- **Recomendada:** A.
- **Por quê:** Só o run-worker comanda workflows, e a troca entre instâncias é por mensagem.
- **Fonte:** ADR 0040; ADR 0032; RP/RunTable.java:63-80; TF linhas 246-262.

#### D28. Envio de mensagem para fora da plataforma e entrada de fora

- **Opções:**
  - A. Evento de webhook message.sent para participantes externos, mais as atividades de conector; entrada pelos tipos PUBLISH_MESSAGE e PUBLISH_SIGNAL da integração. Ganha: reaproveita assinatura, entrega e credencial. Perde: dois tipos de entrada novos.
  - B. Só conectores. Perde: não há como publicar mensagem de um processo para um assinante.
- **Recomendada:** A.
- **Por quê:** ADR 0048 já é o dono da entrada e da saída de eventos.
- **Fonte:** IC/domain/model/InboundKind.java:9; IC/domain/model/WebhookEvent.java.

#### D29. Número de semântica

- **Opções:**
  - A. 4 a partir da F1; as demais só sobem o número quando mudarem o que já é publicável; cada fatia tem o próprio marcador getVersion. Ganha: versões publicadas não mudam. Perde: a semântica 4 cresce ao longo das fatias.
  - B. Um número por fatia. Ganha: fronteira exata. Perde: até nove números para construções que versões antigas não conseguem conter.
  - C. Publicar 4 só na última fatia. Perde: nenhuma fatia fica provada de ponta a ponta.
- **Recomendada:** A.
- **Por quê:** O que as fatias F2 a F9 acrescentam são campos e tipos que uma versão antiga não tem.
- **Fonte:** ADR 0043; plano da entrega, linha 137; PG/Semantics.java:27.

#### D30. Forma no catálogo de nós

- **Opções:**
  - A. Manter os tipos atuais, acrescentar throw-event e receive-task e dar eventDefinitions a wait-event, exception e end. Ganha: versões e rascunhos continuam legíveis. Perde: os nomes internos não são os do BPMN.
  - B. Trocar pelos nomes do BPMN. Perde: migração de documentos e de execuções.
- **Recomendada:** A.
- **Por quê:** O painel já apresenta os tipos na notação BPMN, e o catálogo é versionado.
- **Fonte:** PG/NodeKind.java; PG/NodeTypes.java:17 (VERSION = 5).

#### D31. Tela das definições

- **Opções:**
  - A. Diálogo Definições no editor, aberto pela coluna da esquerda, com abas; editar pede processes:update e ver pede processes:read. Ganha: fica junto de quem usa. Perde: não há visão entre processos.
  - B. Rota própria no menu. Só faz sentido com o catálogo do workspace (D08 B).
- **Recomendada:** A.
- **Por quê:** As raias já são editadas nessa coluna.
- **Fonte:** FE/process-editor.tsx:101; FE/process-permissions.ts:3-5.

#### D32. Eventos de borda de mensagem, sinal e escalação

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. A parte 1 entrega a posição de borda desses gatilhos, e a parte 2 completa a semântica de borda. Ganha: os requisitos 10:10-221 e 10:10-325 fecham aqui. Perde: parte do trabalho da parte 2 vem antes.
  - B. Adiar a borda para a parte 2. Perde: requisitos desta parte ficam abertos até ela.
- **Recomendada:** A.
- **Por quê:** A parte 2 depende da 1.
- **Fonte:** Tabela de partes do plano da entrega.

#### D33. Requisitos que só fecham com outra parte (10:10-006, 10:10-007, 11:11-153, 02:02-094 a 096, 04:04-012 e 102)

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Mantê-los na parte 1, construir o mecanismo aqui e marcar atendido quando a parte dependente entregar (13 para compensação e cancelamento, 17 para conversas, 11 para o subprocesso de evento, 16 para o desenho dos pools). Ganha: a lista confirmada não muda. Perde: a issue #156 não fecha sozinha.
  - B. Movê-los para as partes dependentes. Ganha: cada parte fecha inteira. Perde: muda as listas e as contagens confirmadas.
- **Recomendada:** A.
- **Por quê:** Mover requisito é mudança de escopo, que é decisão do mantenedor.
- **Fonte:** Plano da entrega, tabela de partes.

#### D34. Estimativa

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Registrar a estimativa por fatia (soma 128) e revisar os 34 pontos da parte. Ganha: tamanho honesto. Perde: muda o total de 446.
  - B. Comprimir as fatias para somar 34. Perde: número sem base.
- **Recomendada:** A.
- **Por quê:** São 199 requisitos, nenhum atendido, em sete camadas.
- **Fonte:** Plano da entrega, tabela de partes, linha da parte 1.

#### D35. Quando sai a mensagem, o sinal, o erro ou a escalação de um evento de fim

- **Opções:**
  - A. Quando o caminho chega ao Fim, mesmo com outros caminhos ativos. Ganha: o resultado não espera o resto da instância. Perde: um erro de fim interrompe os outros caminhos do escopo que o capturar.
  - B. Só quando a instância termina. Perde: a resposta atrasa sem o texto pedir.
- **Recomendada:** A.
- **Por quê:** O lançamento é o efeito da ativação do evento.
- **Fonte:** 10.4.1, regras de execução do evento de lançamento, L10937-10943; 13.4.6 L20654-20682.

#### D36. O que dispara a borda de erro de um subprocesso

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Só um erro lançado dentro dele (evento de fim de erro ou falha de atividade, D14); a exceção registrada por pessoa continua nas versões publicadas e no tipo de borda que já existe. Ganha: segue a propagação. Perde: duas origens convivem na mesma borda.
  - B. Também uma ação externa sobre o subprocesso. Perde: erro é propagado, e não endereçado.
- **Recomendada:** A.
- **Por quê:** O erro vai do lugar do lançamento ao escopo envolvente.
- **Fonte:** L10904-10906; PG/RunActions.java:210-219.

### 3.3 Onde cada pergunta em aberto que toca a parte é respondida

| Pergunta (resumo)                                               | Resposta                                                                                              |
| --------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------- |
| MessageFlow para caixa preta exige confirmação de entrega?      | D22: o envio conclui ao enviar                                                                        |
| Quais falhas contam como erro do processo?                      | D14                                                                                                   |
| A Message da SendTask casa com a da ReceiveTask por qual chave? | D20                                                                                                   |
| O que a Operation determina em relação ao messageRef?           | D21                                                                                                   |
| Correlação ao criar a instância                                 | D03; a criação da instância por mensagem é da parte 3                                                 |
| Correlação do subprocesso de evento                             | D22 (captura correlaciona como a Receive Task) e D33 (fecha quando a parte 11 entregar o subprocesso) |
| Casamento do errorRef e precedência                             | D09 e D16                                                                                             |
| Casamento e propagação do escalationRef                         | D09, D16 e D24                                                                                        |
| Mensagem do evento de fim sai com outros caminhos ativos?       | D35                                                                                                   |
| Mensagem que chega antes da espera                              | D18                                                                                                   |
| Sinal endereçado a uma ativação atende à captura de mensagem?   | D19                                                                                                   |
| SendTask e evento de lançamento têm a mesma semântica?          | D22                                                                                                   |
| Alcance do sinal e sinal sem ouvinte                            | D17                                                                                                   |
| Mensagem interrompe a atividade em qualquer estado?             | D23                                                                                                   |
| Erro do processo chamado na borda da CallActivity               | D24                                                                                                   |
| Erro ou escalação sobe de nível sem borda?                      | D24                                                                                                   |
| O que dispara a borda de erro de um SubProcess?                 | D36                                                                                                   |
| supportedInterfaceRef tem efeito?                               | D25                                                                                                   |
| Como os errorRef de uma Operation entram no fluxo?              | D13 e D14                                                                                             |
| O que distingue ReceiveTask de evento de captura?               | D22                                                                                                   |
| Erro em instância de multi-instância                            | parte 10                                                                                              |
| Eventos de borda admitidos em SendTask e ReceiveTask            | partes 2 e 8                                                                                          |
| Gateway por eventos equivale a Receive Task com borda de tempo? | parte 7                                                                                               |
| Início por mensagem cria instância nova sempre?                 | parte 3                                                                                               |

## 4. Desenho

Os modelos seguidos são os do próprio repositório: a coleção de raias no documento (`PG/Graph.java`, `FE/properties/lanes-editor.tsx`), o interpretador puro (`ADR 0039`), o número de semântica (`ADR 0043`), o catálogo de atividades (`ADR 0044`), outbox e fila de entrada (`ADR 0032` e `0040`) e a rota de sinal do `run` (`RA/in/rest/RunSignalsResource.java`).

### 4.1 Definições no documento e no grafo

Membro opcional `declarations` no nível de cima do documento do processo (versão 2, sem mudança de número). O nome não é `definitions` porque `Definitions` já é a porta de repositório das definições de processo (`PublishVersion`).

```json
{
  "version": 2,
  "lanes": [],
  "declarations": {
    "itemDefinitions": [
      {
        "id": "item-pedido",
        "kind": "information",
        "collection": false,
        "structure": { "type": "object" }
      }
    ],
    "messages": [
      {
        "id": "msg-pedido",
        "name": "pedido.recebido",
        "itemRef": "item-pedido",
        "retention": "PT24H"
      }
    ],
    "signals": [
      { "id": "sig-parada", "name": "parada.geral", "itemRef": null }
    ],
    "errors": [
      {
        "id": "err-credito",
        "name": "Crédito negado",
        "errorCode": "credito_negado",
        "structureRef": null
      }
    ],
    "escalations": [
      {
        "id": "esc-prazo",
        "name": "Prazo em risco",
        "escalationCode": "prazo_risco",
        "structureRef": null
      }
    ],
    "eventDefinitions": [
      { "id": "ed-1", "type": "error", "errorRef": "err-credito" }
    ],
    "interfaces": [
      {
        "id": "if-1",
        "name": "Pedidos",
        "implementationRef": null,
        "operations": [
          {
            "id": "op-1",
            "name": "criar",
            "inMessageRef": "msg-pedido",
            "outMessageRef": null,
            "errorRefs": ["err-credito"]
          }
        ]
      }
    ],
    "supportedInterfaceRefs": [],
    "correlationProperties": [
      {
        "id": "prop-pedido",
        "name": "pedido",
        "type": "text",
        "retrievalExpressions": [
          { "messageRef": "msg-pedido", "messagePath": "mensagem.numero" }
        ]
      }
    ],
    "correlationKeys": [
      {
        "id": "key-pedido",
        "name": "Pedido",
        "correlationPropertyRefs": ["prop-pedido"]
      }
    ],
    "correlationSubscriptions": [
      {
        "id": "sub-1",
        "correlationKeyRef": "key-pedido",
        "bindings": [
          {
            "correlationPropertyRef": "prop-pedido",
            "dataPath": "etapas.pedido.numero"
          }
        ]
      }
    ],
    "collaboration": { "participants": [], "messageFlows": [] }
  }
}
```

Os valores do exemplo são ilustrativos; o prazo de retenção depende de D18.

- `PG/Graph.java` passa a `record Graph(nodes, edges, lanes, declarations)`, com `declarations` vazio por padrão; só o nível de cima as tem, como as raias.
- `PD/DocumentReader.java` e `PD/DocumentWriter.java` leem e escrevem o membro, com recusa por caminho (`DocumentPath`) para o que está errado. Hoje o leitor ignora campo de nó que não conhece; no membro novo ele é estrito.
- `PC/domain/model/CanonicalGraph.java` inclui `declarations` só quando há conteúdo. `FORMAT` continua 1 e o hash das versões publicadas não muda; um teste fixa o hash de um documento de referência.
- O rascunho viaja como objeto livre (`DocumentRequest.document` é `JsonObject`), e por isso o OpenAPI do `process` não muda de forma para as definições.

### 4.2 Catálogo de nós (versão 6)

| Tipo                                 | Hoje                                         | Passa a ter                                                                                         |
| ------------------------------------ | -------------------------------------------- | --------------------------------------------------------------------------------------------------- |
| `wait-event` (captura intermediária) | `eventName`                                  | `eventDefinitions` e `eventDefinitionRefs` (lista ordenada), saída de dados para os campos da etapa |
| `throw-event` (novo, F2)             | não existe                                   | definições de sinal, mensagem ou escalação, entrada por expressão (`inputMappings`)                 |
| `receive-task` (novo, F4)            | não existe                                   | `messageRef`, `operationRef`, saída de dados                                                        |
| `send-message` e `automated-task`    | atividade, conexão, `inputMappings`          | `messageRef`, `operationRef`                                                                        |
| `exception` (borda)                  | gatilho `error` ou `timeout`, `interrupting` | definições de erro, escalação, sinal ou mensagem                                                    |
| `end`                                | `outcome`                                    | definições de erro, escalação, sinal ou mensagem                                                    |

O início por mensagem ou sinal é da parte 3; o subprocesso de evento, da parte 11. Os subconjuntos por posição (11:11-005) seguem a Table 10.93 e as tabelas de cada evento, e ficam em `PG/NodeTypes.java`, de onde a validação e o painel os leem (`GET /v1/workspaces/{workspaceId}/node-types`).

### 4.3 Validação e publicação

Classes novas ao lado das regras atuais de `PC/domain/model` e compostas pelo `GraphValidator`: `DeclarationRules` (ids e nomes únicos, referências existentes), `EventRules` (definição permitida na posição, `messageRef` obrigatório, `errorCode` e `escalationCode` obrigatórios no lançamento, borda de erro só interruptiva, dados compatíveis com o `ItemDefinition`), `CorrelationRules` e `InterfaceRules`. Cada recusa é um código novo de problema, com o texto em PT-BR, como em `FieldRules`. A publicação continua gravando `Semantics.CURRENT` (`PC/domain/model/ProcessVersion.java:42`), e a simulação recebe respostas novas (mensagem, sinal, erro) por `PA/in/rest/SimulationReader.java`.

### 4.4 Interpretador puro

- Acontecimentos (`PG/RunEvent.java`): `ActivityFailed(step, token, code, values)`, `SignalReceived(step, token, signal, values)`, `MessageReceived` passa a levar o nome e os valores, `ChildFinished` passa a levar o código de erro ou de escalação não capturado na filha.
- Efeitos (`PG/RunEffect.java`): `ErrorThrown`, `ErrorCaught`, `ErrorUnresolved`, `EscalationThrown`, `EscalationCaught`, `EscalationUnresolved`, `SignalThrown`, `MessageSent`, `SubscriptionOpened`, `SubscriptionClosed`, `CorrelationUpdated`.
- Propagação: função pura a partir do lugar do lançamento, do escopo interno para o externo (D16), até a raiz; na execução filha, o código sobe no fim dela (D24).
- Correlação: a extração usa a porta `ExpressionEngine` já existente; o estado guarda os valores das chaves da instância (`PG/RunState.java`); o casamento é uma função pura da lib, chamada também por quem entrega a mensagem.
- Nada de relógio nem de identificador aleatório dentro da lib, como hoje.

### 4.5 Worker e entrega dos gatilhos

- Cada fatia entra com o próprio `Workflow.getVersion` (`bpmn-errors`, `bpmn-escalations`, `bpmn-signals`, `bpmn-messages`, `bpmn-correlation`), no padrão dos marcadores de `InterpreterWorkflow.java`, e com histórias de replay em `apps/backend/run/worker/src/test/resources/histories/`.
- Falha de atividade: o código já chega ao workflow (`ActivityFailures.Detail(code, message)`; o Go envia `failureDetail`). Antes de abrir o incidente, o workflow pergunta ao interpretador se há captura; havendo, aplica `ActivityFailed`; não havendo, abre o incidente como hoje. A falha incerta não traz código; a resolução "registrar como falha" aplica o código `effect_uncertain`.
- Envio: o worker grava na outbox o fato (`run.message-sent.v1` ou `run.signal-thrown.v1`) junto com a projeção; o barramento entrega na `run-inbox`; a rota nova em `RW/adapters/in/queue/` lê a partição de inscritos, casa as chaves e manda o update a cada workflow com o identificador `messageId#activationId` (repetição não duplica, `ADR 0032`).
- Inscrições: item gravado e removido junto com a ativação, na tabela do `run`, com a partição `WS#<workspaceId>#SUB#<message|signal>#<nome>`, no formato das chaves de `RP/RunTable.java:63-80`. Não pede índice novo.
- Retenção (D18): a mensagem sem inscrito vira item com TTL na mesma tabela; ao abrir a inscrição, o worker confere os itens guardados antes de esperar.

### 4.6 Serviços

| Serviço           | Mudança                                                                                                                                                                                                                                                                                                       |
| ----------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `process`         | validação, simulação, catálogo de nós 6, interfaces do catálogo de atividades, importação de WSDL (F8)                                                                                                                                                                                                        |
| `run`             | rota `POST /v1/workspaces/{workspaceId}/runs/{runId}/messages` (`executions:manage`, `Idempotency-Key`, `409 activation_not_waiting`), modelo em `RunSignalsResource`; chaves de correlação no detalhe da execução; causa de incidente `unhandled-error` e resolução `fail` (`RC/domain/model/Incident.java`) |
| `integration`     | `InboundKind` com `PUBLISH_MESSAGE` e `PUBLISH_SIGNAL`; `InboundPayload` passa a aceitar a carga em objeto (hoje só texto); evento de webhook `message.sent`                                                                                                                                                  |
| `task`            | nada: a exceção registrada por pessoa continua como está                                                                                                                                                                                                                                                      |
| `board`           | nada nesta parte; o início por mensagem é da parte 3                                                                                                                                                                                                                                                          |
| `activity-worker` | F1 usa os códigos atuais; F8 traz o conector SOAP                                                                                                                                                                                                                                                             |

Entre serviços, nenhuma operação síncrona nova: tudo que muda estado vai por comando ou evento (`ADR 0024`).

### 4.7 Contratos e infraestrutura

- `packages/contracts/schemas`: `run.message-sent.v1`, `run.signal-thrown.v1`, `run.message-publication-requested.v1`, `run.message-requested.v1`, `run.signal-publication-requested.v1`; o `integration.webhook-event.v1` ganha o tipo de mensagem.
- `packages/contracts/activities`: `activity-type.schema.json` ganha a lista de códigos de falha; `soap.call.v1.json` na F8. Versão de atividade publicada é imutável (`ADR 0044`): se o esquema de uma atividade existente mudar de forma incompatível, sai uma versão nova.
- OpenAPI: `process` (problemas de validação, simulação, operações das atividades, importação de WSDL), `run` (rota de mensagem, chaves, incidente), `integration` (tipos de entrada).
- Terraform: linhas novas em `message_destinations` (`TF`, a partir da linha 246) para os comandos e fatos acima; nenhuma tabela ou índice novo.

### 4.8 Semântica e versões publicadas

- O número novo é 4 (`PG/Semantics.java`, hoje `CURRENT = 3`), com um método nomeado para cada comportamento, no padrão de `timerWaitsByItself` e `runsCatalogActivities`.
- A semântica 4 liga: falha definitiva de atividade consultando as capturas, propagação de erro e escalação, e a execução das definições de evento.
- Versão publicada antes continua igual por quatro razões: o documento da versão é imutável; o membro `declarations` não existe nele; o hash canônico não muda; e o comportamento novo depende do número gravado na versão.
- Execuções em andamento: o desvio no workflow é protegido por `getVersion`, e as histórias gravadas continuam passando no replay.
- A migração de execuções entre versões com semânticas diferentes e esperas abertas precisa ser conferida na F1 (ver riscos).

### 4.9 ADRs

- **ADR 0057, novo**: eventos, mensagens, sinais, erros e escalações: onde moram as definições, como se casam, propagação, correlação, retenção, inscrições e semântica 4.
- Revisão no mesmo PR da fatia que muda o que dizem: `0039` (forma canônica com as definições), `0043` (semântica 4; o sinal por ativação como resolução direta; a correlação adiada passa a existir), `0044` (códigos de falha como erros, resolução `fail`, conector SOAP), `0048` (tipos de entrada e evento de webhook novos).

### 4.10 Telas

Onde a pessoa cria e edita cada definição: botão **Definições** na coluna da esquerda do editor (`FE/process-editor.tsx`, junto das raias, só no processo principal), que abre um diálogo com abas, no molde do `FE/form-builder/form-builder-dialog.tsx`. Rota: a do editor (`/processos`). Ver pede `processes:read`; criar, editar e remover pedem `processes:update`; publicar continua com `processes:publish`.

| Tela                                                                                                        | Rota e menu                                  | Permissão                                                                                  | Carregando                                            | Vazio                                                                                         | Erro                                                                                           |
| ----------------------------------------------------------------------------------------------------------- | -------------------------------------------- | ------------------------------------------------------------------------------------------ | ----------------------------------------------------- | --------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------- |
| Definições, abas Itens de dados, Mensagens, Sinais, Erros, Escalações, Interfaces, Correlação e Colaboração | `/processos`, botão no editor                | `processes:read` e `processes:update`                                                      | junto com a abertura do processo (sem pedido próprio) | "Nenhuma mensagem definida" (um texto por aba) com a ação de criar; sem permissão, só leitura | problema de validação no item, como nos blocos; recusa de remover item em uso diz onde é usado |
| Importar WSDL (aba Interfaces)                                                                              | mesma                                        | `processes:update`                                                                         | indicador no botão                                    | arquivo sem operação: aviso                                                                   | `ErrorState` com o motivo devolvido pelo `process`                                             |
| Propriedades do evento e da tarefa (escolher definição ou criar na hora)                                    | painel de propriedades do editor             | `processes:update`                                                                         | não há pedido                                         | lista vazia com a ação de criar                                                               | marca de problema no bloco                                                                     |
| Execução: esperas de mensagem e sinal, chaves, "Registrar mensagem"                                         | `/processos/execucao`                        | `executions:read` para ver, `executions:manage` para registrar                             | o da tela atual                                       | sem espera, a seção não aparece                                                               | recusa do `run` com o texto do código                                                          |
| Intervenções: "Erro sem captura" e "Registrar como falha"                                                   | `/processos/intervencoes`                    | `executions:read` para ver, `executions:manage` para resolver (`RunInterventions.java:26`) | o da tela atual                                       | o da tela atual                                                                               | o da tela atual                                                                                |
| Entrada externa: publicar mensagem ou sinal                                                                 | `/administracao/integracoes`, aba de entrada | `workspace:manage`                                                                         | o da tela atual                                       | o da tela atual                                                                               | o da tela atual                                                                                |

Todo campo do formulário de definições usa o `CheckField` para caixa de marcação e texto em PT-BR com rótulos acessíveis, como manda o `AGENTS.md` do painel. A biblioteca de blocos ganha "Lançar evento" e "Receber mensagem" com os símbolos da notação já usada (`FE/model/block-notation.ts`).

### 4.11 Observabilidade

O que cada coisa nova da parte precisa mostrar quando roda: a linha de log, a medida, o rastro e o painel. A seção diz o que **deve existir** ao fim de cada fatia; ela não afirma o que o código já tem.

Fontes: o guia `docs/guides/observabilidade-de-recurso-novo.md` (o checklist por tipo de mudança; ele entra na `main` com o trabalho de observabilidade da outra frente), os ADRs [0051](../../../docs/adr/0051-pilha-local-de-observabilidade.md), [0052](../../../docs/adr/0052-traces-http-com-opentelemetry-nos-servicos.md), [0055](../../../docs/adr/0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md) e [0056](../../../docs/adr/0056-traces-no-temporal.md) e, no que eles não cobrem, o código citado. As decisões M1 a M5 estão no [relatório de decisões](../13-relatorio-de-decisoes.md), entrada "Retomada (24/12 17:22)".

#### Regras das linhas e das medidas (valem para as partes 1 a 5)

1. **O núcleo não loga.** `packages/process-graph` e `RC` devolvem o resultado como valor (veredito, contagem), e a linha sai do adaptador: a rota da fila, o workflow, o consumidor.
2. **O fato já é o registro durável.** O que vira fato aparece na linha do tempo da execução; não se escreve também uma linha de log para dizer que ele foi gravado. A linha é para o que **não** vira fato: o que foi recusado, ignorado, repetido, guardado ou recebido tarde.
3. **No workflow**, só `Workflow.getLogger` (outro logger repete a linha a cada replay), com `run={}` e `operationId={}` no texto (M4), porque a chave não está no MDC. O valor é o `correlationId` da entrada (`RW/adapters/in/engine/RunInput.java:32`). Nenhum span é aberto dentro do workflow.
4. **Na rota da fila**, a linha sai dentro de `LogContext.during(message.logFields(), ...)`, porque o caso de uso responde em outra thread. Zero também é resultado: a linha sai do mesmo jeito.
5. **Nível**: `INFO` para o resultado de uma entrega e para o que chegou e não mudou nada; `WARN` quando alguém precisa olhar; `ERROR` só para o inesperado. Abrir e fechar inscrição, armar e recalcular são passo a passo e não têm linha.
6. **Medida**: constante nova em `packages/outbox/src/main/java/dev/processplatform/outbox/MetricLines.java`, com nome em PascalCase como as que existem (`MessageAge`, `RunTransitions`). A dimensão é só `Service`; o que distingue um caso do outro vai como propriedade, porque o `MetricLines` não aceita outra dimensão. Nome novo é **proposta**, salvo o que uma decisão já fixou. O que vira fato conta uma vez **na gravação do fato** (`packages/run-persistence`), e o resultado de uma entrega conta na rota. O descarte que só o workflow vê conta pelo `Workflow.getLogger`, que cala no replay; por outro logger, cada histórico relido contaria de novo.
7. **Prova**: cada linha nova tem teste com `CapturedLog.assertCorrelated` (nível, campos e chaves), e cada medida, com o `MetricLines` recebendo as linhas numa lista. Todo caminho novo do workflow tem história gravada nas **duas** listas de replay, a de `RecordedHistoriesReplayTest` e a de `WorkflowTracingReplayTest`; esquecer a segunda não quebra teste nenhum.

#### O que a parte cria, contra o checklist do guia

| O que a parte cria                                                                                                           | Tipo no checklist                   | Vem sozinho (mecanismo)                                                                                                                                                   | Tem de ser escrito                                                                                                                                                                                                                                        | Onde (fatia)                                                                                 |
| ---------------------------------------------------------------------------------------------------------------------------- | ----------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------- |
| Efeitos `ErrorThrown`, `ErrorCaught`, `ErrorUnresolved`                                                                      | efeito do interpretador e fato      | linha do tempo, outbox, registro de mudanças, correlação e `traceparent` (`CommandRecords`, `OutboxItem`); span `RunActivity:` da projeção                                | cada elo do efeito ao fato, na ordem do guia (`EffectView`, emissão no workflow, `EffectTranslation`, `InterpreterEffect`, `ProcessRun`, `RunFact`, `EventBodies`); o texto na linha do tempo, com o nome e o código do erro                              | RW, RC, RP, `apps/frontend/backoffice/src/shared/process/timeline-text.ts` (F1)              |
| Falha definitiva de atividade que pergunta por captura (`ActivityFailed`)                                                    | workflow                            | `activity_failed` por tentativa no `activity-worker`, com o `code`; span da atividade no trace da execução                                                                | nada além do fato, quando há captura: a falha tratada pelo processo não é aviso; sem captura, a linha do incidente                                                                                                                                        | RW/adapters/in/engine/InterpreterWorkflow.java (F1)                                          |
| Incidente `unhandled-error`                                                                                                  | incidente                           | fatos `run.incident-*`, lista de incidentes                                                                                                                               | a linha `WARN` com execução, ativação, origem e código; texto da causa na tela                                                                                                                                                                            | InterpreterWorkflow.java, FE/intervencoes (F1)                                               |
| Resolução `fail` (aplica `effect_uncertain`)                                                                                 | intervenção                         | `request_completed` da rota, fato do pedido, tudo o que o `InboxPoller` registra na entrega                                                                               | a recusa como fato (`run.incident-resolution-rejected.v1`, que já existe para as outras resoluções) e o texto dela                                                                                                                                        | RC, RW (F1)                                                                                  |
| Efeitos `EscalationThrown`, `EscalationCaught`, `EscalationUnresolved`                                                       | efeito do interpretador e fato      | o mesmo dos efeitos de erro                                                                                                                                               | os elos e o texto; a escalação sem captura fica na linha do tempo (D15), sem linha de log                                                                                                                                                                 | RW, RC, RP, `timeline-text.ts` (F2)                                                          |
| Escalação que sobe da execução filha para a mãe (sinal de workflow para workflow)                                            | sinal do Temporal                   | span `SignalExternalWorkflow:<sinal>` do lado da filha, no trace das duas; nada do lado da mãe; nenhuma linha, medida, `eventId` ou DLQ                                   | a linha de cada descarte, dos dois lados (tabela seguinte); história nas duas listas de replay e a asserção do span                                                                                                                                       | InterpreterWorkflow.java (F2)                                                                |
| Efeito `SignalThrown` e mensagem `run.signal-thrown.v1`                                                                      | fato e mensagem no barramento       | item da outbox, span `publish <tipo>` com link, `WARN` e republicação pela varredura (`OutboxPending`), `ERROR` da recusa pelo esquema                                    | esquema com `traceparent` opcional, exemplo `valid/with-traceparent.json`, destino em `message_destinations`, texto do fato e linha no runbook da DLQ                                                                                                     | CT/schemas, CT/examples, TF, `docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md` (F3)        |
| Comando `run.signal-publication-requested.v1` e entrada `PUBLISH_SIGNAL`                                                     | mensagem e rota HTTP que já existe  | na entrada, `request_completed` e o trace; na mensagem, o mesmo da linha anterior                                                                                         | o mesmo da linha anterior; o código da recusa da carga, com o texto. O `integration` não põe `workspaceId` nem `operationId` nas linhas dele (lacuna 4 do guia)                                                                                           | IC, CT, TF (F3)                                                                              |
| Rotas `SignalThrownRoute` e `SignalPublicationRequestedRoute`                                                                | consumidor                          | chaves no MDC, `MessageAge` com `messageType`, span `process <tipo>` com link, `WARN` da falha, linha do lote (`InboxPoller`)                                             | a linha do resultado da difusão, com as contagens, e a medida do alcance (M5)                                                                                                                                                                             | RW/adapters/in/queue (F3)                                                                    |
| Entrega do sinal a cada execução inscrita                                                                                    | sinal do Temporal                   | span `SignalWorkflow:<sinal>` dentro do `process <tipo>`                                                                                                                  | a linha da execução encerrada, com as chaves; as linhas do que o workflow ignora ou recusa                                                                                                                                                                | RW/adapters/out/engine/TemporalExecutionEngine.java, InterpreterWorkflow.java (F3)           |
| Efeitos `SubscriptionOpened` e `SubscriptionClosed` e o item da inscrição                                                    | efeito do interpretador             | a gravação na transação da projeção                                                                                                                                       | nada: é passo a passo. A espera aparece pela ativação aberta e pelo fato da espera                                                                                                                                                                        | RP (F3, F4)                                                                                  |
| Rota `POST /v1/workspaces/{workspaceId}/runs/{runId}/messages`                                                               | rota HTTP em serviço Java           | `request_completed`, `requestId`, trace, medidas por rota, `workspaceId` e `runId` no MDC (`RequestCapture` do `run`)                                                     | o `code` `activation_not_waiting` com status 409 e texto no painel; a rota na lista fixa do BFF, com os nomes `{workspaceId}` e `{runId}` (`apps/backend/backoffice-bff/cmd/backoffice-bff/run_routes.go:11`)                                             | RA/in/rest/RunMessagesResource.java, BFF (F4)                                                |
| Mensagens `run.message-sent.v1`, `run.message-publication-requested.v1` e `run.message-requested.v1`                         | mensagem no barramento              | o mesmo do sinal                                                                                                                                                          | três esquemas com `traceparent`, três exemplos, três destinos e as linhas do runbook                                                                                                                                                                      | CT, TF, runbook (F4)                                                                         |
| Consumo das três mensagens na `run-inbox`                                                                                    | consumidor                          | o mesmo das rotas do sinal                                                                                                                                                | a linha do resultado da entrega e a medida `MessageDeliveries` (proposta)                                                                                                                                                                                 | RW/adapters/in/queue (F4, F5 e F6)                                                           |
| Entrega da mensagem por update, com `messageId#activationId`                                                                 | update do Temporal                  | span `UpdateWorkflow:`; `HandleUpdate` é silenciado                                                                                                                       | as linhas da repetição e da recusa; história nas duas listas                                                                                                                                                                                              | InterpreterWorkflow.java (F4)                                                                |
| Evento de webhook `message.sent`                                                                                             | mensagem no barramento              | no `integration-consumer`, `Inbox message fanned out` com o número de assinaturas e `Delivery attempt finished` com o resultado; estado da entrega na tela de integrações | o tipo no esquema `integration.webhook-event.v1` e um exemplo. O `traceparent` **não** vai no webhook (ADR 0055). A `MessageAge` e a `OutboxPending` não saem dessa aplicação (lacunas 1 e 10)                                                            | IC, CT (F4)                                                                                  |
| Mensagem guardada pelo prazo (item com TTL)                                                                                  | tabela                              | nada                                                                                                                                                                      | a linha ao guardar, a linha ao entregar a guardada, a do vencimento (ponto em aberto 1) e a medida `MessageRetentionTime` (proposta)                                                                                                                      | RW, RP (F5)                                                                                  |
| Efeito `CorrelationUpdated` e o recálculo da inscrição                                                                       | efeito do interpretador             | a gravação na transação dos dados                                                                                                                                         | nada no log: a tela mostra a chave da execução; em log, só o **nome** da chave, nunca o valor                                                                                                                                                             | RW, FE/viewer (F5 e F6)                                                                      |
| Declarações, validação, catálogo de nós 6, Interface e Operation, colaboração definicional                                   | rota HTTP que já existe e erro novo | `request_completed` das rotas de validação, publicação e simulação do `process`                                                                                           | o texto de cada código novo de problema. Recusa de regra não é logada, por decisão da base (lacuna 12)                                                                                                                                                    | PC, FE (F1 a F9)                                                                             |
| Importação de WSDL                                                                                                           | rota HTTP em serviço Java           | `request_completed`, `requestId`, trace e medidas por rota                                                                                                                | a rota na lista do BFF (`process_routes.go`); os códigos da recusa e os textos; a linha do resultado e a da dependência que falhou, com `workspaceId` e `requestId` no texto, porque o `process` não tem `RequestCapture` (lacuna 4)                      | PA/in/rest, PA/out, BFF (F8)                                                                 |
| Atividade `soap.call.v1` e conector SOAP                                                                                     | atividade automática em Go          | `activity_completed` e `activity_failed` por tentativa, trace, incidente pelo tipo do erro                                                                                | a entrada no catálogo, a ligação com `measured` (dá `ConnectorCallDuration` e `ConnectorFailures` com o valor novo na dimensão `Connector`), o `code` de cada falha em minúsculas e sublinhado, a chave nova em `safeKeys` e o destino sem instrumentação | AW/cmd/activity-worker (`engine.go`, `runtime.go`), AW/internal/soapcall, CT/activities (F8) |
| Marcadores `bpmn-errors`, `bpmn-escalations`, `bpmn-signals`, `bpmn-messages`, `bpmn-correlation` e as seis histórias novas  | workflow                            | o replay de cada história com os interceptors de trace, quando ela está na segunda lista                                                                                  | cada história nas duas listas                                                                                                                                                                                                                             | `apps/backend/run/worker/src/test` (F1 a F6)                                                 |
| Telas: Definições, propriedades do evento, "Registrar mensagem", "Registrar como falha", entrada externa, importação de WSDL | tela                                | o pedido, a partir do BFF, com o `X-Request-Id` na resposta                                                                                                               | texto de cada fato e de cada código, com os testes `timeline-text.spec.ts` e o dos códigos; o estado de falha de cada ação                                                                                                                                | FE, `shared/process`, `shared/api` (F1 a F9)                                                 |

#### Recusas, descartes e decisões que levam linha de log

Os campos "chaves" são as do MDC da mensagem (`workspaceId`, `runId`, `operationId`), pelo `LogContext`. Nas linhas do workflow, `run` e `operationId` vão no texto.

| Caso, com a decisão do desenho                                                                         | Nível  | Campos da linha                                                                                                                         | Quem escreve                                   | Fatia |
| ------------------------------------------------------------------------------------------------------ | ------ | --------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------- | ----- |
| Erro sem captura abre o incidente `unhandled-error` (D15)                                              | `WARN` | `run`, `operationId`, ativação, origem, código do erro                                                                                  | workflow                                       | F1    |
| Escalação da filha com a mãe já encerrada: fica sem destino (D24)                                      | `INFO` | `run`, `operationId`, execução mãe, código, quantidade de escalações que ficaram sem destino                                            | workflow da filha                              | F2    |
| Escalação repetida, já tratada pela mãe                                                                | `INFO` | `run`, `operationId`, execução filha, código                                                                                            | workflow da mãe                                | F2    |
| Escalação de filha que a mãe não espera mais                                                           | `INFO` | `run`, `operationId`, execução filha, código                                                                                            | workflow da mãe                                | F2    |
| Escalação da filha recusada pelo interpretador                                                         | `WARN` | `run`, `operationId`, execução filha, código                                                                                            | workflow da mãe                                | F2    |
| Resultado da difusão, inclusive sem ninguém à escuta ("descarta e registra", D17)                      | `INFO` | chaves, nome do sinal, inscritas, entregues, já encerradas, execução que lançou (ou integração), `eventId`                              | as duas rotas do sinal                         | F3    |
| Entrega a execução que já encerrou: não conta como entregue                                            | `INFO` | chaves, execução destino, nome do sinal                                                                                                 | `TemporalExecutionEngine`, com as chaves       | F3    |
| Sinal repetido, pelo `deliveryId`                                                                      | `INFO` | `run`, `operationId`, nome do sinal, `deliveryId`                                                                                       | workflow                                       | F3    |
| Execução que não escuta mais o sinal quando ele chega                                                  | `INFO` | `run`, `operationId`, nome do sinal, `deliveryId`                                                                                       | workflow                                       | F3    |
| Sinal recusado pelo interpretador                                                                      | `WARN` | `run`, `operationId`, nome do sinal, motivo                                                                                             | workflow                                       | F3    |
| Resultado da entrega de uma mensagem                                                                   | `INFO` | chaves, nome da mensagem, `messageId`, resultado (`delivered`, `retained`, `ambiguous`, `mismatched` ou `not_waiting`), quantas esperas | a rota que consome a mensagem                  | F4    |
| Mensagem para uma ativação que deixou de esperar entre o pedido e a entrega (`activation_not_waiting`) | `INFO` | `run`, `operationId`, ativação, `messageId`                                                                                             | workflow; ver o ponto em aberto 3              | F4    |
| Entrega repetida, pelo `messageId#activationId`                                                        | `INFO` | `run`, `operationId`, ativação, `messageId`                                                                                             | workflow                                       | F4    |
| Mensagem de borda que cancela atividade em curso, com o efeito possível (D23)                          | `WARN` | `run`, `operationId`, ativação, atividade, nome da mensagem; e o fato de que o efeito pode ter ocorrido                                 | workflow                                       | F4    |
| Mensagem sem espera, guardada (D18)                                                                    | `INFO` | chaves, nome da mensagem, `messageId`, instante em que vence                                                                            | a rota que consome a mensagem                  | F5    |
| Mensagem guardada entregue quando a inscrição abre (D18)                                               | `INFO` | `run`, `operationId`, ativação, nome da mensagem, `messageId`, tempo guardada                                                           | quem confere os guardados ao abrir a inscrição | F5    |
| Mensagem guardada que venceu sem ninguém a esperar                                                     | `WARN` | nome da mensagem, `messageId`, workspace, desde quando                                                                                  | ponto em aberto 1                              | F5    |
| Mais de uma candidata na correlação por chave (`message_ambiguous`, D03 e D20)                         | `WARN` | chaves, nome da mensagem, `messageId`, quantas candidatas, **nomes** das chaves de correlação                                           | a rota que consome a mensagem                  | F5    |
| Valor de chave que não bate com o da instância (`correlation_mismatch`)                                | `WARN` | chaves, execução, nome da mensagem, `messageId`, **nome** da chave que divergiu                                                         | a rota ou o workflow, conforme quem recusar    | F5    |
| WSDL importado                                                                                         | `INFO` | workspace, processo, `requestId`, contagem de interfaces, operações, mensagens e tipos                                                  | o recurso da importação                        | F8    |
| Documento externo do WSDL que não pôde ser buscado, ou que a guarda de destino barrou                  | `WARN` | workspace, `requestId`, código, só o host do destino                                                                                    | o adaptador do leitor                          | F8    |

Sem linha nova, e por quê:

- **Falha de atividade com captura, erro e escalação capturados ou propagados, escalação sem captura**: são fatos na linha do tempo.
- **Uma entrega da difusão que falha**: o comando inteiro falha, a mensagem volta, e o `InboxPoller` já registra o `WARN` com o tipo, o `eventId` e o número de recebimentos.
- **Recusa na rota HTTP** (`409`, `422`, carga externa malformada): o status sai na `request_completed` e o código vai no corpo; a base não loga recusa de regra (lacuna 12 do guia).
- **Falha do conector SOAP**: a `activity_failed` já traz o tipo e o `code`.

#### Medidas

| Medida                                                                                 | Situação                                | Unidade e valor                                                                       | Quando conta                                                                                     | Propriedades                                                                                           | Onde (fatia)                                                              |
| -------------------------------------------------------------------------------------- | --------------------------------------- | ------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------- |
| `SignalBroadcastReach`                                                                 | decidida (M5)                           | `Count`: quantas execuções receberam o sinal; zero também conta, e a já encerrada não | uma vez por mensagem difundida, depois das entregas                                              | `messageType`, `signalName`                                                                            | rotas do sinal no `run-worker` (F3)                                       |
| `ErrorThrown`, `ErrorCaught`, `ErrorPropagated`, `ErrorUnhandled`                      | nomes do pacote de correção das F1 a F3 | `Count`: 1 por fato                                                                   | na gravação do fato                                                                              | `errorCode`; `origin` no lançado                                                                       | `run-persistence` (F1)                                                    |
| `EscalationThrown`, `EscalationCaught`, `EscalationPropagated`, `EscalationUnresolved` | idem                                    | `Count`: 1 por fato                                                                   | na gravação do fato                                                                              | `escalationCode`; `origin` no lançado e no sem captura; `interrupting` no capturado                    | `run-persistence` (F2)                                                    |
| `SignalThrown`, `SignalCaught`                                                         | idem                                    | `Count`: 1 por fato                                                                   | na gravação do fato                                                                              | `signalName`; `interrupting` no capturado                                                              | `run-persistence` (F3)                                                    |
| `EscalationDiscarded`, `SignalDiscarded`                                               | idem                                    | `Count`: 1 por descarte                                                               | junto da linha do descarte                                                                       | `escalationCode` ou `signalName`; `reason` (como `repeated`, `run_closed`, `not_listening`, `refused`) | workflow (F2 e F3)                                                        |
| `MessageDeliveries`                                                                    | proposta                                | `Count`: quantas esperas receberam a mensagem; zero também conta                      | uma vez por mensagem consumida, com o resultado                                                  | `messageType`, `messageName`, `result` (os mesmos da linha)                                            | rotas da mensagem no `run-worker` (F4; os resultados da correlação na F5) |
| `MessageRetentionTime`                                                                 | proposta                                | `Milliseconds`: de guardar a mensagem até entregá-la                                  | quando a inscrição abre e leva a guardada; é o que diz se o prazo de retenção está bem escolhido | `messageName`                                                                                          | `run-worker` (F5)                                                         |
| `ConnectorCallDuration` e `ConnectorFailures`                                          | já existem; ganham um valor na dimensão | as de hoje                                                                            | a cada chamada do conector SOAP                                                                  | dimensão `Connector` com o tipo de conexão que a F8 der ao SOAP                                        | `activity-worker`, por `measured` (F8)                                    |
| `MessageAge`                                                                           | já existe; nada a fazer                 | as de hoje                                                                            | a cada mensagem nova da `run-inbox`                                                              | `messageType` com os cinco tipos novos                                                                 | `InboxPoller` (F3 e F4)                                                   |

Os nomes das F1 a F3 são os que o pacote de correção está escrevendo, lidos no código ainda sem commit em 24/12; se um deles mudar até entrar na `main`, vale o do código, e a tabela é ajustada. As fatias seguintes seguem o mesmo padrão: uma contagem por fato de evento e uma por descarte, com `reason`.

Por que medir o alcance do sinal: não há proteção contra laço de sinais (um processo que escuta e lança o mesmo sinal). O laço aparece como `SignalBroadcastReach` contando sem parar para o mesmo `signalName`.

#### Rastro

- O tipo com esquema dá nome ao span: `publish run.signal-thrown.v1` e `process run.signal-thrown.v1`, ligados por **link**, e não por pai (ADR 0055). Por isso toda mensagem nova desta parte tem esquema.
- Dentro do `process`, o span do sinal ou do update do Temporal. O que a execução faz **depois** de receber o sinal ou a mensagem fica no trace do **início** dela (ADR 0056); quem liga os dois é o `runId`.
- A mensagem lançada pelo processo é gravada por uma atividade do workflow. O guia avisa que nenhum teste prova o `traceparent` no item gravado assim: a F3 e a F4 provam, ou registram a lacuna.
- O webhook `message.sent` e a chamada SOAP saem sem contexto de trace para fora da plataforma.

#### O que não vai para log nem para medida

Os valores da carga de um sinal, de uma mensagem, de um erro e de uma escalação; os **valores** das chaves de correlação (risco 7); o conteúdo do `ItemDefinition`; a mensagem de erro livre do serviço chamado, inclusive o texto do Fault do SOAP; o corpo do WSDL e a URL com query; credencial e segredo da conexão; o token da entrada externa. Vão só nomes (do sinal, da mensagem, da chave), códigos, ids e contagens.

#### Painel local

Pela M1, um painel no Grafana local que lê as linhas EMF pelo Loki, sem alarme. É o painel próprio "Execução" (relatório de decisões, "Retomada (24/12 17:31)"), em `infra/terraform/modules/observability-stack/config/`, ligado em `main.tf` do módulo como os quatro que existem, com o assert no teste do módulo. Ele nasce no pacote de correção das F1 a F3, com erros, escalações, sinais, alcance da difusão e descartes; cada fatia seguinte que cria medida acrescenta os quadros dela ao mesmo arquivo. Quadros que esta parte precisa ter:

- alcance dos sinais por `signalName`, com a contagem de difusões, que é onde um laço aparece;
- erros, escalações e descartes por código e por `reason`;
- mensagens por `result` (F4);
- tempo que a mensagem ficou guardada (F5);
- linhas `WARN` do `run-worker`.

Nenhum dos quatro painéis de hoje lê linhas EMF: a consulta em LogQL de cada quadro novo é conferida na pilha, no fechamento da entrega.

#### Como conferir na pilha local, no fechamento

Suba a pilha e implante o que mudou (`pnpm nx run infra-local-observability:apply`, `pnpm nx deploy <serviço>`, `pnpm nx docker:run run-worker`). Um processo por elemento, iniciado pela tela; o `X-Request-Id` da resposta vai no dashboard **Logs**, e o `runId`, no Explore:

| Processo de prova                                             | O que conferir                                                                                                                                                                                             |
| ------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Erro com captura na borda, e o mesmo sem captura              | fatos do erro com texto na linha do tempo; no segundo, `{service_name="run-worker", level="WARN"}` com a origem `unhandled-error` e o código                                                               |
| Escalação de uma execução filha, e a mãe encerrada antes      | span `SignalExternalWorkflow:` no trace da mãe; no segundo, a linha `INFO` sem destino, com o código                                                                                                       |
| Sinal com dois ouvintes, com nenhum e com um já encerrado     | três linhas do resultado com as contagens; três linhas de `SignalBroadcastReach` (2, 0 e o número certo sem o encerrado); `{ link:traceID = "<id>" }` leva do lançamento ao `process run.signal-thrown.v1` |
| Mensagem registrada pela tela, por outro processo e de fora   | linha do resultado e `MessageDeliveries` de cada uma; `Delivery attempt finished` do webhook `message.sent`                                                                                                |
| Correlação por chave: certa, ambígua, divergente e antecipada | uma linha por caso, **sem** o valor da chave; a antecipada mostra a linha ao guardar e a linha ao entregar, com `MessageRetentionTime`                                                                     |
| Correlação por predicado com duas esperas                     | `MessageDeliveries` igual a 2                                                                                                                                                                              |
| Importação de WSDL e chamada SOAP, com sucesso e com Fault    | linha da importação com as contagens; `activity_completed` e `activity_failed` com o `code`; `ConnectorCallDuration` com o valor novo em `Connector`                                                       |

Nos sete, a DLQ termina vazia (passo 1 do runbook), e a busca pelo valor de uma chave ou de um campo da carga no Loki não devolve nada.

#### Pontos em aberto de observabilidade

1. **Quem registra a mensagem guardada que vence** (F5). O desenho a guarda num item com TTL, e o TTL do DynamoDB apaga em silêncio. Falta dizer quem percebe o vencimento; sem isso, a mensagem some sem linha nem medida.
2. **Em que rota entra `run.message-requested.v1`** (F4). O contrato e a API estão na fatia, mas a lista de arquivos do worker só traz a rota do comando de publicação.
3. **Fato da recusa de uma mensagem registrada pela tela** (F4). O sinal recusado grava `run.signal-rejected.v1` para quem pediu ver; o desenho não diz se a mensagem grava um fato parecido (`run.message-rejected.v1`, como proposta).
4. **Rota do BFF para `/messages` e para a importação de WSDL** (F4 e F8): a lista de rotas do BFF é fixa e não aparece nos arquivos por camada.
5. **Onde a carga externa é conferida contra o `ItemDefinition`** (F3 e F4, risco 7): na entrada, a recusa é um `4xx`; no `run-worker`, ela precisa de linha `WARN` e de um resultado próprio.
6. **Expressão de extração que falha** (`messagePath` e `dataPath`, F5 e F6): o desenho não diz o que acontece com a mensagem nem com a inscrição, e o que registrar depende disso.
7. **Fato da espera de mensagem** (F4): o desenho não diz se ela reaproveita `run.signal-wait-started.v1` ou ganha tipo próprio, com texto próprio.

## 5. Fatias

Ordem F1 a F9, uma de cada vez (os arquivos centrais se repetem). Cada uma é sub-issue da #156 e cabe num PR. Todo requisito da parte aparece em uma única fatia (conferido por programa). Os casos de conformidade entram na suíte da issue #153, cuja estrutura de execução ainda não existe: existe só a lista `requirements.tsv`.

### F1. Erros: definição, lançamento, captura e falha de atividade

- **Objetivo:** A pessoa declara Error e ItemDefinition no processo, lança o erro por um Fim de erro, captura na borda da atividade ou do subprocesso, e a falha definitiva de uma atividade automática vira Error capturável. Traz a base de EventDefinition e de definições do processo que as demais fatias usam. Introduz a semântica 4.
- **Depende de:** nenhuma fatia.
- **Estimativa:** 21.
- **Requisitos (36: 22 ausentes, 14 parciais):** 01:01-459, 01:01-460, 01:01-461, 02:02-135, 02:02-136, 02:02-137, 02:02-138, 02:02-139, 02:02-140, 02:02-141, 03:03-122, 07:07-216, 07:07-233, 09:09-104, 09:09-105, 09:09-106, 09:09-107, 09:09-108, 10:10-005, 10:10-012, 10:10-031, 10:10-032, 10:10-041, 10:10-042, 10:10-158, 10:10-159, 10:10-160, 10:10-243, 11:11-001, 11:11-002, 11:11-005, 11:11-008, 11:11-009, 11:11-010, 11:11-033, 11:11-034.
- **Ordem dentro da fatia:** Definições no documento e no grafo (com o teste de hash inalterado); validação; interpretador e casos de conformidade; worker e incidente; painel; e2e.
- **Casos da suíte de conformidade (11):** 02:02-137, 07:07-216, 07:07-233, 09:09-107, 09:09-108, 10:10-005, 10:10-012, 10:10-158, 10:10-159, 10:10-160, 10:10-243.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/Declarations.java, PG/ItemDeclaration.java, PG/ErrorDeclaration.java e PG/EventDefinition.java (novos); PG/Graph.java, PG/NodeField.java, PG/FieldType.java, PG/NodeTypes.java (VERSION 6), PG/RunEvent.java, PG/RunEffect.java, PG/Interpreter.java, PG/RunActions.java, PG/RunCompiler.java, PG/RunStep.java, PG/Semantics.java (CURRENT = 4).
  - Documento: PD/DocumentReader.java, PD/DocumentWriter.java, PD/DocumentValues.java, PD/DocumentValueWriter.java.
  - Validação e publicação: PC/domain/model/CanonicalGraph.java, PC/domain/model/GraphValidator.java, PC/domain/model/DeclarationRules.java e EventRules.java (novos), PC/domain/model/Simulation.java, PA/in/rest/SimulationReader.java.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java (marcador getVersion bpmn-errors), RW/adapters/in/engine/ActivityFailures.java, RC/domain/model/Incident.java (causa unhandled-error e resolução fail), RP/EventBodies.java, RP/TimelineItem.java; apps/backend/run/worker/src/test/resources/histories/errors.json.
  - Contratos: apps/backend/process/openapi/openapi.yaml (códigos de validação e respostas de simulação), apps/backend/run/openapi/openapi.yaml (causa e resolução de incidente), CT/activities/activity-type.schema.json (lista de códigos de falha), CT/activities/http.request.v1.json e email.send.v1.json.
  - Painel: FE/definitions/ (novo: diálogo Definições, abas Itens de dados e Erros), FE/process-editor.tsx, FE/model/document.ts, FE/model/draft-reading.ts, FE/document-payload.ts, FE/properties/event-fields.tsx, FE/model/exceptions.ts, FE/model/block-specs.ts, FE/model/block-notation.ts, FE/intervencoes/incident-resolution-dialog.tsx, FE/simulation-answers.ts, FE/viewer/step-details.ts.
  - E2E: E2E/process-definitions.spec.ts e E2E/process-errors.spec.ts (novos), E2E/support/process-service/, E2E/support/run-service/, E2E/support/execution/.
  - Observabilidade: linha `WARN` do incidente `unhandled-error` em RW/adapters/in/engine/InterpreterWorkflow.java; `errors.json` nas duas listas de replay; texto dos fatos de erro, da causa `unhandled-error` e da resolução `fail` em `shared/process` (`timeline-text.ts` e os arquivos que ele junta), com o teste; medidas `ErrorThrown`, `ErrorCaught`, `ErrorPropagated` e `ErrorUnhandled` na gravação do fato, em `packages/run-persistence`.
- **Critério de aceite de observabilidade:**
  - Cada fato de erro conta uma vez na medida dele, com `errorCode`, provado em `DynamoRunsMetricTest`.
  - O erro sem captura escreve uma linha `WARN` com `run`, `operationId`, ativação, origem `unhandled-error` e código, provada por teste; o erro capturado não escreve linha.
  - `errors.json` está em `RecordedHistoriesReplayTest` e em `WorkflowTracingReplayTest`.
  - Cada fato novo de erro e a resolução `fail` têm texto na linha do tempo (o teste falha se aparecer o nome do tipo), e a recusa da resolução vira o fato `run.incident-resolution-rejected.v1`.
  - Nenhum valor da carga do erro aparece em linha de log, provado por teste.

### F2. Escalações e propagação entre escopos

- **Objetivo:** Escalation declarada, lançada por evento de fim ou intermediário, capturada por borda interruptiva ou não, sem parar o caminho que a lançou; erro e escalação sem captura ficam registrados como não resolvidos.
- **Depende de:** F1.
- **Estimativa:** 8.
- **Requisitos (15: 15 ausentes, 0 parciais):** 02:02-147, 02:02-148, 02:02-149, 02:02-150, 02:02-151, 02:02-152, 03:03-123, 10:10-011, 10:10-013, 10:10-014, 10:10-161, 10:10-162, 10:10-163, 11:11-035, 11:11-036.
- **Ordem dentro da fatia:** Definição e validação; lançamento e propagação no interpretador; borda não interruptiva no worker; painel; e2e.
- **Casos da suíte de conformidade (6):** 10:10-011, 10:10-013, 10:10-014, 10:10-161, 10:10-162, 10:10-163.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/EscalationDeclaration.java (novo); PG/EventDefinition.java, PG/NodeKind.java (throw-event), PG/NodeTypes.java, PG/RunEffect.java, PG/RunActions.java, PG/RunCompiler.java.
  - Validação: PC/domain/model/EventRules.java, PC/domain/model/DeclarationRules.java.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java (marcador bpmn-escalations), RP/EventBodies.java; histories/escalations.json.
  - Contratos: apps/backend/process/openapi/openapi.yaml, apps/backend/run/openapi/openapi.yaml.
  - Painel: FE/definitions/ (aba Escalações), FE/properties/event-fields.tsx, FE/model/exceptions.ts, FE/nodes/event-node.tsx, FE/viewer/step-details.ts.
  - E2E: E2E/process-escalations.spec.ts (novo), E2E/support/execution/.
  - Observabilidade: linhas dos descartes da escalação entre filha e mãe em RW/adapters/in/engine/InterpreterWorkflow.java (mãe encerrada, repetida, filha que saiu, recusada); `escalations.json` nas duas listas de replay; texto dos fatos de escalação em `shared/process`; medidas `EscalationThrown`, `EscalationCaught`, `EscalationPropagated` e `EscalationUnresolved` na gravação do fato e `EscalationDiscarded` junto da linha do descarte.
- **Critério de aceite de observabilidade:**
  - Cada fato de escalação e cada descarte conta uma vez, com `escalationCode` e, no descarte, `reason`; o replay não conta de novo, provado por teste.
  - Cada um dos quatro descartes tem uma linha com `run`, `operationId`, a outra execução e o código (`WARN` só na recusa do interpretador; `INFO` nas demais), provada por teste.
  - A linha da mãe encerrada traz a quantidade de escalações sem destino.
  - `escalations.json` está nas duas listas de replay, e um teste confere o span `SignalExternalWorkflow:` do aviso da filha.
  - A escalação sem captura aparece com texto na linha do tempo, sem linha de log.

### F3. Sinais: difusão entre instâncias e entrada externa

- **Objetivo:** Signal declarado, lançado por evento intermediário ou de fim, recebido por todas as capturas inscritas no workspace (inclusive na borda), e publicável por sistema externo pela integração.
- **Depende de:** F1 (e F2 para o bloco de lançamento intermediário).
- **Estimativa:** 13.
- **Requisitos (8: 8 ausentes, 0 parciais):** 10:10-007, 10:10-009, 10:10-219, 10:10-220, 10:10-221, 10:10-222, 11:11-071, 11:11-072.
- **Ordem dentro da fatia:** Inscrições e outbox; consumo na run-inbox; interpretador; integração; painel; e2e.
- **Casos da suíte de conformidade (4):** 10:10-007, 10:10-009, 10:10-220, 10:10-222.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/SignalDeclaration.java (novo); PG/EventDefinition.java, PG/NodeTypes.java, PG/RunEvent.java (SignalReceived), PG/RunEffect.java (SignalThrown, SubscriptionOpened), PG/RunSignals.java.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java (marcador bpmn-signals), RW/adapters/in/queue/SignalThrownRoute.java e SignalPublicationRequestedRoute.java (novos, modelo ExternalSignalRequestedRoute.java), RP/RunTable.java (partição WS#<w>#SUB#signal#<nome>), RP/OutboxItem.java; histories/signal-broadcast.json.
  - Contratos e infraestrutura: CT/schemas/run.signal-thrown.v1.json e run.signal-publication-requested.v1.json (novos), TF (message_destinations).
  - Integração: IC/domain/model/InboundKind.java (PUBLISH_SIGNAL), IC/domain/model/InboundPayload.java (carga em objeto), IC/domain/model/InboundMessage.java, apps/backend/integration/openapi/openapi.yaml.
  - Painel: FE/definitions/ (aba Sinais), FE/properties/event-fields.tsx, FE/viewer/run-step-signals.tsx, apps/frontend/backoffice/src/app/(painel)/administracao/integracoes/inbound-target-fields.tsx e inbound-draft.ts.
  - E2E: E2E/process-signals.spec.ts (novo), E2E/support/run-service/, E2E/support/execution/.
  - Observabilidade: linha do resultado da difusão nas duas rotas de RW/adapters/in/queue, linha da execução encerrada com as chaves em RW/adapters/out/engine/TemporalExecutionEngine.java, linhas do sinal repetido, não escutado e recusado no workflow; medidas `SignalBroadcastReach` na rota, `SignalThrown` e `SignalCaught` na gravação do fato e `SignalDiscarded` junto da linha do descarte; `traceparent` e `valid/with-traceparent.json` nos dois esquemas novos; as duas mensagens no runbook da DLQ; `signal-broadcast.json` nas duas listas de replay.
- **Critério de aceite de observabilidade:**
  - Cada uma das duas rotas escreve uma linha `INFO` com as chaves, o nome do sinal e as contagens de inscritas, entregues e já encerradas; o teste cobre zero ouvintes.
  - `SignalBroadcastReach` sai uma vez por mensagem, com `messageType` e `signalName`, conta zero e não conta a execução encerrada, provado por teste.
  - `SignalThrown`, `SignalCaught` e `SignalDiscarded` contam uma vez por caso, com `signalName` e, no descarte, `reason`; o replay não conta de novo, provado por teste.
  - A linha da entrega a execução encerrada sai com `workspaceId`, `runId` e `operationId`, provada por teste.
  - Sinal repetido, sinal que a execução não escuta mais (`INFO`) e sinal recusado pelo interpretador (`WARN`) têm linha com `run`, `operationId`, nome do sinal e `deliveryId`.
  - Os esquemas `run.signal-thrown.v1` e `run.signal-publication-requested.v1` aceitam `traceparent` e têm o exemplo `with-traceparent.json`; o destino de cada um está em `message_destinations`; o runbook diz que são seguras de reprocessar e por quê.
  - Um teste prova o `traceparent` no item que a projeção grava para `run.signal-thrown.v1`, ou a lacuna fica escrita na issue.
  - Nenhum valor da carga do sinal aparece em linha de log ou em medida, provado por teste.

### F4. Mensagens: definição, envio, recebimento e dados

- **Objetivo:** Message com ItemDefinition declarada no processo; SendTask, ReceiveTask, eventos intermediários e de borda de mensagem, com os dados entrando e saindo; entrega endereçada (resolução direta) pela tela da execução, e publicação externa pela integração.
- **Depende de:** F1.
- **Estimativa:** 21.
- **Requisitos (29: 18 ausentes, 11 parciais):** 01:01-030, 01:01-279, 01:01-280, 01:01-284, 01:01-455, 01:01-456, 01:01-457, 01:01-458, 01:01-466, 01:01-467, 01:01-468, 01:01-571, 01:01-584, 01:01-649, 03:03-061, 03:03-062, 03:03-070, 03:03-071, 03:03-072, 03:03-131, 07:07-099, 07:07-113, 07:07-115, 07:07-116, 10:10-008, 10:10-200, 10:10-202, 11:11-051, 11:11-052.
- **Ordem dentro da fatia:** Definição e validação; interpretador; envio pela outbox; recebimento endereçado; integração; painel; e2e.
- **Casos da suíte de conformidade (4):** 03:03-062, 07:07-115, 10:10-008, 10:10-202.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/MessageDeclaration.java (novo); PG/NodeKind.java (receive-task), PG/NodeTypes.java, PG/NodeField.java, PG/RunEvent.java (MessageReceived com valores), PG/RunEffect.java (MessageSent), PG/RunSignals.java, PG/RunCompiler.java.
  - Validação: PC/domain/model/EventRules.java, PC/domain/model/DataRules.java, PC/domain/model/ActivityIssues.java.
  - Execução: RW/adapters/in/engine/InterpreterWorkflow.java (marcador bpmn-messages), RW/adapters/in/queue/MessagePublicationRequestedRoute.java (novo), RC/application/service/RequestMessage.java (novo, modelo RequestSignal.java), RA/in/rest/RunMessagesResource.java (novo, modelo RunSignalsResource.java); histories/messages.json.
  - Contratos e infraestrutura: CT/schemas/run.message-sent.v1.json, run.message-publication-requested.v1.json e run.message-requested.v1.json (novos), CT/schemas/integration.webhook-event.v1.json, apps/backend/run/openapi/openapi.yaml, TF.
  - Integração: IC/domain/model/InboundKind.java (PUBLISH_MESSAGE), IC/domain/model/InboundPayload.java, IC/domain/model/WebhookEvent.java (message.sent).
  - Painel: FE/definitions/ (aba Mensagens), FE/properties/event-fields.tsx, FE/properties/block-fields.tsx, FE/properties/data-mappings-editor.tsx, FE/model/block-specs.ts, FE/viewer/run-step-signals.tsx, apps/frontend/backoffice/src/shared/process/use-signal.ts (registro de mensagem), shared/api/run-api.ts, administracao/integracoes/.
  - E2E: E2E/process-messages.spec.ts (novo), E2E/support/run-service/, E2E/support/execution/.
  - Observabilidade: linha do resultado em cada rota que consome mensagem em RW/adapters/in/queue; linhas da entrega repetida, da ativação que deixou de esperar e do cancelamento com efeito possível no workflow; medida `MessageDeliveries` (proposta) em `MetricLines.java`; `traceparent` e exemplo nos três esquemas; tipo `message.sent` no esquema do webhook, com exemplo; as três mensagens no runbook da DLQ; a rota `/messages` em `apps/backend/backoffice-bff/cmd/backoffice-bff/run_routes.go`; `messages.json` nas duas listas de replay; quadro das mensagens por resultado no painel "Execução".
- **Critério de aceite de observabilidade:**
  - Cada mensagem consumida escreve uma linha `INFO` com as chaves, o nome da mensagem, o `messageId`, o resultado e quantas esperas receberam, provada por teste em cada rota, inclusive com zero.
  - `MessageDeliveries` sai uma vez por mensagem, com `messageType`, `messageName` e `result`, e conta zero, provado por teste.
  - A entrega repetida (`messageId#activationId`) e a mensagem para ativação que deixou de esperar têm linha `INFO` com `run`, `operationId`, ativação e `messageId`.
  - A mensagem de borda que cancela atividade em curso escreve `WARN` e deixa na linha do tempo que o efeito pode ter ocorrido, com texto.
  - `run.message-sent.v1`, `run.message-publication-requested.v1` e `run.message-requested.v1` têm esquema com `traceparent`, exemplo `with-traceparent.json`, destino em `message_destinations`, rota na `run-inbox` e linha no runbook da DLQ.
  - Um teste prova o `traceparent` no item que a projeção grava para `run.message-sent.v1`, ou a lacuna fica escrita na issue.
  - `POST .../messages` passa pelo BFF com o modelo da rota na `request_completed` dos dois lados; `activation_not_waiting` tem texto no painel.
  - `messages.json` está nas duas listas de replay; cada fato novo tem texto na linha do tempo, com teste.
  - O painel "Execução" mostra as mensagens por resultado no Grafana local, com a consulta conferida na pilha.
  - Nenhum valor da carga da mensagem aparece em linha de log ou em medida, provado por teste.

### F5. Correlação por chave

- **Objetivo:** CorrelationProperty, CorrelationKey e expressões de extração declaradas; a mensagem publicada acha a instância certa pelas chaves, inicializa e confere os valores, e fica guardada pelo prazo declarado quando ninguém a espera.
- **Depende de:** F4.
- **Estimativa:** 21.
- **Requisitos (46: 36 ausentes, 10 parciais):** 01:01-036, 02:02-073, 02:02-074, 02:02-075, 02:02-076, 02:02-077, 02:02-078, 02:02-080, 02:02-081, 02:02-082, 02:02-083, 02:02-084, 02:02-085, 02:02-086, 02:02-087, 02:02-088, 02:02-089, 02:02-097, 02:02-098, 02:02-099, 02:02-100, 02:02-101, 02:02-102, 02:02-103, 02:02-104, 02:02-105, 02:02-106, 02:02-107, 02:02-108, 02:02-109, 02:02-110, 02:02-111, 02:02-112, 02:02-113, 02:02-114, 02:02-129, 05:05-005, 05:05-077, 05:05-078, 05:05-079, 05:05-080, 05:05-081, 07:07-236, 08:08-196, 10:10-006, 10:10-321.
- **Ordem dentro da fatia:** Declarações e validação; extração e casamento puros no interpretador; inscrições e entrega; retenção; painel; e2e.
- **Casos da suíte de conformidade (23):** 02:02-073, 02:02-075, 02:02-076, 02:02-077, 02:02-078, 02:02-080, 02:02-082, 02:02-085, 02:02-088, 02:02-102, 02:02-103, 02:02-104, 02:02-105, 02:02-106, 02:02-107, 02:02-129, 05:05-005, 05:05-077, 05:05-081, 07:07-236, 08:08-196, 10:10-006, 10:10-321.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/CorrelationProperty.java, PG/CorrelationKey.java e PG/RetrievalExpression.java (novos); PG/RunState.java (valores das chaves da instância), PG/RunEffect.java (CorrelationUpdated), PG/Interpreter.java, PG/ExpressionEngine.java; packages/process-cel (leitura de mensagem).
  - Validação: PC/domain/model/CorrelationRules.java (novo).
  - Execução: RP/RunTable.java (inscrições com os valores e mensagens guardadas com TTL), RW/adapters/in/queue/MessageSentRoute.java (novo), RW/adapters/in/queue/MessagePublicationRequestedRoute.java, RW/adapters/in/engine/InterpreterWorkflow.java (marcador bpmn-correlation), RC (recusas message_ambiguous e correlation_mismatch); histories/correlation.json.
  - Contratos: apps/backend/run/openapi/openapi.yaml (chaves da execução), CT/schemas/run.message-sent.v1.json.
  - Painel: FE/definitions/ (aba Correlação), FE/viewer/run-step-panel.tsx e run-step-records.tsx (chaves e mensagens recebidas).
  - E2E: E2E/process-correlation.spec.ts (novo), E2E/support/execution/.
  - Observabilidade: linhas da mensagem guardada, da guardada entregue, da ambígua e da divergente em RW/adapters/in/queue e no ponto que confere os guardados; registro do vencimento, pelo mecanismo que fechar o ponto em aberto 1; medida `MessageRetentionTime` (proposta) em `MetricLines.java`, com o quadro dela no painel; os resultados `retained`, `ambiguous` e `mismatched` em `MessageDeliveries`; `correlation.json` nas duas listas de replay.
- **Critério de aceite de observabilidade:**
  - O ponto em aberto 1 da seção 4.11 está decidido antes do código, e a mensagem que vence sem ninguém a esperar deixa registro (`WARN` com nome da mensagem, `messageId` e desde quando), provado por teste.
  - Guardar e entregar a guardada escrevem cada um uma linha `INFO`; a segunda traz o tempo guardada e sai junto com `MessageRetentionTime`, provado por teste.
  - `message_ambiguous` e `correlation_mismatch` escrevem `WARN` com o nome da mensagem, o `messageId`, a contagem de candidatas ou a execução, e o **nome** da chave; os dois contam em `MessageDeliveries`.
  - Um teste procura o valor da chave de correlação em todas as linhas e medidas do caminho e não o acha.
  - A falha da expressão de extração tem comportamento decidido (ponto em aberto 6) e linha com o nome da propriedade, sem o valor.
  - `correlation.json` está nas duas listas de replay; o painel mostra o tempo guardado.

### F6. Correlação por contexto e por predicado

- **Objetivo:** CorrelationSubscription do processo calcula a chave a partir dos dados da execução e a atualiza quando eles mudam; a correlação por predicado entrega a mesma mensagem a várias esperas.
- **Depende de:** F5; o caso de 11:11-153 depende do subprocesso de evento (parte 11).
- **Estimativa:** 13.
- **Requisitos (24: 23 ausentes, 1 parciais):** 02:02-079, 02:02-090, 02:02-091, 02:02-092, 02:02-093, 02:02-115, 02:02-116, 02:02-117, 02:02-118, 02:02-119, 02:02-120, 02:02-121, 02:02-122, 02:02-123, 02:02-124, 02:02-125, 02:02-126, 02:02-127, 02:02-128, 04:04-144, 07:07-237, 08:08-197, 10:10-325, 11:11-153.
- **Ordem dentro da fatia:** Assinatura e vínculos; recálculo após cada efeito que grava dados; predicado; painel; e2e.
- **Casos da suíte de conformidade (12):** 02:02-079, 02:02-090, 02:02-093, 02:02-118, 02:02-119, 02:02-126, 02:02-127, 02:02-128, 07:07-237, 08:08-197, 10:10-325, 11:11-153.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/CorrelationSubscription.java e PG/PropertyBinding.java (novos); PG/RunState.java, PG/Interpreter.java.
  - Validação: PC/domain/model/CorrelationRules.java.
  - Execução: RP (regravação da inscrição na mesma transação dos dados), RW/adapters/in/queue/MessageSentRoute.java (entrega a várias esperas), RW/adapters/in/engine/InterpreterWorkflow.java; histories/correlation-context.json.
  - Contratos: apps/backend/process/openapi/openapi.yaml (códigos de validação).
  - Painel: FE/definitions/ (aba Correlação: assinaturas e vínculos), FE/properties/event-fields.tsx.
  - E2E: E2E/process-correlation-context.spec.ts (novo).
  - Observabilidade: linha do resultado com o número de esperas em RW/adapters/in/queue/MessageSentRoute.java e o valor maior que um em `MessageDeliveries`; `correlation-context.json` nas duas listas de replay. O recálculo da inscrição não tem linha: é passo a passo.
- **Critério de aceite de observabilidade:**
  - A mensagem por predicado que chega a várias esperas escreve uma linha só, com a contagem, e conta o mesmo número em `MessageDeliveries`, provado por teste com duas esperas e com nenhuma.
  - O recálculo da chave não escreve o valor em log; a falha da expressão do vínculo segue o comportamento decidido na F5 e tem linha com o nome da propriedade.
  - `correlation-context.json` está nas duas listas de replay.

### F7. Interface e Operation

- **Objetivo:** Interface e Operation declaradas no processo, e as atividades do catálogo apresentadas como Interfaces embutidas; operationRef em ServiceTask, SendTask, ReceiveTask e MessageEventDefinition; supportedInterfaceRefs no processo.
- **Depende de:** F1 (errorRefs) e F4 (inMessageRef e outMessageRef).
- **Estimativa:** 13.
- **Requisitos (28: 14 ausentes, 14 parciais):** 01:01-449, 01:01-450, 01:01-451, 01:01-452, 01:01-453, 01:01-454, 01:01-469, 03:03-135, 03:03-136, 03:03-137, 03:03-138, 03:03-139, 03:03-140, 03:03-145, 03:03-146, 03:03-147, 03:03-148, 03:03-149, 03:03-150, 03:03-152, 03:03-153, 04:04-122, 07:07-089, 07:07-102, 07:07-121, 08:08-072, 08:08-077, 11:11-053.
- **Ordem dentro da fatia:** Declarações; interfaces embutidas do catálogo; validação de operationRef contra messageRef; painel; e2e.
- **Casos da suíte de conformidade (0):** nenhum requisito de execução nesta fatia; a prova é a validação, a publicação e o e2e.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/InterfaceDeclaration.java e PG/OperationDeclaration.java (novos); PG/ActivityCatalog.java, PG/ActivityType.java, PG/NodeField.java (OPERATION_REF), PG/NodeTypes.java.
  - Validação: PC/domain/model/InterfaceRules.java (novo), PC/domain/model/ActivityIssues.java, PC/application/service/ListActivityTypes.java.
  - Contratos: apps/backend/process/openapi/openapi.yaml (ActivityTypesResponse com as operações).
  - Painel: FE/definitions/ (aba Interfaces), FE/properties/activity-fields.tsx, FE/properties/event-fields.tsx, FE/activity-choices.ts.
  - E2E: E2E/process-interfaces.spec.ts (novo), E2E/support/process-service/.
  - Observabilidade: nenhuma linha nem medida nova: a fatia muda declaração, validação, catálogo e tela, e a chamada da Operation usa a atividade que já existe, com `activity_completed`, `activity_failed` e as medidas do conector. Entram os textos dos códigos novos de validação.
- **Critério de aceite de observabilidade:**
  - Cada código novo de problema tem texto em PT-BR no painel, com teste.
  - A atividade chamada por `operationRef` continua com a linha por tentativa e as medidas do conector, provado pelo teste do `activity-worker` que já existe ou por um novo, se o caminho mudar.
  - A resposta das atividades com as operações sai na `request_completed` do `process` e do BFF, sem rota nova fora da lista.

### F8. WSDL e EndPoint

- **Objetivo:** Importar WSDL 1.1 para Interface, Operation, Message e ItemDefinition; EndPoint ligado à conexão do workspace; chamada SOAP pelo worker de atividades.
- **Depende de:** F7; a escolha da biblioteca e a decisão de XSD da parte 14.
- **Estimativa:** 13.
- **Requisitos (6: 5 ausentes, 1 parciais):** 01:01-287, 03:03-141, 03:03-142, 03:03-143, 03:03-151, 03:03-154.
- **Ordem dentro da fatia:** Leitor de WSDL atrás de porta; rota e tela de importação; conector SOAP; e2e e conferência no Floci contra um serviço SOAP de teste.
- **Casos da suíte de conformidade (0):** nenhum requisito de execução nesta fatia; a prova é a validação, a publicação e o e2e.
- **Arquivos por camada:**
  - Processo: PC/application/service/ImportWsdl.java (novo), PC/domain/port/out/ (porta do leitor de WSDL), PA/out/ (adaptador), PA/in/rest/ (rota de importação), apps/backend/process/openapi/openapi.yaml.
  - Worker de atividades: AW/internal/soapcall/ (novo, com a proteção de destino de AW/internal/httpcall/guard.go), AW/cmd/activity-worker/activities.go, CT/activities/soap.call.v1.json (novo), AW/internal/catalog/.
  - Painel: FE/definitions/ (importar WSDL na aba Interfaces), FE/properties/activity-connection-select.tsx, apps/frontend/backoffice/src/shared/api/.
  - E2E: E2E/process-wsdl.spec.ts (novo), E2E/support/process-service/.
  - Observabilidade: linha `INFO` da importação com as contagens e `WARN` do documento externo que falhou, no `process`, com `workspaceId` e `requestId` no texto; a rota da importação em `apps/backend/backoffice-bff/cmd/backoffice-bff/process_routes.go`; conector SOAP ligado com `measured` em AW/cmd/activity-worker/engine.go, códigos de falha em minúsculas e sublinhado e chave nova em `safeKeys` (AW/cmd/activity-worker/runtime.go).
- **Critério de aceite de observabilidade:**
  - A importação aceita escreve uma linha `INFO` com o workspace, o processo, o `requestId` e as contagens; o documento externo que falhou ou foi barrado escreve `WARN` com o código e só o host; as duas provadas por teste.
  - Cada recusa da importação tem `code` e texto no painel; o corpo do WSDL não aparece em log.
  - Toda chamada SOAP escreve `activity_completed` ou `activity_failed` com o `code`, e conta em `ConnectorCallDuration` e `ConnectorFailures` com o valor novo de `Connector`, provado como em `connector_metrics_test.go`.
  - O texto do Fault, a credencial e a entrada da atividade não aparecem em log, provado por teste.
  - A chamada SOAP sai sem cabeçalho de trace para o terceiro.

### F9. Colaboração definicional: chaves e mensagens nos fluxos de mensagem

- **Objetivo:** A colaboração definicional do processo guarda participantes, fluxos de mensagem com messageRef e as CorrelationKeys que valem para eles, editados em tabela; a parte 16 desenha os pools sobre o mesmo modelo.
- **Depende de:** F4 e F5; o desenho de pools é da parte 16.
- **Estimativa:** 5.
- **Requisitos (7: 7 ausentes, 0 parciais):** 01:01-278, 01:01-281, 02:02-094, 02:02-095, 02:02-096, 04:04-012, 04:04-102.
- **Ordem dentro da fatia:** Modelo e validação; tabela no diálogo; e2e.
- **Casos da suíte de conformidade (2):** 02:02-095, 02:02-096.
- **Arquivos por camada:**
  - Catálogo: PG/CollaborationDeclaration.java (novo), PG/Declarations.java.
  - Validação: PC/domain/model/CorrelationRules.java, PC/domain/model/DeclarationRules.java.
  - Contratos: apps/backend/process/openapi/openapi.yaml (códigos de validação).
  - Painel: FE/definitions/ (aba Colaboração).
  - E2E: E2E/process-definitions.spec.ts (casos da colaboração).
  - Observabilidade: nenhuma linha nem medida nova: a fatia muda declaração, validação e tela. Entram os textos dos códigos novos de validação.
- **Critério de aceite de observabilidade:**
  - Cada código novo de problema tem texto em PT-BR no painel, com teste.
  - A validação e a publicação com colaboração saem na `request_completed` do `process` e do BFF, sem linha nova e sem o conteúdo das definições em log.

## 6. Riscos

1. **Tamanho**: F4 e F5 têm muitos requisitos; se passarem de 100 commits, dividem-se (envio e recebimento; chaves e retenção).
2. **Partes que se cruzam**: 11:11-153 (parte 11), 10:10-006 (parte 13), 10:10-007 (parte 17), 02:02-094 a 096 e 04:04-012 e 102 (parte 16). Sem D33 decidida, a issue #156 não fecha.
3. **Determinismo**: cada mudança no workflow precisa de marcador e de história de replay; um erro aqui quebra execuções em andamento.
4. **Ordem de entrega**: a resposta pode chegar antes de a inscrição existir (D18); o teste precisa forçar essa ordem.
5. **Concorrência**: duas mensagens para a mesma espera; a segunda é recusada ou guardada, sem efeito duplicado.
6. **Difusão**: muitos inscritos num sinal pedem paginação da partição e limite de lote.
7. **Segurança**: carga externa validada contra o `ItemDefinition` e com teto de tamanho (o item do DynamoDB vai até 400 KB); importação de WSDL sem resolver entidade externa nem buscar `import` remoto sem a proteção de destino; conector SOAP com a mesma guarda do HTTP (`AW/internal/httpcall/guard.go`); valor de chave de correlação fora dos logs.
8. **Migração de execuções**: mover execução com espera aberta para uma versão com outra semântica não foi conferido.
9. **Dependência nova**: leitor de WSDL (F8) só depois de apresentadas as opções com evidência.

## 7. O que não foi conferido

- Nenhum teste, build ou execução no Floci rodou neste passo.
- A ausência de cada requisito foi confirmada por busca de termos, leitura dos caminhos citados e conferência das citações da matriz, e não por uma releitura independente de todo o código para cada um dos 199.
- A Table 10.93 (marcadores por tipo de evento) é uma figura de tabela no texto extraído; os subconjuntos por posição precisam ser lidos no PDF antes da F1.
- A especificação 2.0.2 não foi obtida; tudo aqui é da 2.0 (formal/2011-01-03).
- Bibliotecas para WSDL não foram pesquisadas.
- Migração de execuções (`ADR 0049`), permissão de importação de integração além do menu e o comportamento do Floci com TTL de item não foram conferidos.
- Os nomes de arquivo novos são propostos; os existentes foram conferidos no repositório.

## Anexo: os 199 requisitos, com estado, citação e fatia

Citação: arquivo, linha e trecho da `main` (`b1bde5205`).

| Requisito | Estado  | Elemento                                                                                                 | Citação                                                                                                                                                                                                                                   | O que falta                                                                                                                                            | Fatia |
| --------- | ------- | -------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------ | ----- |
| 01:01-030 | ausente | Message                                                                                                  | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | Não há o elemento Message.                                                                                                                             | F4    |
| 01:01-036 | ausente | Correlation                                                                                              | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/Interpreter.java:85 `case RunEvent.Raise raise -> RunActions.raise(target, rai...`                                                                 | Não há correlação: chave, propriedade nem assinatura de correlação.                                                                                    | F5    |
| 01:01-278 | ausente | message [sub-classe Analytic]                                                                            | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | Não há o elemento Message: o nome do evento e a mensagem que inicia são textos livres. Falta a definição com id, nome e estrutura, referenciada por... | F9    |
| 01:01-279 | ausente | message [sub-classe Analytic]                                                                            | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | Não há o elemento Message: o nome do evento e a mensagem que inicia são textos livres. Falta a definição com id, nome e estrutura, referenciada por... | F4    |
| 01:01-280 | ausente | message [sub-classe Analytic]                                                                            | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | Não há o elemento Message: o nome do evento e a mensagem que inicia são textos livres. Falta a definição com id, nome e estrutura, referenciada por... | F4    |
| 01:01-281 | ausente | message [sub-classe Analytic]                                                                            | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | Não há o elemento Message: o nome do evento e a mensagem que inicia são textos livres. Falta a definição com id, nome e estrutura, referenciada por... | F9    |
| 01:01-284 | ausente | messageRef (sub-classe Analytic)                                                                         | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | messageRef não existe em nenhum evento; a sub-classe o dispensa, mas a especificação completa não.                                                     | F4    |
| 01:01-287 | ausente | Common Executable: linguagem de definição de interface de serviço                                        | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`                                                                                                                                                       | Não há Service Interface em WSDL.                                                                                                                      | F8    |
| 01:01-449 | parcial | Operation [sub-classe Common Executable, classes de apoio]                                               | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`                                                                                                                                                       | Não há Interface nem Operation no processo: a atividade do catálogo faz o papel de operação, com esquema de entrada e de saída.                        | F7    |
| 01:01-450 | parcial | Operation [sub-classe Common Executable, classes de apoio]                                               | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`                                                                                                                                                       | Não há Interface nem Operation no processo: a atividade do catálogo faz o papel de operação, com esquema de entrada e de saída. A referência "nome@... | F7    |
| 01:01-451 | parcial | Operation [sub-classe Common Executable, classes de apoio]                                               | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`                                                                                                                                                       | Não há Interface nem Operation no processo: a atividade do catálogo faz o papel de operação, com esquema de entrada e de saída. O título da ativida... | F7    |
| 01:01-452 | parcial | Operation [sub-classe Common Executable, classes de apoio]                                               | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`                                                                                                                                                       | Não há Interface nem Operation no processo: a atividade do catálogo faz o papel de operação, com esquema de entrada e de saída. Não há Message refe... | F7    |
| 01:01-453 | parcial | Operation [sub-classe Common Executable, classes de apoio]                                               | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`                                                                                                                                                       | Não há Interface nem Operation no processo: a atividade do catálogo faz o papel de operação, com esquema de entrada e de saída. Não há Message refe... | F7    |
| 01:01-454 | ausente | Operation [sub-classe Common Executable, classes de apoio]                                               | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`                                                                                                                                                       | A atividade do catálogo não declara erros.                                                                                                             | F7    |
| 01:01-455 | ausente | Message [sub-classe Common Executable, classes de apoio]                                                 | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | Não há o elemento Message: o nome do evento e a mensagem que inicia são textos livres. Falta a definição com id, nome e estrutura, referenciada por... | F4    |
| 01:01-456 | ausente | Message [sub-classe Common Executable, classes de apoio]                                                 | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | Não há o elemento Message: o nome do evento e a mensagem que inicia são textos livres. Falta a definição com id, nome e estrutura, referenciada por... | F4    |
| 01:01-457 | ausente | Message [sub-classe Common Executable, classes de apoio]                                                 | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | Não há o elemento Message: o nome do evento e a mensagem que inicia são textos livres. Falta a definição com id, nome e estrutura, referenciada por... | F4    |
| 01:01-458 | ausente | Message [sub-classe Common Executable, classes de apoio]                                                 | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | Não há o elemento Message: o nome do evento e a mensagem que inicia são textos livres. Falta a definição com id, nome e estrutura, referenciada por... | F4    |
| 01:01-459 | ausente | Error [sub-classe Common Executable, classes de apoio]                                                   | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`                                                                                          | Não há o elemento Error: o gatilho "erro" da exceção não aponta um erro definido.                                                                      | F1    |
| 01:01-460 | ausente | Error [sub-classe Common Executable, classes de apoio]                                                   | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`                                                                                          | Não há o elemento Error: o gatilho "erro" da exceção não aponta um erro definido.                                                                      | F1    |
| 01:01-461 | ausente | Error [sub-classe Common Executable, classes de apoio]                                                   | PG/NodeTypes.java:263 `private static NodeType exception() {`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`                                                                                          | Não há o elemento Error: o gatilho "erro" da exceção não aponta um erro definido.                                                                      | F1    |
| 01:01-466 | parcial | MessageEventDefinition [sub-classe Common Executable, classes de apoio]                                  | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | Há um nome de evento em texto; não há a definição de evento de mensagem.                                                                               | F4    |
| 01:01-467 | ausente | MessageEventDefinition [sub-classe Common Executable, classes de apoio]                                  | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | A definição não é um objeto com identificador.                                                                                                         | F4    |
| 01:01-468 | ausente | MessageEventDefinition [sub-classe Common Executable, classes de apoio]                                  | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | Não há Message a referenciar.                                                                                                                          | F4    |
| 01:01-469 | ausente | MessageEventDefinition [sub-classe Common Executable, classes de apoio]                                  | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | Não há Operation a referenciar.                                                                                                                        | F7    |
| 01:01-571 | ausente | Message                                                                                                  | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | Não há o elemento Message.                                                                                                                             | F4    |
| 01:01-584 | parcial | Event Message                                                                                            | PG/NodeKind.java:16 `WAIT_EVENT("wait-event", "Aguardar evento"),`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                                   | Só a captura intermediária funciona, sem Message; início por mensagem não executa e fim, lançamento e borda de mensagem não existem.                   | F4    |
| 01:01-649 | ausente | Message (tabela estendida)                                                                               | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`                                                                     | Não há o elemento Message.                                                                                                                             | F4    |
| 02:02-073 | parcial | Correlation (contexto)                                                                                   | PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`; RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`                                  | Há execuções longas em paralelo e entrada assíncrona por sinal externo, mas sem Message nem Conversation: o sinal é endereçado por identificador té... | F5    |
| 02:02-074 | ausente | Correlation                                                                                              | IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`; IC/domain/model/InboundPayload.java:115 `requireText(fields, RUN_ID_FIELD, RUN_ID_MAX_LENGTH, refu...`                             | Faltam Message, Conversation, CorrelationKey/CorrelationProperty e a correlação pelo conteúdo da carga (do cadastro na tela à validação, ao motor e... | F5    |
| 02:02-075 | ausente | Correlation (dados de negócio)                                                                           | IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`; IC/domain/model/InboundPayload.java:115 `requireText(fields, RUN_ID_FIELD, RUN_ID_MAX_LENGTH, refu...`                             | As duas entradas de sinal exigem identificador técnico (activationId na API da execução; runId na integração, que recusa outros campos); falta corr... | F5    |
| 02:02-076 | parcial | Correlation + SendTask/ReceiveTask (instance routing)                                                    | IC/domain/model/InboundPayload.java:115 `requireText(fields, RUN_ID_FIELD, RUN_ID_MAX_LENGTH, refu...`; RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`                | O roteamento de instância é só técnico e só na entrada: por activationId na API da execução, ou por runId e nome do evento na integração (recusado...  | F5    |
| 02:02-077 | ausente | Correlation + Message catch/throw Events                                                                 | PG/NodeKind.java:15 `SEND_MESSAGE("send-message", "Enviar mensagem"),`; PG/NodeKind.java:16 `WAIT_EVENT("wait-event", "Aguardar evento"),`                                                                                                | Nem as tarefas de envio e recebimento nem os eventos de mensagem de captura e lançamento têm correlação; falta a mesma regra de correlação para os...  | F5    |
| 02:02-078 | parcial | Correlation (níveis e momento)                                                                           | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; RW/adapters/in/engine/InterpreterWorkflow.java:1174 `: interpreter.apply(plan, state, new RunEvent.MessageRece...`    | A associação em tempo de execução só ocorre no nível do Process, por identificador técnico (runId ou activationId); faltam os níveis de Collaborati... | F5    |
| 02:02-079 | parcial | Correlation (predicados)                                                                                 | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; RC/domain/model/Activation.java:242 `return eventName.map(event::equals).orElse(true);`                                                               | O único predicado é a igualdade do nome do evento (além do identificador técnico), e a espera sem nome aceita qualquer um; faltam predicados modelá... | F6    |
| 02:02-080 | parcial | SendTask/ReceiveTask + Conversation + CorrelationKey                                                     | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`                                                                  | A espera identifica a mensagem só pelo nome do evento e o envio não referencia Message; faltam a participação em Conversations e a relação com Corr... | F5    |
| 02:02-081 | ausente | Correlation (dois mecanismos)                                                                            | IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`; PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`                                                    | Faltam os dois mecanismos (por chave e por contexto). Faltam Message, Conversation, CorrelationKey/CorrelationProperty e a correlação pelo conteúdo... | F5    |
| 02:02-082 | ausente | Correlação por chave (key-based)                                                                         | IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`; RC/domain/model/Activation.java:242 `return eventName.map(event::equals).orElse(true);`                                            | Falta correlacionar as mensagens de uma Conversation por CorrelationKeys comuns.                                                                       | F5    |
| 02:02-083 | ausente | Correlação por chave (carga da Message)                                                                  | IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`; IC/domain/model/InboundPayload.java:62 `"Campo desconhecido para esta integração."));`                                             | A carga aceita não carrega valores de chave; falta exigir que toda mensagem da Conversation leve ao menos uma CorrelationKey.                          | F5    |
| 02:02-084 | ausente | CorrelationKey (chave composta)                                                                          | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta definir na tela uma CorrelationKey composta.                                                                                                     | F5    |
| 02:02-085 | ausente | CorrelationKey (inicialização)                                                                           | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                 | Falta inicializar as CorrelationProperties da Conversation com a primeira mensagem enviada ou recebida.                                                | F5    |
| 02:02-086 | ausente | CorrelationKey (validade)                                                                                | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                 | Falta considerar a chave válida só com todos os campos preenchidos.                                                                                    | F5    |
| 02:02-087 | ausente | CorrelationKey (chave já inicializada)                                                                   | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; RC/domain/model/Activation.java:242 `return eventName.map(event::equals).orElse(true);`                               | Falta exigir a coincidência entre o valor da mensagem seguinte e a chave já inicializada.                                                              | F5    |
| 02:02-088 | ausente | CorrelationKey (chave ainda não inicializada)                                                            | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                 | Falta associar à Conversation a chave ainda não inicializada que uma mensagem seguinte derivar.                                                        | F5    |
| 02:02-089 | ausente | CorrelationProperty (várias mensagens)                                                                   | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta uma CorrelationPropertyRetrievalExpression por tipo de mensagem para cada CorrelationProperty.                                                   | F5    |
| 02:02-090 | ausente | Correlação por contexto (context-based)                                                                  | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; RC/domain/model/Activation.java:242 `return eventName.map(event::equals).orElse(true);`                               | Falta a correlação por contexto, com Data Objects e Properties influenciando o casamento.                                                              | F6    |
| 02:02-091 | ausente | CorrelationSubscription                                                                                  | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta a CorrelationSubscription do Process com uma CorrelationPropertyBinding por CorrelationProperty.                                                 | F6    |
| 02:02-092 | ausente | CorrelationPropertyBinding                                                                               | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta a CorrelationPropertyBinding, com a FormalExpression sobre o contexto do processo.                                                               | F6    |
| 02:02-093 | ausente | CorrelationKey populada pelo contexto do Process                                                         | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; RC/domain/model/Activation.java:242 `return eventName.map(event::equals).orElse(true);`                               | Falta preencher e atualizar a instância da chave a partir do contexto do processo.                                                                     | F6    |
| 02:02-094 | ausente | Correlation + MessageFlow (Collaboration e Choreography)                                                 | PG/Edge.java:15 `public record Edge(String id, String source, String sourc...`; PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`                                                                           | Não há Message Flow, Collaboration nem Choreography a que aplicar a correlação.                                                                        | F9    |
| 02:02-095 | ausente | CorrelationKey aplicável a um MessageFlow                                                                | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; PG/Edge.java:15 `public record Edge(String id, String source, String sourc...`                                                                           | Falta herdar as CorrelationKeys dos contêineres do Message Flow (Collaboration, Choreography, Conversation Node, Choreography Activity).               | F9    |
| 02:02-096 | ausente | Chamada de Collaboration/Choreography (contenção para correlação)                                        | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`                                                                        | Faltam Call Choreography e Call Conversation e a aplicação das chaves do chamador aos fluxos chamados.                                                 | F9    |
| 02:02-097 | ausente | CorrelationKey                                                                                           | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Faltam CorrelationKey e CorrelationProperty (chaves parciais com expressões de extração).                                                              | F5    |
| 02:02-098 | ausente | CorrelationProperty + CorrelationPropertyRetrievalExpression                                             | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta exigir, para cada mensagem da Conversation, a expressão de extração de cada CorrelationProperty.                                                 | F5    |
| 02:02-099 | ausente | CorrelationKey (herança)                                                                                 | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; PG/Node.java:13 `public record Node(String id, NodeKind kind, String label...`                                                                           | CorrelationKey não existe; precisa dos atributos de BaseElement.                                                                                       | F5    |
| 02:02-100 | ausente | CorrelationKey.name                                                                                      | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta o nome da CorrelationKey (0..1).                                                                                                                 | F5    |
| 02:02-101 | ausente | CorrelationKey.correlationPropertyRef                                                                    | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta correlationPropertyRef (0..*) na CorrelationKey.                                                                                                 | F5    |
| 02:02-102 | ausente | Correlação por chave (casamento)                                                                         | RC/domain/model/Activation.java:242 `return eventName.map(event::equals).orElse(true);`; RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`                               | Falta extrair a chave composta da mensagem recebida e compará-la com a instância da Conversation.                                                      | F5    |
| 02:02-103 | ausente | Correlação por chave (token conjunto)                                                                    | IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`; IC/domain/model/InboundPayload.java:115 `requireText(fields, RUN_ID_FIELD, RUN_ID_MAX_LENGTH, refu...`                             | Falta o token conjunto da Conversation passado nas mensagens de saída e de entrada; a mensagem de saída não leva identificador que a entrada reconh... | F5    |
| 02:02-104 | ausente | Correlação por chave (associação à Conversation)                                                         | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; RC/domain/model/Activation.java:242 `return eventName.map(event::equals).orElse(true);`                               | Falta associar a mensagem à Conversation pela coincidência da chave composta.                                                                          | F5    |
| 02:02-105 | ausente | SendTask/ReceiveTask inicial da Conversation                                                             | PG/NodeKind.java:15 `SEND_MESSAGE("send-message", "Enviar mensagem"),`; PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`                                                                              | Falta a primeira tarefa de envio ou recebimento da Conversation preencher a CorrelationKey.                                                            | F5    |
| 02:02-106 | ausente | Correlação por chave (mensagens seguintes)                                                               | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; RC/domain/model/Activation.java:242 `return eventName.map(event::equals).orElse(true);`                               | Falta identificar a Conversation das mensagens seguintes pela chave extraída.                                                                          | F5    |
| 02:02-107 | ausente | Correlação por chave (Message não iniciadora)                                                            | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                 | Falta guardar na instância da Conversation os valores derivados por mensagem não iniciadora.                                                           | F5    |
| 02:02-108 | ausente | CorrelationProperty (herança)                                                                            | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; PG/Node.java:13 `public record Node(String id, NodeKind kind, String label...`                                                                           | CorrelationProperty não existe; é um RootElement com os atributos de BaseElement.                                                                      | F5    |
| 02:02-109 | ausente | CorrelationProperty.name                                                                                 | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta o nome da CorrelationProperty (0..1).                                                                                                            | F5    |
| 02:02-110 | ausente | CorrelationProperty.type                                                                                 | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta o tipo da CorrelationProperty (0..1).                                                                                                            | F5    |
| 02:02-111 | ausente | CorrelationProperty.correlationPropertyRetrievalExpression                                               | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta correlationPropertyRetrievalExpression (1..*) na CorrelationProperty.                                                                            | F5    |
| 02:02-112 | ausente | CorrelationPropertyRetrievalExpression (herança)                                                         | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; PG/Node.java:13 `public record Node(String id, NodeKind kind, String label...`                                                                           | CorrelationPropertyRetrievalExpression não existe; precisa dos atributos de BaseElement.                                                               | F5    |
| 02:02-113 | ausente | CorrelationPropertyRetrievalExpression.messagePath                                                       | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta messagePath: FormalExpression de extração sobre a carga da mensagem.                                                                             | F5    |
| 02:02-114 | ausente | CorrelationPropertyRetrievalExpression.messageRef                                                        | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`                                                                       | Falta messageRef para uma definição de Message; hoje há só o nome livre do evento.                                                                     | F5    |
| 02:02-115 | ausente | Correlação por contexto                                                                                  | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; RC/domain/model/Activation.java:242 `return eventName.map(event::equals).orElse(true);`                               | Falta a correlação por contexto construída sobre a correlação por chave.                                                                               | F6    |
| 02:02-116 | ausente | Process + CorrelationSubscription                                                                        | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta o Process declarar uma CorrelationSubscription para uma CorrelationKey.                                                                          | F6    |
| 02:02-117 | ausente | Conversation + contexto do Process                                                                       | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; RC/domain/model/Activation.java:242 `return eventName.map(event::equals).orElse(true);`                               | Falta decidir o recebimento da mensagem também por dados de contexto atualizáveis do processo.                                                         | F6    |
| 02:02-118 | ausente | CorrelationKey dinâmica                                                                                  | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; RC/domain/model/Activation.java:242 `return eventName.map(event::equals).orElse(true);`                               | Falta recalcular a instância da chave quando os Data Objects ou Properties mudam.                                                                      | F6    |
| 02:02-119 | ausente | CorrelationPropertyBinding (preenchimento)                                                               | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Faltam as CorrelationPropertyBindings que preenchem e atualizam cada CorrelationProperty em execução.                                                  | F6    |
| 02:02-120 | ausente | CorrelationSubscription (herança)                                                                        | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; PG/Node.java:13 `public record Node(String id, NodeKind kind, String label...`                                                                           | CorrelationSubscription não existe; precisa dos atributos de BaseElement.                                                                              | F6    |
| 02:02-121 | ausente | CorrelationSubscription.correlationKeyRef                                                                | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta correlationKeyRef na CorrelationSubscription.                                                                                                    | F6    |
| 02:02-122 | ausente | CorrelationSubscription.correlationPropertyBinding                                                       | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta correlationPropertyBinding (0..*) na CorrelationSubscription.                                                                                    | F6    |
| 02:02-123 | ausente | CorrelationPropertyBinding (herança)                                                                     | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; PG/Node.java:13 `public record Node(String id, NodeKind kind, String label...`                                                                           | CorrelationPropertyBinding não existe; precisa dos atributos de BaseElement.                                                                           | F6    |
| 02:02-124 | ausente | CorrelationPropertyBinding.dataPath                                                                      | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta dataPath: FormalExpression sobre o contexto do processo.                                                                                         | F6    |
| 02:02-125 | ausente | CorrelationPropertyBinding.correlationPropertyRef                                                        | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                    | Falta correlationPropertyRef na CorrelationPropertyBinding.                                                                                            | F6    |
| 02:02-126 | ausente | Correlação na criação da instância de Process                                                            | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                 | Falta inicializar as chaves de todas as Conversations na criação da instância.                                                                         | F6    |
| 02:02-127 | ausente | SubscriptionProperty (atualização)                                                                       | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; RC/domain/model/Activation.java:242 `return eventName.map(event::equals).orElse(true);`                               | Falta atualizar os valores de assinatura quando o contexto muda e casar as mensagens com a chave preenchida.                                           | F6    |
| 02:02-128 | ausente | SubscriptionProperty (mudança posterior)                                                                 | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; RC/domain/model/Activation.java:242 `return eventName.map(event::equals).orElse(true);`                               | Falta mudar o critério de correlação quando o contexto muda de novo.                                                                                   | F6    |
| 02:02-129 | ausente | Correlação por chave como alternativa                                                                    | PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                               | Falta o mecanismo alternativo em que a primeira tarefa de envio ou recebimento preenche a chave.                                                       | F5    |
| 02:02-135 | parcial | Error                                                                                                    | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`; RC/domain/model/Incident.java:69 `public record Detail(Optional<String> code, String messag...`                                                      | Há o gatilho "erro técnico" no evento de borda e o código e a mensagem da falha no incidente, mas não há Error como conteúdo do evento nem como Fau... | F1    |
| 02:02-136 | ausente | Error + ItemDefinition                                                                                   | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`; PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`                                                                    | Falta a definição de Error com ItemDefinition que descreva a carga, escolhida no evento e usada nas expressões.                                        | F1    |
| 02:02-137 | parcial | Error (geração)                                                                                          | RW/adapters/in/engine/InterpreterWorkflow.java:1663 `private void activityStopped(String activation, Incident....`; RW/adapters/in/engine/InterpreterWorkflow.java:1674 `openActivityIncident(step, cause, detail,`                       | A falha da atividade é detectada e vira incidente, sem gerar um Error que o evento de borda capture; falta gerar o Error na falha crítica da ativid... | F1    |
| 02:02-138 | ausente | Error (herança)                                                                                          | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`; PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`                                                                      | Error não existe como RootElement; precisa dos atributos de BaseElement.                                                                               | F1    |
| 02:02-139 | ausente | Error.structureRef                                                                                       | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`; PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`                                                                    | Falta structureRef (0..1) do Error para definir a carga.                                                                                               | F1    |
| 02:02-140 | ausente | Error.name                                                                                               | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`; PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`                                                                    | Falta o nome do Error; o título do bloco é o nome do evento, não do erro.                                                                              | F1    |
| 02:02-141 | ausente | Error.errorCode                                                                                          | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`; PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`                                                                    | Falta o errorCode do Error, lançado pelo End Event e casado pelo evento de borda.                                                                      | F1    |
| 02:02-147 | ausente | Escalation                                                                                               | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`; PG/NodeField.java:33 `"política de vencimento", "expired-path", "open-incident"...`                                                                  | Falta a definição de Escalation e os eventos que a lançam e capturam; a reatribuição no vencimento não é Escalation do BPMN.                           | F2    |
| 02:02-148 | ausente | Escalation + ItemDefinition                                                                              | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`                                                                    | Falta a ItemDefinition que descreve a carga da Escalation.                                                                                             | F2    |
| 02:02-149 | ausente | Escalation (herança)                                                                                     | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`; PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`                                                                        | Escalation não existe como RootElement; precisa dos atributos de BaseElement.                                                                          | F2    |
| 02:02-150 | ausente | Escalation.structureRef                                                                                  | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`; PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`                                                                        | Falta structureRef (0..1) da Escalation.                                                                                                               | F2    |
| 02:02-151 | ausente | Escalation.name                                                                                          | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`; PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`                                                                        | Falta o nome da Escalation.                                                                                                                            | F2    |
| 02:02-152 | ausente | Escalation.escalationCode                                                                                | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`; PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`                                                                    | Falta o escalationCode, lançado pelos eventos de fim e intermediário e casado pela borda.                                                              | F2    |
| 03:03-061 | parcial | Message                                                                                                  | PG/NodeField.java:40 `RECIPIENT("recipient", FieldType.TEXT, "Destinatário", "d...`; PG/NodeField.java:41 `CHANNEL("channel", FieldType.CHOICE, "Canal", "canal", "e...`                                                                  | O envio tem destinatário, canal e conteúdo como campos do bloco, e a única atividade de envio do catálogo é email.send.v1. Não há o elemento Messag... | F4    |
| 03:03-062 | ausente | Message e ItemDefinition                                                                                 | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; RC/domain/model/Signal.java:11 `public record Signal(IdempotencyKey id, ActivationId acti...`                                                         | Criar Message cuja estrutura é uma ItemDefinition, usada por envio, recebimento, eventos e fluxos de mensagem.                                         | F4    |
| 03:03-070 | ausente | Message (herança)                                                                                        | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | Message como elemento raiz das definições, com os atributos de BaseElement.                                                                            | F4    |
| 03:03-071 | parcial | Message.name                                                                                             | PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`; PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`                                                                   | Há nomes de mensagem como texto livre no início e na espera, repetidos por nó; o do início não dispara execução. Falta Message.name num elemento Me... | F4    |
| 03:03-072 | ausente | Message.itemRef (ItemDefinition)                                                                         | RC/domain/model/Signal.java:11 `public record Signal(IdempotencyKey id, ActivationId acti...`; PG/RunEvent.java:85 `record MessageReceived(String step, String token) impleme...`                                                         | Message.itemRef com o esquema do conteúdo, recebido, validado e disponível como dado do processo.                                                      | F4    |
| 03:03-122 | ausente | Error (XSD tError)                                                                                       | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`; PG/NodeKind.java:26 `EXCEPTION("exception", "Evento de exceção"),`                                                                                   | Criar Error como elemento raiz com name, errorCode e structureRef, usado pelos eventos de erro, pelas operações e pelo intercâmbio XML.                | F1    |
| 03:03-123 | ausente | Escalation (XSD tEscalation)                                                                             | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`; PG/NodeKind.java:9 `public enum NodeKind {`                                                                                                          | Criar Escalation como elemento raiz, com os eventos de escalação que o usam e o intercâmbio XML.                                                       | F2    |
| 03:03-131 | ausente | Message (XSD tMessage)                                                                                   | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                                   | message como elemento raiz com name e itemRef, referenciado por nós e fluxos de mensagem e presente no XML.                                            | F4    |
| 03:03-135 | parcial | Pacote Service                                                                                           | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`; PG/ActivityType.java:22 `List<ActivityField> input, List<ActivityField> output) {`                                                                   | Serviços são modelados pelo catálogo de atividades e pelas conexões. Faltam os construtos Interface, Operation, Message, Error e EndPoint.             | F7    |
| 03:03-136 | ausente | Interface                                                                                                | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`; PC/domain/model/ConnectionType.java:10 `public enum ConnectionType {`                                                                                | Criar Interface com o conjunto de operações implementadas pelo serviço, administrável na tela.                                                         | F7    |
| 03:03-137 | ausente | Interface (herança)                                                                                      | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`; PC/domain/model/ConnectionType.java:10 `public enum ConnectionType {`                                                                                | Interface como elemento raiz com os atributos de BaseElement.                                                                                          | F7    |
| 03:03-138 | ausente | Interface.name                                                                                           | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`; PC/domain/model/ConnectionType.java:10 `public enum ConnectionType {`                                                                                | Interface.name.                                                                                                                                        | F7    |
| 03:03-139 | ausente | Interface.operations                                                                                     | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`; PC/domain/model/ConnectionType.java:10 `public enum ConnectionType {`                                                                                | Interface.operations com pelo menos uma Operation.                                                                                                     | F7    |
| 03:03-140 | ausente | Interface.callableElements                                                                               | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`; PC/domain/model/ProcessDefinition.java:24 `public record ProcessDefinition(ProcessId id, WorkspaceId...`                                             | Interface.callableElements (processos e tarefas globais que usam a interface).                                                                         | F7    |
| 03:03-141 | ausente | Interface.implementationRef                                                                              | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`; PC/domain/model/ConnectionType.java:10 `public enum ConnectionType {`                                                                                | Interface.implementationRef para o artefato concreto (por exemplo, porttype WSDL).                                                                     | F8    |
| 03:03-142 | parcial | EndPoint                                                                                                 | PC/domain/model/ConnectionSettings.java:27 `public record ConnectionSettings(String name, ConnectionT...`; PC/domain/model/ConnectionSettings.java:28 `String destination, int capacity, String idempotencyHeader,`                       | O endereço real do serviço fica na conexão do workspace. Falta o elemento EndPoint, ponto de extensão que estende RootElement.                         | F8    |
| 03:03-143 | ausente | EndPoint (extensão)                                                                                      | PC/domain/model/ConnectionSettings.java:27 `public record ConnectionSettings(String name, ConnectionT...`; PC/domain/model/ConnectionSettings.java:28 `String destination, int capacity, String idempotencyHeader,`                       | Permitir estender o EndPoint com referências de endereço de outras especificações.                                                                     | F8    |
| 03:03-145 | parcial | Operation                                                                                                | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`; PG/ActivityType.java:22 `List<ActivityField> input, List<ActivityField> output) {`                                                                   | A versão de atividade define entrada e saída por esquema. Não é uma Operation com Messages referenciadas nem declara erros.                            | F7    |
| 03:03-146 | parcial | Operation (herança)                                                                                      | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`                                                                                                                                                       | A atividade tem identidade (nome e versão), título e descrição no contrato, mas não é o elemento Operation com extensões de BaseElement.               | F7    |
| 03:03-147 | parcial | Operation.name                                                                                           | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`; CT/activities/email.send.v1.json:2 `"name": "email.send",`                                                                                           | O nome vem de arquivo do repositório, escolhido na tela; não se modela Operation.name numa Interface.                                                  | F7    |
| 03:03-148 | parcial | Operation.inMessageRef (Message)                                                                         | PG/ActivityType.java:22 `List<ActivityField> input, List<ActivityField> output) {`; CT/activities/email.send.v1.json:36 `"required": ["to", "subject", "body"]`                                                                           | Há exatamente um esquema de entrada por atividade, mas não é inMessageRef para uma Message.                                                            | F7    |
| 03:03-149 | parcial | Operation.outMessageRef (Message)                                                                        | PG/ActivityType.java:22 `List<ActivityField> input, List<ActivityField> output) {`; CT/activities/email.send.v1.json:48 `"required": ["messageId"]`                                                                                       | Há um esquema de saída por atividade, sempre presente; falta outMessageRef (0..1) para uma Message.                                                    | F7    |
| 03:03-150 | ausente | Operation.errorRef (Error)                                                                               | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`; AW/internal/core/errors.go:16 `KindFailed    Kind = "failed"`                                                                                        | Declarar por operação os Errors possíveis e fazê-los chegar aos eventos de erro.                                                                       | F7    |
| 03:03-151 | ausente | Operation.implementationRef                                                                              | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`                                                                                                                                                       | Operation.implementationRef para o artefato concreto de implementação.                                                                                 | F8    |
| 03:03-152 | ausente | Interface (XSD tInterface)                                                                               | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`; PC/domain/model/ConnectionType.java:10 `public enum ConnectionType {`                                                                                | interface como elemento raiz com operation (1..*), name obrigatório e implementationRef, no modelo e no XML.                                           | F7    |
| 03:03-153 | parcial | Operation (XSD tOperation)                                                                               | PG/ActivityType.java:20 `public record ActivityType(ActivityRef ref, String title,`; PG/ActivityType.java:22 `List<ActivityField> input, List<ActivityField> output) {`                                                                   | Há name, entrada e saída por atividade. Faltam inMessageRef e outMessageRef para Messages, errorRef, implementationRef e a forma XML.                  | F7    |
| 03:03-154 | ausente | EndPoint (XSD tEndPoint)                                                                                 | PC/domain/model/ConnectionSettings.java:27 `public record ConnectionSettings(String name, ConnectionT...`; PC/domain/model/ConnectionType.java:10 `public enum ConnectionType {`                                                          | endPoint como elemento raiz sem conteúdo próprio, extensível, no modelo e no XML.                                                                      | F8    |
| 04:04-012 | ausente | Collaboration.correlationKeys                                                                            | RW/adapters/in/queue/ExternalSignalRequestedRoute.java:42 `String runId = body.text("runId");`; PD/DocumentReader.java:47 `return level(graphPath.object(document.get("graph")), gra...`                                                  | Sem CorrelationKey: o sinal externo chega endereçado pelo runId e pelo nome do evento. Modelar as CorrelationKeys da Collaboration e usar o conteúd... | F9    |
| 04:04-102 | ausente | MessageFlow.messageRef                                                                                   | PG/Edge.java:15 `public record Edge(String id, String source, String sourc...`; PG/Edge.java:16 `String target, String targetPort, String label) {`                                                                                       | MessageFlow.messageRef [0..1] apontando para uma Message definida (com itemRef), que dá a estrutura da carga enviada e recebida.                       | F9    |
| 04:04-122 | ausente | Process: Interfaces                                                                                      | PC/domain/model/ProcessDefinition.java:24 `public record ProcessDefinition(ProcessId id, WorkspaceId...`; PC/domain/model/ProcessDefinition.java:25 `String name, String description, boolean archived, long d...`                        | Referência do Process a Interfaces (com Operations) que definem o comportamento externo, declaradas na tela e usadas pela chamada e pelas mensagens.   | F7    |
| 04:04-144 | ausente | Process.correlationSubscriptions                                                                         | RW/adapters/in/queue/ExternalSignalRequestedRoute.java:42 `String runId = body.text("runId");`; PC/domain/model/ProcessDefinition.java:24 `public record ProcessDefinition(ProcessId id, WorkspaceId...`                                  | CorrelationSubscriptions no processo, correlacionando mensagens recebidas com dados do contexto da instância, em vez de endereçar pelo runId.          | F6    |
| 05:05-005 | parcial | Conversation + CorrelationKey (roteamento de Message)                                                    | RW/adapters/in/queue/ExternalSignalRequestedRoute.java:42 `String runId = body.text("runId");`; RW/adapters/in/queue/ExternalSignalRequestedRoute.java:47 `integrationId, body.text("senderKey"), body.text("eventNa...`                  | A mensagem chega à instância certa só pelo identificador técnico (runId e nome do evento). Falta a CorrelationKey de pares nome-valor gravada na ca... | F5    |
| 05:05-077 | parcial | Correlation em Message Flows de uma Conversation                                                         | RW/adapters/in/queue/ExternalSignalRequestedRoute.java:42 `String runId = body.text("runId");`; RW/adapters/in/queue/ExternalSignalRequestedRoute.java:47 `integrationId, body.text("senderKey"), body.text("eventNa...`                  | A atribuição da mensagem à instância existe só por identificador técnico (runId) na entrada de sinal. Falta a correlação definida nos Message Flows... | F5    |
| 05:05-078 | ausente | Correlation: padrão simples com dados conceituais                                                        | IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`; IC/domain/model/InboundPayload.java:41 `EVENT_NAME_FIELD);`                                                                        | Falta declarar conversações entre processos com os dados conceituais conhecidos pelos dois lados (sem exigir tipos idênticos) e correlacionar por e... | F5    |
| 05:05-079 | ausente | Correlation: troca simples de mensagens                                                                  | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`; RW/adapters/in/queue/ExternalSignalRequestedRoute.java:42 `String runId = body.text("runId");`                                                           | Falta a troca simples de mensagens entre dois processos da plataforma: um processo não entrega mensagem a outro pelo modelo, só chama subprocesso.     | F5    |
| 05:05-080 | parcial | Correlation: Tasks de envio e recebimento                                                                | PG/NodeTypes.java:177 `return activity(NodeKind.SEND_MESSAGE, OutputMode.SINGLE,`; PG/NodeTypes.java:179 `CONNECTION_ID, REQUIRED, INPUT_MAPPINGS, CONDITIONAL, REC...`                                                                   | Há envio com dados (Enviar mensagem) e espera por sinal (Aguardar evento), mas o recebimento não aceita os dados da mensagem, não há Receive Task e... | F5    |
| 05:05-081 | ausente | Correlation: campos de correlação                                                                        | IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`; IC/domain/model/InboundPayload.java:41 `EVENT_NAME_FIELD);`                                                                        | Faltam os campos de correlação (subconjunto dos dados conceituais, como o número do pedido), declarados e usados no roteamento.                        | F5    |
| 07:07-089 | parcial | ServiceTask.operationRef                                                                                 | PG/NodeField.java:37 `OPERATION("operation", FieldType.TEXT, "Operação", "opera...`; PG/NodeField.java:44 `ACTIVITY_TYPE("activityType", FieldType.ACTIVITY_REFERENC...`                                                                  | A operação é a atividade do catálogo escolhida (e um texto livre "Operação"); não há Operation com inMessage, outMessage e errorRefs.                  | F7    |
| 07:07-099 | ausente | SendTask.messageRef                                                                                      | PG/NodeTypes.java:177 `return activity(NodeKind.SEND_MESSAGE, OutputMode.SINGLE,`; PG/NodeTypes.java:179 `CONNECTION_ID, REQUIRED, INPUT_MAPPINGS, CONDITIONAL, REC...`                                                                   | Não há Message nem messageRef.                                                                                                                         | F4    |
| 07:07-102 | parcial | SendTask.operationRef                                                                                    | PG/ActivityBlocks.java:21 `private static final Set<NodeKind> KINDS = Set.of(NodeKin...`; PG/ActivityRules.java:103 `ActivityProblem.Code.ACTIVITY_NOT_MESSAGE, node,`                                                                    | A operação é a atividade de mensagem do catálogo; não há Operation com inMessage.                                                                      | F7    |
| 07:07-113 | ausente | ReceiveTask com messageRef (ItemDefinition do Data Output)                                               | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; PG/NodeTypes.java:187 `return new NodeType(NodeKind.WAIT_EVENT, NodeCategory.EVE...`                                                                  | Sem Data Output nem Message com ItemDefinition.                                                                                                        | F4    |
| 07:07-115 | parcial | ReceiveTask (sem Data Output)                                                                            | PG/RunSignals.java:55 `if (target.step().kind() != NodeKind.WAIT_EVENT) {`; PG/RunSignals.java:58 `return RunActions.choose(target, List.of(Ports.RECEIVED),...`                                                                          | O comportamento (a carga não flui) vale para todo Aguardar evento, mas não há Receive Task.                                                            | F4    |
| 07:07-116 | parcial | ReceiveTask.messageRef                                                                                   | PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`; RW/adapters/in/engine/InterpreterWorkflow.java:1194 `return awaited == null \|\| awaited.equals(signal.eventName...`                                  | A mensagem é identificada só por um nome de evento em texto; não há Message nem messageRef.                                                            | F4    |
| 07:07-121 | ausente | ReceiveTask.operationRef                                                                                 | PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`; PG/NodeTypes.java:190 `DEADLINE, OPTIONAL, MILESTONE, OPTIONAL),`                                                                                   | Não há operationRef na espera.                                                                                                                         | F7    |
| 07:07-216 | parcial | Activity: estado Failed                                                                                  | RW/adapters/in/engine/InterpreterWorkflow.java:1644 `openActivityIncident(step, Incident.Cause.ACTIVITY_FAILED,`; RW/adapters/in/engine/InterpreterWorkflow.java:1663 `private void activityStopped(String activation, Incident....`      | A falha abre um incidente para resolver; a atividade não passa ao estado Failed nem dispara evento de erro.                                            | F1    |
| 07:07-233 | parcial | ServiceTask (fault do serviço)                                                                           | RW/adapters/in/engine/InterpreterWorkflow.java:1644 `openActivityIncident(step, Incident.Cause.ACTIVITY_FAILED,`; PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`                                     | A falha vira incidente para uma pessoa resolver; não vira erro interruptivo capturável por evento de borda automaticamente.                            | F1    |
| 07:07-236 | parcial | ReceiveTask (correlação por chave)                                                                       | RC/application/service/DeliverExternalSignal.java:22 `* ativação: o sinal vai à ativação única que espera o eve...`; RW/adapters/in/engine/InterpreterWorkflow.java:1194 `return awaited == null \|\| awaited.equals(signal.eventName...` | Correlação por execução e nome do evento para uma ativação; não há CorrelationKey, CorrelationProperty nem unicidade entre instâncias.                 | F5    |
| 07:07-237 | ausente | ReceiveTask (correlação por predicado)                                                                   | RC/application/service/DeliverExternalSignal.java:22 `* ativação: o sinal vai à ativação única que espera o eve...`; PG/RunSignals.java:55 `if (target.step().kind() != NodeKind.WAIT_EVENT) {`                                           | Não há correlação por predicado nem entrega a várias esperas.                                                                                          | F6    |
| 08:08-072 | ausente | CallableElement -> Interface                                                                             | PC/domain/model/ProcessDefinition.java:24 `public record ProcessDefinition(ProcessId id, WorkspaceId...`; PC/domain/model/ProcessDefinition.java:25 `String name, String description, boolean archived, long d...`                        | Falta o conceito de Interface e a referência dele pelo elemento chamável.                                                                              | F7    |
| 08:08-077 | ausente | CallableElement.supportedInterfaceRefs                                                                   | PC/domain/model/ProcessDefinition.java:24 `public record ProcessDefinition(ProcessId id, WorkspaceId...`; PC/domain/model/ProcessDefinition.java:25 `String name, String description, boolean archived, long d...`                        | Falta supportedInterfaceRefs no chamável.                                                                                                              | F7    |
| 08:08-196 | parcial | ReceiveTask (correlação por chave)                                                                       | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; RC/application/service/DeliverExternalSignal.java:73 `if (waiting.size() > 1) {`                                      | O sinal externo vai à ativação única daquela execução que espera o evento; falta CorrelationKey e a garantia, no modelo, de um só receive ativo por... | F5    |
| 08:08-197 | ausente | ReceiveTask (correlação por predicado)                                                                   | RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`; RC/application/service/DeliverExternalSignal.java:73 `if (waiting.size() > 1) {`                                      | Falta correlação por predicado entregando a mensagem a várias Receive Tasks; hoje duas esperas ao mesmo tempo recusam a entrega.                       | F6    |
| 09:09-104 | ausente | Event com EventDefinition associada a elemento com ItemDefinition (Message, Escalation, Error ou Signal) | PG/RunSignals.java:58 `return RunActions.choose(target, List.of(Ports.RECEIVED),...`; apps/backend/run/openapi/openapi.yaml:684 `SignalBody:`                                                                                             | Falta a EventDefinition ligada a Message, Escalation, Error ou Signal com ItemDefinition, e as restrições de dados que dela decorrem.                  | F1    |
| 09:09-105 | ausente | Event com múltiplas EventDefinitions                                                                     | PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`; PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MIL...`                                                                | Faltam várias EventDefinitions no mesmo evento e a correspondência, por ordem, com Data Inputs ou Data Outputs.                                        | F1    |
| 09:09-106 | ausente | Event: par EventDefinition e DataInput/DataOutput                                                        | PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`; apps/backend/run/openapi/openapi.yaml:684 `SignalBody:`                                                                                             | Falta o par EventDefinition e Data Input ou Data Output com ItemDefinition equivalente ao do item referido.                                            | F1    |
| 09:09-107 | ausente | ThrowEvent sem DataInput (Message, Escalation, Error, Signal)                                            | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MIL...`; apps/backend/run/openapi/openapi.yaml:684 `SignalBody:`                                                                                             | Não há evento de lançamento de mensagem, sinal, erro ou escalação (o Fim tem só desfecho e marco), então não há como lançar com ou sem dado.           | F1    |
| 09:09-108 | parcial | CatchEvent sem DataOutput (Message, Escalation, Error, Signal)                                           | PG/RunSignals.java:58 `return RunActions.choose(target, List.of(Ports.RECEIVED),...`; apps/backend/run/openapi/openapi.yaml:684 `SignalBody:`                                                                                             | A espera nunca leva carga para o processo porque o sinal não tem carga; faltam a carga de Message, Signal, Error e Escalation e o Data Output que a... | F1    |
| 10:10-005 | parcial | ThrowEvent: lançamento implícito e explícito                                                             | RW/adapters/in/engine/InterpreterWorkflow.java:734 `new RunEvent.DeadlineReached(step.step(), step.token(), n...`; PG/RunSignals.java:55 `if (target.step().kind() != NodeKind.WAIT_EVENT) {`                                             | Há gatilho implícito (prazo do temporizador) e sinal externo; não existe lançamento explícito por throw event.                                         | F1    |
| 10:10-006 | parcial | Event: estratégias de encaminhamento do gatilho                                                          | IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`; RC/application/service/DeliverExternalSignal.java:68 `List<ActivationId> waiting = run.activationsAwaitingSignal(`                 | Só há entrega direta a uma espera (execução e nome do evento), exceção presa à própria etapa e cancelamento da execução; faltam publicação, propaga... | F5    |
| 10:10-007 | ausente | Gatilhos publicados (publication)                                                                        | PG/Graph.java:18 `public record Graph(List<Node> nodes, List<Edge> edges, L...`                                                                                                                                                           | Criar a publicação de eventos (assinatura em qualquer escopo) e as Conversations que os agrupam.                                                       | F3    |
| 10:10-008 | parcial | MessageEventDefinition: Message como gatilho                                                             | IC/domain/model/InboundKind.java:9 `SIGNAL_RUN`; IC/domain/model/InboundPayload.java:40 `private static final Set<String> SIGNAL_FIELDS = Set.of(R...`                                                                                    | Mensagem externa só chega por SIGNAL_RUN com o id da execução e o nome do evento, e é recusada se mais de uma espera casar; faltam Message, Pools e... | F4    |
| 10:10-009 | ausente | SignalEventDefinition: Signal como gatilho                                                               | PG/NodeField.java:21 `"manual", "message", "schedule"),`                                                                                                                                                                                  | Criar a definição de Signal (broadcast por nome), com lançamento, assinatura, entrega a todos os interessados e tela.                                  | F3    |
| 10:10-011 | ausente | ErrorEventDefinition e EscalationEventDefinition: propagação                                             | PG/RunActions.java:210 `RunStep.Boundary boundary = step.boundary(boundaryId);`                                                                                                                                                           | Implementar propagação de Error e Escalation do escopo que lança até o envolvente mais interno com evento de captura; hoje só a etapa ativa aciona...  | F2    |
| 10:10-012 | parcial | ErrorEventDefinition: criticidade                                                                        | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`; PG/RunActions.java:219 `return moveOn(target, effect, ways, boundary.interrupting...`                                                                | A exceção de erro interruptiva retira a ficha da etapa, mas é acionada por pessoa e pode ser não interruptiva; não há lançamento de Error que suspe... | F1    |
| 10:10-013 | ausente | EscalationEventDefinition: criticidade                                                                   | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`                                                                                                                                                       | Criar Escalation (nome e escalationCode), lançamento, propagação ao escopo envolvente e captura, com a tela.                                           | F2    |
| 10:10-014 | ausente | Error e Escalation sem captura                                                                           | PG/RunActions.java:210 `RunStep.Boundary boundary = step.boundary(boundaryId);`                                                                                                                                                           | Definir o tratamento de Error/Escalation lançado sem captura (estado não resolvido).                                                                   | F2    |
| 10:10-031 | ausente | CatchEvent.eventDefinitionRefs                                                                           | PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`                                                                                                                                                      | Criar EventDefinitions de nível superior reutilizáveis e as referências ordenadas em eventos de captura.                                               | F1    |
| 10:10-032 | parcial | CatchEvent.eventDefinitions                                                                              | PG/NodeField.java:21 `"manual", "message", "schedule"),`; PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`                                                                                              | Cada tipo de nó embute um único gatilho em campos soltos; não há lista ordenada de EventDefinitions por evento.                                        | F1    |
| 10:10-041 | ausente | ThrowEvent.eventDefinitionRefs                                                                           | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MIL...`                                                                                                                                                      | Criar EventDefinitions de nível superior reutilizáveis e as referências ordenadas em eventos de lançamento.                                            | F1    |
| 10:10-042 | ausente | ThrowEvent.eventDefinitions                                                                              | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MIL...`                                                                                                                                                      | Modelar EventDefinition (lista ordenada, própria e por referência) nos eventos, com validação, execução e tela.                                        | F1    |
| 10:10-158 | ausente | EndEvent + ErrorEventDefinition: efeito no escopo                                                        | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MIL...`                                                                                                                                                      | Criar o Error End Event, gerando o erro nomeado e terminando as threads ativas do Sub-Process.                                                         | F1    |
| 10:10-159 | ausente | EndEvent + ErrorEventDefinition: captura                                                                 | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MIL...`                                                                                                                                                      | Capturar o erro pelo Catch Error de mesmo errorCode, ou sem código, na Activity pai mais próxima.                                                      | F1    |
| 10:10-160 | ausente | EndEvent + ErrorEventDefinition: erro sem captura                                                        | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MIL...`                                                                                                                                                      | Definir o tratamento de erro lançado sem captura (por exemplo, terminar a instância e registrar incidente).                                            | F1    |
| 10:10-161 | ausente | EndEvent + EscalationEventDefinition: efeito no escopo                                                   | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MIL...`                                                                                                                                                      | Criar Escalation (nome e escalationCode), lançamento, propagação ao escopo envolvente e captura, com a tela. As demais threads continuam.              | F2    |
| 10:10-162 | ausente | EndEvent + EscalationEventDefinition: captura                                                            | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MIL...`                                                                                                                                                      | Criar Escalation (nome e escalationCode), lançamento, propagação ao escopo envolvente e captura, com a tela. Casamento por escalationCode.             | F2    |
| 10:10-163 | ausente | EndEvent + EscalationEventDefinition: sem captura                                                        | PG/NodeTypes.java:283 `fields(OUTCOME, EXPECTED, OUTCOME_LABEL, CONDITIONAL, MIL...`                                                                                                                                                      | Definir o tratamento de Escalation sem captura.                                                                                                        | F2    |
| 10:10-200 | parcial | IntermediateCatchEvent e IntermediateThrowEvent + MessageEventDefinition                                 | PG/NodeKind.java:16 `WAIT_EVENT("wait-event", "Aguardar evento"),`; PG/RunSignals.java:55 `if (target.step().kind() != NodeKind.WAIT_EVENT) {`                                                                                            | Há só a recepção (Aguardar evento, sem Message); o envio é a tarefa de envio, não um Message Intermediate Event.                                       | F4    |
| 10:10-202 | parcial | IntermediateCatchEvent + MessageEventDefinition: efeito                                                  | PG/RunSignals.java:55 `if (target.step().kind() != NodeKind.WAIT_EVENT) {`; PG/RunSignals.java:58 `return RunActions.choose(target, List.of(Ports.RECEIVED),...`                                                                          | A captura faz o processo continuar; não há mensagem que mude o fluxo para exceção (borda de mensagem).                                                 | F4    |
| 10:10-219 | ausente | IntermediateEvent + SignalEventDefinition                                                                | PG/NodeKind.java:16 `WAIT_EVENT("wait-event", "Aguardar evento"),`                                                                                                                                                                        | Criar a definição de Signal (broadcast por nome), com lançamento, assinatura, entrega a todos os interessados e tela.                                  | F3    |
| 10:10-220 | ausente | SignalEventDefinition: sem alvo específico                                                               | RC/domain/model/Signal.java:11 `public record Signal(IdempotencyKey id, ActivationId acti...`; RC/domain/model/Signal.java:12 `String eventName) {`                                                                                       | Criar a definição de Signal (broadcast por nome), com lançamento, assinatura, entrega a todos os interessados e tela. Sem alvo específico.             | F3    |
| 10:10-221 | ausente | SignalEventDefinition: envio e recebimento por posição                                                   | PG/NodeKind.java:16 `WAIT_EVENT("wait-event", "Aguardar evento"),`; PG/NodeKind.java:26 `EXCEPTION("exception", "Evento de exceção"),`                                                                                                    | Permitir enviar ou receber Signal no fluxo normal e só receber na borda.                                                                               | F3    |
| 10:10-222 | ausente | SignalEventDefinition x ErrorEventDefinition                                                             | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`                                                                                                                                                       | Criar o Signal como condição geral, de escopo maior que o do Error, para interromper Activities.                                                       | F3    |
| 10:10-243 | parcial | BoundaryEvent + ErrorEventDefinition: casamento                                                          | FE/properties/event-fields.tsx:53 `{ value: 'error', label: 'Erro técnico' },`; PG/RunActions.java:210 `RunStep.Boundary boundary = step.boundary(boundaryId);`                                                                           | A exceção de erro não tem nome nem errorCode e é escolhida por uma pessoa; faltam o casamento por Error nomeado e a captura genérica de qualquer erro. | F1    |
| 10:10-321 | ausente | IntermediateCatchEvent + MessageEventDefinition: correlação                                              | RW/adapters/in/engine/InterpreterWorkflow.java:1194 `return awaited == null \|\| awaited.equals(signal.eventName...`; RC/domain/model/Signal.java:11 `public record Signal(IdempotencyKey id, ActivationId acti...`                       | Criar CorrelationKey/CorrelationProperty e o roteamento de mensagens por correlação para instâncias.                                                   | F5    |
| 10:10-325 | ausente | BoundaryEvent + MessageEventDefinition: correlação                                                       | RW/adapters/in/engine/InterpreterWorkflow.java:1194 `return awaited == null \|\| awaited.equals(signal.eventName...`                                                                                                                      | Criar CorrelationKey/CorrelationProperty e o roteamento de mensagens por correlação para instâncias. Borda de mensagem.                                | F6    |
| 11:11-001 | parcial | EventDefinition                                                                                          | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`; PG/NodeField.java:21 `"manual", "message", "schedule"),`                                                                                               | Não há EventDefinition como elemento: o gatilho é um campo solto (trigger do Início, exceptionTrigger da borda, eventName da espera, timerMode do t... | F1    |
| 11:11-002 | parcial | EventDefinition: subtipos                                                                                | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`; PG/NodeField.java:21 `"manual", "message", "schedule"),`                                                                                               | Só existem formas reduzidas de Message (nome em texto no Início e na espera), Timer e Error (gatilho "error" da borda). Faltam Cancel, Compensation... | F1    |
| 11:11-005 | parcial | StartEvent, IntermediateEvent e EndEvent: subconjuntos de EventDefinition                                | PG/NodeField.java:21 `"manual", "message", "schedule"),`; PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`                                                                                             | Cada posição tem uma lista própria (Início: manual, mensagem, agendamento; borda: erro, tempo; Fim: nenhuma), mas os subconjuntos não são os da esp... | F1    |
| 11:11-008 | parcial | EventDefinition (classe abstrata): definição reutilizável ou contida no Event                            | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`                                                                | A definição só existe contida, como campos soltos do nó; não há definição reutilizável no documento (Definitions) referenciada por vários eventos (... | F1    |
| 11:11-009 | ausente | EventDefinition: herança de BaseElement                                                                  | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`                                                                   | As definições precisam ser elementos com id, documentation e extensionElements (BaseElement), para referência e intercâmbio.                           | F1    |
| 11:11-010 | ausente | ErrorEventDefinition, EscalationEventDefinition, SignalEventDefinition e MessageEventDefinition: dados   | PG/RunEvent.java:85 `record MessageReceived(String step, String token) impleme...`; RW/adapters/in/engine/SignalInput.java:11 `String activationId, String eventName) {`                                                                  | Criar Error, Escalation e Signal com estrutura de dados e Message referenciada pela MessageEventDefinition, com a carga chegando à etapa (contrato...  | F1    |
| 11:11-033 | parcial | ErrorEventDefinition                                                                                     | PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`; PG/RunCompiler.java:179 `String trigger = written == null ? DEFAULT_TRIGGER : writ...`                                                               | Só há o gatilho "error" da borda, sem definição nem errorRef: quem dispara é uma pessoa na decisão da tarefa, e a falha de atividade abre incidente... | F1    |
| 11:11-034 | ausente | ErrorEventDefinition.error (Error [0..1])                                                                | PG/NodeTypes.java:266 `fields(EXCEPTION_TRIGGER, OPTIONAL, TIMEOUT, CONDITIONAL,`; PG/RunStep.java:466 `public record Boundary(String id, String name, String tri...`                                                                     | Catálogo de erros (nome, errorCode, estrutura) referenciado pela definição e usado para casar o erro lançado.                                          | F1    |
| 11:11-035 | ausente | EscalationEventDefinition                                                                                | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`; PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`                                                                    | Criar a EscalationEventDefinition, com lançamento (intermediário e fim) e captura (borda e subprocesso de evento).                                     | F2    |
| 11:11-036 | ausente | EscalationEventDefinition.escalationRef (Escalation [0..1])                                              | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`; PG/NodeField.java:60 `"Gatilho da exceção", "gatilho da exceção", "error", "tim...`                                                                    | Catálogo de escalações (nome, escalationCode, estrutura) referenciado por escalationRef.                                                               | F2    |
| 11:11-051 | parcial | MessageEventDefinition                                                                                   | PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`; PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`                                                                   | A mensagem é só um texto (triggerMessage no Início e eventName na espera); não há Message nem Operation referenciadas, e o Início por mensagem nunc... | F4    |
| 11:11-052 | parcial | MessageEventDefinition.messageRef (Message [0..1])                                                       | PC/domain/model/FieldRules.java:245 `if ("message".equals(trigger) && noMessage) {`; PC/domain/model/NodeRules.java:44 `List.of(new OperationalField(NodeField.EVENT_NAME,`                                                               | No Início por mensagem a publicação exige o nome; na espera por evento a falta é só aviso, e o nome não referencia uma Message com estrutura. Falta... | F4    |
| 11:11-053 | ausente | MessageEventDefinition.operationRef (Operation [0..1])                                                   | PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`; PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`                                                                   | Operation (interface de serviço) escolhida na definição de mensagem, obrigatória em processo executável e usada na execução.                           | F7    |
| 11:11-071 | ausente | SignalEventDefinition                                                                                    | PG/NodeField.java:21 `"manual", "message", "schedule"),`; RW/adapters/in/engine/SignalInput.java:11 `String activationId, String eventName) {`                                                                                            | Criar a SignalEventDefinition: lançamento com difusão e captura em Início, intermediário, borda e subprocesso de evento. A rota "signal" do run ent... | F3    |
| 11:11-072 | ausente | SignalEventDefinition.signalRef (Signal [0..1])                                                          | RW/adapters/in/engine/SignalInput.java:11 `String activationId, String eventName) {`; PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`                                                                  | Catálogo de sinais referenciado por signalRef.                                                                                                         | F3    |
| 11:11-153 | ausente | Event Sub-Process disparado por Message: correlação                                                      | PG/NodeTypes.java:275 `OPTIONAL, PROCESS, OPTIONAL, CALLED, OPTIONAL,`; PG/RunEvent.java:85 `record MessageReceived(String step, String token) impleme...`                                                                                | Correlação de mensagem para Event Sub-Process, igual à da tarefa de recebimento (a plataforma não tem correlação por dados).                           | F6    |
