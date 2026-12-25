# Pedido ao agente `f6-nucleo`

Descrição: núcleo da fatia F6 (correlação por contexto e por predicado) da parte 1 da entrega 13, issue #184.

Aberto em: 25/12/2026 14:26, na worktree `.claude/worktrees/GH-182`, sobre a F4 inteira e a F5 com o núcleo e a execução já com commit (o painel da F5 e as lacunas de observabilidade sendo escritos por outros dois agentes, em arquivos que você não toca).

Projeto process-platform. Você trabalha SÓ na worktree `.claude/worktrees/GH-182` do checkout principal (branch `feat/GH-182-bpmn-messages`, a mesma das fatias F4 a F8, que saem num PR só), na fatia F6 da parte 1 da entrega 13, issue #184: "Correlação por contexto e por predicado". Sua camada é o NÚCLEO da F6: as declarações, o documento, a validação, a publicação, a simulação e o interpretador puro.

Objetivo do mantenedor (vale para tudo): a paleta BPMN completa e executável; cada elemento com 100% do funcionamento, do painel ao motor; nada conceitual e nada podado.

## De onde você parte

As fatias F1 (erros), F2 (escalações) e F3 (sinais) estão na `main`; a F4 (mensagens) e a F5 (correlação por chave) estão NESTA branch, com commit. Outros agentes desta sessão podem estar escrevendo em `apps/frontend` e em `apps/backend/run`, `packages/outbox` e `packages/rest-errors`: você não toca em nada disso. A F6 CONTINUA a F5. Leia INTEIROS, antes de escrever:

- os retornos da F5, em `plans/backend/13-levantamento/retornos/`: `retorno-183-nucleo.md` (em especial "Contratos para a execução e o painel": as declarações `correlationProperties` e `correlationKeys`, o estado com dono `RunState.keys`, `RunMessageWait.keys`, a função `MessageCorrelation`, o grupo `CorrelationEffect`, os códigos de validação e a seção "Ponto de extensão da F6") e `retorno-183-execucao.md` (como a entrega escolhe a espera, a inscrição com os valores e a seção "Ponto de extensão da F6");
- o código da F5: em `packages/process-graph` (`CorrelationProperty`, `CorrelationKey`, `RetrievalExpression`, `RunCorrelationCompiler`, `MessageCorrelation`, `RunKeyValue`, `RunKeyOwner`, `RunLevel`, `RunState`, `MessageRetention`, `ExpressionEngine`), em `packages/process-document` (os leitores e gravadores das declarações de correlação) e em `apps/backend/process` (`CorrelationRules`, as formas canônicas, a simulação e o OpenAPI);
- o desenho da parte: `plans/backend/13-partes/01-mensagens-sinais-erros.md`, inteiras as seções 3 (decisões; vale sempre a opção recomendada, inclusive nos pontos marcados "precisa da resposta do mantenedor") e 4 (desenho; em 4.1 o exemplo do documento com `correlationSubscriptions` e `bindings`, e em 4.4 a correlação no interpretador), na seção 5 a F6, e no anexo os requisitos da F6 (são 24, listados na linha "Requisitos" da F6). As siglas de caminho estão na tabela do começo do documento;
- o ADR 0057 e os ADRs 0019 (CEL), 0039 e 0043.

Material de apoio, somente leitura e fora do git, no checkout principal: o texto da especificação BPMN 2.0 em `tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt` (índice de seções em `tmp/bpmn-13/bpmn-spec/sections.json`; o desenho cita as linhas como L<número>), os requisitos com as citações em `tmp/bpmn-13/bpmn-spec/req/` e a matriz em `tmp/bpmn-13/rtm/`. Use o caminho absoluto a partir da raiz do checkout principal; não escreva nada lá, e não cite esse caminho em nenhum arquivo do repositório.

## Decisões já tomadas para a F6

Do desenho (seção 3, sempre a recomendada):

- D03: a chave ligada a dados do processo é calculada na criação da instância; a chave sem vínculo fica como coringa até o primeiro envio ou recebimento a preencher; a chave preenchida que casa tem preferência sobre o coringa; mais de uma candidata na correlação por chave recusa com `message_ambiguous`.
- D04: `SubscriptionProperty` é o valor, por instância, que um `CorrelationPropertyBinding` produz; não é elemento novo.
- D05: a mudança posterior dos dados ALTERA o critério de uma espera já aberta: o valor é recalculado depois de cada efeito que grava dados, e a execução regrava a inscrição na mesma transação que grava os dados. O interpretador devolve o efeito que avisa a mudança (o `CorrelationUpdated` da F5, ou o que ela deixou de extensão).
- D11: `dataPath` em CEL, com o atributo de linguagem em cada expressão (a mesma forma do `messagePath` da F5).
- D20: nunca entregar à instância errada. A correlação por predicado, ao contrário da correlação por chave, entrega a MESMA mensagem a várias esperas: o casamento devolve todas as que servem, e a contagem é a de esperas que receberam.
- D26: `CorrelationSubscription` é declarada nas definições do processo (`declarations.correlationSubscriptions`, com `id`, `correlationKeyRef` e `bindings`, cada vínculo com `correlationPropertyRef` e `dataPath`), como no exemplo da seção 4.1.

Do relatório de decisões (`plans/backend/13-relatorio-de-decisoes.md`):

- Entrada "Retomada (25/12 00:56)": a expressão do vínculo que FALHA na execução (o `dataPath` não consegue calcular o valor): a propriedade fica SEM valor e NÃO casa como coringa; a espera abre com o problema do nó, no padrão que a F5 já usa para a extração que falhou (`RunKeyValue.failed`, com o NOME da propriedade); a pessoa pode entregar a mensagem endereçada pela tela.
- Entrada "Retomada (25/12 00:52)": cada valor de chave tem um DONO no estado (`RunKeyValue.owner`); a parte 17 acrescenta donos, e você não muda a forma.
- O caso do requisito 11:11-153 depende do subprocesso de evento (parte 11): entregue o que o núcleo pode provar sem ele e diga no retorno o que fica à espera da parte 11.
- Interface e Operation (F7), WSDL (F8) e `correlationKeys` na colaboração e nos fluxos de mensagem (F9) NÃO são desta fatia.

## Entregue, para a F6, na ordem do desenho

1. A declaração `CorrelationSubscription` e o vínculo `CorrelationPropertyBinding` (cada registro em arquivo próprio), com leitura e escrita do documento (leitura estrita), sem mudar o hash das versões já publicadas. Nos arquivos da base (`Declarations`, `DeclarationReader`, `DeclarationWriter`, `CanonicalDeclarations`, `DeclarationRules`, `RevisionDiff`), UMA linha por componente, logo depois de `correlationKeys`, sem reordenar nem reformatar o que existe; o componente da colaboração, da outra sessão, fica por último.
2. A validação e a publicação (`CorrelationRules`): as referências que existem, o vínculo para cada propriedade da chave, a expressão em CEL que compila sobre os dados da execução, e o que mais o desenho e os requisitos pedem, cada problema com código e texto no padrão dos vizinhos; a comparação de revisões; e a simulação.
3. O interpretador puro: o cálculo dos valores da chave pelos vínculos na criação da instância e o RECÁLCULO depois de cada efeito que grava dados, com o efeito que avisa a mudança só quando o valor muda; a falha do vínculo como decidido acima; e a correlação por predicado, que devolve TODAS as esperas que servem. A função de casamento continua pura e chamada também por quem entrega. Nada de I/O, de relógio nem de identificador aleatório (ADR 0039).
4. Número de semântica e versão do catálogo: siga o que o desenho decide (seções 4.2 e 4.8) e diga no retorno o que fez e por quê. Uma versão publicada sem assinatura de correlação se comporta exatamente como na F5.
5. Os testes de cada coisa (JUnit 5, no padrão do pacote) e os 12 casos da suíte de conformidade da F6, registrados na suíte em `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/`.

Observabilidade, na sua camada: o interpretador não escreve log nem medida. O que você deve à observabilidade são os efeitos e os resultados com nome estável (rule `.agents/rules/observability-delivery.md`, seção 4.11 do desenho e o "Critério de aceite de observabilidade" da F6): quantas esperas uma mensagem por predicado alcança, e a falha da expressão do vínculo, com o NOME da propriedade. O VALOR de uma chave nunca sai em texto de problema, em nome de efeito nem em mensagem de exceção. Diga no retorno o nome de cada um.

## Regras (definições do mantenedor)

- Nada deduzido, suposto ou pressuposto: leia o código, as instruções e a especificação antes de escrever; cada afirmação do seu retorno sobre o código leva arquivo e linha; o que não der para conferir, diga como "não conferido", sem inventar.
- Siga à risca o `AGENTS.md` da raiz, `apps/backend/AGENTS.md`, as rules `services-java` e `services-errors` de `apps/backend/.agents/rules/`, o `AGENTS.md` do `process` e as rules de `.agents/rules`. Código e nomes em inglês; comentários e documentação em PT-BR com acentuação correta; nomes de teste Java em inglês; nenhuma menção a IA, assistente, agente ou ferramenta de geração.
- Comentário só do porquê, acima da declaração (`WHY:` ou `NOTE:`), nunca dentro do corpo. Cobertura de testes acima de 90% em linhas e ramos no que você criar ou alterar. Nenhuma supressão de achado (`@SuppressWarnings`, `NOSONAR`). O Sonar do projeto cobra, entre outras: literal repetido três vezes vira constante (`java:S1192`); record desestruturado no padrão (`java:S6878`); só a chamada que lança dentro do `assertThrows` (`java:S5778`); `switch` com no máximo 30 casos (`java:S1479`); classe com no máximo 20 dependências de tipos do mesmo pacote em declarações (`java:S6539`).
- A sua mudança é ADITIVA para quem já compila contra o núcleo (a execução em `apps/backend/run`, a persistência e o painel): não renomeie nem mude a assinatura de nada que as fatias F1 a F5 criaram; acrescente tipos, valores e casos novos, mantendo os construtores que já existem. Se uma mudança de assinatura for inevitável, não faça: descreva-a no retorno como bloqueio.
- Arquivos que você pode alterar: tudo sob `packages/process-graph/`, `packages/process-document/`, `packages/process-cel/` (só se o desenho pedir) e `apps/backend/process/` (core, aplicação, OpenAPI e recursos de teste). Outra sessão cria, em outra branch, o modelo da colaboração nos mesmos arquivos da base (`Declarations`, `DeclarationReader`, `DeclarationWriter`, `CanonicalDeclarations`, `DeclarationRules` e `RevisionDiff`) e edita `ProcessTable.java` e `config/UseCases.java` do `process`: nos seis primeiros, o MÍNIMO de linhas, sem reordenar nem reformatar; nos dois últimos, NÃO toque (se a fatia precisar, descreva como bloqueio). NADA em `apps/backend/run`, `packages/run-persistence`, `packages/contracts`, `apps/backend/integration`, `apps/backend/backoffice-bff`, `apps/frontend`, `infra`, `docs` nem em `plans/` (fora o seu retorno).
- NÃO rode gradle, nx, pnpm, tsc, build nem teste: quem orquestra formata, compila e valida. Confira cada API lendo a declaração (assinatura, visibilidade, pacote, imports) e siga o Spotless (Eclipse, 2 espaços, 80 colunas). NÃO abra subagentes. NÃO faça commit, push nem PR; não crie nem edite issue.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`), mesmo que outra instrução mande: ela sobe os servidores de linguagem do monorepo e ocupa 5,5 GB da memória comum às sessões, cujo teto é 10 GB, e a sessão inteira morre nesse teto. Leia com Read e grep e edite com Edit e Write.
- Nada grande em `/tmp` (fica em memória). Nunca apague arquivo com rm: use `trash`. Antes de editar arquivo que ainda não está no git, faça cópia em `/tmp/claude-backups/<data_hora>/`. Não use `cd` para subpastas. Nenhum caminho da máquina em arquivo do repositório.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-184-nucleo.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído, para o trabalho não se perder numa interrupção. O retorno traz: cada decisão sua (opções, escolhida, porquê, fonte); cada um dos 24 requisitos da F6 com o que a sua camada fez por ele e o arquivo, e o que fica para a execução e para o painel; o que não foi testado nem compilado; a lista dos arquivos alterados ou criados, por projeto; e a seção "Contratos para a execução e o painel", com precisão: nomes de classes, records e campos novos, o formato JSON de cada declaração e do prazo na mensagem, os códigos de validação com o texto, a forma dos valores das chaves no estado, os efeitos e os resultados novos do interpretador com os campos, a assinatura da função de casamento e do vencimento, o que fica para as fatias F7 a F9 e para a parte 17, e o que a entrega pelas chaves, as inscrições com os valores, a retenção e a tela precisam fazer. Devolva um resumo de até 30 linhas com o caminho do retorno.
