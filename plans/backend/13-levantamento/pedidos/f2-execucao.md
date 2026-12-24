# Pedido ao agente `f2-execucao`

Aberto em (UTC). Descrição: Execução da fatia F2 (escalações).

Projeto process-platform. Você trabalha SÓ na worktree (branch feat/GH-179-bpmn-errors), na fatia F2 da parte 1 da entrega 13, issue #180: "Escalações e propagação entre escopos". Sua camada é a EXECUÇÃO da F2 (o serviço que roda os processos).

Objetivo do mantenedor (vale para tudo): a paleta BPMN completa e executável; cada elemento com 100% do funcionamento, do painel ao motor; nada conceitual e nada podado.

Regras (definições do mantenedor):

- Nada deduzido, suposto ou pressuposto: leia o código, as instruções e a especificação antes de escrever; cada afirmação do seu relatório sobre o código leva arquivo e linha; o que não der para conferir, diga como "não conferido", sem inventar.
- Siga à risca o AGENTS.md da raiz, apps/backend/AGENTS.md, apps/backend/.agents/rules/services-java.md e services-errors.md, apps/backend/run/AGENTS.md e README.md (inclusive a regra dos traces no Temporal e a do determinismo do workflow) e as rules de .agents/rules. Código e nomes em inglês; comentários e documentação em PT-BR com acentuação correta; nomes de teste Java em inglês; nenhuma menção a IA, assistente ou ferramenta de geração.
- Comentário só do porquê, acima da declaração (WHY: ou NOTE:), nunca dentro do corpo. Cobertura de testes acima de 90% em linhas e ramos no que você criar.
- Não faça commit, push nem PR; não crie issue; não abra subagentes. NÃO rode gradle, nx, tsc, build nem teste nenhum: a máquina está no limite, e quem orquestra formata, compila e valida no fim. Confira cada API lendo a declaração (assinatura, visibilidade, pacote, imports) e siga o Spotless (Eclipse, 2 espaços, 80 colunas).
- Nunca apague arquivo com rm: use trash. Antes de editar arquivo que ainda não está no git, faça cópia em /tmp/claude-backups/<data_hora>/. Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.
- Versões de processo já publicadas e execuções em andamento continuam como estão: comportamento novo no workflow do Temporal leva marcador de versão (Workflow.getVersion), como a F1 fez com o marcador dos erros.

Estado da worktree:

- O núcleo da F1 (erros) e o da F2 (escalações) estão escritos, compilam e têm commit. A execução da F1 (erros) também: leia o relatório dela em scratchpad/retorno-179-execucao.md INTEIRO, porque a F2 segue o mesmo desenho (marcador de versão, tradução dos efeitos, fatos da linha do tempo, projeção da execução filha, incidentes), e o código que ela criou (InterpreterWorkflow, EffectViews, EffectTranslation, RunView, ProcessRun, RunFact, EventBodies, InterpreterWorkflowErrorsTest, ProcessRunErrorsTest).
- O que o núcleo da F2 deixou para você: leia scratchpad/retorno-180-nucleo.md INTEIRO, em especial "Pendências para os outros agentes" e "Contratos para a execução e o painel". Em resumo: tratar o efeito RunEffect.EscalationPropagated (hoje cai no default do InterpreterWorkflow) e os outros efeitos de escalação; aplicar RunEvent.ChildEscalated na execução mãe; quando a borda interrompe a etapa que chamou, cancelar a execução filha; gravar e mostrar os efeitos novos na linha do tempo.
- DECISÃO JÁ TOMADA (registrada no relatório da entrega): a escalação lançada numa execução filha chega à execução mãe NA HORA DO LANÇAMENTO, e não no fim da filha. A filha segue quando a borda não interrompe e é cancelada quando a borda interrompe.
- Outros agentes trabalham agora nesta mesma worktree: um em apps/frontend (o painel) e outro em packages/process-graph, packages/process-document e apps/backend/process (o núcleo da fatia de sinais). Não toque nesses caminhos. O núcleo pode ganhar tipos novos enquanto você trabalha (sinais): use só o que é de erro e de escalação.

Arquivos que você pode alterar: tudo sob apps/backend/run/ (core, aplicação, worker, openapi e READMEs), packages/run-persistence/ e, só se o contrato exigir, packages/contracts/. Nada além disso.

O desenho da fatia está em plans/backend/13-partes/01-mensagens-sinais-erros.md: leia as seções 3 (decisões; vale sempre a opção recomendada) e 4 (desenho) e, na seção 5, a F2, linhas "Execução" e "Contratos"; e, no anexo, os requisitos da F2. Material de apoio, somente leitura: o texto da especificação BPMN 2.0 em tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt (o documento cita as linhas como L<número>).

Entregue: o workflow seguindo o interpretador nas escalações, com marcador de versão próprio; a entrega da escalação da filha à mãe na hora do lançamento, com o cancelamento da filha quando a borda interrompe; os fatos e os itens da linha do tempo; o OpenAPI do run onde o contrato muda; os testes de cada coisa no padrão dos da F1 (classe própria para o workflow das escalações). Se precisar de um histórico de repetição gravado pelo Gradle, não grave: deixe o teste pronto e o comando de gravação no README do worker, como a F1 fez.

Retorno: grave o relatório completo em scratchpad/retorno-180-execucao.md (cada decisão com opções, escolhida, porquê e fonte; cada requisito da F2 da sua camada com o que foi feito e o arquivo; o que não foi testado nem compilado; os arquivos alterados; o que o painel precisa saber) e devolva um resumo de até 30 linhas com o caminho do relatório.
