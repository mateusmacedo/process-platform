# ADR 0017: Diagrama da execução em `/processos/execucao`

- **Status**: Aceito; revisto em 11/12/2026, na entrega 03: o diagrama e a lista leem as execuções do serviço `run`, pelo `runId`, e o painel deixou de calcular o estado das etapas; revisto em 13/12/2026, na entrega 06: o diagrama mostra a execução filha, as esperas novas das etapas (temporizador, sinal, intervenção, filha e compensação) e a pausa solicitada; revisto em 19/12/2026, na entrega 11: a execução migrada entre versões mostra a execução de origem e a de destino, ligadas pelos links "Migrada de" e "Migrada para", com a versão de cada uma ([ADR 0049](./0049-migracao-de-execucoes-entre-versoes.md)).
- **Data**: 2026-11-26

## Contexto

Um card do quadro (`/quadro`) pode seguir um processo desenhado no editor (`/processos`), e quem acompanha o card precisa ver o diagrama com a etapa atual destacada. O diagrama reaproveita os blocos e as conexões do editor, que são do React Flow.

Duas regras já valiam:

- O React Flow é restrito ao editor de processos ([ADR 0016](./0016-react-flow-no-editor-de-processos.md)): os 20 pacotes transitivos dele só carregam na rota `/processos`.
- `quadro` e `processos` não se importam, em nenhum sentido. Os dois dependem só de `src/shared/process`, que guarda o que eles dividem (o catálogo, a decisão de tarefa, os pedidos à execução e os tipos do diagrama), sem React Flow.

Mostrar o diagrama dentro do painel do card quebraria as duas: o quadro passaria a importar o editor e a carregar o React Flow, mesmo com carregamento dinâmico.

## Decisão

- O diagrama da execução fica na página **`/processos/execucao?run=<runId>`**, dentro da rota do editor e fora do quadro. O viewer somente leitura (`processos/viewer`) usa o React Flow e os blocos do editor, e marca cada bloco pelo endereço da etapa: os passos que o serviço `run` devolve têm o id do bloco do desenho (com os subprocessos separados por `/`). O `/` vale só para o subprocesso desenhado no próprio bloco, que roda embutido na mesma execução; o subprocesso que chama uma versão publicada é uma execução filha, com `runId`, diagrama e linha do tempo próprios ([ADR 0043](./0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)).
- O card tem um link "Ver diagrama da execução", e não um diagrama embutido. A página traz o nome do processo e a versão, a situação, a última mudança e, para quem tem `executions:manage`, os pedidos de pausar, retomar e cancelar. A pausa é em duas fases: enquanto ela é só solicitada (`lifecycle` `active` com `pending.kind` `pause`), o selo diz "Pausa solicitada", e a execução só fica "Pausada" no ponto seguro. A execução filha mostra o link "Execução mãe" e o selo "Execução filha", não oferece pausar nem retomar (o `run` responde `409 run_is_child`: a pausa e a retomada valem na mãe, e as filhas acompanham) e cancela, o que abre uma intervenção na mãe. A execução migrada **não** é filha: a antiga (fechada com a causa `migrated`) mostra "Migrada para a versão M" com o link para a nova, a nova mostra "Migrada da versão N" com o link para a antiga, e as duas seguem as regras normais de uma execução (pausar e retomar valem na nova), sem o selo nem o bloqueio da filha; o diagrama de cada uma lê o desenho da versão dela.
- **A página lê da API** ([ADR 0023](./0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)): a execução no serviço `run` (`GET .../runs/{runId}` e a linha do tempo, `GET .../runs/{runId}/timeline`) e o desenho da versão dela no serviço `process`. O estado de cada etapa vem pronto do `run` (`stepStates`, calculado pelo interpretador a cada passo e gravado na projeção): concluída, em curso, esperando numa junção, as saídas percorridas e o andamento de um Laço ou de um "Para cada" (`progress`, mostrado como "2 de 3 passagens" ou "2 de 5 itens"), na mesma forma da simulação do `process`; o painel não calcula estado de etapa nenhum. Na execução gravada antes desse campo, o diagrama marca só a etapa resolvida (fato `run.step-decided.v1`) e a etapa em curso (`activations`). O `404` do `run` (execução de outro workspace, ou com o início ainda pendente) vira o aviso de que a execução não está no espaço.
- **As esperas das etapas em curso** vêm da lista `activations` do `run` (`waiting`), e o painel do bloco ganha uma seção por espera, sem calcular nada: o temporizador (`time`, seção "Temporizador", com o vencimento), o sinal (`signal`, seção "Sinal", com o evento esperado, o prazo e a ação "Registrar sinal" para quem tem `executions:manage`), a intervenção (`incident`, seção "Intervenção", com a causa e o link para a tela "Intervenções"), a execução filha (`child`, seção "Execução filha", com o estado da filha e o link para o diagrama dela) e a compensação (seção "Compensação", na etapa original). A tarefa de compensação (`compensationOf`) não marca a etapa original como em curso, porque ela já foi concluída; com a compensação aberta, a execução em cancelamento mostra "Desfazendo etapas". O diagrama da mãe não lê o `stepStates` da filha: o bloco do subprocesso leva à execução filha, que tem o diagrama dela.
- **O diagrama da execução também imprime em folhas**, pela mesma janela do editor ([ADR 0016](./0016-react-flow-no-editor-de-processos.md)), com as marcas da execução de quando a janela abriu. A simulação, que já é uma janela, não oferece a impressão.
- **A altura do diagrama tem mínimo**: a partir de 992 px de largura, o diagrama ocupa a altura que sobra na página, com o mínimo de 24rem; quando a janela não comporta, quem rola é a página. A simulação tem o mesmo mínimo.
- A página lê o `run` do endereço no navegador, como o quadro lê o card do endereço, e por isso a rota continua estática.
- Sem `run`, que é como o item "Execuções" do menu a abre (com `executions:read`), a mesma rota lista as execuções do workspace pelo serviço `run` (`GET .../runs?state=`), filtradas pela situação no serviço, e cada linha leva ao diagrama da execução.
- Alternativas descartadas:
  - diagrama no painel do card, com `next/dynamic`: leva o React Flow e o código do editor para a rota do quadro;
  - desenho próprio no quadro, em SVG, sem o React Flow: duplica o desenho dos blocos e deixa o diagrama diferente do editor;
  - promover os blocos do editor para `src/shared`: é o gatilho de revisão do ADR 0016, e um viewer que mora em `/processos` não precisa disso.

## Consequências

- **Ganhos**: a rota do quadro continua sem o React Flow; editor e execução têm um desenho só; o quadro e o editor seguem independentes, ligados só pelo `runId` no endereço.
- **Custos e riscos**: ver o diagrama tira o usuário do quadro; o diagrama da mãe não mostra o interior da filha, e ver as etapas dela é abrir a execução filha. A vista é a situação de um momento, não acompanha a execução ao vivo; ela é relida quando a pessoa volta para a aba e depois de cada pedido. Na execução gravada antes do `stepStates`, as etapas atravessadas sozinhas (início, junção, decisão automática) e a espera numa junção ficam sem marca; a linha do tempo é lida até 10 páginas.
- **Gatilho de revisão**: necessidade de diagrama ao vivo dentro do card, ou um segundo lugar fora de `/processos` que precise do viewer.
