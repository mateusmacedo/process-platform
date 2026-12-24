# Pedido ao agente `adr-pacote-1b`

Aberto em 2026-12-24T19:06 (UTC). Descrição: ADRs: sinais e execução filha.

Projeto process-platform. Você trabalha SÓ na worktree (branch feat/GH-179-bpmn-errors), SÓ em arquivos de docs/adr/. É a segunda passada dos ADRs do primeiro pacote da entrega 13 (fatias F1 erros #179, F2 escalações #180 e F3 sinais #181): a primeira passada escreveu o ADR 0057 e revisou os 0039, 0043 e 0044 quando parte do código ainda não existia. Agora o código está completo e com commit, e três coisas precisam entrar.

O que fazer:

1. docs/adr/0057-eventos-mensagens-sinais-erros-e-escalacoes.md: a difusão do sinal entre execuções está na subseção de "decidido e ainda não implementado"; ela foi implementada. Mova para a "Decisão" e descreva o que o código faz, conferindo cada afirmação no código: onde ficam as inscrições (agregado `ProcessRun`, itens na tabela do `run`), como a escuta é projetada (`RunSubscriptions.of`), o fato `run.signal-thrown.v1` na outbox e no barramento até a `run-inbox`, a difusão às OUTRAS execuções do workspace (a própria é tratada pelo interpretador), a entrega por um sinal do Temporal por instância com identificador de entrega (sem repetição), o marcador `bpmn-signals`, e a entrada externa pelo serviço de integrações (`PUBLISH_SIGNAL`). Acrescente o marcador `bpmn-signals` onde o texto cita `bpmn-errors` e `bpmn-escalations`. Confira a tabela de posições e o parágrafo dos sinais dentro da execução contra o núcleo atual.
2. No mesmo 0057 (e no 0043, se ele descrever o erro que sobe da execução filha): a regra da falha de atividade na execução filha mudou depois da primeira passada. Hoje: a mãe informa à filha, ao iniciá-la, o que a cadeia de chamada captura de erro (`CaughtByCaller`, calculado por `CaughtByCaller.around` no plano da mãe e levado em `RunInput`); a falha definitiva de uma atividade sem captura na filha sobe só quando a cadeia captura aquele código, e nos outros casos abre o incidente `activity-failed` na atividade, com nova tentativa, como numa execução comum; o erro lançado por evento de Fim continua subindo sempre. Confira em packages/process-graph (`CaughtByCaller.java`, `RunErrors.java`, `RunLevel.java`) e em apps/backend/run/worker (`RunInput.java`, `InterpreterWorkflow.java`) e escreva o que o código faz.
3. docs/adr/0048-*.md: o tipo novo de entrada `PUBLISH_SIGNAL` (sem quadro nem coluna; a carga com o nome do sinal e valores opcionais, sem referência de arquivo; o identificador da entrega). Confira em apps/backend/integration (core, aplicação e openapi) e em packages/contracts (os esquemas e exemplos novos), e atualize o texto no lugar, no padrão do arquivo.
4. docs/adr/README.md, se o título ou o resumo de algum ADR mudar.

Fontes para ler antes (além do código): os retornos em plans/backend/13-levantamento/retornos/ (retorno-181-nucleo.md, retorno-181-execucao.md, retorno-179-d14-nucleo.md e retorno-pacote1-adr.md, que é o da primeira passada e lista exatamente estas pendências) e as entradas de 24/12 a partir das 15:30 em plans/backend/13-relatorio-de-decisoes.md. O desenho está em plans/backend/13-partes/01-mensagens-sinais-erros.md; onde o desenho e o código divergem, vale o código (divergências já conhecidas: `structureRef` no sinal; um sinal do Temporal por instância, e não um update por ativação; a escalação da filha entregue no lançamento).

Regras (definições do mantenedor):

- Nada deduzido, suposto ou pressuposto: cada afirmação do ADR sobre o código é conferida no código desta worktree antes de ser escrita. O que não conseguir conferir, não escreva como fato: diga no retorno.
- Formato dos ADRs do repositório (docs/adr/TEMPLATE.md e docs/adr/README.md): o ADR descreve o que está em vigor; a revisão é feita no lugar, sem adendo datado; não remova seção. PT-BR com acentuação correta, linguagem simples e direta. Nomes de código entre crases. Nenhuma menção a IA, assistente, agente ou ferramenta de geração. ADR não cita plano nem rascunho.
- Arquivos que você pode alterar: SÓ docs/adr/**. Outro agente edita apps/frontend agora; não toque em mais nada.
- Não faça commit, push nem PR; não crie issue; não abra subagentes. Não rode gradle, nx, tsc nem testes. Pode rodar no fim só `pnpm exec biome format --write docs/adr` e `node tools/ai/check-legacy-name.mjs`.
- Nunca apague arquivo com rm (use trash). Encerre o turno só com o retorno gravado.

Retorno: grave em scratchpad/retorno-pacote1-adr-b.md (arquivos alterados; cada decisão sua com opções, escolhida, porquê e fonte; divergências entre desenho e código que encontrou; o que não conferiu) e devolva um resumo de até 20 linhas com o caminho.
