# ADR 0017: Diagrama da execução em `/processos/execucao`

- **Status**: Aceito; revisto em 11/12/2026, na entrega 03: o diagrama e a lista leem as execuções do serviço `run`, pelo `runId`, e o painel deixou de calcular o estado das etapas.
- **Data**: 2026-11-26

## Contexto

Um card do quadro (`/quadro`) pode seguir um processo desenhado no editor (`/processos`), e quem acompanha o card precisa ver o diagrama com a etapa atual destacada. O diagrama reaproveita os blocos e as conexões do editor, que são do React Flow.

Duas regras já valiam:

- O React Flow é restrito ao editor de processos ([ADR 0016](./0016-react-flow-no-editor-de-processos.md)): os 20 pacotes transitivos dele só carregam na rota `/processos`.
- `quadro` e `processos` não se importam, em nenhum sentido. Os dois dependem só de `src/shared/process`, que guarda o que eles dividem (o catálogo, a decisão de tarefa, os pedidos à execução e os tipos do diagrama), sem React Flow.

Mostrar o diagrama dentro do painel do card quebraria as duas: o quadro passaria a importar o editor e a carregar o React Flow, mesmo com carregamento dinâmico.

## Decisão

- O diagrama da execução fica na página **`/processos/execucao?run=<runId>`**, dentro da rota do editor e fora do quadro. O viewer somente leitura (`processos/viewer`) usa o React Flow e os blocos do editor, e marca cada bloco pelo endereço da etapa: os passos que o serviço `run` devolve têm o id do bloco do desenho (com os subprocessos separados por `/`).
- O card tem um link "Ver diagrama da execução", e não um diagrama embutido. A página traz o nome do processo e a versão, a situação, a última mudança e, para quem tem `executions:manage`, os pedidos de pausar, retomar e cancelar.
- **A página lê da API** ([ADR 0023](./0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)): a execução no serviço `run` (`GET .../runs/{runId}` e a linha do tempo, `GET .../runs/{runId}/timeline`) e o desenho da versão dela no serviço `process`. O estado de cada etapa vem pronto do `run` (`stepStates`, calculado pelo interpretador a cada passo e gravado na projeção): concluída, em curso, esperando numa junção, as saídas percorridas e o andamento de um Laço ou de um "Para cada" (`progress`, mostrado como "2 de 3 passagens" ou "2 de 5 itens"), na mesma forma da simulação do `process`; o painel não calcula estado de etapa nenhum. Na execução gravada antes desse campo, o diagrama marca só a etapa resolvida (fato `run.step-decided.v1`) e a etapa em curso (`activations`). O `404` do `run` (execução de outro workspace, ou com o início ainda pendente) vira o aviso de que a execução não está no espaço.
- A página lê o `run` do endereço no navegador, como o quadro lê o card do endereço, e por isso a rota continua estática.
- Sem `run`, que é como o item "Execuções" do menu a abre (com `executions:read`), a mesma rota lista as execuções do workspace pelo serviço `run` (`GET .../runs?state=`), filtradas pela situação no serviço, e cada linha leva ao diagrama da execução.
- Alternativas descartadas:
  - diagrama no painel do card, com `next/dynamic`: leva o React Flow e o código do editor para a rota do quadro;
  - desenho próprio no quadro, em SVG, sem o React Flow: duplica o desenho dos blocos e deixa o diagrama diferente do editor;
  - promover os blocos do editor para `src/shared`: é o gatilho de revisão do ADR 0016, e um viewer que mora em `/processos` não precisa disso.

## Consequências

- **Ganhos**: a rota do quadro continua sem o React Flow; editor e execução têm um desenho só; o quadro e o editor seguem independentes, ligados só pelo `runId` no endereço.
- **Custos e riscos**: ver o diagrama tira o usuário do quadro. A vista é a situação de um momento, não acompanha a execução ao vivo; ela é relida quando a pessoa volta para a aba e depois de cada pedido. Na execução gravada antes do `stepStates`, as etapas atravessadas sozinhas (início, junção, decisão automática) e a espera numa junção ficam sem marca; a linha do tempo é lida até 10 páginas.
- **Gatilho de revisão**: necessidade de diagrama ao vivo dentro do card, ou um segundo lugar fora de `/processos` que precise do viewer.
