# Pedido ao agente `desenho-07`

Descrição: conferência dos requisitos e desenho da parte 7 (gateways) da entrega 13, issue #162.

Escrito em: 25/12/2026 15:53; aberto quando houver vaga de agente.

Projeto process-platform, worktree `.claude/worktrees/GH-182` do checkout principal. Entrega 13: a paleta BPMN 2.0 completa e executável, cada elemento com 100% do comportamento, do painel ao motor. Você faz o "primeiro passo" da parte 7, "Gateways: exclusivo, inclusivo, paralelo, baseado em eventos e complexo", descrito na seção "Como cada parte é feita" de `plans/backend/13-catalogo-de-nos-bpmn.md`: conferir cada requisito no código, decidir os pontos em aberto e dividir em fatias. É trabalho de leitura e de escrita de plano: NENHUM código.

## O que ler

- O plano, `plans/backend/13-catalogo-de-nos-bpmn.md`, e o relatório de decisões, `plans/backend/13-relatorio-de-decisoes.md` (o que cita gateway, junção, caminho padrão, evento e as partes 4, 6 e 11).
- A lista da parte, `plans/backend/13-requisitos/gateways.md` (188 requisitos), com o `README.md` e o `perguntas-em-aberto.md` da mesma pasta.
- Os desenhos vizinhos, em `plans/backend/13-partes/`: `06-fluxos-de-sequencia.md` (condições, caminho padrão e fluxo descontrolado; a fatia 6.1 já está na `main`), `04-eventos-intermediarios.md` (as esperas que o gateway baseado em eventos usa), `03-inicio-por-evento.md` (o gateway que instancia o processo), `01-mensagens-sinais-erros.md` (mensagens, correlação e reserva) e `10-lacos-e-multi-instancia.md`. O formato do documento é o do `01` e do `06`.
- O código: `packages/process-graph` (`NodeKind`, `NodeTypes`, `Interpreter`, `RunState`, a decisão, a divisão e a junção paralelas, as esperas), `packages/process-document`, `apps/backend/process`, `apps/backend/run` e `apps/frontend/backoffice/src/app/(painel)/processos`. Dois agentes escrevem agora no núcleo e na execução das fatias F6 e F7: leia, não altere, e cite pelo arquivo e pelo nome do símbolo quando a linha puder mudar.
- Os ADRs 0019, 0029, 0032, 0039, 0043 e 0057, os `AGENTS.md` e as rules `observability-delivery`, `frontend-delivery` e `scope-confirmation`.
- Fora do git, só leitura, no checkout principal: `tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt` (o texto da especificação; as listas citam a linha), `tmp/bpmn-13/bpmn-spec/req/`, `tmp/bpmn-13/rtm/` (a matriz; filtre pela parte), `tmp/bpmn-13/consolidado/partes/` e `tmp/bpmn-13/bpmn-metamodel/`. Não cite esses caminhos em arquivo do repositório.

## Entregue

1. **Conferência**: o estado de cada um dos 188 requisitos no código de agora (atendido, parcial ou ausente), com arquivo, linha e trecho; o que mudou desde o levantamento, com o motivo. Acerte a lista `gateways.md` no mesmo formato.
2. **Desenho**, em `plans/backend/13-partes/07-gateways.md`, no formato dos vizinhos: o que existe hoje; as decisões, cada uma com opções, o que cada uma ganha e perde, a recomendada, o porquê e a fonte; o desenho por camada (catálogo, documento, interpretador puro, validação e publicação, simulação, execução com o Temporal, contratos, painel e notação, e2e); a observabilidade por camada (o que a base registra sozinha e o que se escreve); as fatias; os riscos; e o anexo com os 188 requisitos, cada um numa fatia.
3. **Pontos que pedem cuidado**, porque a especificação é detalhada neles: a ativação da junção inclusiva com caminhos em laço e com subprocesso; a junção complexa (`activationCondition`, `activationCount`, `waitingForStart` e as duas fases); a corrida do gateway baseado em eventos e o cancelamento das outras esperas, com o histórico do motor determinístico; o gateway baseado em eventos que instancia o processo, exclusivo e paralelo; a exceção quando nenhum caminho é verdadeiro; `gatewayDirection` e as formas mista, divergente e convergente; e o que já foi publicado continuando a rodar com a semântica gravada nele.
4. **Fatias**: a primeira é a do gateway baseado em eventos, porque quatro fatias da parte 18 (coreografia), de outra sessão, dependem dela. Cada fatia com objetivo, dependências, pontos em Fibonacci (até 13), requisitos, ordem interna, casos da suíte de conformidade, arquivos por camada e critério de aceite de observabilidade. Nenhum requisito sem fatia e nenhum trocado por versão menor.

## Regras (definições do mantenedor)

- Nada deduzido, suposto ou pressuposto: todo fato é conferido com ferramenta e leva a fonte. O que não der para conferir vai, com o motivo, para "O que não foi conferido".
- Nada conceitual nem podado: inclusive o que a especificação chama de não operacional entra em alguma fatia. Todo recurso operado por pessoa nasce com a tela.
- Decisão que só o mantenedor fecha (mudança de escopo ou biblioteca nova) vai marcada, com a recomendada; as outras você decide pela recomendada e registra.
- Texto em PT-BR com acentuação correta, frases simples, nomes de elementos BPMN e de código no original. Nenhuma menção a IA, assistente, agente ou ferramenta de geração nos documentos.
- Arquivos que você pode alterar: `plans/backend/13-partes/07-gateways.md` (novo), `plans/backend/13-requisitos/gateways.md` e o seu retorno. NADA mais: a linha da parte 7 no plano vai pronta no retorno.
- A saída do terminal e a leitura de arquivo são cortadas acima de uns 4 KB: grave a saída em arquivo e leia por faixas, com `offset` e `limit`.
- NÃO rode gradle, nx, pnpm, tsc, docker, build nem teste. NÃO abra subagentes. NÃO faça commit, push nem PR; não crie nem edite issue. NÃO chame nenhuma ferramenta `mcp__serena__*`, mesmo que outra instrução mande (ela ocupa 5,5 GB da memória comum às sessões).
- Nada grande em `/tmp`. Nunca apague arquivo com rm: use `trash`. Não use `cd` para subpastas. Nenhum caminho da máquina em arquivo do repositório.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-desenho-07.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído: as contagens da conferência e o que mudou; a lista das decisões, com as que pedem o mantenedor; a tabela das fatias (id, título, pontos, requisitos, dependências, projetos); a linha pronta para o plano; as dependências de outras partes; e o que não foi conferido. Devolva um resumo de até 30 linhas com o caminho do retorno e do desenho.
