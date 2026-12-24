# Pedido ao agente `observabilidade-desenhos`

Aberto em 24/12/2026, 17:27. Descrição: seção "Observabilidade" nos desenhos das partes 1 a 5 da entrega 13.

Projeto process-platform. Você trabalha SÓ na worktree `.claude/worktrees/GH-179` do checkout principal (branch `feat/GH-179-bpmn-errors`), SÓ nos cinco arquivos de desenho das partes 1 a 5 da entrega 13 (paleta BPMN completa e executável):

- `plans/backend/13-partes/01-mensagens-sinais-erros.md`
- `plans/backend/13-partes/02-eventos-de-borda.md`
- `plans/backend/13-partes/03-inicio-por-evento.md`
- `plans/backend/13-partes/04-eventos-intermediarios.md`
- `plans/backend/13-partes/05-eventos-de-fim.md`

## Por quê

O mantenedor cobrou em 24/12/2026: "percebi que observabilidade vou deixada de lado, o projeto conta com uma solida base já implementada que já pega alguma coisa, porem com os novos recursos isso devia ter sido considerado, falha de planejamento novamente". Os cinco desenhos não têm nenhuma menção a log, medida, rastro ou painel. Cada desenho ganha a seção "Observabilidade", e cada fatia ganha o que ela entrega de observabilidade e o critério de aceite.

## Fontes, para ler inteiras antes de escrever

1. O guia da base, escrito hoje pela outra sessão (SOMENTE LEITURA; não edite nada naquela worktree): `.claude/worktrees/GH-224/docs/guides/observabilidade-de-recurso-novo.md`. O "Checklist por tipo de mudança" diz, para cada tipo (rota HTTP, caso de uso, fato de domínio, evento no barramento ou mensagem em fila, consumidor, workflow, atividade, sinal, timer e execução filha no Temporal, efeito do interpretador, atividade automática, rota do BFF, tela ou ação do painel, recurso de infraestrutura, incidente e intervenção, erro, configuração), o que "vem sozinho", por qual mecanismo, e o que "tem de ser escrito", com o exemplo a copiar. Leia também "Três caminhos que enganam" e "Lacunas da base".
2. Os ADRs 0051, 0052, 0055 e 0056 e `docs/guides/observabilidade-local.md`.
3. Cada desenho inteiro: as decisões, o desenho por camada e as fatias, com os arquivos por camada de cada fatia.
4. As decisões de observabilidade já tomadas: entrada "observabilidade do primeiro pacote, decisões e o agente do backend" (24/12 17:22) de `plans/backend/13-relatorio-de-decisoes.md` (M1 a M5).

## O que escrever, em cada um dos cinco desenhos

1. Uma seção nova "Observabilidade", no nível das seções do desenho (antes das fatias), com:
   - uma tabela "o que a parte cria" contra o checklist do guia: cada coisa nova do desenho (fato, mensagem, rota, consumidor, efeito do interpretador, marcador de workflow, sinal ou timer do Temporal, incidente, tela), o tipo dela no checklist, o que vem sozinho (com o mecanismo), o que tem de ser escrito (a linha de log, com o nível, os campos e quando sai; a medida, com o nome no padrão das existentes, as dimensões e quando conta; o rastro; o exemplo com `traceparent` do esquema; o runbook), e onde;
   - os descartes, as recusas e as decisões do código novo que precisam de linha de log (retentativa, repetição ignorada, ninguém à escuta, mensagem guardada ou vencida, execução encerrada), um por um, tirados do próprio desenho;
   - o que NÃO vai para o log nem para a medida (valores de carga, dados de formulário, segredos): só nomes, códigos, ids e contagens;
   - o painel local (decisão M1: painel no Grafana pelas linhas EMF do Loki, sem alarme), se a parte cria medida que vale acompanhar;
   - como conferir na pilha local, no fechamento, com um processo por elemento.
2. Em cada fatia da seção de fatias: uma linha "Observabilidade" nos arquivos por camada (o que a fatia entrega) e um item "Critério de aceite de observabilidade" (o que precisa estar provado por teste: as linhas de log e as medidas de cada caminho novo da fatia).
3. No desenho da parte 1, as fatias F1, F2 e F3 já foram implementadas: escreva nelas o que DEVE existir (outro agente está corrigindo o código agora contra o mesmo guia); não afirme que já existe.

## Regras (definições do mantenedor)

- Nada deduzido, suposto ou pressuposto. O que a base faz sozinha vem do guia e, onde o guia não cobrir, do código, com arquivo e linha; o que cada parte cria vem do próprio desenho. Onde o desenho não disser o bastante para saber o que observar, escreva isso como ponto em aberto na seção, sem inventar. Nomes de medida e de campo seguem o padrão dos que existem (o guia lista); nome novo é proposta, dita como proposta.
- PT-BR com acentuação correta, linguagem simples e direta; nomes de código entre crases. Nenhuma menção a IA, assistente, agente ou ferramenta de geração. Não remova nem reescreva o que os desenhos já têm: só acrescente. Não mude estimativas nem a divisão das fatias; se a observabilidade aumentar o tamanho de uma fatia de modo relevante, diga no retorno, com a fatia e o motivo.
- Arquivos que você pode alterar: SÓ os cinco desenhos. Outros agentes editam `apps/` e `docs/` agora.
- Não faça commit, push nem PR; não crie issue; não abra subagentes; não rode gradle, nx, build nem teste. Pode rodar no fim `pnpm exec biome format --write` com os caminhos literais dos cinco arquivos e `node tools/ai/check-legacy-name.mjs`.
- Grave o retorno parcial a cada desenho concluído (o mesmo arquivo, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo). Encerre o turno só com o retorno final gravado.

## Retorno

Grave em `/tmp/claude-1000/s/802215762291/scratchpad/retorno-13-observabilidade-desenhos.md`: por desenho, o que entrou (quantas coisas novas mapeadas, quantas linhas de log, medidas e pontos em aberto); cada decisão sua com opções, escolhida, porquê e fonte; as fatias cujo tamanho muda; para as fatias que ainda não começaram (F4 a F9 da parte 1 e todas das partes 2 a 5), o texto pronto do critério de aceite de observabilidade de cada uma, com o número da issue quando o desenho o traz, para entrar no corpo da issue; o que não foi conferido. Devolva um resumo de até 25 linhas com o caminho.
