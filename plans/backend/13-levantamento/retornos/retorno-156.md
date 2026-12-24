# #156, primeiro passo da parte 1: relatório de decisões e limites

Documento principal: `tmp/bpmn-13/partes/01-mensagens-sinais-erros.md`.

## Resultado

- 199 requisitos conferidos: 148 ausentes, 51 parciais, 0 atendidos; nenhum estado corrigido.
- 9 fatias, 128 pontos (a parte registra 34).
- 6 pontos da especificação, 30 decisões de perguntas e desenho e 4 decisões de método.
- Aguardam o mantenedor: D03, D08, D10, D11, D12, D14, D15, D16, D18, D32, D33, D34, D36.

## Decisões de método (tomadas neste passo)

#### P01. Como conferir o estado dos 199 requisitos

- **Opções:**
  - A. Conferir de novo cada citação da matriz na main, buscar os termos do metamodelo no código e ler os caminhos de execução citados. Ganha: cobre os 199 com prova mecânica. Perde: a ausência se apoia em busca e na matriz.
  - B. Refazer a análise de cada requisito do zero. Ganha: independência. Perde: repete o levantamento sem fonte nova.
- **Escolhida:** A.
- **Por quê:** O código da main é o mesmo commit do levantamento (b1bde5205).
- **Fonte:** git rev-parse e conferência das 461 citações.

#### P02. Critério de divisão em fatias

- **Opções:**
  - A. Por tipo de gatilho e depois correlação e serviços. Ganha: cada fatia vai do catálogo à tela. Perde: arquivos centrais mudam em várias fatias.
  - B. Por camada. Perde: nada fica utilizável até o fim.
  - C. Por capítulo da especificação. Perde: os capítulos repetem os mesmos mecanismos.
- **Escolhida:** A.
- **Por quê:** O plano pede fatia de ponta a ponta.
- **Fonte:** Plano da entrega, "Como cada parte é feita".

#### P03. Ordem das fatias

- **Opções:**
  - A. Sequencial F1 a F9. Ganha: sem dois trabalhos no mesmo arquivo. Perde: sem paralelismo.
  - B. F2, F3 e F4 em paralelo depois da F1. Perde: as três mexem em Interpreter, NodeTypes e InterpreterWorkflow.
- **Escolhida:** A.
- **Por quê:** A regra de orquestração proíbe dois trabalhos no mesmo arquivo.
- **Fonte:** .agents/rules/agent-orchestration.md.

#### P04. Estados conferidos

- **Opções:**
  - A. Manter 148 ausentes, 51 parciais e 0 atendidos.
  - B. Rebaixar as parciais de Operation a ausentes, por não haver o elemento.
- **Escolhida:** A.
- **Por quê:** A equivalência entre atividade do catálogo e Operation está registrada em D13; se for recusada, as linhas mudam.
- **Fonte:** D13.

## Decisões da parte (recomendações, ainda não tomadas)

#### D01. 02:02-101: CorrelationKey sem correlationPropertyRef é válida?

- **Opções:**
  - A. Aceitar no rascunho e recusar na publicação quando um evento, uma tarefa ou uma assinatura a usa. Ganha: documento válido pelo XSD continua legível e a execução não recebe chave vazia. Perde: publicação mais estrita que o XSD.
  - B. Publicar e tratar a chave vazia como nunca casada. Ganha: aceita tudo. Perde: mensagem que nunca chega, sem erro visível.
  - C. Recusar já na leitura do documento. Ganha: regra única. Perde: rascunho e futura importação de XML válido falham.
- **Escolhida (recomendação):** A.
- **Por quê:** A tabela admite zero e o texto fala em uma ou mais; a validação é o lugar em que a plataforma já recusa o que não executa.
- **Fonte:** L4578-4580 e L4599-4600 da especificação; FieldRules.java:236-248 (recusas na validação).

#### D02. 02:02-110: CorrelationProperty.type é string ou QName?

- **Opções:**
  - A. Gravar como texto com o id de um ItemDefinition declarado ou um tipo simples (text, number, date, boolean). Ganha: serve às duas formas e é conferível. Perde: o QName de um XML importado vira texto.
  - B. Exigir QName. Ganha: fiel ao XSD. Perde: a plataforma não tem espaços de nomes.
- **Escolhida (recomendação):** A.
- **Por quê:** O documento da plataforma é JSON sem namespaces.
- **Fonte:** L4632 (Table 8.32) e L4740 (XSD).

#### D03. 02:02-126: valores iniciais na criação da instância e preenchimento pelo primeiro envio ou recebimento

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Chave ligada a dados do processo é calculada na criação; chave sem vínculo fica como coringa até o primeiro envio ou recebimento a preencher; chave preenchida que casa tem preferência sobre coringa; mais de uma candidata na correlação por chave recusa com message_ambiguous. Ganha: atende as duas passagens. Perde: há uma regra de preferência que o texto não escreve.
  - B. Chave não preenchida nunca casa. Ganha: sem ambiguidade. Perde: contraria L4703-4705.
  - C. Só o coringa, sem preferência. Ganha: literal. Perde: com duas instâncias em aberto, toda mensagem é ambígua.
- **Escolhida (recomendação):** A.
- **Por quê:** O próprio texto diz que o preenchimento pelo primeiro Send ou Receive continua valendo como alternativa.
- **Fonte:** L4703-4711 e a passagem de Key-based Correlation ("At runtime the first Send Task or Receive Task").

#### D04. 02:02-127: o que é SubscriptionProperty?

- **Opções:**
  - A. É o valor, por instância, produzido por um CorrelationPropertyBinding. Ganha: não cria elemento fora do metamodelo. Perde: interpretação de um nome que o texto só usa nesse parágrafo.
  - B. Um elemento novo, com atributos próprios. Perde: não há tabela nem XSD para ele.
- **Escolhida (recomendação):** A.
- **Por quê:** O termo aparece só no parágrafo de execução, ligado ao FormalExpression do vínculo.
- **Fonte:** L4703-4711; duas ocorrências do termo no texto inteiro.

#### D05. 02:02-128: mudança posterior dos dados altera o critério de uma espera já aberta?

- **Opções:**
  - A. Recalcular e regravar a inscrição na mesma transação que grava os dados. Ganha: atende "can, again, change". Perde: uma escrita a mais por mudança.
  - B. Congelar os valores quando a espera abre. Ganha: simples. Perde: contraria o texto.
- **Escolhida (recomendação):** A.
- **Por quê:** O texto diz que o critério muda implicitamente.
- **Fonte:** L4706-4709.

#### D06. 03:03-149: outMessageRef diz "at most one input Message"

- **Opções:**
  - A. Seguir o XSD: outMessageRef 0..1, mensagem de saída. Ganha: coerente com o nome e com o XSD.
  - B. Seguir a frase ao pé da letra. Perde: a saída da operação ficaria sem regra.
- **Escolhida (recomendação):** A.
- **Por quê:** Erro de redação da própria tabela.
- **Fonte:** L5698-5699.

#### D07. Table 2.4 cita structureRef em Message, e o metamodelo tem itemRef

- **Opções:**
  - A. Message.itemRef aponta o ItemDefinition, e structureRef é o ItemDefinition.structureRef. Ganha: um só modelo. Perde: o nome da tabela não vira atributo de Message.
  - B. Criar também Message.structureRef. Perde: dois caminhos para o mesmo dado.
- **Escolhida (recomendação):** A.
- **Por quê:** O atributo do elemento é itemRef (03:03-072).
- **Fonte:** Table 2.4 (01:01-458); 8.3.11 Message, L5168-5265.

#### D08. Onde moram Message, Signal, Error, Escalation, ItemDefinition, Interface e correlação

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. No documento do processo (membro declarations), versionado, com hash e imutável na versão. Ganha: a versão publicada é autossuficiente e o modelo de raias já existe. Perde: a mesma definição se repete entre processos, casada por nome ou código.
  - B. Catálogo do workspace (agregado novo no process), com cópia na publicação. Ganha: uma fonte e uma tela de administração. Perde: agregado, permissões, rotas e regra de cópia novos.
  - C. Sinais e mensagens no workspace, o resto no processo. Ganha: reuso onde há comunicação. Perde: dois modelos.
- **Escolhida (recomendação):** A.
- **Por quê:** ADR 0039 define a versão como o grafo exato; o Definitions do BPMN é o contêiner do arquivo do diagrama, que aqui é o documento do processo.
- **Fonte:** PG/Graph.java; FE/properties/lanes-editor.tsx; ADR 0039; L12149-12163.

#### D09. Como casar lançamento e captura entre processos diferentes

- **Opções:**
  - A. Message e Signal pelo name; Error pelo errorCode e Escalation pelo escalationCode; captura sem referência ou sem código pega qualquer um. Ganha: regra escrita na especificação para códigos e igual ao eventName de hoje. Perde: nomes iguais por engano se cruzam.
  - B. Identificador global gerado. Ganha: sem colisão. Perde: dois processos precisam copiar o id um do outro.
- **Escolhida (recomendação):** A.
- **Por quê:** Os documentos são independentes e só o nome ou o código é comum.
- **Fonte:** 8.3.3 L4795-4835 e 8.3.4 L4838-4877; Activation.java:242.

#### D10. Linguagem de tipos do ItemDefinition.structureRef

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Recorte de JSON Schema 2020-12, com typeLanguage gravado; XSD decidido na parte 14. Ganha: reaproveita validador, formulário e contratos. Perde: a subclasse Common Executable exige XSD até a parte 14 fechar.
  - B. XSD já nesta parte. Ganha: atende a subclasse. Perde: antecipa a parte 14 sem os requisitos dela.
  - C. Os dois. Perde: dois validadores desde o início.
- **Escolhida (recomendação):** A.
- **Por quê:** O ADR 0035 é o formato de dados tipados do repositório.
- **Fonte:** ADR 0035; 8.3.10 L5101-5163; 01:01-286 e 01:01-475 (lista de dados).

#### D11. Linguagem de messagePath e dataPath

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. CEL, com o atributo language em cada FormalExpression. Ganha: uma linguagem só, já avaliada no interpretador. Perde: XPath da subclasse Common Executable fica para a parte 14.
  - B. CEL e XPath já. Perde: dois motores de expressão.
- **Escolhida (recomendação):** A.
- **Por quê:** ADR 0019; FormalExpression.language sobrescreve a linguagem das definições (03:03-013).
- **Fonte:** ADR 0019; packages/process-cel.

#### D12. 01:01-287: a linguagem de definição de interface deve ser WSDL

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Importar WSDL 1.1 e chamar SOAP (conector novo). Ganha: atende o requisito de ponta a ponta. Perde: parser e conector novos e dependência a escolher.
  - B. Só JSON Schema do catálogo, com o requisito não atendido. Ganha: nada novo. Perde: poda um requisito, o que a definição do mantenedor não permite.
  - C. WSDL só como fonte de nomes, chamada pelo conector HTTP. Perde: atendimento pela metade.
- **Escolhida (recomendação):** A.
- **Por quê:** O mantenedor definiu que nada fica conceitual nem podado.
- **Fonte:** L1455-1459; plano da entrega, "O que o mantenedor definiu".

#### D13. Atividades do catálogo como Operations

- **Opções:**
  - A. Cada atividade é uma Operation de uma Interface embutida: entrada é a inMessage, saída a outMessage, códigos de falha os errorRefs, e a conexão é o EndPoint. Ganha: nada se duplica. Perde: as linhas parciais dependem dessa equivalência.
  - B. Interface só a declarada por quem modela. Perde: o catálogo fica fora do BPMN e as 51 parciais de serviço viram ausentes.
- **Escolhida (recomendação):** A.
- **Por quê:** ADR 0044 já dá a cada atividade entrada, saída, tipo de conexão e versão imutável.
- **Fonte:** PG/ActivityType.java:20-22; CT/activities/http.request.v1.json.

#### D14. Que falhas viram Error BPMN e o que fica como falha técnica

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Falha definitiva (failed, depois das retentativas) vira Error com o código do conector e pode ser capturada; efeito incerto continua incidente, com a resolução nova "registrar como falha", que lança o Error; transitória segue repetindo; sem captura, incidente como hoje. Ganha: atende o fault interruptivo sem adivinhar efeito. Perde: o incerto pede uma pessoa.
  - B. Só as falhas que o autor mapear. Perde: o texto diz que o fault é erro interruptivo, sem mapeamento.
  - C. Tudo, inclusive o incerto, automaticamente. Perde: o fluxo seguiria como se o efeito não tivesse ocorrido.
- **Escolhida (recomendação):** A.
- **Por quê:** O texto trata como erro o fault devolvido e a operação que falhou; o resultado incerto ainda não é nenhum dos dois.
- **Fonte:** L20016-20022; 8.3.3 L4798; AW/internal/core/errors.go:10-18; run/core Incident.java:27-37.

#### D15. Error e Escalation sem captura

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Error abre incidente unhandled-error (resoluções confirmar, que encerra o caminho, e cancelar a execução); Escalation é registrada na linha do tempo e o caminho segue. Ganha: nada some em silêncio. Perde: o texto só diz "unresolved".
  - B. Error encerra a execução como falha. Perde: derruba caminhos paralelos sem pessoa decidir.
  - C. Ignorar os dois. Perde: erro crítico invisível.
- **Escolhida (recomendação):** A.
- **Por quê:** Erro é crítico e suspende no local; escalação não é crítica e continua.
- **Fonte:** L10906-10910.

#### D16. Precedência entre subprocesso de evento e evento de borda

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Do escopo mais interno para o externo: primeiro o subprocesso de evento do escopo, depois a borda desse escopo; no mesmo nível, o código específico antes do genérico. Ganha: segue o "innermost". Perde: a ordem entre os dois do mesmo escopo é leitura do texto.
  - B. Borda primeiro. Perde: o tratamento interno nunca roda quando há borda.
- **Escolhida (recomendação):** A.
- **Por quê:** O subprocesso de evento está dentro do escopo; a borda, fora.
- **Fonte:** L10904-10906.

#### D17. Alcance do sinal e sinal sem ninguém à escuta

- **Opções:**
  - A. Todas as capturas inscritas no workspace naquele momento, inclusive a instância que lançou; sem inscritos, descarta e registra. Ganha: é a difusão descrita. Perde: quem se inscreve depois não recebe.
  - B. Guardar o sinal para inscritos futuros. Perde: o texto compara a um sinalizador, sem retenção.
- **Escolhida (recomendação):** A.
- **Por quê:** Sinal é difusão sem alvo; o isolamento por workspace vem do ADR 0033.
- **Fonte:** L10898-10900 e L11741-11745; ADR 0033.

#### D18. Mensagem que chega antes de a espera existir

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Guardar pelo prazo declarado na Message e entregar quando a inscrição aparecer. Ganha: cobre a resposta que chega entre o envio e o recebimento. Perde: extensão que o texto não descreve e um prazo a escolher.
  - B. Recusar, como hoje (activation_not_waiting). Ganha: simples. Perde: com barramento assíncrono, a resposta rápida se perde.
- **Escolhida (recomendação):** A.
- **Por quê:** O texto não fala em retenção nem em descarte, e a entrega por outbox não garante a ordem entre enviar e passar a esperar.
- **Fonte:** Busca por buffer, queued e discarded no texto sem ocorrência sobre mensagens; ADR 0032.

#### D19. O sinal de hoje, endereçado a uma ativação

- **Opções:**
  - A. Manter a rota como resolução direta de mensagem para versões publicadas e para esperas sem messageRef; definições novas usam correlação ou difusão. Ganha: versões publicadas iguais. Perde: dois caminhos convivem.
  - B. Remover a rota. Perde: quebra o ADR 0043 e o ADR 0048.
- **Escolhida (recomendação):** A.
- **Por quê:** Endereçar a uma ativação é resolução direta, sem messageRef nem correlação.
- **Fonte:** ADR 0043, decisão dos sinais; DeliverExternalSignal.java:68.

#### D20. A Message de uma SendTask precisa de chave para chegar a uma ReceiveTask?

- **Opções:**
  - A. Casa por name e pelas CorrelationKeys; sem chave, entrega só se houver exatamente uma espera, e recusa como ambígua se houver várias. Ganha: caso simples sem configuração e nunca entrega à instância errada. Perde: recusa em carga.
  - B. Exigir chave em toda captura. Perde: processo simples não publica.
  - C. Entregar a todas. Perde: correlação por chave permite no máximo uma instância.
- **Escolhida (recomendação):** A.
- **Por quê:** Na correlação por chave a mensagem casa com no máximo uma instância.
- **Fonte:** L20024-20030; DeliverExternalSignal.java:73.

#### D21. operationRef e messageRef na mesma SendTask ou ReceiveTask

- **Opções:**
  - A. Coexistem só se o inMessageRef (envio) ou o outMessageRef ou inMessageRef (recebimento) da operação for o messageRef; sem operationRef, a mensagem é publicada pela plataforma; com operationRef, a operação é chamada com a mensagem. Ganha: sem contradição possível. Perde: regra de validação que o texto não enuncia.
  - B. operationRef vence em silêncio. Perde: o messageRef vira enfeite.
- **Escolhida (recomendação):** A.
- **Por quê:** A SendTask admite no máximo um DataInput, com ItemDefinition equivalente ao da Message.
- **Fonte:** L7853-7908 e L7910-7969; L5698.

#### D22. SendTask e evento intermediário de lançamento de mensagem; ReceiveTask e evento de captura

- **Opções:**
  - A. Mesmo envio e mesma correlação; a diferença é que a tarefa é Activity (borda, laço, entradas e saídas). Ganha: um só caminho de execução.
  - B. Semânticas separadas. Perde: nada no texto as separa no envio.
- **Escolhida (recomendação):** A.
- **Por quê:** O texto manda o evento intermediário correlacionar como a Receive Task.
- **Fonte:** L20024-20030 e L20501.

#### D23. A mensagem de borda interrompe a atividade em qualquer estado?

- **Opções:**
  - A. Sim, inclusive atividade automática em andamento: o worker pede o cancelamento e registra que o efeito pode ter ocorrido. Ganha: segue o texto. Perde: efeito externo pode ter saído.
  - B. Esperar a atividade terminar. Perde: deixa de ser interrupção.
- **Escolhida (recomendação):** A.
- **Por quê:** O texto cancela a Activity sem distinguir estado.
- **Fonte:** L20504-20511.

#### D24. Erro lançado em processo chamado ou em subprocesso sem borda

- **Opções:**
  - A. Sobe nível a nível, inclusive para a atividade de chamada da execução pai, que recebe o código no fim da filha; só o topo sem captura abre incidente. Ganha: é a propagação descrita. Perde: ChildFinished passa a levar o código.
  - B. A filha abre o próprio incidente. Perde: a borda da CallActivity nunca captura.
- **Escolhida (recomendação):** A.
- **Por quê:** O gatilho vai ao escopo envolvente mais interno capaz de capturá-lo.
- **Fonte:** L10904-10906; PG/RunEvent.java (ChildFinished).

#### D25. supportedInterfaceRefs tem efeito na execução?

- **Opções:**
  - A. Não: gravado, conferido na validação e exibido. Ganha: não inventa comportamento. Perde: nada executável.
  - B. Restringir as mensagens aceitas pelo processo às das interfaces. Perde: o texto não pede.
- **Escolhida (recomendação):** A.
- **Por quê:** O texto só diz que as interfaces definem o comportamento externo.
- **Fonte:** 04:04-122 e 08:08-072.

#### D26. Onde declarar CorrelationKey antes de existir colaboração desenhada

- **Opções:**
  - A. Nas definições do processo, como a colaboração definicional dele; a parte 16 desenha os pools e a 17 liga as chaves às conversas. Ganha: a correlação sai agora. Perde: o contêiner muda de tela depois.
  - B. Esperar as partes 16 e 17. Perde: as dependências ficam em círculo, porque a 16 depende da 1.
- **Escolhida (recomendação):** A.
- **Por quê:** CorrelationKey pertence à colaboração ou ao nó de conversa, e o processo referencia a colaboração definicional.
- **Fonte:** L5805, L6653 e L7401-7408.

#### D27. Entrega de sinal e mensagem entre instâncias

- **Opções:**
  - A. Outbox, barramento, run-inbox e run-worker, com itens de inscrição na tabela do run (WS#<w>#SUB#<tipo>#<nome>). Ganha: segue os ADRs 0024, 0032 e 0040 e não pede índice novo. Perde: latência do barramento.
  - B. Um workflow sinaliza o outro direto. Perde: não há como achar os inscritos.
  - C. Atributos de busca do Temporal. Perde: consulta eventual dentro da regra de entrega.
- **Escolhida (recomendação):** A.
- **Por quê:** Só o run-worker comanda workflows, e a troca entre instâncias é por mensagem.
- **Fonte:** ADR 0040; ADR 0032; RP/RunTable.java:63-80; TF linhas 246-262.

#### D28. Envio de mensagem para fora da plataforma e entrada de fora

- **Opções:**
  - A. Evento de webhook message.sent para participantes externos, mais as atividades de conector; entrada pelos tipos PUBLISH_MESSAGE e PUBLISH_SIGNAL da integração. Ganha: reaproveita assinatura, entrega e credencial. Perde: dois tipos de entrada novos.
  - B. Só conectores. Perde: não há como publicar mensagem de um processo para um assinante.
- **Escolhida (recomendação):** A.
- **Por quê:** ADR 0048 já é o dono da entrada e da saída de eventos.
- **Fonte:** IC/domain/model/InboundKind.java:9; IC/domain/model/WebhookEvent.java.

#### D29. Número de semântica

- **Opções:**
  - A. 4 a partir da F1; as demais só sobem o número quando mudarem o que já é publicável; cada fatia tem o próprio marcador getVersion. Ganha: versões publicadas não mudam. Perde: a semântica 4 cresce ao longo das fatias.
  - B. Um número por fatia. Ganha: fronteira exata. Perde: até nove números para construções que versões antigas não conseguem conter.
  - C. Publicar 4 só na última fatia. Perde: nenhuma fatia fica provada de ponta a ponta.
- **Escolhida (recomendação):** A.
- **Por quê:** O que as fatias F2 a F9 acrescentam são campos e tipos que uma versão antiga não tem.
- **Fonte:** ADR 0043; plano da entrega, linha 137; PG/Semantics.java:27.

#### D30. Forma no catálogo de nós

- **Opções:**
  - A. Manter os tipos atuais, acrescentar throw-event e receive-task e dar eventDefinitions a wait-event, exception e end. Ganha: versões e rascunhos continuam legíveis. Perde: os nomes internos não são os do BPMN.
  - B. Trocar pelos nomes do BPMN. Perde: migração de documentos e de execuções.
- **Escolhida (recomendação):** A.
- **Por quê:** O painel já apresenta os tipos na notação BPMN, e o catálogo é versionado.
- **Fonte:** PG/NodeKind.java; PG/NodeTypes.java:17 (VERSION = 5).

#### D31. Tela das definições

- **Opções:**
  - A. Diálogo Definições no editor, aberto pela coluna da esquerda, com abas; editar pede processes:update e ver pede processes:read. Ganha: fica junto de quem usa. Perde: não há visão entre processos.
  - B. Rota própria no menu. Só faz sentido com o catálogo do workspace (D08 B).
- **Escolhida (recomendação):** A.
- **Por quê:** As raias já são editadas nessa coluna.
- **Fonte:** FE/process-editor.tsx:101; FE/process-permissions.ts:3-5.

#### D32. Eventos de borda de mensagem, sinal e escalação

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. A parte 1 entrega a posição de borda desses gatilhos, e a parte 2 completa a semântica de borda. Ganha: os requisitos 10:10-221 e 10:10-325 fecham aqui. Perde: parte do trabalho da parte 2 vem antes.
  - B. Adiar a borda para a parte 2. Perde: requisitos desta parte ficam abertos até ela.
- **Escolhida (recomendação):** A.
- **Por quê:** A parte 2 depende da 1.
- **Fonte:** Tabela de partes do plano da entrega.

#### D33. Requisitos que só fecham com outra parte (10:10-006, 10:10-007, 11:11-153, 02:02-094 a 096, 04:04-012 e 102)

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Mantê-los na parte 1, construir o mecanismo aqui e marcar atendido quando a parte dependente entregar (13 para compensação e cancelamento, 17 para conversas, 11 para o subprocesso de evento, 16 para o desenho dos pools). Ganha: a lista confirmada não muda. Perde: a issue #156 não fecha sozinha.
  - B. Movê-los para as partes dependentes. Ganha: cada parte fecha inteira. Perde: muda as listas e as contagens confirmadas.
- **Escolhida (recomendação):** A.
- **Por quê:** Mover requisito é mudança de escopo, que é decisão do mantenedor.
- **Fonte:** Plano da entrega, tabela de partes.

#### D34. Estimativa

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Registrar a estimativa por fatia (soma 128) e revisar os 34 pontos da parte. Ganha: tamanho honesto. Perde: muda o total de 446.
  - B. Comprimir as fatias para somar 34. Perde: número sem base.
- **Escolhida (recomendação):** A.
- **Por quê:** São 199 requisitos, nenhum atendido, em sete camadas.
- **Fonte:** Plano da entrega, tabela de partes, linha da parte 1.

#### D35. Quando sai a mensagem, o sinal, o erro ou a escalação de um evento de fim

- **Opções:**
  - A. Quando o caminho chega ao Fim, mesmo com outros caminhos ativos. Ganha: o resultado não espera o resto da instância. Perde: um erro de fim interrompe os outros caminhos do escopo que o capturar.
  - B. Só quando a instância termina. Perde: a resposta atrasa sem o texto pedir.
- **Escolhida (recomendação):** A.
- **Por quê:** O lançamento é o efeito da ativação do evento.
- **Fonte:** 10.4.1, regras de execução do evento de lançamento, L10937-10943; 13.4.6 L20654-20682.

#### D36. O que dispara a borda de erro de um subprocesso

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Só um erro lançado dentro dele (evento de fim de erro ou falha de atividade, D14); a exceção registrada por pessoa continua nas versões publicadas e no tipo de borda que já existe. Ganha: segue a propagação. Perde: duas origens convivem na mesma borda.
  - B. Também uma ação externa sobre o subprocesso. Perde: erro é propagado, e não endereçado.
- **Escolhida (recomendação):** A.
- **Por quê:** O erro vai do lugar do lançamento ao escopo envolvente.
- **Fonte:** L10904-10906; PG/RunActions.java:210-219.

## Não testado e não conferido

- Nenhum teste, build, lint ou execução no Floci rodou: o passo é só leitura.
- Os 199 estados foram confirmados por conferência das 461 citações, busca de termos e leitura dos caminhos de execução, e não por uma releitura independente de todo o código para cada requisito.
- Table 10.93 não é extraível como texto; especificação 2.0.2 não obtida.
- Bibliotecas de WSDL não pesquisadas.
- Migração de execuções entre semânticas e TTL no Floci não conferidos.
- A estrutura da suíte de conformidade (#153) ainda não existe; os casos foram mapeados pela lista `requirements.tsv`.
- As estimativas são julgamento, sem histórico de velocidade por fatia.

## Bloqueios

- Sem bloqueio para este passo. A F1 depende das respostas a D08, D10, D14, D15 e D16.

## Arquivos alterados

- Nenhum arquivo versionado.
- Criados fora do git: `tmp/bpmn-13/partes/01-mensagens-sinais-erros.md` e `scratchpad/retorno-156.md`.
