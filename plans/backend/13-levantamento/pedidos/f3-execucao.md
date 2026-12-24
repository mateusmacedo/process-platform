# Pedido ao agente `f3-execucao`

Aberto em (UTC). Descrição: Execução da fatia F3 (sinais).

Projeto process-platform. Você trabalha SÓ na worktree (branch feat/GH-179-bpmn-errors), na fatia F3 da parte 1 da entrega 13, issue #181: "Sinais: difusão entre instâncias e entrada externa". Sua camada é a EXECUÇÃO da F3: o serviço que roda os processos (run), a persistência dele, o serviço de integrações (entrada externa) e, se o desenho pedir, a infraestrutura local e os contratos.

Objetivo do mantenedor (vale para tudo): a paleta BPMN completa e executável; cada elemento com 100% do funcionamento, do painel ao motor; nada conceitual e nada podado.

Regras (definições do mantenedor):

- Nada deduzido, suposto ou pressuposto: leia o código, as instruções e a especificação antes de escrever; cada afirmação do seu relatório sobre o código leva arquivo e linha; o que não der para conferir, diga como "não conferido", sem inventar.
- Siga à risca o AGENTS.md da raiz (inclusive "um único dono por recurso" e o contrato só pelo SSM), apps/backend/AGENTS.md, as rules services-java, services-errors e services-bff, apps/backend/run/AGENTS.md e README.md (traces no Temporal e determinismo do workflow), apps/backend/integration/AGENTS.md e README.md, infra/terraform/AGENTS.md, e os ADRs 0024 (operação entre serviços só por mensagem), 0029, 0032 (outbox e idempotência), 0033 (isolamento por workspace), 0043 e 0048. Código e nomes em inglês; comentários e documentação em PT-BR com acentuação correta; nomes de teste Java em inglês; nenhuma menção a IA, assistente ou ferramenta de geração.
- Comentário só do porquê, acima da declaração (WHY: ou NOTE:), nunca dentro do corpo. Cobertura de testes acima de 90% em linhas e ramos no que você criar.
- Não faça commit, push nem PR; não crie issue; não abra subagentes. NÃO rode gradle, nx, tsc, terraform, build nem teste nenhum: a máquina está no limite, e quem orquestra formata, compila e valida no fim. Confira cada API lendo a declaração e siga o Spotless (Eclipse, 2 espaços, 80 colunas) e o `terraform fmt`.
- Nunca apague arquivo com rm: use trash. Antes de editar arquivo que ainda não está no git, faça cópia em /tmp/claude-backups/<data_hora>/. Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.
- Versões de processo já publicadas e execuções em andamento continuam como estão: comportamento novo no workflow do Temporal leva marcador de versão próprio (Workflow.getVersion), como as fatias de erros e de escalações fizeram.
- Dependência nova (biblioteca) não entra sem apresentação: se o desenho pedir alguma, não adicione; descreva no retorno como bloqueio.

Estado da worktree (tudo com commit, e compilando):

- Núcleo das fatias F1 (erros), F2 (escalações) e F3 (sinais): packages/process-graph, packages/process-document, apps/backend/process.
- Execução das fatias F1 e F2: apps/backend/run e packages/run-persistence. Leia os relatórios INTEIROS, porque você continua o mesmo desenho: scratchpad/retorno-179-execucao.md e retorno-180-execucao.md.
- O que o núcleo da F3 deixou para você: leia scratchpad/retorno-181-nucleo.md INTEIRO, em especial a seção de contratos para a execução. Em resumo: o interpretador emite o efeito do sinal lançado; quem executa difunde o sinal só às OUTRAS instâncias que o escutam (a própria instância já foi tratada pelo interpretador) e consulta também as inscrições de "qualquer sinal".
- Outro agente trabalha agora nesta mesma worktree em apps/frontend (o painel). Não toque nesse caminho nem em packages/process-graph, packages/process-document e apps/backend/process.

Arquivos que você pode alterar: tudo sob apps/backend/run/ (core, aplicação, worker, openapi, READMEs), packages/run-persistence/, apps/backend/integration/ (core, aplicação, consumer, openapi, READMEs), packages/integration-persistence/, packages/contracts/ e, só se o desenho pedir recurso novo (tabela, índice, fila), infra/terraform/ no ambiente local, com o parâmetro SSM canônico. Nada além disso.

O desenho da fatia está em plans/backend/13-partes/01-mensagens-sinais-erros.md: leia as seções 3 (decisões; vale sempre a opção recomendada, inclusive nos pontos marcados "precisa da resposta do mantenedor": o alcance do sinal é o workspace) e 4 (desenho: 4.5 worker e entrega dos gatilhos, 4.6 serviços, 4.7 contratos e infraestrutura) e, na seção 5, a F3, linhas "Execução" e "Contratos"; e, no anexo, os requisitos da F3. Material de apoio, somente leitura: o texto da especificação BPMN 2.0 em tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt (o documento cita as linhas como L<número>).

Entregue: o registro das inscrições de sinal das instâncias que esperam; a difusão do sinal lançado às outras instâncias do workspace, idempotente e pela mensageria que o projeto já usa; a entrada externa de um sinal pelo serviço de integrações; o workflow seguindo o interpretador nos sinais, com marcador de versão; os fatos e os itens da linha do tempo; os OpenAPI onde o contrato muda; os esquemas de packages/contracts das mensagens novas; a infraestrutura local, se houver recurso novo; e os testes de cada coisa no padrão dos das fatias anteriores.

Retorno: grave o relatório completo em scratchpad/retorno-181-execucao.md (cada decisão com opções, escolhida, porquê e fonte; cada requisito da F3 da sua camada com o que foi feito e o arquivo; o que não foi testado nem compilado; os arquivos alterados; o que o painel precisa saber; bloqueios) e devolva um resumo de até 30 linhas com o caminho do relatório.
