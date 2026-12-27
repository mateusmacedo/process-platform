# Pedido ao agente `requisitos-inicios`

Descrição: acertar as listas de requisitos do Início por evento, dos gateways e da chamada de outro processo com o que o pacote D entregou, com citação conferida.

Aberto em: 27/12/2026 09:55, na worktree `.claude/worktrees/GH-185` (branch `feat/GH-198-start-events`). O código está todo em commit. Outra pessoa da sessão envia o PR e pode corrigir código enquanto você trabalha: você só LÊ código, e cita o que tem commit (`git show HEAD:<caminho>`).

Você trabalha SÓ nessa worktree e SÓ nestes arquivos: `plans/backend/13-requisitos/inicio-por-evento.md`, `plans/backend/13-requisitos/gateways.md`, `plans/backend/13-requisitos/chamada-e-globais.md`, a linha de contagem dessas três partes no plano `plans/backend/13-catalogo-de-nos-bpmn.md` e o seu retorno. NENHUM arquivo de código muda.

Definição do mantenedor (25/12/2026): nenhuma issue nova; o que for descoberto é relatado no retorno, para ser feito nesta entrega.

## De onde você parte

- `plans/backend/13-requisitos/README.md` (como ler uma linha; o estado é o título da seção em que a linha está) e a seção "Atendidos" de `plans/backend/13-requisitos/eventos-intermediarios.md`, que é o MODELO: "Falta: nada. Atendido na ... (#<issue>): ..." com cada citação na forma `caminho:linha` seguida do trecho entre crases, e a prova (teste e e2e) no fim.
- O pedido e o retorno da mesma tarefa no pacote anterior: `plans/backend/13-levantamento/pedidos/requisitos-listas.md` e `plans/backend/13-levantamento/retornos/retorno-requisitos-listas.md`. Use os mesmos critérios de "atendido" (de ponta a ponta: catálogo, validação, interpretador, execução, tela e teste), "parcial" e "ausente".
- O corte de escopo do mantenedor: `plans/backend/13-levantamento/proposta-de-escopo.md`.
- Os retornos `plans/backend/13-levantamento/retornos/retorno-inicios-nucleo.md`, `retorno-inicios-quadro.md`, `retorno-inicios-painel.md` e `retorno-inicios-execucao.md`, e os desenhos `plans/backend/13-partes/03-inicio-por-evento.md` e `07-e-12-gateway-de-eventos-e-chamada.md`. A fonte final é o CÓDIGO: o retorno aponta onde olhar.
- O texto da especificação BPMN 2.0, somente leitura, no checkout principal: `tmp/bpmn-13/bpmn-spec/` (as listas citam a linha dele). Não cite esse caminho em arquivo do repositório.

## Tarefa

1. **`inicio-por-evento.md`**: os 51 requisitos das issues #198, #199, #200 e #201.
   - #198: 01:01-108, 01:01-109, 01:01-110, 01:01-321, 01:01-322, 01:01-323, 01:01-578, 01:01-599, 10:10-033, 10:10-055, 10:10-057, 10:10-058, 10:10-059, 10:10-060, 10:10-064, 10:10-066, 10:10-067, 10:10-071, 10:10-134, 10:10-310, 10:10-312, 11:11-087, 11:11-088, 11:11-089.
   - #199: 01:01-122, 01:01-123, 01:01-124, 01:01-125, 10:10-076, 10:10-316, 11:11-078, 11:11-086.
   - #200: 01:01-177, 01:01-178, 01:01-179, 01:01-180, 10:10-082, 10:10-083.
   - #201: 01:01-114, 01:01-115, 01:01-116, 01:01-117, 01:01-376, 01:01-377, 01:01-378, 01:01-379, 01:01-380, 01:01-381, 10:10-073, 10:10-303, 10:10-304.
     Um id que mora em outra lista (Conversation, Collaboration) fica lá: diga no retorno qual e em que lista, com o estado que o código prova, sem editar a outra lista.
2. **`gateways.md`**: o que é do gateway baseado em eventos que NÃO inicia o processo (#162). O gateway complexo e o que inicia o processo saíram do escopo.
3. **`chamada-e-globais.md`**: a passagem de dados na chamada (#167). As tarefas globais saíram do escopo.

Para cada requisito: leia o que a especificação exige, confira no código (núcleo, execução, painel e e2e) e ponha a linha na seção certa, com as citações no modelo. O que saiu pelo corte ou depende de outra issue continua em `Parciais` ou `Ausentes` com o destino escrito ("fora do escopo pelo corte de 25/12/2026", ou a issue em que fecha). Não presuma que está atendido.

## Regras

- Nada deduzido, suposto ou pressuposto. Cada citação é `caminho:linha` com o trecho EXATO da linha. Antes de terminar, rode `python3 -I tmp/bpmn-13/realinha-lista.py <lista.md>` nas três listas (leia o cabeçalho dele) e não deixe NENHUMA citação sem bater. Confira também que cada nome de teste citado existe.
- As contagens acompanham: o título de cada seção, a linha "Levantamento de 24/12/2026: ..." de cada lista (acrescente a frase da atualização, sem apagar o original) e a linha de cada parte no plano, se ele repetir os números. A soma de cada lista não muda.
- Não mude a redação do que a especificação diz: só o estado, o "Falta" e as citações.
- Documentação em PT-BR com acentuação correta. Nenhuma menção a IA, assistente, agente ou ferramenta de geração nas listas. Nenhum caminho da máquina em arquivo do repositório.
- NÃO rode gradle, nx, pnpm, tsc, build nem teste. NÃO abra subagentes. NÃO faça commit, push nem PR; não crie nem edite issue. NÃO chame ferramenta `mcp__serena__*`: leia com Read e grep, edite com Edit e Write. Nunca apague com rm. A saída de comando acima de 4 KB é cortada: leia em faixas curtas.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado; vaga em fila de validação se espera no próprio comando.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-requisitos-inicios.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada lista concluída:

- por issue, quantos requisitos ficaram atendidos, parciais e ausentes, e cada id que NÃO ficou atendido, com o motivo;
- **o que falta e cabe nesta entrega** (o requisito está no escopo e o código não o cumpre): com o arquivo e a linha, em lista separada e no topo;
- por critério de aceite das seis issues, inclusive os de "Observabilidade" (`tmp/bpmn-13/pacote-d/<número>.md`), a prova: classe e método de teste, ou "sem prova";
- a contagem de cada lista antes e depois, cada decisão de critério (opções, escolhida, porquê), o resultado do conferidor e o que não foi conferido.

Devolva um resumo de até 30 linhas com o caminho do retorno.
