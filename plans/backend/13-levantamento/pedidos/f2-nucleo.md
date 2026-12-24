# Pedido ao agente `f2-nucleo`

Aberto em 2026-12-24T17:44 (UTC). Descrição: Núcleo da fatia F2 (escalações).

Projeto process-platform. Você trabalha SÓ na worktree (branch feat/GH-179-bpmn-errors), na fatia F2 da parte 1 da entrega 13, issue #180: "Escalações e propagação entre escopos". Sua camada é o NÚCLEO da F2.

Objetivo do mantenedor (vale para tudo): a paleta BPMN completa e executável; cada elemento com 100% do funcionamento, do painel ao motor; cada comportamento, aspecto e característica utilizável, funcional e executável; nada conceitual e nada podado.

Regras (definições do mantenedor):

- Nada deduzido, suposto ou pressuposto: leia o código, as instruções e a especificação antes de escrever; o que não der para conferir, diga no retorno, sem inventar.
- Siga à risca o AGENTS.md da raiz, apps/backend/AGENTS.md, apps/backend/.agents/rules/services-java.md e services-errors.md, apps/backend/process/AGENTS.md e as rules de .agents/rules. Código e nomes em inglês; comentários e documentação em PT-BR com acentuação correta; nomes de teste Java em inglês; nenhuma menção a IA, assistente ou ferramenta de geração.
- Comentário só do porquê, acima da declaração (WHY: ou NOTE:), nunca dentro do corpo. Cobertura de testes acima de 90% em linhas e ramos no que você criar.
- Não faça commit, push nem PR; não crie issue; não abra subagentes. Não rode gradle, nx, tsc, build nem testes: quem orquestra formata, compila e valida no fim. Confira cada API lendo a declaração (assinatura, visibilidade, pacote, imports) e siga o Spotless (Eclipse, 2 espaços, 80 colunas).
- Nunca apague arquivo com rm: use trash. Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.
- Versões de processo já publicadas continuam rodando como estão: comportamento novo entra só pela semântica nova (ADR 0043).

Estado da worktree, que você precisa conhecer antes de escrever:

- O núcleo da fatia F1 (erros) já está escrito e compila: leia o relatório dele em scratchpad/retorno-179-nucleo.md INTEIRO (decisões D1 a D18 e a seção 5, contratos) e o código novo (Declarations, ItemDeclaration, ErrorDeclaration, EventDefinition, RunErrors, a semântica 4, o catálogo na versão 6, os códigos de validação, a simulação). A F2 CONTINUA esse desenho: mesma forma de declaração, de definição de evento, de propagação entre escopos e de casamento por código.
- DOIS OUTROS AGENTES estão trabalhando agora nesta mesma worktree: um em apps/backend/run, packages/run-persistence e packages/contracts (a execução da F1) e outro em apps/frontend (o painel e o e2e da F1). Eles compilam contra o núcleo da F1 como está. Por isso a sua mudança é ADITIVA: não renomeie nem mude a assinatura de nada que a F1 criou (records, enums, métodos públicos, efeitos e acontecimentos, campos do documento, códigos de validação); acrescente tipos, valores e casos novos. Se uma mudança de assinatura for inevitável, não faça: descreva-a no retorno como bloqueio.
- Não toque em nenhum arquivo fora de packages/process-graph/, packages/process-document/, packages/process-cel/ (só se o desenho pedir) e apps/backend/process/ (core, aplicação, openapi e recursos de teste).

O desenho da fatia está em plans/backend/13-partes/01-mensagens-sinais-erros.md: leia inteiras as seções 3 (decisões) e 4 (desenho) e, na seção 5, a F2; e, no anexo, as linhas dos requisitos da F2. Em todo ponto da seção 3, inclusive nos marcados "precisa da resposta do mantenedor", VALE A OPÇÃO RECOMENDADA. As siglas de caminho (PG, PD, PC, PA...) estão na tabela do começo do documento.
Material de apoio, somente leitura e fora do git: o texto da especificação BPMN 2.0 em tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt (índice de seções em tmp/bpmn-13/bpmn-spec/sections.json; o documento cita as linhas como L<número>), os requisitos com as citações em tmp/bpmn-13/bpmn-spec/req/_.json e a matriz em tmp/bpmn-13/rtm/_.json.

Entregue, para a F2, na ordem do desenho:

1. A declaração de Escalation no processo e a definição de evento de escalação, com leitura e escrita do documento, sem mudar o hash das versões já publicadas (o teste GraphHashTest continua valendo).
2. O catálogo: os tipos de nó e os campos que a F2 pede (inclusive o nó de lançamento intermediário, se o desenho o põe na F2), com o golden apps/backend/process/src/test/resources/node-types.json atualizado pelo que o catálogo passa a devolver. Se a versão do catálogo ou o número da semântica precisarem mudar de novo, siga o que o desenho decide e diga no retorno.
3. Validação e publicação no process-core, simulação e adaptadores REST do process, com o OpenAPI do serviço atualizado onde o contrato muda.
4. Interpretador puro: lançamento da escalação (fim e lançamento intermediário, conforme o desenho), captura na borda interrompendo e sem interromper, propagação entre escopos, escalação sem captura, tudo pela semântica nova, sem mudar as semânticas anteriores.
5. Testes de cada coisa (JUnit 5, no padrão do pacote) e os casos da suíte de conformidade da F2 (lista na linha "Casos da suíte de conformidade" da F2), registrados na suíte em packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/.

Retorno: grave o relatório completo em scratchpad/retorno-180-nucleo.md, com: cada decisão sua (opções, escolhida, porquê, fonte); cada requisito da F2 da sua camada com o que foi feito e o arquivo; o que não foi testado nem compilado; a lista dos arquivos alterados; e uma seção "Contratos para a execução e o painel" com precisão (nomes de classes, records e campos novos, valores de enum, códigos de validação, formato JSON das declarações e da definição de evento, efeitos e acontecimentos novos do interpretador). Devolva um resumo de até 30 linhas com o caminho do relatório.
