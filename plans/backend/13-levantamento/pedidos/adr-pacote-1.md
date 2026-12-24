# Pedido ao agente `adr-pacote-1`

Aberto em 2026-12-24T18:32 (UTC). Descrição: ADRs do pacote F1 a F3.

Projeto process-platform. Você trabalha SÓ na worktree (branch feat/GH-179-bpmn-errors). Sua tarefa é de DOCUMENTAÇÃO DE ARQUITETURA do primeiro pacote da entrega 13 (paleta BPMN completa e executável): as fatias F1 (erros, issue #179), F2 (escalações, #180) e F3 (sinais, #181) da parte 1.

O que escrever (seção 4.9 do desenho, em plans/backend/13-partes/01-mensagens-sinais-erros.md):

1. ADR novo docs/adr/0057-<nome-em-kebab-case>.md: eventos, mensagens, sinais, erros e escalações: onde moram as definições, como se casam, propagação, correlação, retenção, inscrições e semântica 4. Escreva como decidido o que as fatias F1, F2 e F3 implementam; o que é das fatias F4 a F9 (mensagens, correlação, retenção, SOAP) entra numa seção própria, dita como decidido no desenho e ainda não implementado, sem afirmar que existe (regra "Roadmap não é realidade" do AGENTS.md da raiz).
2. Revisão dos ADRs que este pacote torna desatualizados, só no que F1 a F3 mudam: 0039 (forma canônica com as definições), 0043 (semântica 4; o sinal), 0044 (códigos de falha das atividades como erros; resolução `fail`), 0048 (entrada externa de sinal, só se o código da worktree já a tiver: outro agente está escrevendo a execução dos sinais agora; se ainda não estiver no código, NÃO altere o 0048 e diga isso no retorno).
3. O índice docs/adr/README.md e qualquer afirmação em docs/ (fora de docs/adr, só o que este pacote tornou falso, como "20 tipos de nó", versão 5 do catálogo ou semântica 3): corrija com a mudança mínima e liste no retorno.

Regras (definições do mantenedor):

- Nada deduzido, suposto ou pressuposto. Cada afirmação do ADR sobre o que o código faz é conferida no código desta worktree antes de ser escrita (leia a classe; não copie do desenho sem conferir). Onde o desenho e o código divergem, vale o código, e a divergência vai para o retorno. Divergência já conhecida: o atributo de dados do sinal é `structureRef` (XSD tSignal), e não `itemRef`.
- Siga à risca o formato dos ADRs do repositório: leia docs/adr/TEMPLATE.md, docs/adr/README.md e, como modelo de tom e tamanho, os ADRs 0043, 0054 e 0056. Numeração de quatro dígitos. PT-BR com acentuação correta, linguagem simples e direta, sem jargão desnecessário. Nomes de código entre crases.
- Nenhuma menção a IA, assistente, agente ou ferramenta de geração. ADR não cita plano nem rascunho efêmero além do que a rule de referências do projeto permite (ADR pode citar specs; na dúvida, cite ADRs, código e a especificação BPMN 2.0, documento OMG formal/2011-01-03, pela seção).
- Não remova seção de ADR existente; acrescente ou ajuste o trecho que mudou, no padrão que os ADRs revisados já usam para revisões (confira como revisões anteriores foram marcadas nesses arquivos).
- Arquivos que você pode alterar: SÓ docs/ (docs/adr/** e, para o item 3, outros arquivos de docs/). Não toque em plans/, apps/, packages/, infra/ nem .agents/. Outros agentes editam apps/ agora.
- Não faça commit, push nem PR; não crie issue; não abra subagentes. Não rode gradle, nx, tsc nem testes. Pode rodar, no fim, só `pnpm exec biome format --write docs/adr` e `node tools/ai/check-legacy-name.mjs` (leves).
- Nunca apague arquivo com rm: use trash. Espere tarefas dentro do seu turno; encerre só com o retorno gravado.

Fontes a ler antes de escrever:

- O desenho: plans/backend/13-partes/01-mensagens-sinais-erros.md, seções 3 (decisões D1 em diante; vale a opção recomendada em todas) e 4.
- As decisões já tomadas na implementação: plans/backend/13-relatorio-de-decisoes.md (as entradas de 24/12 a partir das 13:30) e os retornos em plans/backend/13-levantamento/retornos/ (retorno-179-nucleo.md, retorno-179-execucao.md, retorno-180-nucleo.md, retorno-180-execucao.md, retorno-181-nucleo.md).
- O código: packages/process-graph (Declarations, ErrorDeclaration, EscalationDeclaration, SignalDeclaration, EventDefinition, Semantics, NodeTypes, RunErrors, RunEscalations e o que houver de sinais), packages/process-document, apps/backend/process (validação e simulação), apps/backend/run (InterpreterWorkflow com os marcadores `bpmn-errors` e `bpmn-escalations`, ActivityFailures, Incident, ChildEscalations) e packages/contracts.
- A especificação, só leitura: tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt (o desenho cita as linhas como L<número>).

Retorno: grave o relatório em scratchpad/retorno-pacote1-adr.md (arquivos criados e alterados; cada decisão sua com opções, escolhida, porquê e fonte; divergências entre desenho e código; o que ficou para depois e por quê) e devolva um resumo de até 25 linhas com o caminho do relatório.
