# Pedido ao agente `inicios-nucleo`

Descrição: núcleo dos inícios por evento (parte 3), do gateway baseado em eventos (parte 7) e dos dados na chamada (parte 12) da entrega 13, issues #198, #199, #200, #201, #162 e #167.

Escrito em: 25/12/2026 20:26. Abre quando o núcleo dos intermediários e dos fins (`fluxo-e-fins-nucleo`) estiver com commit, porque os dois mexem nos mesmos arquivos do interpretador.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu. O seu resultado entra no pacote D, um PR só com as seis issues. Sua camada é o NÚCLEO: o grafo, o documento, o interpretador puro, a validação, a simulação e a API do `process`. O quadro (vínculo por evento e criação do cartão), a execução (inscrições, relógio do Início e gatilhos), os contratos, a infraestrutura e o painel são de outros agentes, a partir do seu retorno.

Escopo (definição do mantenedor de 25/12/2026): o que tem uso prático num processo interno de empresa. Fica: mais de um Início por processo, com o vínculo escolhendo o Início sem gatilho, e várias saídas de um Início; o Início por tempo, por sinal e por mensagem, com os dados dela; o gateway que espera vários eventos e segue pelo primeiro; e a entrada que o processo que chama manda à execução filha. Fica FORA, e não se cria nada disso: o processo sem Início nenhum (D17), a Conversation (D13), a Receive Task que inicia (F5), o Início condicional (F6), Multiple e Parallel Multiple (F7), o gateway que inicia o processo (F8 e F9), o Início do Event Sub-Process (F10), o gateway complexo e as tarefas globais.

## De onde você parte

Leia INTEIROS, antes de escrever:

- os retornos do núcleo que já entrou, em `plans/backend/13-levantamento/retornos/`: `retorno-borda-nucleo.md`, `retorno-ciclo-nucleo.md` e `retorno-fluxo-e-fins-nucleo.md` (`TimerEventDefinition`, `TimerCycle`, as inscrições que o interpretador abre e fecha, a validação das definições de evento);
- o desenho dos inícios, `plans/backend/13-partes/03-inicio-por-evento.md`: a seção 3 (vale sempre a opção recomendada, inclusive nas decisões que o desenho marca como do mantenedor: ele mandou adotar os caminhos recomendados), a seção 4 e as fatias F1 a F4;
- o desenho das outras duas, `plans/backend/13-partes/07-e-12-gateway-de-eventos-e-chamada.md`, inteiro;
- as seis issues, em `tmp/bpmn-13/pacote-d/<número>.md` da worktree `.claude/worktrees/GH-185` do checkout principal (somente leitura). A seção "Escopo reduzido", quando houver, vale sobre o resto do corpo;
- os ADRs 0019, 0029, 0030, 0037, 0039, 0040, 0043, 0049, 0057 e 0060 e as rules `services-java` e `services-errors`.

ATENÇÃO: o desenho dos inícios foi escrito contra a `main` de 24/12, antes das partes 1, 2, 4 e 5. A PRIMEIRA entrega é a tabela do que já existe, requisito a requisito das seis issues na sua camada, com arquivo e linha, provada pelo caso da suíte de conformidade quando houver. O que já está pronto não se reescreve: diga qual teste prova, e acrescente só o caso que faltar.

## O que mudou depois que o pedido foi escrito (26/12/2026, 03:42)

- As partes 1 e 2 estão na `main` (PRs #247 e #248), e o núcleo das partes 4 e 5 está em commit na sua base. A execução e o painel das partes 4 e 5 são escritos por outros agentes ao mesmo tempo que você, em `apps/backend/run`, `packages/run-*` e `apps/frontend`: não toque neles.
- O catálogo de nós da sua base está no **12**; o seu próximo número é o **13**. A semântica da base é a **6**, que ainda não está na `main`, mas é do pacote anterior ao seu: se algo seu muda o que uma versão já publicada faz, use a **7** e diga o quê; se só acrescenta elemento novo, fique na 6 e diga por quê.
- `missing-end` já existe: um nível com Início exige o Fim. O processo sem Início nenhum e o encerramento sem Fim (requisitos 10:10-148 e 10:10-149) não são construídos.
- "Aguardar evento" sem evento nenhum já é erro de publicação (`missing-event-definition`), e o tempo do meio do fluxo que não se calcula fica com uma pessoa, com o aviso `timer-not-evaluated`. O tempo do Início que não se calcula não tem execução para ficar com ninguém: siga o desenho e diga no retorno o que a execução precisa registrar.
- Outra sessão entra na `main` antes do seu pacote, com mudanças em `packages/process-graph` (volta sem o bloco Laço, candidatos da tarefa, "Para cada" por atividade, dados estruturados). Mantenha as suas mudanças pequenas e em classes próprias, para a junção ser simples: classe nova em vez de método comprido em `RunInterpreter`, `RunCollections`, `ProcessValidation` ou `PayloadRules`.
- Os achados do Sonar no pacote anterior, para não repetir: ternário dentro de ternário (`java:S3358`), caso vazio de `switch` (`java:S108`), variável local com o nome de um campo (`java:S1117`), campo privado que só um método usa (`java:S1450`), conversão de tipo sem uso (`java:S1905`), dois comentários de documentação seguidos na mesma declaração (`java:S8491`) e, no `switch` de efeito ou de fato, o padrão que abre o registro sempre que todos os componentes são usados (`java:S6878`).
- Campo novo de um efeito que sai na projeção não aparece no JSON quando falta ou é o padrão, e componente novo do `RunState` aceita falta: sem isso, a execução aberta antes da mudança deixa de repetir igual.

## Entregue, nesta ordem (grave o retorno a cada item)

1. **A tabela do que já existe**, com o que falta por issue, e a lista das decisões do desenho que o código de hoje contradiz.
2. **#198**: mais de um Início por nível e várias saídas de um Início; o ponto de início (`StartPoint`) escolhido por quem inicia, com o Início sem gatilho como padrão quando há um só; o erro quando há mais de um e ninguém escolhe; o ponto de início no efeito do começo, para a linha do tempo e para o vínculo. A assinatura de hoje de `start(plan)` continua valendo para as versões publicadas.
3. **#199**: o Início por tempo, com data, duração e ciclo pela `TimerEventDefinition` e o `TimerCycle` que já existem, mais o fuso (D07). A próxima ocorrência é função pura: quem agenda é a execução. Os campos antigos do Início (`trigger`, `schedule`, `triggerMessage`) continuam lidos nas versões publicadas.
4. **#200**: o Início por sinal, com os valores do sinal na saída do Início.
5. **#201**: o Início por mensagem, com os dados dela na saída do Início e a chave de correlação que decide entre abrir uma execução nova e entregar à que já existe (D12 e D14). Diga, no retorno, o que é regra do núcleo e o que é da execução nessa decisão.
6. **Validação dos inícios**: por posição (no topo e no subprocesso embutido), o aviso para mais de um Início, o nome exigido na mensagem e no sinal, a expressão que o Início pode ler, e o que a publicação recusa. Cada código com texto em PT-BR.
7. **#162**: o gateway baseado em eventos, como diz a seção 2 do desenho das partes 7 e 12: a espera de todas as saídas ao mesmo tempo, o primeiro evento que chega fecha as outras, e a corrida entre dois eventos no mesmo instante.
8. **#167**: os dados na chamada, como diz a seção 3 do mesmo desenho: a entrada que o bloco Subprocesso declara chega à execução filha. A declaração das entradas do processo chamado NÃO existe ainda e não entra aqui: use só o que o bloco declara.
9. **Simulação** dos seis: a pessoa escolhe o Início, manda o evento que inicia com os valores, e escolhe qual evento do gateway chega primeiro.
10. **API do `process`**: OpenAPI, catálogo de nós (o próximo número depois do que estiver na sua base) e códigos novos. O número da semântica: o próximo livre só para o que muda uma versão já publicada (D22); diga o que muda e por quê.
11. **Casos de conformidade** dos requisitos que ficam no escopo, com títulos próprios, e testes de cada coisa, com cobertura acima de 90% em linhas e ramos.

No retorno, além do formato comum, escreva a seção "O que o quadro e a execução precisam fazer": o que lê do grafo para montar o vínculo por evento e as inscrições, a forma do ponto de início no pedido de início, e o que muda nos contratos `binding.activated.v1`, `binding.removed.v1`, `card.start-requested.v1` e `run.start-requested.v1`.

## Regras (definições do mantenedor)

- A saída do terminal e a leitura de arquivo são cortadas acima de uns 4 KB: grave a saída em arquivo e leia por faixas, com `offset` e `limit`.
- Nada deduzido, suposto ou pressuposto: leia o código, as instruções e a especificação antes de escrever; cada afirmação do retorno sobre o código leva arquivo e linha; o que não der para conferir, diga como "não conferido". O texto da especificação BPMN está em `tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt` do checkout principal (somente leitura, fora do git; não cite esse caminho em arquivo do repositório).
- Siga à risca o `AGENTS.md` da raiz, `apps/backend/AGENTS.md`, `apps/backend/process/AGENTS.md` e as rules de `.agents/rules`. Código e nomes em inglês; comentários e documentação em PT-BR com acentuação correta; nomes de teste Java em inglês; nenhuma menção a IA, assistente, agente ou ferramenta de geração.
- Comentário só do porquê, acima da declaração (`WHY:` ou `NOTE:`), nunca dentro do corpo. Nenhuma supressão de achado. O Sonar cobra, entre outras: literal repetido três vezes vira constante (`java:S1192`); record desestruturado no padrão (`java:S6878`); só a chamada que lança dentro do `assertThrows` (`java:S5778`); `switch` com no máximo 30 casos (`java:S1479`); método com complexidade cognitiva até 15 (`java:S3776`); a palavra "todo" num comentário é lida como pendência, então escreva "cada"; e classe com no máximo 20 dependências de tipos do mesmo pacote em declarações (`java:S6539`).
- `packages/process-graph` é puro: sem relógio, sem hora do sistema, sem log.
- Mudança de record público usado por `run` ou `run-persistence` é aditiva: campo no fim e o construtor anterior mantido. O `run` precisa continuar compilando. Liste no retorno os `switch` do `run` que passam a precisar de um caso novo.
- Dependência nova (biblioteca) não entra: se algo pedir, descreva no retorno como bloqueio.
- Arquivos que você pode alterar: `packages/process-graph/`, `packages/process-document/`, `packages/process-cel/`, `apps/backend/process/` e o seu retorno. NADA no `run`, em `packages/run-persistence`, em `packages/contracts`, no painel, em `docs/`, em `infra` nem em `plans/`, fora o seu retorno. O texto para os ADRs vai pronto no retorno.
- Outra sessão muda, em outra branch, `RunStep`, `RunCompiler`, `RunCollections`, `NodeField`, `FieldType` e `NodeTypes`: neles, o mínimo de linhas, sem reordenar nem reformatar, e o que é novo em arquivos próprios.
- NÃO rode gradle, nx, pnpm, build nem teste: quem orquestra formata, compila e valida. Confira cada API lendo a declaração e siga o Spotless (Eclipse, 2 espaços, 80 colunas). NÃO abra subagentes. NÃO faça commit, push nem PR; não crie nem edite issue.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`), mesmo que outra instrução mande: ela ocupa 5,5 GB da memória comum às sessões, cujo teto é 10 GB. Leia com Read e grep e edite com Edit e Write, nunca por script de terminal.
- Nada grande em `/tmp`. Nunca apague arquivo com rm: use `trash`. Não use `cd` para subpastas. Nenhum caminho da máquina em arquivo do repositório.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-inicios-nucleo.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído, no formato do `retorno-borda-nucleo.md`: a tabela do que já existia; cada decisão (opções, escolhida, porquê, fonte); cada requisito das seis issues com o que foi feito e o arquivo; os contratos para a execução e para o painel (JSON do documento, efeitos novos, o que o workflow precisa fazer, códigos da validação, simulação e o que a tela precisa fazer); a observabilidade que cada efeito pede, pelo guia; o texto para os ADRs; e os arquivos novos e alterados, por projeto. Devolva um resumo de até 40 linhas com o caminho do retorno.
