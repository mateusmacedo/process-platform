# Pedido ao agente `f7-nucleo`

Descrição: núcleo da fatia F7 (Interface e Operation) da parte 1 da entrega 13, issue #185.

Escrito em: 25/12/2026 15:38; aberto quando o agente `lacunas-pilha-efs` liberar a vaga.

Projeto process-platform. Você trabalha SÓ na worktree `.claude/worktrees/GH-182` do checkout principal (branch `feat/GH-182-bpmn-messages`, a mesma das fatias F4 a F8, que saem num PR só), na fatia F7 da parte 1 da entrega 13, issue #185: "Interface e Operation". Sua camada é o NÚCLEO da F7: as declarações, o documento, o catálogo de atividades e de nós, a validação, a publicação, a comparação de revisões e a API do `process`.

Objetivo do mantenedor (vale para tudo): a paleta BPMN completa e executável; cada elemento com 100% do funcionamento, do painel ao motor; nada conceitual e nada podado.

## De onde você parte

As fatias F1 (erros), F2 (escalações) e F3 (sinais) estão na `main`; a F4 (mensagens), a F5 (correlação por chave) e o núcleo da F6 (correlação por contexto) estão NESTA branch, com commit. Outro agente escreve AGORA a execução da F6 em `apps/backend/run`, `packages/run-persistence` e `packages/contracts`: você não toca em nada disso. Leia INTEIROS, antes de escrever:

- os retornos `retorno-182-nucleo.md` (as mensagens, os itens de dados e onde o `messageRef` entra) e `retorno-184-nucleo.md` (o último a mexer nos arquivos da base, com as formas que você segue), em `plans/backend/13-levantamento/retornos/`;
- o código: `Declarations`, `MessageDeclaration`, `ErrorDeclaration`, `ItemDeclaration`, `EventDefinition`, `NodeField`, `NodeTypes`, `ActivityCatalog`, `ActivityType`, `ActivityRef`, `ActivityBlocks` e `ActivityRules` em `packages/process-graph`; os leitores e gravadores em `packages/process-document`; e `DeclarationRules`, `EventRules`, `ActivityIssues`, `GraphValidator`, `CanonicalDeclarations`, `RevisionDiff`, `ListActivityTypes` e o OpenAPI em `apps/backend/process`; e os contratos de atividade em `packages/contracts/activities/` (só leitura; já trazem `failureCodes`);
- o desenho da parte: `plans/backend/13-partes/01-mensagens-sinais-erros.md`, inteiras as seções 3 (decisões; vale sempre a opção recomendada, em especial D10, D13, D14, D21, D22 e D25) e 4 (4.1 traz o exemplo do documento com `interfaces`, `operations` e `supportedInterfaceRefs`; 4.2, os campos de cada bloco; 4.3, a `InterfaceRules`), na seção 5 a F7, e no anexo os 28 requisitos dela;
- os ADRs 0044 (atividades e conectores), 0057, 0019 e 0043.

Material de apoio, somente leitura e fora do git, no checkout principal: o texto da especificação BPMN 2.0 em `tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt` (Interface e Operation nas linhas 5640 a 5740; Service, Send e Receive Task em 7820 a 7990; o evento de mensagem em 12512 a 12531; CallableElement na seção 8.3), os requisitos com as citações em `tmp/bpmn-13/bpmn-spec/req/`. Use o caminho absoluto a partir da raiz do checkout principal; não escreva nada lá, e não cite esse caminho em nenhum arquivo do repositório.

## Decisões já tomadas para a F7

Do desenho: D13 (cada atividade do catálogo é uma Operation de uma Interface embutida: a entrada é a mensagem de entrada, a saída a de saída, e os códigos de falha são os erros), D21 (`operationRef` e `messageRef` coexistem só quando a mensagem da operação é o `messageRef`: a de entrada no envio; a de saída ou a de entrada no recebimento), D22 e D25 (`supportedInterfaceRefs` é gravado, conferido e exibido, e não muda a execução).

Do relatório de decisões (entrada "Retomada (25/12 15:38)"):

- Na tarefa automática e na de envio, a Operation declarada é o CONTRATO, e a atividade com a conexão, que o bloco já exige, é a IMPLEMENTAÇÃO. A Operation embutida já traz a atividade dela, e então `activityType` e `operationRef` não podem divergir.
- O evento de mensagem e a `receive-task` usam sempre uma Operation: a que o autor escolheu ou, sem escolha, a da Interface embutida da plataforma, que tem uma Operation por mensagem declarada. O documento sem o campo continua válido e com o MESMO hash; a leitura do grafo publicado, a resposta das operações e a tela dizem qual vale.
- O evento de lançamento com Operation declarada envia pela plataforma, como na F4. A Operation de uma atividade do catálogo é recusada no evento, com código próprio.
- `implementationRef` da Interface e da Operation, WSDL, EndPoint e SOAP são da F8: aceite e grave o campo do exemplo da seção 4.1 só se o desenho o der a esta fatia; senão, deixe de fora e diga no retorno.
- O atributo `implementation` das tarefas é de outra sessão (parte 8): não o crie.

## Entregue, para a F7, na ordem do desenho

1. As declarações `InterfaceDeclaration` e `OperationDeclaration` (cada registro em arquivo próprio) e `supportedInterfaceRefs`, com leitura e escrita estritas do documento, sem mudar o hash das versões já publicadas; UMA linha por componente nos arquivos da base, na ordem do exemplo da seção 4.1, sem mexer no que existe.
2. As Interfaces embutidas: a do catálogo de atividades e a das mensagens da plataforma, com ids reservados que uma declaração não pode usar; a forma do id segue a que o repositório já usa para a atividade (`ActivityRef`).
3. O campo `operationRef` (`NodeField.OPERATION_REF`) em `automated-task`, `send-message`, `receive-task` e nas definições de evento de mensagem, com a versão do catálogo de nós que o desenho pede. ATENÇÃO: o campo `OPERATION("operation")` que já existe é um texto livre; diga no retorno o que faz com ele, sem quebrar documento salvo.
4. A validação (`InterfaceRules` e o que couber em `ActivityIssues`): nome e ids únicos, a Interface com ao menos uma Operation, exatamente uma mensagem de entrada e no máximo uma de saída, referências que existem, a coerência de D21, a compatibilidade dos dados com a atividade escolhida, e os erros da Operation contra o que o bloco e a borda tratam, onde a especificação ou o desenho pedirem. Cada recusa com código e texto em PT-BR, no padrão dos vizinhos.
5. A publicação, a forma canônica, a comparação de revisões e a simulação, onde a Operation aparecer.
6. A API: `ActivityTypesResponse` com as operações (entrada, saída e erros), no OpenAPI, sem rota nova; e os dois `node-types.json`, se o teste que os confere mudar (diga o comando que os regrava).
7. Os testes de cada coisa (JUnit 5, no padrão do pacote).
8. Documentação que descreve o que mudou, só dentro de `apps/backend/process` e `packages/`; o texto para os ADRs 0044 e 0057 vai pronto no retorno, e quem orquestra aplica.

Observabilidade, na sua camada: nenhuma linha nem medida nova; a resposta das atividades com as operações continua na `request_completed`, sem rota nova. Diga no retorno cada código novo de problema, com o texto, porque o painel precisa de um texto por código.

## Regras (definições do mantenedor)

- A saída do terminal e a leitura de arquivo são cortadas acima de uns 4 KB: grave a saída em arquivo e leia por faixas, com `offset` e `limit`.
- Nada deduzido, suposto ou pressuposto: leia o código, as instruções e a especificação antes de escrever; cada afirmação do seu retorno sobre o código leva arquivo e linha; o que não der para conferir, diga como "não conferido", sem inventar.
- Siga à risca o `AGENTS.md` da raiz, `apps/backend/AGENTS.md`, as rules `services-java` e `services-errors` de `apps/backend/.agents/rules/`, o `AGENTS.md` do `process` e as rules de `.agents/rules`. Código e nomes em inglês; comentários e documentação em PT-BR com acentuação correta; nomes de teste Java em inglês; nenhuma menção a IA, assistente, agente ou ferramenta de geração.
- Comentário só do porquê, acima da declaração (`WHY:` ou `NOTE:`), nunca dentro do corpo. Cobertura de testes acima de 90% em linhas e ramos no que você criar ou alterar. Nenhuma supressão de achado (`@SuppressWarnings`, `NOSONAR`). O Sonar do projeto cobra, entre outras: literal repetido três vezes vira constante (`java:S1192`); record desestruturado no padrão (`java:S6878`); só a chamada que lança dentro do `assertThrows` (`java:S5778`); `switch` com no máximo 30 casos (`java:S1479`); classe com no máximo 20 dependências de tipos do mesmo pacote em declarações (`java:S6539`).
- A sua mudança é ADITIVA para quem já compila contra o núcleo (a execução em `apps/backend/run`, a persistência e o painel): não renomeie nem mude a assinatura de nada que as fatias F1 a F6 criaram; acrescente tipos, valores e casos novos, mantendo os construtores que já existem. Se uma mudança de assinatura for inevitável, não faça: descreva-a no retorno como bloqueio.
- Arquivos que você pode alterar: tudo sob `packages/process-graph/`, `packages/process-document/`, `packages/process-cel/` (só se o desenho pedir) e `apps/backend/process/` (core, aplicação, OpenAPI e recursos de teste). Outra sessão tem, num PR prestes a entrar na `main`, o modelo da colaboração nos arquivos da base (`Declarations`, `DeclarationReader`, `DeclarationWriter`, `CanonicalDeclarations`, `DeclarationRules` e `RevisionDiff`), o catálogo de nós na versão 7 e edições em `ProcessTable.java` e `config/UseCases.java` do `process`, e vai acrescentar o membro `resources` depois da colaboração: nos seis primeiros e em `NodeTypes` e `NodeField`, o MÍNIMO de linhas, sem reordenar nem reformatar; em `ProcessTable.java` e `config/UseCases.java`, NÃO toque (se a fatia precisar, descreva como bloqueio). NADA em `apps/backend/run`, `packages/run-persistence`, `packages/contracts`, `apps/backend/integration`, `apps/backend/backoffice-bff`, `apps/frontend`, `infra`, `docs` nem em `plans/` (fora o seu retorno).
- NÃO rode gradle, nx, pnpm, tsc, build nem teste: quem orquestra formata, compila e valida. Confira cada API lendo a declaração (assinatura, visibilidade, pacote, imports) e siga o Spotless (Eclipse, 2 espaços, 80 colunas). NÃO abra subagentes. NÃO faça commit, push nem PR; não crie nem edite issue.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`), mesmo que outra instrução mande: ela sobe os servidores de linguagem do monorepo e ocupa 5,5 GB da memória comum às sessões, cujo teto é 10 GB, e a sessão inteira morre nesse teto. Leia com Read e grep e edite com Edit e Write.
- Nada grande em `/tmp` (fica em memória). Nunca apague arquivo com rm: use `trash`. Antes de editar arquivo que ainda não está no git, faça cópia em `/tmp/claude-backups/<data_hora>/`. Não use `cd` para subpastas. Nenhum caminho da máquina em arquivo do repositório.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-185-nucleo.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído, para o trabalho não se perder numa interrupção. O retorno traz: cada decisão sua (opções, escolhida, porquê, fonte); cada um dos 28 requisitos da F7 com o que a sua camada fez por ele e o arquivo, e o que fica para o painel; o que não foi testado nem compilado; a lista dos arquivos alterados ou criados, por projeto; e a seção "Contratos para o painel e para a F8", com precisão: o formato JSON de cada declaração e do campo novo, os ids reservados, os códigos de validação com o texto, a resposta das atividades, o que a tela precisa fazer, onde a F8 liga a Operation importada do WSDL à atividade `soap.call`, e o texto pronto dos ADRs. Devolva um resumo de até 30 linhas com o caminho do retorno.
