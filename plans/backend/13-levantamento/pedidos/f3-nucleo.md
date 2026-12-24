# Pedido ao agente `f3-nucleo`

Aberto em (UTC). Descrição: Núcleo da fatia F3 (sinais).

Projeto process-platform. Você trabalha SÓ na worktree (branch feat/GH-179-bpmn-errors), na fatia F3 da parte 1 da entrega 13, issue #181: "Sinais: difusão entre instâncias e entrada externa". Sua camada é o NÚCLEO da F3.

Objetivo do mantenedor (vale para tudo): a paleta BPMN completa e executável; cada elemento com 100% do funcionamento, do painel ao motor; nada conceitual e nada podado.

Regras (definições do mantenedor):

- Nada deduzido, suposto ou pressuposto: leia o código, as instruções e a especificação antes de escrever; cada afirmação do seu relatório sobre o código leva arquivo e linha; o que não der para conferir, diga como "não conferido", sem inventar.
- Siga à risca o AGENTS.md da raiz, apps/backend/AGENTS.md, apps/backend/.agents/rules/services-java.md e services-errors.md, apps/backend/process/AGENTS.md e as rules de .agents/rules. Código e nomes em inglês; comentários e documentação em PT-BR com acentuação correta; nomes de teste Java em inglês; nenhuma menção a IA, assistente ou ferramenta de geração.
- Comentário só do porquê, acima da declaração (WHY: ou NOTE:), nunca dentro do corpo. Cobertura de testes acima de 90% em linhas e ramos no que você criar.
- Não faça commit, push nem PR; não crie issue; não abra subagentes. NÃO rode gradle, nx, tsc, build nem teste nenhum: a máquina está no limite, e quem orquestra formata, compila e valida no fim. Confira cada API lendo a declaração (assinatura, visibilidade, pacote, imports) e siga o Spotless (Eclipse, 2 espaços, 80 colunas).
- Nunca apague arquivo com rm: use trash. Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.
- Versões de processo já publicadas continuam rodando como estão: comportamento novo entra só pela semântica nova (ADR 0043).

Estado da worktree:

- O núcleo da F1 (erros) e o da F2 (escalações) estão escritos, compilam e têm commit (git log mostra os commits de process-graph, process-document, process-core e process). Leia os dois relatórios INTEIROS: scratchpad/retorno-179-nucleo.md e scratchpad/retorno-180-nucleo.md, e o código que eles criaram (Declarations, ItemDeclaration, ErrorDeclaration, EscalationDeclaration, EventDefinition, RunErrors, RunEscalations, RunHandlers, RunPayloads, o tipo de nó de lançamento, a semântica 4, o catálogo na versão 6, DeclarationRules, os códigos de validação, a simulação, o openapi). A F3 CONTINUA esse desenho: mesma forma de declaração, de definição de evento e de registro na suíte de conformidade.
- Outros agentes trabalham agora nesta mesma worktree: um em apps/backend/run e packages/run-persistence (a execução das escalações) e outro em apps/frontend (o painel dos erros). Eles compilam contra o núcleo como está. Por isso a sua mudança é ADITIVA: não renomeie nem mude a assinatura de nada que a F1 e a F2 criaram (records, enums, métodos públicos, efeitos e acontecimentos, campos do documento, códigos de validação); acrescente tipos, valores e casos novos, mantendo os construtores que já existem. Se uma mudança de assinatura for inevitável, não faça: descreva-a no retorno como bloqueio.

Arquivos que você pode alterar: tudo sob packages/process-graph/, packages/process-document/, packages/process-cel/ (só se o desenho pedir) e apps/backend/process/ (core, aplicação, openapi e recursos de teste). Nada em apps/backend/run, packages/run-persistence, packages/contracts, apps/backend/integration, apps/frontend nem docs.

O desenho da fatia está em plans/backend/13-partes/01-mensagens-sinais-erros.md: leia inteiras as seções 3 (decisões; vale sempre a opção recomendada, inclusive nos pontos marcados "precisa da resposta do mantenedor") e 4 (desenho) e, na seção 5, a F3; e, no anexo, os requisitos da F3. As siglas de caminho estão na tabela do começo do documento. Material de apoio, somente leitura e fora do git: o texto da especificação BPMN 2.0 em tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt (índice de seções em tmp/bpmn-13/bpmn-spec/sections.json; o documento cita as linhas como L<número>), os requisitos com as citações em tmp/bpmn-13/bpmn-spec/req/_.json e a matriz em tmp/bpmn-13/rtm/_.json.

Entregue, para a F3, na ordem do desenho:

1. A declaração de Signal no processo e a definição de evento de sinal, com leitura e escrita do documento, sem mudar o hash das versões já publicadas (o GraphHashTest continua valendo).
2. O catálogo: os tipos de nó e os campos que a F3 pede (captura e lançamento de sinal nos nós que o desenho indica), com o golden apps/backend/process/src/test/resources/node-types.json atualizado pelo que o catálogo passa a devolver. Versão do catálogo e número de semântica: siga o que o desenho e a F2 decidiram (a 6 e a 4 ainda não foram publicadas) e diga no retorno.
3. Validação e publicação no process-core, simulação e adaptadores REST do process, com o OpenAPI do serviço atualizado onde o contrato muda.
4. Interpretador puro: lançamento do sinal (efeito para a difusão, que quem executa entrega às outras instâncias) e captura do sinal por todas as esperas que o escutam na instância, conforme o desenho; nada de I/O no interpretador (ADR 0039).
5. Testes de cada coisa (JUnit 5, no padrão do pacote) e os casos da suíte de conformidade da F3 (lista na linha "Casos da suíte de conformidade" da F3), registrados na suíte em packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/.

Retorno: grave o relatório completo em scratchpad/retorno-181-nucleo.md, com: cada decisão sua (opções, escolhida, porquê, fonte); cada requisito da F3 da sua camada com o que foi feito e o arquivo; o que não foi testado nem compilado; a lista dos arquivos alterados; e uma seção "Contratos para a execução e o painel" com precisão (nomes de classes, records e campos novos, valores de enum, códigos de validação, formato JSON das declarações e da definição de evento, efeitos e acontecimentos novos do interpretador, e o que a entrega do sinal entre instâncias e a entrada externa precisam fazer). Devolva um resumo de até 30 linhas com o caminho do relatório.
