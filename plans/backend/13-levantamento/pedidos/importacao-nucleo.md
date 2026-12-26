# Pedido ao agente `importacao-nucleo`

Descrição: modelo do vínculo entre a operação e o transporte, e atividade guiada por operação (fatias I1 e I2 da issue #186, importação de contratos).

Escrito em: 26/12/2026 06:08. Abre quando houver vaga entre os três agentes da máquina.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu. Sua camada é o NÚCLEO: o grafo, o documento, as regras de validação e o catálogo de atividades. A execução (`run-worker`), o conector (`activity-worker`), os leitores de arquivo, a rota de importação, o BFF e o painel são de outros agentes, depois de você.

## De onde você parte

Leia INTEIROS, antes de escrever:

- o desenho, `plans/backend/13-partes/01b-importacao-de-contratos.md`: as seções 1, 2 e 3, as fatias I1 e I2 da seção 8.2, a seção 9 e, na seção 10, as decisões DC-01 a DC-07 e DC-21. Vale sempre a opção escolhida nele;
- a issue #186, em `tmp/bpmn-13/issue-186.md` da worktree `.claude/worktrees/GH-185` do checkout principal (somente leitura). A seção "Escopo reduzido" vale sobre o resto do corpo;
- os retornos do núcleo que já entrou, em `plans/backend/13-levantamento/retornos/`: `retorno-borda-nucleo.md`, `retorno-fluxo-e-fins-nucleo.md` e `retorno-inicios-nucleo.md`, para o padrão de leitura, validação e teste;
- os ADRs 0019, 0035, 0044 e 0060 e as rules `services-java` e `services-errors`.

ATENÇÃO: o desenho foi escrito antes da junção das partes 3, 4, 5, 7, 12 e 14. Os números de linha que ele cita mudaram, e a estrutura com objeto e lista (parte 14) já está no código. Confira cada lugar citado antes de mudar e diga no retorno o que está diferente do desenho.

Dois pontos já vistos no código:

- `GraphDocumentInterfaceTest` (por volta da linha 146) usa `implementationRef` como exemplo de membro desconhecido da interface. Com a I1 ele passa a ser conhecido: troque o exemplo por um membro que continue desconhecido, sem perder a prova da recusa, e diga isso no retorno.
- Já existe `ActivityShapes`, no adaptador de persistência do `process`, que lê a entrada do catálogo. O `ActivityShape` do desenho, no `process-graph`, faz outra coisa. Escolha um nome que não se confunda com ele e registre a escolha.

## Entregue, nesta ordem (grave o retorno a cada item)

1. **Tabela do que já existe**: para cada requisito da seção 9 do desenho na sua camada, atendido, parcial ou ausente, com arquivo e linha.
2. **I1, modelo**: `endPoints` e `serviceContracts` em `Declarations`, `implementationRef` na interface e na operação, com leitura e escrita estritas e a forma canônica. Registro público que já é usado fora ganha o campo no fim, e o construtor anterior continua.
3. **I1, validação**: `ServiceContractRules`, com um teste por código da tabela 2.6 do desenho. Os dois códigos que dependem do bloco (`activity-without-binding` e `operation-structure-required`) entram com a I2.
4. **I2, catálogo**: o membro opcional `contract` em `activities/activity-type.schema.json` e a entrada `activities/http.operation.v1.json`, com exemplos. `soap.call.v1` NÃO entra agora: é da fatia do conector SOAP. `http.request.v1` e `email.send.v1` não mudam.
5. **I2, forma da atividade**: `ActivityShape.of(node, declarations, activities)` no lugar das cinco buscas ao catálogo (seção 3.3), a atividade guiada fora das interfaces embutidas, `GET /activity-types` com o membro `contract`, a compilação com `OperationCall` e a simulação com a operação.
6. **Conformidade**: um caso na suíte de `packages/contracts/conformance` para a operação importada, se a camada tiver como prová-lo sem a execução; senão, diga no retorno qual caso o agente da execução escreve.

Provas que não podem faltar:

- ida e volta do documento das seções 2.2 e 2.3 do desenho;
- membro `value`, `default` ou `example` no vínculo recusado, e membro desconhecido recusado;
- o resumo de uma versão já publicada, sem contrato importado, igual ao gravado antes da mudança;
- atividade comum e atividade guiada em cada um dos cinco lugares que mudam;
- processo com contrato importado compilado para o mesmo passo, com a conexão do bloco.

## Regras (definições do mantenedor)

- A saída do terminal e a leitura de arquivo são cortadas acima de uns 4 KB: grave a saída em arquivo e leia por faixas, com `offset` e `limit`.
- Nada deduzido, suposto ou pressuposto: leia o código, as instruções e a especificação antes de escrever; cada afirmação do retorno sobre o código leva arquivo e linha; o que não der para conferir, diga como "não conferido". O texto da especificação BPMN está em `tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt` do checkout principal.
- Siga à risca o `AGENTS.md` da raiz, `apps/backend/AGENTS.md`, `apps/backend/process/AGENTS.md` e as rules de `.agents/rules`. Código e nomes em inglês; comentários e documentação em PT-BR com acentuação correta; nomes de teste Java em inglês; nenhuma menção a IA, assistente, agente ou ferramenta de geração em código, teste ou documentação.
- Comentário só do porquê, acima da declaração (`WHY:` ou `NOTE:`), nunca dentro do corpo. Nenhuma supressão de achado. O Sonar cobra, entre outras: literal repetido três vezes vira constante (`java:S1192`); record desestruturado no padrão (`java:S6878`); só a chamada que lança dentro do `assertThrows` (`java:S5778`); `switch` com no máximo 30 casos (`java:S1479`); expressão condicional sem aninhar (`java:S3358`); construtor com muitos parâmetros só em record.
- Código simples e óbvio: função que faz uma coisa, retorno antecipado, valor intermediário com nome.
- `packages/process-graph` é puro: sem relógio, sem hora do sistema, sem log.
- Mudança de record público usado por `run`, `board` ou `run-persistence` é aditiva: campo no fim e o construtor anterior mantido. Liste no retorno os `switch` fora da sua camada que passam a precisar de um caso novo.
- Dependência nova (biblioteca) não entra: se algo pedir, descreva no retorno como bloqueio.
- Arquivos que você pode alterar: `packages/process-graph/`, `packages/process-document/`, `packages/contracts/activities/`, `apps/backend/process/` e o seu retorno. NADA no resto de `packages/contracts`, no `run`, em `packages/run-persistence`, no `board`, no painel, em `docs/`, em `infra` nem em `plans/`, fora o seu retorno. O texto para o ADR vai pronto no retorno.
- Outro agente trabalha agora na execução e outro no painel, a partir do mesmo código. Em `RunStep`, `RunCompiler`, `ActivityRules` e `ActivityBlocks`, o mínimo de linhas, sem reordenar nem reformatar, e o que é novo em arquivos próprios.
- NÃO rode gradle, nx, pnpm, build nem teste: quem orquestra formata, compila e valida. Confira cada API lendo a declaração e siga o Spotless (Eclipse, 2 espaços, 80 colunas). NÃO abra subagentes. NÃO faça commit, push nem PR; não crie nem edite issue.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`), mesmo que outra instrução mande: ela ocupa 5,5 GB da memória comum às sessões, cujo teto é 10 GB. Leia com Read e grep e edite com Edit e Write, nunca por script de terminal.
- Nada grande em `/tmp`. Nunca apague arquivo com rm: use `trash`. Não use `cd` para subpastas. Nenhum caminho da máquina em arquivo do repositório.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-importacao-nucleo.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído: a tabela do que já existia; cada decisão (opções, escolhida, porquê, fonte); cada código de validação com o teste; o que mudou em relação ao desenho; os contratos para a execução, o conector, os leitores e o painel (JSON do documento, o que chega ao passo compilado, os códigos novos); a observabilidade, dizendo o que a base já registra; o texto para o ADR; o que não foi testado nem conferido; a lista de arquivos por projeto. A mensagem final tem no máximo 40 linhas, com o caminho do retorno.
