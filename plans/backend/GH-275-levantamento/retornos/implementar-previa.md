# Retorno: escrita da prévia organizada (31/12/2026)

Pedido: [implementar-374.md](../pedidos/implementar-374.md).

Implementei a parte "previa" (entrada 164) na worktree GH-275, sem commit nem push.

O que muda:

- Com a geração terminada e sem pergunta pendente, a prévia aparece organizada, pela mesma função que o aplicar usa (`describedLevel`). Com pergunta pendente e durante a chegada, os blocos ficam em coluna.
- A câmera enquadra o desenho inteiro quando a geração termina, e de novo se os blocos da proposta pronta mudam. Se a pessoa mexeu na câmera, nada se move.
- Entre rodadas de perguntas, o desenho anterior fica à vista até a primeira parte nova, fora da proposta, sem poder ser aplicado. Cancelar, falhar ou editar à mão o retira.
- "Saíram da proposta" só aparece com a geração terminada.

Validação: depois da última mudança de comportamento (em `canvas-preview.ts`), passaram sozinhos `description-arrival` (hoje 15 testes), `use-preview-camera` (9), `description-screen` (25), `description-changes` (6), `description-resume` (7), `description-resume-unsaved` (2) e `description-stalled` (2). Depois disso só mudaram comentários, o teste de chegada (rodado de novo, 15 passaram) e o e2e. Antes da simplificação em `canvas-preview.ts`, mas já com a implementação, passaram `use-apply-proposal` (15), `proposal-fields` (14), `proposal-changes` (4), `use-resumable-description` (12), `described-level` (2), `use-proposal-selection` (4) e `process-canvas.spec` (3), e não os rodei outra vez. Rodei também `biome check`, só leitura, pelo `heavy-run`, nos meus arquivos; a única falha de formatação foi corrigida à mão.

Carga da máquina: houve um build nativo e um Vitest de outra worktree (GH-323), com load entre 10 e 19 em 8 CPUs. Esperei cerca de 20 minutos, sem a carga cair, e rodei um arquivo por vez com `--maxWorkers=1`. Na primeira rodada de falha esperada, o teste de chegada estourou o limite de 5 s; repeti com `--testTimeout=60000`. As rodadas finais passaram com o limite padrão.

Para o relatório de decisões: a entrada 164 já cobre a revisão de E14 e da decisão 152. As escolhas abaixo ainda não estão lá.

## Arquivos

- apps/frontend/backoffice/src/app/(painel)/processos/description/canvas-preview.ts
- apps/frontend/backoffice/src/app/(painel)/processos/description/use-preview-drawing.ts
- apps/frontend/backoffice/src/app/(painel)/processos/description/use-description-flow.ts
- apps/frontend/backoffice/src/app/(painel)/processos/description/use-preview-canvas.ts
- apps/frontend/backoffice/src/app/(painel)/processos/description/described-level.ts
- apps/frontend/backoffice/src/app/(painel)/processos/description/proposal-panel.tsx
- apps/frontend/backoffice/src/app/(painel)/processos/process-canvas.tsx
- apps/frontend/backoffice/src/app/(painel)/processos/description/use-preview-camera.spec.ts
- apps/frontend/backoffice/src/app/(painel)/processos/description/description-arrival.spec.tsx
- apps/frontend/backoffice-e2e/src/process-description.spec.ts

## Testes

- `use-preview-camera.spec.ts`: enquadra o desenho inteiro quando a geração termina. Antes: Falhou: fitView com 0 chamadas. Depois: Passou.
- `use-preview-camera.spec.ts`: enquadra de novo quando os blocos da proposta pronta mudam, e não quando só os dados mudam. Antes: Falhou: fitView com 0 chamadas. Depois: Passou.
- `use-preview-camera.spec.ts`: não enquadra a geração terminada depois que a pessoa mexe. Antes: Não falhou: é guarda, já passava antes. Depois: Passou.
- `description-arrival.spec.tsx`: é organizada no mesmo lugar em que o aplicar a deixa. Antes: Falhou: a prévia em translate(0px) e o aplicado em translate(48px). Depois: Passou.
- `description-arrival.spec.tsx`: com pergunta pendente fica em coluna, como chegou. Antes: Não falhou: é guarda. Depois: Passou.
- `description-arrival.spec.tsx`: mantém o desenho anterior até a primeira parte nova. Antes: Falhou: 0 blocos onde se esperavam 4. Depois ajustei a espera da segunda parte para until(). Depois: Passou.
- `description-arrival.spec.tsx`: não deixa aplicar o desenho anterior, que some quando o pedido é cancelado. Antes: Falhou na retenção (0 blocos onde se esperavam 4), e não na asserção do aplicar. Depois: Passou.
- `description-arrival.spec.tsx`: não deixa aplicar o desenho anterior, que some quando o pedido seguinte falha. Antes: Não falhou: é guarda. Depois ganhou a asserção dos 4 blocos retidos antes da falha, que não foi vista falhar. Depois: Passou.
- `description-arrival.spec.tsx`: descarta o desenho anterior quando a pessoa edita à mão. Antes: Não falhou: é guarda (o estouro da primeira rodada era erro do próprio teste, que usava pressNow com relógio falso). Ganhou depois a asserção dos 4 blocos retidos. Depois: Passou.
- `description-arrival.spec.tsx`: só diz o que saiu da proposta com a geração terminada. Antes: Falhou: o parágrafo aparecia durante o vazio. Confirmado de novo tirando `finished &&` por uma rodada e restaurando. Depois: Passou.
- `description-arrival.spec.tsx`: cresce um bloco por vez, e cada um fica onde nasceu (existente, alterado). Antes: Falhou depois da implementação (translate(0px) virou translate(48px)): o `watched` termina a geração, e os quadros finais agora vêm organizados. Depois: Passou, agora com `arriving`, sem `finish`.
- `description-arrival.spec.tsx`: não move nenhum bloco enquanto revela uma proposta já terminada no serviço. Antes: Não falhou: é guarda, escrita depois do código para cobrir o caso que o teste anterior deixou de cobrir. Depois: Passou.
- `process-description.spec.ts (e2e)`: D-01: todos os blocos à vista antes de aplicar (trecho acrescentado). Antes: Não rodado. Depois: Não rodado.

## Decisões

- Em que pedido o desenho anterior fica retido? Opções: 1) Em todo ask(), como no desenho: nunca há canvas vazio, mas um pedido com texto novo mostraria o desenho do pedido antigo. 2) Só ao responder as perguntas: segue o texto da entrada 164; um pedido novo começa limpo. Escolhida: 2, só na resposta das perguntas. Por quê: A entrada 164 fala em 'entre rodadas de perguntas'.
- Enquadrar também a rodada pronta que tem pergunta pendente, ainda em coluna? Opções: 1) Enquadrar sempre que a geração termina: a pessoa vê o que chegou. 2) Enquadrar só a prévia organizada: menos movimento entre rodadas. Escolhida: 1, como no desenho do retorno de levantamento. Por quê: A câmera parada nos últimos blocos é o mesmo problema nas rodadas com pergunta. A entrada 164 junta 'organizar' e 'enquadrar' no caso sem pergunta, então vale confirmar essa leitura.
- O teste 'cresce um bloco por vez' quebrou com a organização no fim. O que fazer? Opções: 1) Observar sem `finish` e acrescentar um teste da revelação de proposta já terminada, só até o quarto bloco. 2) Mudar o `watched` comum: afetaria o teste do foco, que depende do fim. 3) Afrouxar a asserção de lugar: perderia a garantia. Escolhida: 1. Por quê: A regra que o teste provava mudou com a entrada 164 só no fim da geração; a garantia de que nada se move durante a chegada continua provada nos dois caminhos.
- Quando mostrar 'Saíram da proposta'? Opções: 1) Só com a geração terminada (`finished`). 2) Como antes, o que enche a lista durante o vazio e a esvazia aos poucos. Escolhida: 1. Com falha no meio da geração, a lista também não aparece. Por quê: Está no pedido; numa falha, a lista mostraria o que apenas não chegou.
- Como obter o nível desenhado em canvasPreviewOf? Opções: 1) `graphAt` sobre o documento desenhado, que pede um caminho reserva nunca usado. 2) `levelGraph`, que já devolve o grafo do nível aberto. Escolhida: 2. Por quê: Reusa a função do editor e não deixa ramo morto.

## Não testado

- typecheck (tsc) e lint do Nx.
- e2e, inclusive o trecho novo de toBeInViewport. Só ele cobre o fitView real logo depois da reorganização, porque o jsdom usa o React Flow simulado.
- Nada foi conferido na tela.
- Raias: `preview?.lanes` no process-canvas não tem teste; também não conferi se 'Descrever processo' é oferecido num nível com raias e sem blocos. Redimensionar uma raia durante a prévia parte agora das larguras da prévia e, como antes, descarta a proposta ao editar.
- Estabilidade das dependências de useActivityChoices: a única evidência é não ter havido laço de renderização nos testes.
- Os specs de model/ e os demais de lógica pura da pasta description não foram rodados, porque a mudança não os toca. Os specs de assisted-rule e expectations, fora da pasta, também não.
- Cobertura e Sonar.

## Revisão

Sem achado alto. Revisão só por leitura: não rodei testes, typecheck nem e2e.

O que a leitura confirmou:

- **Proposta velha entre rodadas:** o desenho retido não pode ser aplicado, porque sem partes `hasProposal` é falso e o `Review` não aparece. Ele sai da tela ao cancelar, ao ficar obsoleto, na edição à mão e na falha sem partes.
- **Laço de render ou de câmera:** não achei. O `sameIds` impede o `fitView` a cada render.
- **Bloco que se move na chegada:** a organização só acontece em `ready` e sem pergunta pendente.
- **Prévia e aplicar:** usam o mesmo `describedLevel`, e o "Aplicar" fica desabilitado fora de `ready`.
- **Movimento reduzido:** o `fitView` não tem duração, e o `setCenter` respeita a preferência.
- **Testes:** nenhum foi enfraquecido. A troca de `watched` por `arriving` no teste de crescimento se justifica, e o teste novo mantém a garantia até o quarto bloco. Os testes que o autor marcou como guarda são de fato guardas.

Risco que fica em aberto: só o e2e prova o `fitView` real logo depois da reorganização, e ele não foi rodado. Além disso, `toBeInViewport()` aceita qualquer fração visível do bloco; `{ ratio: 1 }` tornaria a prova mais forte.

- médio: `apps/frontend/backoffice/src/app/(painel)/processos/description/use-preview-canvas.ts:127`. O enquadramento novo (`settled`) só respeita `moved`, e `moved` não vê o zoom pelos botões de `Controls` nem o arraste ou a roda no `MiniMap` (`process-canvas.tsx:202-203`). Esses movimentos são feitos por código no `@xyflow` 13.0.2 e não chamam o `onMoveStart`: o início do d3 sai cedo quando `!sourceEvent`. A mesma limitação já valia para o enquadramento ao fim da prévia; agora ela atinge a pessoa enquanto revisa a proposta. Cenário: Durante a chegada, a pessoa amplia com o botão "+" para ler um bloco. A geração termina e a câmera salta para o desenho inteiro. Depois ela amplia de novo pelos botões e desmarca um bloco na lista: os ids mudam e a câmera salta outra vez. Isso contraria o "se a pessoa mexeu na câmera, nada se move". O teste "não enquadra a geração terminada depois que a pessoa mexe" só cobre `markMoved` com um `MouseEvent`. Correção: Marcar `moved` também nas ações da pessoa que não passam pelo `onMoveStart`: `onZoomIn` e `onZoomOut` em `Controls`, e o ponteiro e a roda sobre o `MiniMap` (por exemplo `onPointerDown`/`onWheel` num contêiner dele). Acrescentar um teste pelo botão de zoom.
- baixo: `apps/frontend/backoffice/src/app/(painel)/processos/description/proposal-panel.tsx:195`. `finished` é `phase === 'ready'`, e isso inclui a proposta parada (`suggestion.partial`). A lista "Saíram da proposta" passa a mostrar o que só não chegou, o mesmo motivo pelo qual o autor a escondeu na falha. Cenário: Na segunda rodada, a pessoa usa "Parar" depois do primeiro bloco. A tela diz "Parado: a proposta está incompleta" e, junto, "Saíram da proposta: Informar pedido, Aprovação Diretoria, Fim", embora esses blocos não tenham sido descartados pela resposta. Correção: Condicionar a `finished && !suggestion.partial && removed.length > 0` e cobrir com um teste de parada na segunda rodada.
- baixo: `apps/frontend/backoffice/src/app/(painel)/processos/process-canvas.tsx:197`. As raias agora são as da prévia organizada, com larguras ajustadas pelo `autoLayout`, mas as alças continuam ligadas a `editor.resizeLane` (linha 198). O `LaneResizer` envia a largura absoluta `lane.width + deslocamento`, calculada sobre a raia da prévia, e ela é gravada na raia do rascunho. Cenário: A pessoa tem raias sem blocos e descreve o processo. A prévia pronta alarga uma raia e ela arrasta a alça em um passo de grade. A raia do rascunho recebe a largura da prévia mais o passo, e não a dela mais o passo. A edição torna a proposta obsoleta, e sobra no desenho da pessoa uma largura que ela não escolheu. Correção: Não passar `onResizeLane` enquanto houver prévia (`onResizeLane={preview ? undefined : editor.resizeLane}`), com um teste no `process-canvas`.
