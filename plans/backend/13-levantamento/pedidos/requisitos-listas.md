# Pedido ao agente `requisitos-listas`

Descrição: acertar as listas de requisitos das partes 1, 2, 4 e 5 da entrega 13 com o que já foi entregue, com citação conferida.

Aberto em: 25/12/2026 14:45, na worktree `.claude/worktrees/GH-182`. A F4 (#182) tem as três camadas com commit na branch. Outros agentes desta sessão escrevem AGORA em `apps/frontend` e em `apps/backend/run`, `packages/outbox` e `packages/rest-errors`, e há trabalho sem commit em `packages/process-*` e `apps/backend/process` (o núcleo da fatia F6): você só LÊ código, e para as citações use o que tem commit (`git show HEAD:<caminho>` quando o arquivo tiver mudança sem commit, para a linha citada ser a do commit).

Projeto process-platform. Você trabalha SÓ na worktree `.claude/worktrees/GH-182` do checkout principal (branch `feat/GH-182-bpmn-messages`), e SÓ nos arquivos de `plans/backend/13-requisitos/`, na linha de contagem do plano `plans/backend/13-catalogo-de-nos-bpmn.md` e no seu retorno. É trabalho de leitura de código e de escrita de documentação: NENHUM arquivo de código muda.

Definição do mantenedor (25/12/2026): nenhuma issue nova; o que foi descoberto é feito agora. O que foi descoberto aqui: as listas dão como ausente o que o código já tem.

## De onde você parte

- `plans/backend/13-requisitos/README.md` (como ler uma linha; o estado é o título da seção em que a linha está) e a lista da parte 1, `mensagens-sinais-erros.md`, cuja seção "Atendidos" é o MODELO do que você escreve: "Falta: nada. Atendido na fatia F<n> (#<issue>): ..." com cada citação na forma `caminho:linha` seguida do trecho entre crases, e a prova (teste e e2e) no fim.
- O retorno do agente que fez a marcação das fatias F1 a F3, `plans/backend/13-levantamento/retornos/retorno-179-requisitos.md`: o critério que ele usou para "atendido" (o requisito inteiro, de ponta a ponta: catálogo, validação, interpretador, execução, tela e teste), para "parcial" e para dizer o que falta.
- Os retornos das fatias, na mesma pasta: `retorno-179-nucleo.md`, `retorno-180-nucleo.md`, `retorno-181-nucleo.md`, `retorno-179-execucao.md`, `retorno-180-execucao.md`, `retorno-181-execucao.md`, `retorno-179-painel.md`, `retorno-180-181-painel.md`, `retorno-182-nucleo.md`, `retorno-182-execucao.md` e, se existir, `retorno-182-painel.md`. A fonte final é o CÓDIGO da worktree: o retorno aponta onde olhar.
- O texto da especificação BPMN 2.0, somente leitura e fora do git, no checkout principal: `tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt` (as listas citam a linha dele). Use o caminho absoluto a partir da raiz do checkout principal; não escreva nada lá, e não cite esse caminho em arquivo do repositório.

## Tarefa 1: os requisitos da fatia F4 (mensagens), na lista da parte 1

Os 29 requisitos da F4 estão na linha "Requisitos" da F4, na seção 5 do desenho `plans/backend/13-partes/01-mensagens-sinais-erros.md`. Para cada um: leia o que a especificação exige, confira no código o que existe (núcleo, execução e, se já houver commit, painel e e2e) e ponha a linha na seção certa da lista (`Atendidos`, `Parciais` ou `Ausentes`), com as citações no modelo acima. Requisito que só fecha com outra fatia ou parte fica em `Parciais`, dizendo exatamente o que falta e em que fatia ou parte fecha. Reveja também os requisitos das F1 a F3 que estavam parciais "à espera da mensagem": se a F4 os completou, mudam de seção.

## Tarefa 2: nove elementos que o PR #229 entregou e as listas das partes 2, 4 e 5 dão como ausentes

Achado da conferência da parte 20. São 41 linhas, hoje na seção "Ausentes":

- `eventos-de-fim.md` (parte 5): `signalEndEvent` (01:01-181 a 184), `errorEndEvent` (01:01-224 a 227) e `escalationEndEvent` (01:01-238 a 241).
- `eventos-intermediarios.md` (parte 4): `Throwing escalation Intermediate Event` (01:01-234 a 237), `Catching signal Intermediate Event` (01:01-242 a 245) e `Throwing signal Intermediate Event` (01:01-246 a 249).
- `eventos-de-borda.md` (parte 2): `Non-interrupting Boundary escalation Intermediate Event` (01:01-228 a 233), `Boundary signal Intermediate Event` (01:01-250 a 254) e `Non-interrupting Boundary signal Intermediate Event` (01:01-255 a 260).

Para cada linha (o elemento e cada atributo listado: `id`, `name`, `attachedToRef`, `cancelActivity`, a definição de evento): confira no código da worktree se está atendido de ponta a ponta, parcial ou ausente, pelo MESMO critério da tarefa 1, e mova a linha para a seção certa, com as citações. Não presuma que as nove estão atendidas: o achado diz que foram entregues, e é você quem confere cada atributo. Na mesma leitura, confira as linhas vizinhas das três listas que falam de erro, escalação e sinal e que o PR #229 pode ter mudado (por exemplo, `Boundary error Intermediate Event`, 01:01-219 e 01:01-223, em "Parciais"), e acerte o texto de "Falta" onde ele ficou velho.

## Regras

- Nada deduzido, suposto ou pressuposto. Cada citação é `caminho:linha` com o trecho EXATO da linha; antes de terminar, rode o programa que confere as citações da lista da parte 1 (`python3 -I tmp/bpmn-13/realinha-lista.py`, na raiz da worktree; leia o cabeçalho dele para o uso) e escreva um conferidor igual para as outras três listas, ou adapte o mesmo por parâmetro, de modo que NENHUMA citação fique sem bater. Diga no retorno quantas citações cada lista tem e o resultado da conferência.
- As contagens acompanham: o título de cada seção (`## Ausentes (n)`, `## Parciais (n)`, `## Atendidos (n)`), a linha "Levantamento de 24/12/2026: ..." de cada lista (acrescente a frase da atualização, como a lista da parte 1 faz, sem apagar o levantamento original) e a linha de cada parte no plano `plans/backend/13-catalogo-de-nos-bpmn.md`, se ele repetir os números. A soma de cada lista não muda.
- Não mude a redação do que a especificação diz, a seção nem a linha citada do texto: só o estado, o "Falta" e as citações de código.
- Documentação em PT-BR com acentuação correta. Nenhuma menção a IA, assistente, agente ou ferramenta de geração. Nenhum caminho da máquina em arquivo do repositório.
- NÃO rode gradle, nx, pnpm, tsc, build nem teste. NÃO abra subagentes. NÃO faça commit, push nem PR; não crie nem edite issue. NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`): leia com Read e grep; edite com Edit e Write. Nunca apague com rm. Não use `cd` para subpastas.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-requisitos-listas.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada lista concluída: por lista, quantas linhas mudaram de seção (de onde para onde), a contagem antes e depois, as linhas que você esperava atender e ficaram parciais ou ausentes (com o motivo e a fatia ou parte em que fecham), cada decisão de critério (opções, escolhida, porquê), o resultado do conferidor de citações e o que não foi conferido. Devolva um resumo de até 30 linhas com o caminho do retorno.
