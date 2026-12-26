# Pedido ao agente `fluxo-e-fins-nucleo`

Descrição: núcleo dos eventos intermediários (parte 4) e dos eventos de fim (parte 5) da entrega 13, issues #208, #209, #210, #211, #215, #216, #217, #218, #220 e #221.

Escrito em: 25/12/2026 19:42. Revisto às 23:27: o núcleo do ciclo (#191) já está na branch do pacote B.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu. O seu resultado entra no pacote C, um PR só com as dez issues. Sua camada é o NÚCLEO: o grafo, o documento, o interpretador puro, a validação, a simulação e a API do `process`. A execução (`run`) e o painel são de outros agentes, a partir do seu retorno.

Escopo (definição do mantenedor de 25/12/2026): o que tem uso prático num processo interno de empresa. Ficam o marco, a escalação, a mensagem, o sinal e o tempo no meio do fluxo, e os fins de término, mensagem, erro, escalação, sinal e simples. Não crie nada de captura condicional (I5), Link (I6), vários gatilhos (I7 e T4), Cancel, compensação e Transaction (T7) nem coreografia (T8): estão na milestone 32 ou fora.

## De onde você parte

Leia INTEIROS, antes de escrever:

- os retornos do núcleo da borda e do ciclo, em `plans/backend/13-levantamento/retornos/` (`retorno-borda-nucleo.md` e `retorno-ciclo-nucleo.md`): `TimerEventDefinition`, `TimerCycle`, `RunClocks`, a validação do tempo e a semântica 5;
- os retornos do núcleo da parte 1 (`retorno-182-nucleo.md`, `retorno-183-nucleo.md` e `retorno-184-nucleo.md`, e os das #179 a #181, se existirem na pasta): boa parte das partes 4 e 5 já foi feita ali;
- os desenhos, `plans/backend/13-partes/04-eventos-intermediarios.md` (seção 3 e as fatias I1, I2, I3, I4 e I8) e `plans/backend/13-partes/05-eventos-de-fim.md` (seção 3 e as fatias T1, T2, T3, T5 e T6). Vale sempre a opção recomendada, inclusive nas decisões que o desenho marca como do mantenedor: ele mandou adotar os caminhos recomendados;
- as dez issues, em `tmp/bpmn-13/pacote-c/<número>.md` da worktree `.claude/worktrees/GH-185` do checkout principal (somente leitura). A #215 tem uma seção "Escopo reduzido" que vale sobre o resto do corpo dela;
- os ADRs 0019, 0029, 0039, 0040, 0041, 0049 e 0057 e as rules `services-java` e `services-errors`.

ATENÇÃO: os desenhos foram escritos contra a `main` de 24/12, antes da parte 1. A PRIMEIRA entrega é a tabela do que já existe, requisito a requisito das dez fatias na sua camada, com arquivo e linha, provada pelo caso da suíte de conformidade quando houver. O que já está pronto não se reescreve: diga qual teste prova, e acrescente só o caso que faltar.

## Entregue, nesta ordem (grave o retorno a cada item)

1. **A tabela do que já existe**, com o que falta por issue.
2. **#208**: o lançamento sem gatilho (o marco, D05, opção A) e a escalação no meio do fluxo, com o fato que cada um registra (D11).
3. **#209 e #210**: a mensagem e o sinal no fluxo normal, captura e lançamento, no que ainda faltar.
4. **#211**: o temporizador do fluxo com `TimerEventDefinition` (data, duração e ciclo; o ciclo dispara uma vez, na próxima ocorrência depois da chegada, D12). O bloco `timer` e o prazo embutido no `wait-event` (D07) no formato antigo continuam lidos e executados.
5. **#216**: o fim de término. Encerra tudo o que está em curso no nível dele, sem compensar nem tratar evento; dentro do subprocesso, o nível de fora segue (D02); a execução terminada aparece como tal, sem quebrar quem consome (D03); a execução filha segue o que o bloco escolheu (D04); término e caminho paralelo no mesmo passo (D14).
6. **#217 e #218**: os fins de mensagem com dados, de erro, de escalação e de sinal, no que ainda faltar.
7. **#220 e #221**: o fim simples, o fim implícito (D09 e D10), o desfecho quando caminhos paralelos chegam a fins diferentes (D07 da parte 5) e a conclusão da instância por nível.
8. **#215**: os requisitos gerais da parte 4 e o caso do processo de prova na camada do núcleo.
9. **Validação e simulação** de cada um, com código e texto em PT-BR, e a trilha com o que aconteceu.
10. **Semântica**: confira com `git show origin/main:<caminho de Semantics.java>` qual é a versão da `main`. Se a 5 ainda não estiver lá, o comportamento novo entra nela; se já estiver, crie a 6. Nos dois casos, um método por comportamento novo, e a versão publicada antes não muda.
11. **Catálogo de nós**: suba a versão se o catálogo mudar, e atualize o `node-types.json` de teste do `process`.
12. **Contratos**: `apps/backend/process/openapi/openapi.yaml` e o README do `process`, só no que mudar.
13. **Estado que atravessa o recomeço do histórico**: `RunState` passou a viajar em JSON de um histórico do motor para o outro (README do `run-worker`, "O recomeço do histórico"). Componente novo nele aceita falta, sem quebrar o que já foi gravado. Acrescente também `total()` ao `TimerCycle`, o total de ocorrências (vazio na repetição sem fim), com teste: a execução o calcula hoje por busca em `BoundaryCycle`, do `run-core`, e o agente da execução troca a busca por ele.
14. **Testes** de cada coisa, com cobertura acima de 90% em linhas e ramos, e os casos da suíte de conformidade de cada requisito de execução.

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

Grave em `plans/backend/13-levantamento/retornos/retorno-fluxo-e-fins-nucleo.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído, no formato do `retorno-borda-nucleo.md`: a tabela do que já existia; cada decisão (opções, escolhida, porquê, fonte); cada requisito das dez fatias com o que foi feito e o arquivo; os contratos para a execução e para o painel (JSON do documento, efeitos novos, o que o workflow precisa fazer, códigos da validação, simulação e o que a tela precisa fazer); a observabilidade que cada efeito pede, pelo guia; o texto para os ADRs; e os arquivos novos e alterados, por projeto. Devolva um resumo de até 40 linhas com o caminho do retorno.
