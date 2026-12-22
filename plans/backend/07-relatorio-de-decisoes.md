# Entrega 07: relatório de decisões

Relatório pedido pelo mantenedor em 13/12/2026, às 14:59: a entrega 07 segue até o fim adotando os caminhos recomendados, e cada escolha fica registrada aqui, no momento em que é feita, no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md) (opções, escolhida e porquê), como manda a rule `decision-report`. O progresso de cada passo fica no [plano da entrega](./07-atividades-e-conectores.md).

## Decididas pelo mantenedor nesta sessão

| Quando      | Questão                       | Escolha                                                                                                                                                                                                          |
| ----------- | ----------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 13/12 14:56 | O que fazer nesta sessão      | Executar a entrega 07 a partir do primeiro passo desmarcado, um passo por vez, marcando o progresso e o Registro no plano, e trazer antes as decisões pendentes que a bloqueiam, uma por vez, com a recomendação |
| 13/12 14:59 | Como conduzir a entrega 07    | "Seguir até finalizar a entrega adotando os caminhos recomendados, registrando tudo como manda a regra do projeto"                                                                                               |
| 13/12 14:59 | Pendências que bloqueiam a 07 | Decididas pela recomendação (a delegação acima), cada uma com a entrada própria abaixo                                                                                                                           |
| 14/12 08:33 | Commit, push e PR da entrega  | "Commit, push e PR (Recommended)": commits por projeto, push e PR aberto, sem merge                                                                                                                              |
| 14/12 08:56 | CI, correções e merge         | "Quando CI terminar analisar os erros, corrigir, commitar, seguir isso até conseguir colocar o código na main"                                                                                                   |

## Pendências do programa resolvidas pela recomendação

| Passo | Pendência                                | Escolha                                                                                                           |
| ----- | ---------------------------------------- | ----------------------------------------------------------------------------------------------------------------- |
| 07.1  | P51: Camel Quarkus ou conectores em Go   | Conectores próprios em Go no `activity-worker`, worker do Temporal em container (entrada abaixo)                  |
| 07.1  | P29: primeiros conectores                | HTTP com proteção de destino e e-mail pelo SES (entrada abaixo)                                                   |
| 07.1  | P28: limite agregado por destino         | Semáforo por conexão no DynamoDB, com vagas de prazo renovado (entrada abaixo)                                    |
| 07.1  | P30: identidade e permissão das conexões | `workspace:manage`; atividade com a identidade do worker; credencial de cliente na 10 (entrada abaixo)            |
| 07.1  | P53: formulário por esquema              | Entrada da atividade no recorte do ADR 0035, com uma expressão CEL por campo no editor; sem RJSF (entrada abaixo) |

## Escolhidas pelo assistente, pelo caminho recomendado

### Início (13/12 14:57): como levantar as pendências antes de apresentá-las

- **Questão**: o mantenedor pediu as pendências que bloqueiam a 07 antes do primeiro passo; o índice lista P28, P29, P30, P51 e P53 como bloqueios da 07, e o plano foi escrito para o serviço único `workflow` e para o Step Functions.
- **Opções**: 1) ler direto o índice, o plano e os ADRs do motor e da fronteira: ganha a conclusão no contexto principal, onde a recomendação é escrita; perde contexto com a leitura. 2) agente de inventário: ganha contexto limpo; perde tempo antes da primeira pergunta, num levantamento de poucos arquivos conhecidos.
- **Escolhida**: 1.
- **Por quê**: eram poucos arquivos conhecidos (rule global `ferramentas.md`: leitura de 1 a 3 arquivos conhecidos se faz direto); o inventário do código, que pede muitos arquivos, fica para o 07.1.
- **Fonte**: `plans/backend/README.md` ("Decisões pendentes do mantenedor"), o plano da 07 e os ADRs 0027, 0029, 0030, 0035 e 0040, lidos de 14:57 a 14:59.

### Início (13/12 15:00): onde trabalhar e nome da branch

- **Questão**: o checkout principal está na `main` atualizada (`77b2168f`) com 4 alterações sem commit: o relatório e o plano da 06 e o índice do programa (fechamento da 06, que o handoff manda levar para a branch da 07, como na 05 e na 06) e o `.vscode/settings.json` (do mantenedor, fora das entregas).
- **Opções**: 1) branch nova a partir da `main` no checkout principal, levando as alterações: ganha `node_modules`, caches do Gradle, `.env` e Floci prontos, como na 04, na 05 e na 06; perde nada. 2) worktree nova: ganha isolamento; perde a instalação de dependências e os caches.
- **Escolhida**: 1, com a branch `feat/GH-10-activities-and-connectors`. O `.vscode/settings.json` fica fora dos commits da entrega.
- **Por quê**: mesmo critério da 06 (relatório da 06, "Início: onde trabalhar e nome da branch"); nome no padrão `tipo/GH-<n>-descricao-curta` do `AGENTS.md` da raiz, em inglês como as anteriores.
- **Fonte**: `git status -sb`, `git worktree list` e `git fetch --prune` às 14:59.

### Início (13/12 15:00): datas da #10 no Project

- **Questão**: o Project 6 tem a #10 com início em 19/12 e fim previsto em 20/12; o trabalho começa em 13/12, às 15:00. A #10 passou a `In Progress`, como manda a rule `github-tracking`.
- **Opções**: 1) manter as datas e anotar o começo real no Registro: ganha o cronograma aprovado pelo mantenedor; perde a data de início real no Project. 2) mudar o início para 13/12: ganha o Project fiel; perde: antecipar é mudança de cronograma, decisão do mantenedor nas outras entregas.
- **Escolhida**: 1.
- **Por quê**: mesmo critério da 03 à 06 (relatório da 06, "datas da #9 no Project"); se a 07 fechar antes, o status update de fechamento diz isso.
- **Fonte**: `gh project item-list 6` às 14:59 (#10: `Todo`, P2, estimativa 8, de 19/12 a 20/12).

### Início (13/12 15:00): worktree da GH-33 com alterações locais

- **Questão**: `git worktree list` mostra `.claude/worktrees/GH-33-pending-sonar-findings`, na branch `chore/GH-33-pending-sonar-findings` (`129ceeab`, sem commit próprio fora da `main` remota), com o relatório da 03 e o índice do programa alterados e sem commit. A #33 está aberta, na milestone 07, mas é uma issue à parte da #10.
- **Opções**: 1) deixar a worktree como está e relatar ao mantenedor no fim: ganha nenhuma perda de trabalho alheio; perde a worktree parada no disco. 2) levar as alterações para a branch da 07 e remover a worktree: ganha disco; perde: a rule `github-tracking` só remove worktree de trabalho concluído, e as alterações podem ser de outra sessão.
- **Escolhida**: 1.
- **Por quê**: a #33 não está concluída, e a rule `agent-orchestration` não deixa mexer em arquivos de outro trabalho sem passagem por escrito.
- **Fonte**: `git worktree list`, `git -C .claude/worktrees/GH-33-pending-sonar-findings status --short` e `git cherry -v origin/main chore/GH-33-pending-sonar-findings` às 14:59.

### 07.1 (13/12 15:01): como levantar o estado real para realinhar o plano

- **Questão**: o plano foi escrito para o serviço único `workflow` e para o Step Functions (`sqs:sendMessage.waitForTaskToken`, `SendTaskSuccess`, Lambda com `batchItemFailures`, `workflow-core`), e o ADR 0029 já põe os workers de atividade em Go em container, como workers do Temporal. A reescrita para `process`, `run`, `access` e o `activity-worker` precisa do estado real em três frentes: execução (o interpretador e as atividades do `run-worker`, os incidentes da 06, o worker em container no Floci), modelagem, acesso, contratos, infraestrutura e Go (catálogo de nós, permissões, `packages/contracts`, Terraform, gerador `service-go`, `backoffice-bff`) e telas (editor, administração, execução, BFF e e2e).
- **Opções**: 1) três agentes de inventário somente leitura em paralelo, um por frente, cada um gravando o inventário no scratchpad: ganha tempo e deixa o contexto principal limpo para os 17 passos; perde: o resumo de cada agente pode omitir detalhe, conferido depois no arquivo dele. 2) levantar tudo no contexto principal: ganha leitura direta; perde contexto e tempo.
- **Escolhida**: 1, com 3 agentes (o teto da rule `agent-orchestration`), sem edição fora do scratchpad nem validação, e sem o Serena (um projeto ativo só, compartilhado entre sessões).
- **Por quê**: a 04, a 05 e a 06 fizeram o mesmo no primeiro passo (relatório da 06, "06.1: como levantar o estado real"); leitura não disputa arquivo nem memória de validação, e a máquina está com carga 1,73 e 3,2 GB disponíveis.
- **Fonte**: rule `agent-orchestration`; `uptime` e `free -m` às 14:59.

### 07.1 (13/12 15:03): P51, conectores em Camel Quarkus (Java) ou próprios em Go

- **Questão**: a P51 pedia uma prova de Camel Quarkus em Lambda antes de escolher, por tensão com a D1 (Go só nos workers de atividades e conectores). Com o Temporal (P48), o ADR 0029 já põe os workers de atividade em Go em container, porque consultam o servidor o tempo todo: a premissa de Lambda caiu, e a escolha ficou entre manter a D1 ou trocá-la pelo catálogo do Camel.
- **Opções**: 1) conectores próprios em Go no `activity-worker`, worker do Temporal em container: ganha a D1 e o ADR 0027 sem exceção, worker pequeno (sem JVM) e os dois primeiros conectores (HTTP e e-mail) com `net/http` e o SES do AWS SDK for Go v2; perde os Kamelets prontos: cada conector novo é escrito por nós. 2) Camel Quarkus num worker Java de atividades em container, como o `run-worker`: ganha cerca de 245 Kamelets e 271 extensões; perde a D1 (revisão do ADR 0027), JVM por worker (o `run-worker` usou de 146 a 213 MiB na prova do ADR 0029) e as credenciais por workspace com endpoints dinâmicos ainda sem prova. 3) fazer a prova antes: ganha evidência; perde tempo da 07 numa prova cuja premissa (Lambda) não vale mais.
- **Escolhida**: 1. O gatilho de revisão do ADR 0027 ("um conector ou worker que só exista no ecossistema Java") continua valendo para reabrir a questão.
- **Por quê**: era a saída prevista pela própria P51 ("se a prova falhar, conectores próprios em Go, como o plano já prevê"), e a P29 pede só HTTP e e-mail, que o Go cobre com a biblioteca padrão e o SDK que o `backoffice-bff` já usa.
- **Fonte**: `docs/adr/0027-linguagens-do-backend-de-processos.md` (linhas 15 e 28), `docs/adr/0029-motor-de-execucao-temporal-auto-hospedado.md` (linhas 26 e 37), a P51 no plano da 07 e no índice.

### 07.1 (13/12 15:03): P29, primeiros conectores

- **Questão**: quais conectores a 07 entrega.
- **Opções**: 1) requisição HTTP, com proteção de destino, e e-mail pelo SES: ganha os dois casos mais comuns e um teste de ponta a ponta sem conta real, porque o Floci tem o SES com a caixa local `GET /_aws/ses`; perde: dois conectores para escrever e revisar. 2) só HTTP: ganha menos código; perde o critério de aceite da tela (ver a mensagem na caixa local) e o caso de efeito sem consulta posterior que o e-mail representa.
- **Escolhida**: 1.
- **Por quê**: é a recomendação da P29, e o Floci já entrega o código de login do Cognito na caixa local do SES, o que mostra o SES utilizável no ambiente local.
- **Fonte**: a P29 no plano da 07; `docs/adr/0021-identidade-com-cognito-e-servico-access.md` (linha 23).

### 07.1 (13/12 15:03): P28, limite de concorrência agregado por destino

- **Questão**: a recomendação da P28 (uma fila por destino com `maximumConcurrency` vezes a concorrência local) foi escrita para SQS e Lambda. No Temporal, a documentação diz que não há limite de concorrência para a fila de tarefas inteira: o teto é o número de vagas de cada worker (`MaxConcurrentActivityExecutionSize`) vezes o número de workers que consultam a fila; `TaskQueueActivitiesPerSecond` limita a taxa de partida, não as chamadas simultâneas. O critério do plano é "3 workers e destino de capacidade 2 nunca passa de 2 chamadas simultâneas", e as conexões nascem em tempo de execução, cadastradas pelas pessoas.
- **Opções**: 1) fila de tarefas do Temporal por destino, com vagas por worker vezes o número de workers: ganha o recurso nativo, sem escrita a mais; perde: a capacidade só existe em múltiplos do número de workers (capacidade 2 com 3 workers não cabe) e cada conexão nova pede um consumidor criado em tempo de execução. 2) semáforo por conexão no DynamoDB: a capacidade da conexão vira vagas, cada uma ocupada por escrita condicional com prazo (renovado pelo heartbeat e liberado no fim); sem vaga, a atividade devolve um erro de nova tentativa e o Temporal repete com intervalo crescente: ganha capacidade qualquer por conexão, independente do número de workers, e a vaga de um worker que caiu volta sozinha quando o prazo vence; perde duas escritas por chamada e o código da vaga, atrás de uma porta do núcleo. 3) workflow semáforo do Temporal (padrão de exclusão mútua das amostras): ganha nenhuma tabela nova; perde histórico e latência a mais em cada chamada e um workflow vivo por destino.
- **Escolhida**: 2, com a capacidade como atributo da conexão; a biblioteca (ou a escrita condicional direta) é apresentada no 07.2 com evidência.
- **Por quê**: é a única que cumpre o critério do plano e serve a conexões criadas em tempo de execução; a alternativa do contador no DynamoDB já estava na P28 ("mais flexível e com uma escrita a mais por chamada").
- **Fonte**: documentação do Temporal pelo Context7 (`/websites/temporal_io`, "Temporal has no Task Queue-wide concurrency limit", "the cap for the queue is the slot count multiplied by the Worker count"); a P28 e o 07.12 no plano da 07.

### 07.1 (13/12 15:03): P30, identidade das integrações e permissão das conexões

- **Questão**: quem administra as conexões e com que identidade as atividades agem; a P30 junta a isso a credencial de sistemas externos que chamam a plataforma.
- **Opções**: 1) conexões com `workspace:manage`, que já existe no catálogo do `access`; a atividade age com a identidade do worker (a role dele), com a pessoa ou o evento de origem registrado; a credencial de cliente para sistemas externos fica para a entrega que trouxer a entrada externa (10): ganha nenhuma permissão nova e o escopo da 07 sem a entrada externa, que ela não tem; perde a separação entre quem administra o workspace e quem administra só conexões. 2) permissão nova `connections:manage` no catálogo do `access`: ganha a separação; perde uma permissão a mais no catálogo, nos papéis, no painel e nos testes, sem pedido de separação.
- **Escolhida**: 1.
- **Por quê**: é a recomendação da P30, e `workspace:manage` existe (`Permission.WORKSPACE_MANAGE`); a 07 não recebe chamada de sistema externo (a entrada externa é da 10), então a parte da credencial de cliente não tem onde ser aplicada aqui.
- **Fonte**: `apps/backend/access/core/src/main/java/dev/processplatform/access/core/domain/model/Permission.java` (linha 14); a P30 no plano da 07; o objetivo da 10 no índice.
- **Consequência** (anotada às 15:03): o plano da 10 diz "credencial de sistema prevista na 07" para os sinais externos (linha 16); a reescrita do 07.1 passa essa credencial para o plano da 10, junto da entrada externa, e não a deixa como pendência solta.

### 07.1: escolhas do agente do inventário de modelagem, infraestrutura e Go, lidas em 13/12 às 15:10

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-inventario-modelagem-infra.md`, seção 12.

- **SES e SSM**: conferir só pela documentação ou por consultas sem efeito ao Floci em execução. Escolhida: consultas `GET` e `List*` sem efeito (`/_aws/ses`, `/_floci/health`, SES, `GetParametersByPath` só com nomes), sem ler o corpo das mensagens nem valores e sem escrita. Por quê: só a resposta do servidor diz se o SES está ligado.
- **Divergência com o plano**: listar só fatos ou apontar o impacto em cada item do plano. Escolhida: apontar a divergência (seções 0 e 8), sem propor a arquitetura nova. Por quê: o pedido era o estado real para reescrever o plano.
- **Libs compartilhadas**: restringir ao `apps/backend/process` ou incluir `packages/process-graph`, `process-document` e `outbox`. Escolhida: incluir. Por quê: o catálogo de nós e os campos de `automated-task` e `send-message` moram nelas.
- **Context7 para o SDK Go do Temporal**: consultar ou não. Escolhida: consultar, sem dado do projeto na consulta. Por quê: a P28 depende de como o SDK limita atividades; o resultado ficou marcado como não conferido no código-fonte do SDK.
- **Frontend, `run` e `task`**: incluir ou deixar aos outros inventários. Escolhida: deixar, citando só o que cruza com o tema. Por quê: escopo do pedido.

Conferência: nenhuma das cinco escolhas muda a direção das decisões já tomadas; as questões abertas da seção 11 (dono do catálogo e das conexões, como o worker recebe a conexão, forma do worker Go) entram nas entradas do realinhamento.

### 07.1: escolhas do agente do inventário das telas, BFF e e2e, lidas em 13/12 às 15:12

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-inventario-telas.md`, seção "Decisões que tomei".

- **O serviço `workflow` do plano**: reescrever com um dono escolhido por ele ou só registrar a discrepância e as candidatas. Escolhida: só registrar. Por quê: o dono é decisão de quem orquestra.
- **Backend além do OpenAPI**: ler o Java do `process` e do `run` ou só os `openapi.yaml`. Escolhida: só os OpenAPI. Por quê: o painel e o e2e se guiam por eles, e o Java era de outro inventário.
- **Estado da atividade hoje**: contar a espera `activity` do simulador do `process` como execução ou separar simulação e execução. Escolhida: separar. Por quê: a espera é da simulação do editor; o `run` não tem estado de atividade.
- **Ferramentas**: só leitura em trechos, `rg`, `fd`, `sed`, `cat` e `wc`, sem o Serena. Por quê: o pedido proibia o Serena e comandos pesados.
- **Recomendar caminho**: só fatos ou fatos com recomendação marcada onde há lacuna. Escolhida: com recomendação marcada (rotas sob o workspace; formulário pelo recorte do ADR 0035 ou gerador com decisão). Por quê: o plano precisa de uma proposta por pergunta.

Conferência: as recomendações dele (rotas sob `/v1/workspaces/{ws}/` e o formulário pelo recorte) são tratadas nas entradas do realinhamento e da P53, abaixo.

### 07.1 (13/12 15:12): P53, formulário da entrada da atividade no editor

- **Questão**: a P53 recomendava JSON Schema 2020-12 como contrato e o RJSF no painel. No editor, porém, a entrada de uma atividade não é preenchida com valores por quem desenha: cada campo da entrada recebe, na execução, dados das etapas anteriores, e o editor já descreve isso com expressões CEL (`ExpressionInput` no `data-mappings-editor.tsx` do subprocesso, `etapas.<bloco>.<dado>`; os valores iniciais da tarefa também são CEL desde a 03.28c). O painel não tem RJSF, JSON Forms nem Ajv (o Ajv do catálogo só serve ao e2e), e o recorte do ADR 0035 já tem leitura e desenho escritos à mão no `quadro`.
- **Opções**: 1) esquema de entrada das atividades no recorte do ADR 0035 (texto, número, data, sim ou não, lista de opções, sem objeto nem lista aninhados); o editor lê os campos do esquema e mostra uma linha de expressão por campo, com o rótulo, o tipo e o obrigatório do esquema, reaproveitando o `ExpressionInput`; o `process` confere na publicação que todo campo obrigatório tem expressão: ganha nenhuma dependência nova, o formato único do ADR 0035 e o padrão de mapeamento que o editor já tem; perde esquemas com objeto aninhado (cabeçalhos HTTP como mapa, por exemplo), que reabrem o recorte pelo gatilho do ADR 0035. 2) adotar o RJSF com o validador Ajv: ganha qualquer esquema; perde: o RJSF gera controles de valor, não de expressão, pede tema próprio para o CoreUI (não há tema oficial) e a prova de paridade entre Ajv e `networknt` que o ADR 0035 exige antes de validar no painel. 3) JSON Forms: as mesmas perdas da 2, com outro modelo de layout.
- **Escolhida**: 1. A P53 fica resolvida para a entrada da atividade; o gerador por esquema volta à mesa só pelo gatilho do ADR 0035 (um tipo de campo fora do recorte).
- **Por quê**: a necessidade real do editor é mapear dados para cada campo, o que o painel já faz; o RJSF resolveria outra coisa (preencher valores). A regra `reuse-before-build` manda usar primeiro o que o repositório tem.
- **Fonte**: `docs/adr/0035-campos-por-tipo-de-cartao-como-recorte-de-json-schema.md` (linhas 23 e 36); inventário das telas, seção 2; `apps/frontend/backoffice/src/app/(painel)/processos/properties/data-mappings-editor.tsx` (linhas 1 a 40); `apps/frontend/backoffice/package.json`.

### 07.1: escolhas do agente do inventário da execução, lidas em 13/12 às 15:13

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-inventario-execucao.md`, seção 9.

- **D1, árvore de referência**: a branch da 07 (`77b2168f`, só `plans/` alterado) ou a `main`. Escolhida: a branch. Por quê: é onde a 07 nasce, com as divisões da 06 (`Incidents`, `RunActivityCalls`).
- **D2, incluir o `FOR_EACH`**: ficar só nos dois tipos pedidos ou registrar que `Waiting.ACTIVITY` também cobre o "para cada". Escolhida: registrar. Por quê: evita o desvio por `waiting()` em vez de `NodeKind`.
- **D3, contagem do S6539**: a do relatório da 06 (20, emulador da regra) ou a dele (18, por expressão regular). Escolhida: a do relatório. Por quê: reproduz o critério da regra.
- **D4, fonte da API do SDK**: memória ou Context7. Escolhida: Context7 (`newUntypedActivityStub` com `setTaskQueue`; atividade em fila fora da versão fixada começa na versão corrente da própria fila). Por quê: verificar antes de afirmar.
- **D5, críticas ao plano**: não mencionar ou citar só fatos errados sobre o repositório. Escolhida: citar a linha 15 (a resolução de efeito incerto não existe; a 06 a adiou para a 07) e os nomes dos serviços. Por quê: muda o escopo.
- **D6, recomendar desenho**: não. Por quê: o pedido era inventário.

Conferência: o achado da linha 15 entra no escopo reescrito (origem de incidente nova e resoluções da atividade); o limite do S6539 sem margem entra na entrada do desenho do desvio no workflow.

### 07.1 (13/12 15:14): como a atividade automática chega ao worker Go

- **Questão**: o plano manda a atividade por `sqs:sendMessage.waitForTaskToken` a uma Lambda Go com `batchItemFailures` e `SendTask*`. Com o Temporal, o ADR 0029 já põe os workers de atividade em Go em container. Os três inventários confirmam que nada do desenho de Step Functions existe e que o interpretador puro já tem `RunEvent.ActivityResult`, nunca usado pelo `run-worker`.
- **Opções**: 1) o `activity-worker` é um worker de atividades do Temporal (SDK Go) em container, numa fila de tarefas própria; o interpretador agenda a atividade pelo nome versionado com `Workflow.newUntypedActivityStub` e `setTaskQueue`, com prazo, heartbeat e política de tentativa vindos do catálogo; a resposta volta como `ActivityResult`: ganha o que o Temporal já faz (tentativa, heartbeat, prazo, histórico) e o que o ADR 0029 já decidiu; perde a escala a zero do worker. 2) SQS entre os dois, com a atividade Java enviando a mensagem e o worker Go (Lambda) concluindo a atividade pelo token assíncrono (`CompleteActivity`): ganha a Lambda para o Go; perde: duas camadas de tentativa (SQS e Temporal), mais código nosso e um desenho que o ADR 0029 não previu.
- **Escolhida**: 1.
- **Por quê**: segue o ADR 0029 (linha 37) sem exceção nova; a documentação do Temporal descreve exatamente esse uso ("invocar atividades implementadas em outras linguagens", cada linguagem com a própria fila).
- **Fonte**: ADR 0029 (linha 37); Context7 (`/websites/temporal_io`, "Invoke Activities with Untyped Activity Stub"); inventário da execução, achados 2 e 8.

### 07.1 (13/12 15:14): dono do catálogo de atividades e das conexões

- **Questão**: o plano põe catálogo e conexões no `workflow`, que não existe; o ADR 0030 diz só que o `activity-worker` é dono dos conectores como atividades do motor. A publicação precisa conferir a conexão de cada bloco, e a recusa `409 connection_in_use` precisa saber quais versões usam a conexão.
- **Opções**: 1) `process`: o catálogo vem de arquivos versionados em `packages/contracts` (fonte única do ADR 0031), servidos pelo `process` e embutidos no worker Go; as conexões são um agregado do `process`, com o segredo no Secrets Manager e um índice de uso gravado na transação da publicação: ganha a conferência da publicação e a recusa de conexão em uso sem consulta entre serviços; perde: o `process` passa a ter Secrets Manager na role e o ADR 0030 ganha uma linha. 2) serviço novo de conexões: ganha separação; perde um serviço a mais (Gradle, Terraform, SSM, BFF, e2e) e uma consulta síncrona da publicação a ele. 3) `run`: ganha o Secrets Manager que o `run-worker` já tem; perde: mistura configuração com execução, e a publicação (no `process`) teria de consultá-lo.
- **Escolhida**: 1, com as rotas sob o workspace, como manda o ADR 0033: `GET /v1/workspaces/{ws}/activity-types`, `GET` e `POST /v1/workspaces/{ws}/connections`, `PATCH` e `DELETE /v1/workspaces/{ws}/connections/{id}`.
- **Por quê**: o catálogo de nós já é do `process` (ADR 0030, linha 19), e as duas conferências ficam locais; os inventários de modelagem e das telas recomendaram o mesmo dono e as rotas sob o workspace.
- **Fonte**: ADR 0030 (linhas 19 e 22), ADR 0033 (linha 14), ADR 0031; inventário de modelagem, seção 11; inventário das telas, achados 1 e 2.

### 07.1 (13/12 15:14): como o worker recebe a conexão

- **Questão**: o worker Go precisa do destino, da capacidade e da referência do segredo da conexão de cada chamada.
- **Opções**: 1) o interpretador lê a conexão no `process` por uma atividade do `run-worker`, pelo `ProcessClient` que ele já usa para o grafo, e passa destino, capacidade e o nome do segredo (nunca o valor) na entrada da atividade Go; o worker lê o valor no Secrets Manager pelo nome: ganha nenhum cliente HTTP nem credencial de máquina no Go, e a conexão lida a cada chamada (troca de segredo vale na hora); perde uma atividade a mais por chamada no histórico. 2) o worker Go consulta o `process` com cliente de máquina próprio: ganha histórico menor; perde cliente do Cognito, escopo novo e código HTTP no Go. 3) o worker lê a tabela do `process`: perde o dono único do dado.
- **Escolhida**: 1.
- **Por quê**: reaproveita o caminho `run` -> `process` que já existe (`apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/rest/ProcessClient.java`), e o segredo nunca entra no histórico.
- **Fonte**: `ProcessClient.java` e `ProcessApi.java` do `run-worker`; inventário de modelagem, seção 11, questão 2.

### 07.1 (13/12 15:14): falha, resultado incerto e incidentes

- **Questão**: o ADR 0043 deixou para a 07 a política de falha da tarefa automatizada e a resolução "verificar efeito incerto" (linha 45). As origens de incidente hoje são `task-expired`, `capacity-expired` e `child-failed`; `retry` e `skip` são recusados para etapa que não é de pessoa nem filha (`RunActions.attendedRefusal`).
- **Opções**: 1) o worker classifica a falha em transitória (repetida pelo Temporal), permanente e incerta (as duas sem nova tentativa); o interpretador abre incidente com a origem nova `activity-failed` (resoluções `retry`, `skip` e `confirm`) ou `uncertain-effect` (resoluções `confirm`, com os valores do resultado, e `retry`); o `process-graph` passa a aceitar `retry` e `skip` para os dois tipos de atividade: ganha o mesmo modelo de incidente da 06, com a tela "Intervenções" pronta; perde mudanças na lib compartilhada do grafo e no OpenAPI do `run`. 2) falha permanente segue pela saída de erro do bloco, sem incidente: ganha nenhuma origem nova para a falha; perde: o grafo não tem saída de erro nesses blocos hoje, e o autor teria de desenhar uma.
- **Escolhida**: 1. Uma falha antes de a requisição sair (DNS, conexão recusada, vaga indisponível) é transitória mesmo para efeito sem repetição segura; depois de enviada e sem resposta, é incerta, salvo quando a conexão declara cabeçalho de idempotência.
- **Por quê**: é o que o ADR 0043 previa, e a ordem do inventário das telas vale: o painel aprende os valores novos (contrato e falsos do e2e) antes de o `run` emiti-los, porque hoje descarta valor desconhecido.
- **Fonte**: ADR 0043 (linha 45); inventário da execução, seção 3 e achado 5; inventário das telas, achado 3.

### 07.1 (13/12 15:14): versões publicadas antes e marcador no workflow

- **Questão**: versões publicadas antes da 07 concluem atividade automática e envio de mensagem por pessoa. A P27 (06) fixou a semântica por versão publicada.
- **Opções**: 1) semântica 3 (`Semantics.CURRENT` passa de 2 a 3): só versões publicadas depois executam no worker; as anteriores continuam com a pessoa; o desvio no `dispatch` decide por `NodeKind` (`AUTOMATED_TASK`, `SEND_MESSAGE`), não por `Waiting.ACTIVITY`, que também cobre o "para cada", e entra com o marcador `Workflow.getVersion("ACTIVITIES")` e histórico novo de replay: ganha o mesmo precedente da 06; perde nada. 2) todas as versões passam a executar no worker: perde a P27 e quebra versões antigas sem atividade nem conexão declaradas.
- **Escolhida**: 1.
- **Por quê**: precedente da 06 (P27) e do próprio interpretador (marcadores `REAL_TIMERS`, `SIGNALS`, `INCIDENTS`).
- **Fonte**: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Semantics.java`; inventário da execução, achados 3 e 4.

### 07.1 (13/12 15:14): o que o bloco guarda e o que o editor mostra

- **Questão**: hoje `automated-task` e `send-message` têm só texto livre (`system`, `operation`, `inputs`, `outputs`, `recipient`, `channel`, `content`) e os campos do resultado (`fields`); nada referencia atividade nem conexão. O catálogo de nós está na versão 4.
- **Opções**: 1) catálogo de nós na versão 5 com três campos novos nos dois tipos: a atividade (nome e versão do catálogo), a conexão e as expressões da entrada (um mapeamento campo -> expressão CEL); os campos do resultado passam a vir do esquema de saída da atividade; o `send-message` só aceita atividades da categoria mensagem; os campos de texto livre continuam para as versões antigas e como descrição: ganha o padrão de mapeamento do subprocesso e a conferência na publicação; perde mudanças em cinco lugares (lib do grafo, versão do catálogo, painel, catálogos de teste e fixtures de paridade). 2) só a atividade e a conexão, com a entrada em texto livre interpretado pelo worker: ganha menos mudança; perde a conferência na publicação e o tipo dos dados.
- **Escolhida**: 1.
- **Por quê**: a P53 escolheu o recorte do ADR 0035 com expressão por campo; sem a entrada tipada, a publicação não confere nada e o worker recebe texto sem contrato.
- **Fonte**: inventário de modelagem, seções 1.2 e 1.4; inventário das telas, achado 5.

### 07.1 (13/12 15:14): forma do projeto do worker Go

- **Questão**: o gerador `service-go` só tem `http`, `sqs` e `scheduled` (todos Lambda), e o plugin só infere alvos Go a partir de `serverless.yml`; o Java tem `--type=worker`. O `AGENTS.md` da raiz manda projeto novo nascer de gerador.
- **Opções**: 1) estender o `service-go` com `--type=worker` (só container: `cmd/<serviço>` com shutdown no `SIGTERM`, health por subcomando do binário, `Dockerfile` distroless, `project.json` com os alvos de teste, lint, build e imagem) e gerar o `activity-worker` com ele: ganha a regra do gerador e um molde para o próximo worker Go; perde o trabalho no plugin, com testes. 2) gerar com `--type=http` e reescrever: perde a regra (o gerado sai quase todo). 3) projeto à mão: contraria o `AGENTS.md` da raiz.
- **Escolhida**: 1, com o projeto em `apps/backend/activity-worker` (módulo Go próprio, como o ADR 0030 o lista à parte).
- **Por quê**: é a única que cumpre a regra do gerador; espelha o `--type=worker` do Java.
- **Fonte**: `tools/serverless/src/generators/service-go/schema.json` (linha 19), `tools/serverless/src/index.ts` (linha 32), `apps/backend/AGENTS.md` (seção "Serviço novo e serverless.yml"); inventários da execução (achado 9) e de modelagem (achado 2).

### 07.1 (13/12 15:14): fila e versionamento do worker Go

- **Questão**: o plano previa filas por perfil de carga; o `run-worker` usa Worker Versioning com `PINNED`.
- **Opções**: 1) uma fila só agora, `activity-standard`, com o perfil declarado em cada atividade do catálogo (perfil novo vira fila nova quando houver atividade que peça); o worker Go sem Worker Versioning, com a compatibilidade dada pelo nome versionado da atividade (`http.request.v1`): ganha o mínimo que funciona; a documentação do Temporal diz que atividade numa fila fora da versão fixada começa na versão corrente da própria fila; perde nada agora. 2) filas por perfil e worker versionado desde já: perde trabalho sem atividade que peça.
- **Escolhida**: 1.
- **Por quê**: decisão adiada para o último momento responsável (skill `skill-evolutionary-architecture`); a versão nova de uma atividade já é entrada nova no catálogo.
- **Fonte**: inventário da execução, seção 2.4; plano da 07 (escopo do backend).

### 07.1 (13/12 15:14): "tentando de novo" na tela

- **Questão**: o plano pede, na execução, os estados executando, tentando de novo e resultado incerto. As novas tentativas acontecem dentro do Temporal: o workflow só vê o fim (resultado ou falha), e a API do `run` (Lambda) não fala com o Temporal.
- **Opções**: 1) mostrar "executando" enquanto a atividade está em curso e o resultado incerto ou a falha pelo incidente; as novas tentativas não aparecem à parte: ganha nenhuma mudança na fronteira do `run`; perde o número da tentativa na tela. 2) o workflow faz as tentativas sozinho, com espera entre elas, gravando cada uma na projeção: ganha a tentativa na tela; perde histórico, código de comando num workflow sem margem no S6539 e a política de tentativa do próprio Temporal. 3) a API do `run` consulta o Temporal: perde a fronteira do ADR 0029 (só o worker fala com o servidor).
- **Escolhida**: 1. É corte de escopo, anotado no plano.
- **Por quê**: as outras duas custam fronteira ou o limite do S6539 por um detalhe de tela; o incidente já mostra o que pede ação.
- **Fonte**: inventário da execução (seções 2.2, 2.3 e 4); ADR 0029 (linha 37).

### 07.1 (13/12 15:14): registro de efeito e onde moram as vagas

- **Questão**: a chave de efeito (`workspaceId/runId/activationId/effectId`) precisa distinguir, numa nova tentativa, a chamada que nunca saiu da que saiu sem resposta; o semáforo da P28 precisa de uma tabela.
- **Opções**: 1) uma tabela do `activity-worker` no DynamoDB, do Terraform em L2 (como as do `run` e do `task`, ADR 0040), com dois tipos de item: o efeito (gravado como "enviado" antes da chamada e "concluído" depois; numa nova tentativa, "enviado" sem "concluído" é resultado incerto, salvo destino com idempotência) e as vagas por conexão, com prazo; nome no SSM `activity-worker/table/name`: ganha um lugar só para o estado do worker e o dono do ADR 0004; perde uma tabela nova. 2) sem registro de efeito, confiando só no `attempt` do Temporal: ganha nenhuma tabela para o efeito; perde a distinção entre "não saiu" e "saiu sem resposta" quando o worker cai no meio.
- **Escolhida**: 1.
- **Por quê**: o critério de aceite da entrega é "um único efeito confirmado ou uma pendência explícita de reconciliação", que pede saber se a chamada saiu; dado que sobrevive ao código é do Terraform (ADR 0004).
- **Fonte**: critérios de aceite do plano da 07; ADR 0004; ADR 0040 (linha 40).

### 07.1 (13/12 15:14): onde o worker roda no Floci e com que permissões

- **Questão**: o plano previa `serverless.yml` com gatilho SQS e role com `states:SendTask*`.
- **Opções**: 1) serviço ECS do Terraform em L4 no Floci, no molde do `run-worker` (`container_services` e `services.auto.tfvars`), com o repositório ECR na plataforma; permissões: ler segredos no prefixo das conexões, enviar e-mail pelo SES e ler e gravar a tabela do worker; o `process` ganha criar, trocar e apagar segredos no mesmo prefixo; o ARN curinga do prefixo vai para o SSM, porque o `task_permissions` só aceita ARN vindo de parâmetro: ganha o caminho já provado do `run-worker`; perde nada. 2) só `docker:run`: perde a implantação pelo Terraform que o `run-worker` já tem.
- **Escolhida**: 1, com o prefixo `process-platform/local/process/connections/<workspace>/` (o domínio do dono, como a convenção `process-platform/local/<domínio>/<nome>` dos segredos atuais).
- **Por quê**: precedente do `run-worker`; o prefixo do plano (`workflow/connections`) citava o serviço que não existe.
- **Fonte**: inventário de modelagem, achados 7 e 10 e seção 4; inventário da execução, seção 5.

### 07.2 (13/12 15:18): dependências novas do worker Go

- **Questão**: o worker precisa do SDK do Temporal, de um validador de JSON Schema 2020-12 (o ADR 0031 deixou a escolha para esta entrega) e dos módulos do AWS SDK for Go v2 para SES, DynamoDB e Secrets Manager. Nada disso existe no repositório além do `secretsmanager` e do `config` do `backoffice-bff`.
- **Opções**: 1) `go.temporal.io/sdk` v1.53.0 (Temporal Technologies, MIT, publicada em 08/12/2026, exige Go 1.26, a mesma linha do `backoffice-bff`), `github.com/santhosh-tekuri/jsonschema/v6` v6.0.3 (Apache-2.0, 1.306 estrelas, último push em 08/12/2026, suporta o 2020-12) e, da AWS, `sesv2` v1.81.0, `dynamodb` v1.75.1, `secretsmanager` v1.52.1 e `config`: ganha os mantidos e reconhecidos de cada tema; perde nada. 2) validar a entrada à mão, sem biblioteca de JSON Schema: ganha uma dependência a menos; perde o contrato único com o Java (`networknt`) e contraria o ADR 0031 e a rule `reuse-before-build`.
- **Escolhida**: 1. A documentação do Temporal diz que todas as versões do SDK servem a todas as versões do servidor, o que cobre o servidor local 1.32.2.
- **Por quê**: é a pesquisa de 01/12/2026 conferida de novo com ferramenta; o `xeipuuv/gojsonschema` já tinha saído por estar parado.
- **Fonte**: `proxy.golang.org` (`@latest` e `.mod` de cada módulo) e `gh api repos/...` às 15:17; Context7 (`/websites/temporal_io`, "All SDK versions support all server versions"); `plans/backend/pesquisa-open-source.md` (linhas 132 e 145).

### 07.2 (13/12 15:18): o que sai da pesquisa por causa do Temporal

- **Questão**: a pesquisa listava, para o worker Go, Watermill com `watermill-aws` (laço de consumo do SQS), `errgroup`, `sony/gobreaker` com `cenkalti/backoff` ou `failsafe-go`.
- **Opções**: 1) não adotar nenhuma: o worker não consome SQS (o SDK do Temporal faz o laço de consulta e limita as execuções por worker), a política de tentativa com intervalo crescente é do Temporal e o disjuntor não tem caso agora: ganha menos dependência; perde o disjuntor pronto se um destino lento derrubar o worker. 2) adotar o disjuntor já: perde: dependência sem caso, e o limite por conexão (P28) já impede que um destino lento ocupe todas as vagas do worker.
- **Escolhida**: 1.
- **Por quê**: o Temporal cobre o laço e a tentativa; disjuntor fica para quando houver um destino que peça.
- **Fonte**: `plans/backend/pesquisa-open-source.md` (linhas 129 a 137 e 182 a 183); ADR 0044.

### 07.2 (13/12 15:18): biblioteca para as vagas por conexão (P28)

- **Questão**: as vagas com prazo podem vir de uma biblioteca de trava no DynamoDB ou da escrita condicional do próprio SDK.
- **Opções**: 1) escrita condicional com o módulo `dynamodb` (que o worker já usa para o registro de efeito): cada vaga é um item `CONN#<workspace>#<conexão>` / `SLOT#<n>`, ocupado com `attribute_not_exists` ou prazo vencido, renovado no heartbeat da atividade e liberado só pelo dono: ganha nenhuma dependência e a renovação junto do heartbeat do Temporal; perde cerca de 60 linhas nossas, testadas atrás da porta. 2) `cirello.io/dynamolock/v2` v2.2.0 (Apache-2.0, 135 estrelas, ativo em 12/12/2026): ganha a lógica de concessão pronta; perde: é trava exclusiva (a capacidade N viraria N travas), tem a própria goroutine de renovação ao lado do heartbeat do Temporal e o próprio formato de tabela.
- **Escolhida**: 1.
- **Por quê**: a rule `reuse-before-build` põe o SDK que já está no projeto antes de biblioteca nova, e a escrita condicional é a primitiva que o repositório já usa para o limite de WIP do `board`.
- **Fonte**: `proxy.golang.org` e `gh api repos/cirello-io/dynamolock` às 15:17.

### 07.2 (13/12 15:18): Secrets Manager no `process`

- **Questão**: o `process` passa a criar, trocar e apagar segredos.
- **Opções**: 1) `io.quarkiverse.amazonservices:quarkus-amazon-secretsmanager`, pelo BOM `quarkus-amazon-services-bom` que o `process` já importa e que o `run-worker` já usa: ganha nenhuma dependência nova no repositório; perde nada. 2) cliente do AWS SDK v2 direto: perde a configuração do Quarkus (endpoint do Floci, credenciais) que os outros clientes do `process` usam.
- **Escolhida**: 1, sem pergunta: já é dependência do projeto (rule `reuse-before-build`).
- **Por quê**: mesmo padrão do `quarkus-amazon-dynamodb` e do `quarkus-amazon-s3` do `process`.
- **Fonte**: `apps/backend/run/worker/build.gradle` (linha 34) e `apps/backend/process/build.gradle` (linhas 28 e 35 a 36).

### 07.3 a 07.7 (13/12 15:21): divisão da primeira onda entre agentes

- **Questão**: os passos 07.3 a 07.17 tocam o `process`, o Go novo, o painel, o BFF, o e2e, o `run-worker` e a infra; a rule `agent-orchestration` permite até 3 agentes com listas de arquivos exclusivas, e as dependências pedem o catálogo e as conexões antes do editor e do interpretador.
- **Opções**: 1) três agentes agora: `process` (07.3 e a parte de backend do 07.4: `packages/contracts`, `apps/backend/process` e o prefixo de segredos na infra), Go (07.6 e 07.7: `tools/serverless` e `apps/backend/activity-worker`) e a tela "Conexões" no painel, só o código do painel, pelo desenho compartilhado; BFF e e2e das rotas novas depois que o OpenAPI do `process` existir: ganha as três frentes independentes andando juntas; perde: a tela segue o desenho antes do OpenAPI e pode pedir ajuste. 2) um agente por vez, na ordem do plano: ganha nenhum risco de ajuste; perde dias no cronograma. 3) dois agentes (sem a tela): ganha nenhum ajuste de tela; perde a terceira vaga parada.
- **Escolhida**: 1, com o desenho compartilhado em `/tmp/claude-1000/s/090869415733/scratchpad/07-desenho.md`, a trava única de validação (`flock` em `/tmp/claude-1000/s/090869415733/scratchpad/heavy.lock` com o `heavy-run`) e cada agente rodando, uma vez no fim, só os testes do que mudou.
- **Por quê**: as três listas de arquivos não se cruzam (o `.gitignore` da raiz fica só com o agente Go; o BFF e o e2e ficam para depois); a máquina está folgada para edição, e a validação passa por uma trava só.
- **Fonte**: rule `agent-orchestration`; `uptime` e `free -m` às 15:21; plano reescrito no 07.1.

### 07.4: escolhas do agente da tela "Conexões", lidas em 13/12 às 15:39

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-ui-conexoes.md`, decisões D1 a D13 (cada uma com as opções no arquivo).

- **D1**: o cliente é uma chave nova `connections` no `PanelApi`, e não métodos no `ProcessApi`. Por quê: cada recurso do painel tem a própria chave.
- **D2**: a lista usa o `usePagedList` existente (`Page<ConnectionData>`, `nextCursor` ausente lido como `null`). Por quê: mesmo carregamento, erro e releitura das outras listas.
- **D3**: contrato assumido antes do OpenAPI: lista `{ items }`, `POST` 201, `PATCH` com campo ausente = mantém e `null` nos cabeçalhos = limpa, `PATCH` e `DELETE` com `If-Match` da `revision`, erro `{ "error": { "code", "message", "fields" } }`. Por quê: o OpenAPI ainda não existia; a conferência fica para quando ele sair (pendência abaixo).
- **D4**: o tipo não muda na edição. Por quê: trocar `http` por `email` muda o significado do destino e do segredo.
- **D5**: os oito test kits que montam o `PanelApi` inteiro ganham `connections` (`{} as ConnectionApi` ou o falso completo). Por quê: a chave nova é obrigatória e o `tsconfig` inclui os specs.
- **D6**: criar e editar numa janela (`ConfirmModal`) sobre a lista, com Enter salvando. Por quê: padrão de `process-text-dialogs.tsx`.
- **D7**: segredo em campo `password` sempre vazio, `autoComplete="new-password"`; vazio mantém, digitado troca. Por quê: o segredo nunca volta ao painel (ADR 0044).
- **D8**: a coluna "Segredo" mostra "Não se aplica" para e-mail. Por quê: o desenho só dá segredo ao `http`.
- **D9**: o vazio é `Nenhuma conexão neste espaço.`, com ponto. Por quê: as outras telas terminam com ponto.
- **D10**: recusa do formulário com aviso geral e o motivo junto do campo, pelo `fields` ou pelo `code`. Por quê: padrão das telas com corpo de erro.
- **D11**: a tela não confere `workspace:manage` de novo. Por quê: o menu e o serviço já conferem.
- **D12**: o test kit da tela monta o `PanelApi` inteiro com `{} as XApi`. Por quê: o `tsc` recusou o objeto parcial (TS2352).
- **D13**: o spec do formulário dividido em três arquivos. Por quê: passou de 300 linhas (rule `file-size-limits`).

Conferência: nenhuma muda decisão anterior. Validação do agente: 41 de 41 testes da tela e `tsc --noEmit` do painel; o `tsconfig.spec.json` acusa 3 erros que já existiam (`run-marks.spec.ts:254`, `step-task-offers.spec.ts:10`, `use-bff-session.spec.tsx:55`), a confirmar na validação de lote.

### 07.4 (13/12 15:39): remover só o segredo de uma conexão

- **Questão**: o agente da tela apontou que o desenho não prevê tirar só o segredo, mantendo a conexão.
- **Opções**: 1) fora da 07: para tirar o segredo, troca-se o valor ou remove-se a conexão: ganha o contrato do desenho sem mudança; perde um caso raro sem caminho direto. 2) `PATCH` com `secret: null` apaga o segredo: ganha o caso; perde mais um ramo no `process`, no painel e nos testes agora.
- **Escolhida**: 1, anotado como fora de escopo no plano.
- **Por quê**: nenhum critério da 07 pede isso, e a conexão de e-mail nem tem segredo.
- **Fonte**: retorno do agente da tela, D7 e pendências.

### 07.5 (13/12 15:39): o editor antes da lib do grafo

- **Questão**: a vaga do agente da tela abriu; o 07.5 tem a parte do painel (editor) e a do backend (`process-graph` versão 5, `process-document` e a conferência da publicação no `process`). O agente do `process` ainda edita o `process` e pode tocar o `process-document`.
- **Opções**: 1) abrir agora o agente do editor, só com `apps/frontend/backoffice/src/**` (fora da tela "Conexões" já pronta), pelo desenho compartilhado (seção 3), e deixar o backend do 07.5 para quando o agente do `process` terminar: ganha a vaga em uso sem cruzar arquivos; perde: o formato do bloco no rascunho é fixado pelo painel antes da lib ler, conferido depois. 2) esperar o `process` e fazer o 07.5 inteiro de uma vez: perde a vaga parada.
- **Escolhida**: 1.
- **Por quê**: o desenho já fixa os nomes dos campos do bloco (`activityType`, `connectionId`, `inputMappings`), e o painel e a lib não dividem arquivo.
- **Fonte**: desenho compartilhado (seção 3); listas dos agentes em andamento.

### 07.6 e 07.7: escolhas do agente do Go, lidas em 13/12 às 15:52

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-go.md`, decisões D1 a D19 (cada uma com as opções no arquivo).

- **D1**: os alvos de imagem saem do `worker-layout.ts` do Java para `tools/serverless/src/generators/shared/container-targets.ts`, usado pelos dois geradores. Por quê: um molde só para os alvos de imagem.
- **D2**: imagens base fixadas por digest: `golang:1.26-alpine@sha256:d8fb4fff…` e a distroless do antigo `example-go` (`sha256:afa5c872…`). Por quê: action e imagem fixadas por digest são regra do repositório.
- **D3**: tag `scope:` deixada como pendência, com recomendação `scope:activity-worker` (decidida na entrada seguinte).
- **D4**: molde próprio do `--type=worker`, sem os arquivos comuns da Lambda; as opções de Lambda são ignoradas no worker. Por quê: recusá-las quebraria a CLI, porque o schema as preenche com padrão.
- **D5**: health por `GET /health` e pelo subcomando `<binário> health`; no `SIGTERM`, o worker drena e o health fecha por último (25 s, abaixo dos 30 s do `stopTimeout`). Por quê: distroless não tem `curl`.
- **D6**: `LOG_LEVEL` inválido falha na partida. Por quê: configuração validada num ponto só (`apps/backend/AGENTS.md`).
- **D7**: `COPY go.*` no `Dockerfile` antes do código, para o cache de módulos.
- **D8**: catálogo atrás de porta no núcleo; `jsonschema` só no adaptador. Por quê: núcleo sem biblioteca de infraestrutura.
- **D9**: o worker confere na partida a estrutura do que usa (categoria, tipo de conexão, perfil, prazos, heartbeat menor que o prazo, esquema que compila) e falha se o catálogo vier vazio.
- **D10**: erros num tipo só, `core.ActivityError`, com `Kind` (`transient`, `failed`, `uncertain`) e `Code` estável; o entrypoint traduz para `ActivityTransient`, `ActivityFailed` e `UncertainEffect`.
- **D11**: o conector devolve `core.CallError` dizendo o que se sabe (não saiu, recusado, sem resposta); erro desconhecido, inclusive cancelamento, vale como sem resposta (o lado seguro); destino bloqueado por SSRF é recusa.
- **D12**: repetir depois de a chamada sair só com `safeToRepeat` da atividade ou cabeçalho de idempotência da conexão.
- **D13**: a porta de efeitos ganha escrita condicional e o desfazer do "enviado" quando a chamada não saiu. Por quê: sem isso, uma falha de DNS viraria incerta na nova tentativa.
- **D14**: a chamada termina 3 s antes do prazo da atividade; gravar o "concluído" e liberar a vaga têm prazo próprio de 5 s, mesmo depois do cancelamento.
- **D15**: a vaga é renovada junto do heartbeat; falha na renovação vira aviso pela porta `Monitor` e não interrompe a chamada em voo.
- **D16**: `test`, `lint` e `build` do worker dependem de `contracts:sync-go`.
- **D17**: o catálogo entra na imagem pelo `COPY internal`; sugestão de tirar `entries` do contexto pelo `.dockerignore`.
- **D18**: documentação fora da lista dele ficou como pendência (`apps/backend/AGENTS.md`, `skill-go`, guias, índice de escopos).
- **D19**: corrigido um teste dele que procurava `HEALTHCHECK` no texto inteiro do `Dockerfile` (o molde estava certo).

Conferência: nenhuma muda decisão anterior. Validação do agente: `pnpm nx test activity-worker` (núcleo 100%, catálogo 92,9%, `cmd` 95,8%), `pnpm nx test nx-serverless` (302 testes) e `check-instructions` ok. Pendências levadas ao 07.16: o `.github/workflows/sonar.yml` roda `go test` sem o Nx (sem o `contracts:sync-go`, o `go:embed` não compila), o índice de escopos, a label de área e a documentação do tipo novo.

### 07.6 (13/12 15:52): tag de escopo e label de área do `activity-worker`

- **Questão**: o worker nasceu sem tag `scope:` e sem label de área no `.github/labeler.yml` e na rule `github-tracking`.
- **Opções**: 1) `scope:activity-worker` e label nova `area:activity-worker` (na tabela da Configuração da rule, no `labeler.yml` e criada no GitHub): ganha o padrão `scope:<serviço>` dos outros serviços e o filtro por parte do sistema; perde uma label a mais. 2) reaproveitar `scope:run` e `area:run`: ganha nenhuma label nova; perde: o ADR 0030 trata o worker como unidade própria, e o filtro misturaria execução e conectores.
- **Escolhida**: 1, aplicada no 07.16 com a documentação.
- **Por quê**: padrão de todos os serviços; a rule `github-tracking` manda a label nova entrar primeiro na Configuração e no `labeler.yml`.
- **Fonte**: retorno do agente do Go (D3 e pendências); rule `github-tracking` (seção "Labels, milestones e PRs").

### 07.8 a 07.10 e 07.12 (13/12 15:54): quem faz o resto do worker Go

- **Questão**: o entrypoint do Temporal, os adaptadores (DynamoDB, Secrets Manager, SES), o conector HTTP e o teste das vagas com 3 workers ficam todos no `apps/backend/activity-worker`, sobre as portas que o agente do Go acabou de escrever.
- **Opções**: 1) continuar o mesmo agente, pela mensagem, com a mesma lista de arquivos (sem o `tools/serverless`): ganha o contexto do núcleo que ele escreveu; perde: contexto longo no agente. 2) agente novo: ganha contexto limpo; perde a releitura do núcleo inteiro.
- **Escolhida**: 1. Os testes de integração rodam contra o Floci e o Temporal locais, que estão no ar (`docker ps` às 15:53), com tag de build e sufixo `_integration_test.go` (rule `services-go`).
- **Por quê**: o trecho seguinte depende só das portas dele, e nenhum outro agente toca o worker.
- **Fonte**: retorno do agente do Go; `docker ps` às 15:53.

### 07.4 (13/12 16:03): contrato do `PATCH` e do `DELETE` de conexão (divergência entre o `process` e a tela)

- **Questão**: o agente do `process` implementou o `PATCH` e o `DELETE` sem `If-Match` (revisão no corpo, `409 conflict` na disputa), com `null` = mantém e `""` = limpa cabeçalho, e `secret: ""` tirando o segredo; a tela manda `If-Match` com a `revision`, trata `412` e `428` e manda `null` para limpar cabeçalho. O desenho não fixava esses pontos.
- **Opções**: 1) alinhar o `process` à tela e às rotas de processo do próprio serviço: `If-Match` obrigatório no `PATCH` e no `DELETE` (`428 precondition_required` sem ele, `412 precondition_failed` com revisão velha, `ETag` com a `revision`), `null` explícito também limpa cabeçalho (com `""` mantido) e `secret: ""` continua tirando o segredo: ganha a convenção do serviço e a proteção contra edição sobre dado velho; perde cerca de uma hora e uma rodada dos testes do `process`. 2) a tela muda para mandar `""` e tira o `If-Match`: ganha menos trabalho no backend; perde a proteção e se afasta das rotas de processo do mesmo serviço.
- **Escolhida**: 1. O `secret: ""` fica no backend, sem botão na tela: o corte do 07.4 ("remover só o segredo") vale para a tela.
- **Por quê**: a convenção já existe no `process` (rotas de processo com `If-Match`), e a tela foi escrita sobre ela.
- **Fonte**: mensagem do agente do `process` às 16:02 (`connection-api.ts`, linhas 38 a 53, e `connection-errors.ts` do painel; `ChangeProcessRequest` do `process`).

### 07.4: segunda rodada do agente da tela, lida em 13/12 às 16:08

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-ui-conexoes.md`, seção "Revisão depois da resposta de `impl-process-07`" (D14 a D17). O agente da tela foi retomado por uma mensagem direta do agente do `process` com as diferenças de contrato e ajustou a tela antes de chegar a decisão das 16:03; os ajustes ficam compatíveis com ela.

- **D14**: o `PATCH` limpa cabeçalho com `""`. Por quê: era o que o serviço fazia; com a decisão das 16:03, `""` e `null` limpam, então segue valendo.
- **D15**: segredo e cabeçalho do segredo andam juntos no formulário; apagar o cabeçalho tira o segredo (`{ "authHeader": "", "secret": "" }`). Por quê: o `process` recusa um sem o outro com `400` sem `fields`, e só o formulário consegue apontar o campo. Substitui a pendência do D7; o corte "botão para remover só o segredo" segue de pé, porque não há botão: o segredo sai junto do cabeçalho.
- **D16**: textos próprios para a disputa e para o `400 invalid_input` sem `fields`. Por quê: a mensagem genérica não dizia nada. Com a decisão das 16:03, a disputa responde `412`, que já tinha texto.
- **D17**: `If-Match` mantido no `PATCH` e no `DELETE`, sem mudança. Por quê: funciona com o serviço exigindo o cabeçalho, como ficou decidido.

Conferência: compatível com a entrada das 16:03. Divergência de processo anotada: a mensagem direta entre agentes retomou um agente já concluído; a partir daqui, os briefings pedem que divergência vá só a quem orquestra.

### 07.5: escolhas do agente do editor, lidas em 13/12 às 16:11

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-ui-editor.md`, decisões D1 a D17 (cada uma com as opções no arquivo).

- **D1**: o catálogo de atividades entra no `ProcessApi` (`listActivityTypes`), ao lado do `listNodeTypes`, sem chave nova no `PanelApi`. Por quê: o dono da rota é o `process`, como o catálogo de nós.
- **D2**: entrada do catálogo fora do recorte do ADR 0035 é descartada sozinha, sem derrubar as outras.
- **D3**: os avisos ficam junto de cada controle (atividade, conexão, campo obrigatório); a recusa de verdade é do `process`.
- **D4**: em `automated-task` e `send-message`, o editor de "Campos do resultado" virou a lista do `output` da atividade, só para leitura; o `fields` antigo fica no documento, sem edição nem oferta às expressões.
- **D5**: os campos de texto livre antigos ficam visíveis como descrição, abaixo da atividade.
- **D6**: catálogo e conexões são lidos ao abrir o editor e chegam ao painel por um contexto.
- **D7**: a lista mostra a versão mais nova de cada atividade e a versão que o bloco já usa; o envio de mensagem só vê `category: message`.
- **D8**: ao trocar de atividade, a conexão fica se for do mesmo tipo, e ficam só as expressões dos campos que a nova atividade também tem.
- **D9 e D10**: expressão em branco tira a entrada da lista; a escrita passa pelo comando `setActivityInput`.
- **D11 a D13**: mapa local dos nomes de tipo de conexão (o da tela "Conexões" ficou fora da lista dele); `offeredSteps({ graph, activityResult })` para as sugestões; o test kit de processos ganhou um falso vazio de conexões.
- **D14 a D17**: reuso do `ExpressionInput` onde está; `tsc` também nos specs; divisão do `activity-fields.tsx`; escolha dos specs a rodar.

Formato gravado no bloco: `"activityType": "http.request.v1"`, `"connectionId": "c-erp"`, `"inputMappings": [{ "id": "…", "key": "method", "expression": "\"POST\"" }]`. Validação do agente: 380 testes em 31 specs, Biome e `tsc` limpos (o `tsconfig.spec.json` segue com os 3 erros que já existiam). Pendências levadas adiante: e2e e BFF das rotas novas, a simulação do `process` pelo `output` da atividade na semântica 3 e um código por campo da entrada com `itemId` (backend do 07.5), documentação (07.16).

### 07.5 (13/12 16:11): permissão da leitura das conexões para quem desenha processos

- **Questão**: o desenho pôs a lista de conexões só com `workspace:manage`; quem desenha processos só com `processes:update` não consegue escolher a conexão no editor.
- **Opções**: 1) `GET` da lista e por id aceitam também `processes:read`; criar, alterar e remover continuam com `workspace:manage`: ganha o editor funcionando para quem desenha; a resposta não tem segredo, então a leitura não expõe nada sensível; perde nada. 2) rota de leitura reduzida (id, nome e tipo) com `processes:read`: ganha a menor exposição; perde uma rota a mais no `process`, no BFF e no e2e. 3) manter `workspace:manage`: perde o editor para quem não administra o espaço.
- **Escolhida**: 1.
- **Por quê**: a resposta já não carrega segredo (ADR 0044), e o catálogo de atividades usa a mesma permissão de leitura.
- **Fonte**: retorno do agente do editor, pendência 3; desenho compartilhado, seção 2.

### 07.8 a 07.10 e 07.12: escolhas do agente do Go (rodada 2), lidas em 13/12 às 16:19

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-go.md`, seção "Rodada 2", decisões R2-D1 a R2-D18 (cada uma com as opções no arquivo).

- **R2-D1**: versões das dependências as do 07.2; o SDK da AWS já é dependência do repositório.
- **R2-D2**: o segredo da conexão é o valor do cabeçalho, em texto, no Secrets Manager.
- **R2-D3**: `HTTP_PRIVATE_ALLOWLIST` só aceita entradas `host:porta`, casadas antes da resolução, e só com `AWS_ENDPOINT_URL` definida (ambiente local); sem ela, a partida falha.
- **R2-D4**: mudança no núcleo: o `SentMark` ganha `Attempt` (o dono da vaga), para a retentativa interna do SDK do DynamoDB depois de uma gravação que deu certo não virar efeito incerto falso.
- **R2-D5**: SES sem retentativa do próprio SDK (a tentativa é do Temporal).
- **R2-D6**: cada versão do catálogo é ligada ao conector no código; versão nova sem conector faz o worker falhar na partida.
- **R2-D7**: conexão com `authHeader` e sem segredo é recusa (`secret_missing`, vira incidente); Secrets Manager indisponível é transitório; sem cache do valor, a troca vale na chamada seguinte.
- **R2-D8**: no HTTP, 429 é transitório e 3xx conclui; o erro do transporte é desembrulhado do `url.Error` para o log não levar o endereço com a query.
- **R2-D9**: sem proxy do ambiente (o proxy discaria no lugar da proteção) e sem seguir redirecionamento.
- **R2-D10**: só as versões do perfil `standard` entram na fila `activity-standard`.
- **R2-D11**: a causa do `ActivityTransient` vai só para o log da tentativa, não para o histórico do Temporal.
- **R2-D12**: o health é só de vida (204): Temporal fora do ar não reinicia as réplicas.
- **R2-D13**: retenção: efeito por 30 dias, vaga até 1 dia depois do último prazo; leitura do efeito sempre consistente.
- **R2-D14**: adaptadores em `internal/dynamo`, `internal/secrets`, `internal/httpcall` e `internal/email`.
- **R2-D15**: entrypoint testado com o `testsuite` do SDK; a renovação a cada meio heartbeat fica coberta no núcleo com `synctest`.
- **R2-D16**: correção de produção (não do teste): o endereço com a query ia para o log; só o pacote `internal/httpcall` rodou de novo.
- **R2-D17**: no SES, limite de taxa e falta de conexão são transitórios; recusa do lado de quem chama é permanente; o código do SES vai só para o log.
- **R2-D18**: o teste de integração das vagas cria e apaga uma tabela de nome único no Floci; os testes de integração ficam fora dos alvos do Nx, para não entrarem no `affected`.

Conferência: R2-D4 muda o núcleo do 07.7 de forma compatível com o desenho; R2-D7 traz o código `secret_missing`, que o painel precisa conhecer no texto do incidente (07.14). Validação do agente: `pnpm nx test activity-worker` (núcleo 100%, demais pacotes de 92% a 100%) e `go test -race -tags integration ./...` contra o Floci (envio pelo SES visto em `/_aws/ses`; pico de 2 chamadas com 3 `Runner` e capacidade 2). Pendências levadas ao 07.11 (SSM, TTL, variáveis, health check e permissões da task), ao 07.16 (revisão `security` e o `sonar.yml`).

### 07.11 (13/12 16:20): quem faz a infra do worker e quando

- **Questão**: a tabela do worker e os parâmetros SSM entram no `infra/terraform/envs/local/data/main.tf`, que o agente do `process` editou para o prefixo dos segredos; o ECR e o serviço ECS entram na plataforma e em `services.auto.tfvars`. O agente do `process` agora só roda testes e ajusta o código do `process`.
- **Opções**: 1) o agente do Go faz o 07.11 agora (Terraform, imagem, `docker:push-floci`, `plan` e `apply` no Floci), com a lista `infra/terraform/**` e `apps/backend/activity-worker/**`: ganha quem conhece as variáveis, o health check e as permissões do worker; o `data/main.tf` já foi liberado pelo `process`; perde nada. 2) esperar o fim do agente do `process`: perde tempo sem ganho, porque ele não volta à infra.
- **Escolhida**: 1, com `apply` só no Floci (configuração local), validação pesada com a trava e o `heavy-run`, e sem tocar nos parâmetros do `process` já escritos.
- **Por quê**: as listas não se cruzam a partir de agora; o deploy no Floci é o padrão do repositório (`AGENTS.md` da raiz, "Serviços serverless").
- **Fonte**: `git status --short infra/` às 16:20; mensagem do agente do `process` (aviso do `data/main.tf`); retorno do agente do Go (pendências de infra).

### 07.11: escolhas do agente do Go (rodada 3), lidas em 13/12 às 16:30

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-go.md`, seção "Rodada 3" (7 decisões, com as opções no arquivo).

- **Identidade do SES**: chave nova `platform/ses-identities/arn` (ARN `identity/*`) na plataforma, porque o `task_permissions` só aceita ARN lido do SSM e a identidade de envio é fundação da conta (L1).
- **Prefixo dos segredos**: o `apply` do `data` criou também as duas chaves do prefixo que o agente do `process` declarou e não tinha aplicado (só criações, e o worker depende delas).
- **Parada antes do `services`**: o `plan` recriaria a task definition do `run-worker` (1 alteração e 1 destruição), porque a tag de imagem é uma só sobre `apps/backend` e `packages` e passou de `sha-20ed51e-…` (implantada) para `sha-77b2168-…`, que não existe no ECR do `run-worker`; o agente parou sem aplicar, como pedia o briefing.
- **Conferência sem ECS**: a imagem `sha-77b2168-dirty-c00a2e008eab` (35,1 MB) subiu pelo `docker:run`, conectou ao namespace `process-platform-local` e consultou a fila `activity-standard` (poller `UNVERSIONED`); health pelo binário e `SIGTERM` saíram com 0; o container foi removido.
- **Divergência anotada**: o README do Terraform diz que o `apply` do `services` depende do push da imagem de cada serviço, mas o `project.json` depende só do `init`, e o `local:provision` não publica imagens; o agente não mudou isso, para o worker não ficar diferente do `run-worker`.

### 07.11 (13/12 16:30): como aplicar o `services` sem recriar o `run-worker`

- **Questão**: o `apply` completo do `services` recriaria a task do `run-worker` com uma tag que não existe no ECR dele.
- **Opções**: 1) `apply` só do worker (`-target='module.ecs["activity-worker"]'` e `-target='aws_iam_role_policy.ecs_task["activity-worker"]'`): ganha o worker no ar sem tocar no `run-worker`; perde: a diferença de tag do `run-worker` fica para o próximo `apply` completo. 2) fixar a tag antiga no registro do `run-worker`: perde: um valor fixo que envelhece no arquivo versionado. 3) publicar o `run-worker` com a tag atual, aplicar tudo e promover: ganha o ambiente alinhado; perde: reimplanta o `run-worker` antes de o interpretador do 07.13 existir, e de novo no 07.15.
- **Escolhida**: 1. O `apply` completo, com o `run-worker` publicado e promovido, fica no 07.15, depois do interpretador.
- **Por quê**: o `run-worker` muda de qualquer forma no 07.13; reimplantá-lo agora seria trabalho dobrado.
- **Fonte**: retorno do agente do Go (rodada 3, opções 1 a 3).

Resultado do `apply` com alvos (lido às 16:32): `plan` gravado em arquivo só com os dois alvos do worker (7 a criar, nada alterado nem destruído, nenhuma linha do `run-worker`) e aplicado sem replanejar; serviço `ACTIVE` com 1 de 1 task (`task-definition/activity-worker:1`), health 0 dentro do container, poller na fila `activity-standard` sem Worker Versioning; o `run-worker` segue na `task-definition/run-worker:8`.

### 07.5 e 07.13 (13/12 16:33): segunda onda: lib do grafo e BFF com e2e

- **Questão**: com o Go concluído, há duas vagas; o agente do `process` ainda edita `apps/backend/process`. O backend do 07.5 tem uma parte na lib (`process-graph`: catálogo de nós versão 5, semântica 3, regras do bloco; `process-document`: leitura e escrita dos campos novos) e uma no `process` (conferência da conexão na publicação, simulação pelo `output`); o 07.13 precisa da lib aceitando `retry` e `skip` para atividades; o BFF e o e2e das rotas novas não dividem arquivo com ninguém.
- **Opções**: 1) agora, um agente para a lib (`packages/process-graph`, `packages/process-document`, com a mudança do `RunActions` do 07.13) e um para o BFF e o e2e (`apps/backend/backoffice-bff`, `apps/frontend/backoffice-e2e`, sem rodar o e2e, que é de quem orquestra no fim); a parte do `process` do 07.5 e o interpretador do 07.13 depois, em sequência, para o `run-worker` não compilar contra uma lib pela metade: ganha as duas vagas em uso sem cruzar arquivo; perde: o e2e é escrito com o OpenAPI do `process` quase final (falta só o ajuste de permissão). 2) esperar o `process` terminar: perde as duas vagas paradas.
- **Escolhida**: 1.
- **Por quê**: as listas não se cruzam, e a ordem lib -> interpretador evita o defeito que a rule `agent-orchestration` cita (um agente deixando o núcleo sem compilar para o outro).
- **Fonte**: `git status --short packages/ apps/backend/backoffice-bff apps/frontend/backoffice-e2e` às 16:32 (o `process-document` não foi tocado); rule `agent-orchestration`; retorno do agente do editor (pendências 1, 2, 4 e 5).

### 07.5 e 07.13: escolhas do agente da lib do grafo, lidas em 13/12 às 16:59

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-graph.md`, decisões G1 a G16 (cada uma com as opções no arquivo).

- **G1**: as regras do bloco ficam numa classe própria (`ActivityRules`) que devolve o tipo de problema que o validador já usa.
- **G2**: `inputMappings` usa o `DATA_MAPPINGS` que já existe (formato dos `dataInputs`).
- **G3**: os "Campos a preencher" (`fields`) continuam no catálogo dos dois tipos, com o porquê num `NOTE:`. Por quê: tirar mudaria o formulário das versões das semânticas 1 e 2 em execução. Diverge do painel, que não os edita mais nesses tipos (D4 do editor); a divergência é aceita: o documento guarda os dois, e o editor só esconde.
- **G4**: `activityType` e `connectionId` obrigatórios e `inputMappings` condicional na versão 5; a decisão de tirar os avisos de sistema e destinatário e rebaixar os campos antigos para opcional fica para o `process`.
- **G5**: porta `ActivityTypes` síncrona (`Optional<ActivityType> find(ActivityRef)`, `none()`, `of(Collection)`), porque a lib é Java puro sem Mutiny e o catálogo é imutável; prazo, heartbeat e tentativas ficam fora da porta (o `run-worker` lê do catálogo embutido).
- **G6**: semântica 3 decidida pelo predicado público `ActivityBlocks.runsActivity(Node, Semantics)`, para o `run-worker` desviar pela mesma regra.
- **G7 e G13**: nas expressões das etapas seguintes, os campos do resultado vêm da saída da atividade, com a chave igual ao nome da propriedade (`messageId` não passa pelo formato de chave, que só aceita minúsculas), por `ActivityBlocks.activityResult(...)` e `OfferedStep.of(graph, semantics, activities)`.
- **G8**: acréscimo aditivo: sobrecargas de `RunLevel.of` e `RunLevel.withChildRuns` com o catálogo, para o resultado do worker e o `confirm` guardarem os valores; as assinaturas antigas delegam com `ActivityTypes.none()`.
- **G9**: a conferência de existência e tipo da conexão fica no `process`, pelo `connectionUses(...)` e `ConnectionUse.check(tipo)`, com a mesma recursão do `GraphValidator.innerIssues`; a mesma lista serve ao índice de uso.
- **G10 e G11**: códigos e mensagens no padrão dos problemas do grafo; `itemId` = nome do campo; expressão em branco, chave repetida e chave com espaço recusadas.
- **G12**: `reopen` e `skip` valem só para a etapa que executa atividade (semântica 3 com `activityType`); nas semânticas 1 e 2, essas etapas seguem recusando.
- **G14 a G16**: validação pelos projetos do `settings.gradle`; leitura da atividade escrita no bloco; testes novos ao lado dos existentes e o README da lib.

Conferência: G3 diverge do painel e fica aceita (acima); nenhuma muda decisão anterior. Validação do agente: `process-graph` 303 testes e `process-document` 34, sem falha; `:process-core`, `:run-core` e `:run-worker` compilam. Pendências para o `process` (próximo agente): ligar o `ActivityRules` ao `GraphValidator`, trocar as chamadas do `DataRules` e do `Simulation.java:59`, `src/test/resources/node-types.json` na versão 5 (e a cópia do e2e), as fixtures `validation-parity`, o README (catálogo "versão 4") e pular as regras de campo antigo nos blocos de atividade; para o `run-worker` (07.13): catálogo em `RunDocuments.planOf` e desvio por `ActivityBlocks.runsActivity`.

### 07.13 (13/12 17:00): como o `run-worker` lê o catálogo de atividades

- **Questão**: o `run-worker` precisa do catálogo (porta `ActivityTypes` da lib e prazo, heartbeat e tentativas, que ficaram fora da porta). O `process` lê as entradas de `packages/contracts/activities` copiadas no build pelo `processResources`, com um índice, como o `outbox` faz com `contracts/schemas`.
- **Opções**: 1) o `run-worker` lê as mesmas entradas pelo mesmo mecanismo, com um adaptador próprio: ganha o contrato como fonte única (ADR 0031: cada serviço lê o contrato com o próprio adaptador) e nenhuma lib nova; perde umas dezenas de linhas de leitura parecidas nos dois serviços. 2) lib Java nova em `packages/` com o leitor, usada pelos dois: ganha a leitura num lugar só; perde uma lib a mais (Gradle, tags, README) no meio da entrega, sem gerador do Nx para lib Java. 3) o interpretador recebe a política na entrada vinda do `process`: perde: o `process` não executa nada e não deveria ditar a política de execução.
- **Escolhida**: 1. Se um terceiro consumidor aparecer, o leitor vira lib.
- **Por quê**: segue o precedente do `outbox` e do `process` e o modelo do ADR 0031.
- **Fonte**: retorno do agente do `process` (decisão do catálogo no Java: `packages/outbox/build.gradle`, linhas 33 a 41); retorno da lib do grafo (G5).

### 07.13 (13/12 17:00): abrir o interpretador agora

- **Questão**: a lib do grafo terminou e o `process` ainda valida; o interpretador mexe só no `run` (`apps/backend/run/**`) e no `packages/run-persistence`.
- **Opções**: 1) abrir agora, sem o painel nem o e2e (o contrato do painel para os valores novos e os falsos do `run` no e2e ficam para o agente do 07.14, na mesma entrega): ganha a vaga em uso; perde nada, porque as listas não se cruzam. 2) esperar o `process`: perde tempo.
- **Escolhida**: 1.
- **Por quê**: a ordem "painel antes do `run`" vale para implantação, e a 07 implanta tudo junto no 07.15.
- **Fonte**: listas dos agentes em andamento; inventário das telas, achado 3.

### 07.3 a 07.5: escolhas do agente do BFF e do e2e, lidas em 13/12 às 17:03

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-bff-e2e.md`, decisões D1 a D16 (cada uma com as opções no arquivo).

- **D1**: as rotas do BFF foram montadas pelos recursos JAX-RS antes de o OpenAPI trazer as conexões, e conferidas depois contra o OpenAPI regravado.
- **D2**: o `process` simulado lê o catálogo direto de `packages/contracts/activities` (só os `*.v<n>.json`), como o `sync-go`.
- **D3**: o falso não confere permissão; a negativa é da tela, como nas rotas de processo do falso.
- **D4 a D6**: o estado das conexões fica no mundo do teste (um por teste); o falso aplica as regras do contrato (revisão, `If-Match`, em uso, nome repetido, destino recusado, par segredo e cabeçalho, segredo nunca devolvido), na mesma ordem de recusa do `process`.
- **D7**: o "processo novo" do editor é semeado só com rascunho, e o bloco entra pela paleta, com a chave `registrar` para o caminho do resultado ser fixo.
- **D8**: conexões de exemplo compartilhadas pelos dois specs (`connection-seeds.ts`).
- **D9**: o repasse da revisão (`If-Match` na ida, `ETag` na volta) e do erro provado em casos novos dos testes do BFF.
- **D10 e D16**: validação do e2e por Biome e `tsc` (o e2e não tem testes de unidade dos falsos).
- **D11 e D12**: o teste do BFF esperou o OpenAPI regravado (resposta de quem orquestra às 16:47).
- **D13**: falha do teste novo dele na primeira rodada (comparava o `ETag` com chave de cabeçalho fora da forma canônica); só o teste mudou, e o código de produção não.
- **D14**: o falso conferido contra o OpenAPI regravado com o mesmo Ajv estrito do e2e, por um script no scratchpad (12 conferências ok).
- **D15**: o `node-types.json` do e2e não foi copiado, porque o original do `process` ainda está na versão 4 (a cópia fica para quem orquestra, depois do `process`).

Conferência: nenhuma muda decisão anterior. Validação do agente: `pnpm nx test backoffice-bff` (o `cmd` em 92,7%, com o teste de contrato contra o OpenAPI regravado), Biome e `tsc` do e2e, `check-instructions` ok. Specs novos: "Conexões" (9 testes) e "Atividades no editor de processos" (3 testes); o e2e roda no fim, com quem orquestra.

### 07.14 (13/12 17:03): o painel da execução antes do OpenAPI do `run`

- **Questão**: o agente do interpretador ainda define os corpos dos fatos e o OpenAPI do `run`; o painel precisa conhecer a espera `activity`, as origens `activity-failed` e `uncertain-effect`, as resoluções e os fatos `activity-started` e `activity-completed` (desenho, seção 6), e o código `secret_missing` do worker.
- **Opções**: 1) abrir agora o agente do painel só com `apps/frontend/backoffice/src/**`, pelo desenho, deixando os falsos do `run` no e2e e a conferência contra o OpenAPI do `run` para depois do interpretador: ganha a vaga em uso; perde: pode pedir um ajuste pequeno nos leitores quando o OpenAPI sair. 2) esperar o interpretador: perde tempo.
- **Escolhida**: 1.
- **Por quê**: os nomes estão fixados no desenho; o ajuste, se houver, fica nos leitores do contrato.
- **Fonte**: desenho compartilhado (seção 6); retorno da Go (R2-D7, `secret_missing`); inventário das telas (achado 3, o painel descarta valor desconhecido).

### 07.13 (13/12 17:10): avaliar os `inputMappings` da etapa aberta

- **Questão**: o escopo das expressões de uma etapa (`etapas.<bloco>.<campo>` do nível dela e `entrada` do subprocesso embutido) só sai de classes de pacote da lib (`RunExpressions`, `RunPlace`); de fora, `RunOutputs.offeredBy` serve só à raiz, e um bloco de atividade num canvas interno teria o escopo errado.
- **Opções**: 1) método público novo e puro na lib, `ActivityBlocks.inputOf(RunLevel plan, RunState state, String ref, ExpressionEngine expressions)` devolvendo `ActivityInput(values, problems)`, no padrão do `RunOpenSteps.initialValues`, feito pelo agente do interpretador com a lista ampliada só para isso: ganha a regra num lugar só; perde nada. 2) `RunOpenSteps.scopeOf` público e o worker avalia: perde a normalização do valor (`RunExpressions.value`) duplicada no worker. 3) copiar a lógica no worker: duplica regra da lib.
- **Escolhida**: 1, com `packages/process-graph/**` na lista do agente do interpretador só para esse método e os testes dele; nenhum outro agente edita a lib agora.
- **Por quê**: a recomendação dele evita regra duplicada, e a lib está livre (o agente dela encerrou às 16:59).
- **Fonte**: mensagem do agente do interpretador às 17:09.

### 07.14: escolhas do agente do painel da execução, lidas em 13/12 às 17:14

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-ui-run.md`, decisões D1 a D10 (cada uma com as opções no arquivo).

- **D1**: o título da atividade vem em `activations[].activityTitle` (opcional; sem ele, "Atividade automática").
- **D2 e D3**: o motivo da falha vem em `incident.detail { code, message }`; texto próprio para `secret_missing`, `invalid_destination` e `http_client_error`; código novo mostra a mensagem do worker; sem nada, frase geral.
- **D4**: o `retry` do efeito incerto exige marcar "Entendo que o efeito pode acontecer duas vezes".
- **D5 e D8**: situação `running-activity` no cartão e seção "Atividade" no painel do bloco do diagrama, além do "Executando: <título>" pedido.
- **D6**: o texto da causa do incidente numa função (`incidentCauseText`), por causa do motivo variável.
- **D7**: fatos `run.activity-started.v1` (`activityTitle`, `connectionName`) e `run.activity-completed.v1` (`summary`), com a frase degradando quando falta algum campo.
- **D9**: testes novos ao lado do código.
- **D10**: o contrato continua recusando a execução com espera desconhecida (o leitor devolve `null`, e a página inteira sai do formato, mais grave que o "descarta" do inventário): o `run` só emite os valores novos junto deste painel.

Conferência: os formatos assumidos (D1, D2, D7, e o `uncertain-effect` com `fields` e `initialValues` para o `confirm`) vão ao agente do interpretador como o contrato a seguir (entrada abaixo). Validação do agente: 19 specs, 285 testes, Biome e `tsc` limpos. Achado: o `run-step-states.ts` passou de 300 linhas (297 para 315) nesta entrega.

### 07.13 e 07.14 (13/12 17:14): quem se alinha a quem nos valores novos da execução

- **Questão**: o painel assumiu formatos para os valores novos (acima); o interpretador ainda está escrevendo os dele.
- **Opções**: 1) o `run` segue os formatos do painel (`activityTitle` na ativação, `detail { code, message }` no incidente, os dois fatos com essas chaves, `uncertain-effect` com `fields` e `initialValues` do resultado), salvo motivo forte, que volta a quem orquestra: ganha o painel pronto e testado sem mudança; perde: o interpretador ajusta nomes. 2) o painel se ajusta ao que o `run` emitir: perde uma rodada a mais no painel.
- **Escolhida**: 1.
- **Por quê**: o painel já está testado, e os nomes seguem o desenho (seção 6).
- **Fonte**: retorno do agente do painel da execução; desenho compartilhado.

### 07.14 (13/12 17:14): o `run-step-states.ts` acima de 300 linhas

- **Questão**: o arquivo passou de 297 para 315 linhas nesta entrega (rule `file-size-limits`).
- **Opções**: 1) o mesmo agente extrai os `add*Wait` para `run-wait-marks.ts` agora, com os testes do arquivo: ganha o limite respeitado no que a entrega mudou; perde poucos minutos. 2) deixar para depois: perde a rule no código desta entrega.
- **Escolhida**: 1. Os outros dois arquivos acima do teto (`run-step-panel.tsx`, `run-contract.ts`) já passavam antes e ficam como achado do Escoteiro.
- **Por quê**: a regra vale para código novo ou alterado; o que já existia só muda a pedido.
- **Fonte**: retorno do agente do painel da execução (achado 2).

Resultado da extração (lido às 17:16, D11 do retorno do painel da execução): `run-step-states.ts` de 315 para 199 linhas; `run-wait-marks.ts` novo (153 linhas) com `WaitMarks`, `emptyWaitMarks`, `addWaitMarks` (na mesma ordem de antes) e `addCompensation`; sem mudança de comportamento. Validação: `processos/execucao/` com 10 specs e 63 testes, Biome e `tsc` limpos.

### 07.5 e 07.13 (13/12 20:54): retomada depois do limite de uso

- **Questão**: às 17:33, os agentes do `process` (validação final do 07.3 e do 07.4) e do interpretador (07.13, no meio dos testes do workflow) pararam pelo limite de 5 horas de uso, que reiniciou às 19:50. O relato do `process` não muda desde 16:56; o OpenAPI do `process` foi regravado por volta de 16:59, então parte da validação dele rodou. Nada roda na máquina agora (carga 0,04).
- **Opções**: 1) retomar os dois agentes pela mensagem, cada um com o próprio contexto: ganha o que cada um já sabe do código; perde: o estado exato onde pararam precisa ser conferido por eles. 2) agentes novos com o relato de cada um: ganha contexto limpo; perde a releitura de tudo e o risco de refazer trabalho pela metade.
- **Escolhida**: 1: o do `process` confere a validação final e fecha; o do interpretador termina os testes e roda a validação dele, e só depois o agente da parte do `process` no 07.5 entra no `process`.
- **Por quê**: os dois estavam no fim do trabalho, e o contexto deles cobre o que ficou pela metade.
- **Fonte**: mensagens de falha dos dois agentes às 17:33 ("You've hit your 5-hour limit"); `git status` e `uptime` às 20:54.

### 07.3 e 07.4: escolhas do agente do `process`, lidas em 13/12 às 20:56

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-process.md`, decisões D1 a D25 (cada uma com as opções no arquivo; D23 e D24 são as decisões de quem orquestra das 16:03 e 16:11).

- **Catálogo no Java**: as entradas de `packages/contracts/activities` copiadas no build pelo `processResources`, com `index.txt`, e carregadas na partida (`ClasspathActivityCatalog`), como o `outbox` faz com os esquemas; o `sync-go` copia só as entradas, sem o meta-esquema.
- **Segredo**: `SecretString` é o valor do cabeçalho, sem JSON; segredo novo vai ao Secrets Manager antes de a conexão ser gravada e o removido sai depois (`SecretRollback` desfaz no erro); a role do `process` só tem o prefixo; `ConnectionSecretLeakTest` confere resposta e log sem o segredo.
- **Em uso**: o índice gravado na transação da publicação bloqueia o `DELETE` sem corrida; `Versions.publish` recebe `Set<ConnectionId>`; `VersionConnections.of` ainda não lê os blocos (fica para a parte do `process` no 07.5).
- **Contrato**: `If-Match` e `ETag`, `null` limpando cabeçalho (D23); `GET` com `processes:read` (D24, que desfez a marca de quem chamou da D3, com os arquivos dela de volta ao `HEAD`); corpo do `PATCH` como classe com setters, para distinguir ausente de `null` (D25).
- **Onde moram os adaptadores e a permissão**: `ProcessPermission` com `workspace:manage`; adaptadores do Secrets Manager e do classpath em `adapters/out`, como os outros; parâmetros SSM do prefixo em L2.

Conferência: nenhuma muda decisão anterior. Validação do agente: locks, `spotlessApply`, `:process-core:test`, `contracts:validate`, `contracts:test` (35) e `quarkusBuild` (OpenAPI regravado) passaram; `:process:test` com 255 testes e 3 falhas que vêm da lib, e não do `process` (`VersionsResourceTest` espera semântica 2 e recebe 3; `NodeTypesResponseTest` com o catálogo de nós versão 5): o comportamento mudou de propósito no 07.5, e os testes passam a esperar o comportamento novo na parte do `process` do 07.5.

### 07.5 (13/12 20:57): a parte do `process` do 07.5

- **Questão**: falta ligar a lib ao `process`: `ActivityRules` no `GraphValidator`, a conferência da conexão na publicação (`VersionConnections.of` lendo os blocos pelo `connectionUses`), o catálogo como implementação da porta `ActivityTypes`, a simulação pelo `output` da atividade (`Simulation.java:59`), pular as regras de campo antigo nos blocos de atividade, os testes que esperam a semântica 2 e o catálogo versão 4, o `src/test/resources/node-types.json` na versão 5, as fixtures `validation-parity` e o README.
- **Opções**: 1) um agente novo só com `apps/backend/process/**`, sem tocar no `process-graph` (o agente do interpretador ainda tem a lib, só para o `inputOf`), com a explicação de cada teste que muda de expectativa por causa da mudança de comportamento: ganha a vaga em uso e o `process` livre; perde nada. 2) esperar o interpretador: perde tempo.
- **Escolhida**: 1.
- **Por quê**: as listas não se cruzam; os testes que mudam de expectativa estão errados por desenho (a regra do repositório pede a explicação antes da mudança).
- **Fonte**: retornos da lib do grafo (pendências) e do `process` (falhas e pendências).

### 07.13: escolhas do agente do interpretador, lidas em 13/12 às 21:19

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-run.md`, decisões R1 a R16 (cada uma com as opções no arquivo; R11 e R12 são decisões de quem orquestra).

- **R1 e R11**: as expressões da entrada pelo `ActivityBlocks.inputOf`, na lib (decisão das 17:10).
- **R2**: o `retry` reabre a etapa como ativação nova, com a chave `<ws>/<runId>/<ativação nova>/<n + 1>`.
- **R3**: o marcador grava `"activities"`, no padrão dos outros marcadores; o ADR 0044 e o plano foram corrigidos para esse nome às 21:19.
- **R4**: o código novo cabe no S6539 em `RunActivityCalls`, `Incidents`, a classe utilitária `ActivityFailures` e records privados da fila; o emulador da 06 segue em 20, com a mesma lista de tipos.
- **R5 e R13**: a conexão é lida pelo mesmo `ProcessClient`, de forma síncrona antes de projetar a etapa, porque o fato `activity-started` leva o `connectionName`; o `ConnectionDocument` do adaptador não vira tipo do pacote do workflow.
- **R6**: catálogo no `run-worker` pelo mesmo mecanismo do `process` (decisão das 17:00).
- **R7**: `ActivityFailed` e `ActivityTransient` esgotado viram `activity-failed`; `UncertainEffect`, prazo estourado na última tentativa e falha de tipo desconhecido viram `uncertain-effect`, porque a chamada pode ter saído; atividade fora do catálogo, entrada que não se calcula e conexão removida abrem `activity-failed` antes de chamar o worker (`unknown_activity`, `invalid_input`, `connection_not_found`).
- **R8**: campos novos dos JSON gravados saem quando faltam (`NON_NULL`), para os históricos e itens de antes ficarem iguais.
- **R9**: `origin` vazio (`{}`) quando não há pessoa.
- **R10**: a pausa espera a atividade em curso terminar; a etapa concluída pelo worker entra na compensação; o fato `run.activity-withdrawn.v1` (`interrupted` ou `path_ended`) marca a etapa que saiu por outro caminho.
- **R12**: nomes do contrato do painel seguidos em todas as camadas (decisão das 17:14).
- **R14**: `fields` e `initialValues` do resultado no incidente da atividade.
- **R15 e R16**: o histórico novo gravado numa rodada separada, só com o cenário principal; a chave dos campos nos testes segue a que o compilador tira do rótulo.

Conferência: o fato `run.activity-withdrawn.v1` é novo para o painel (sem texto, a linha do tempo mostraria o nome cru) e entra na rodada seguinte do painel e do e2e; a pendência 4 dele (o `process` devolver `name` e aceitar o token de máquina no `GET` por id) já está atendida (`ConnectionResponse` com `name`; `GET` com `processes:read`, decisão das 16:11). O teste do BFF lê o OpenAPI do `run`, que mudou: entra na validação de lote.

### 07.14 e 07.17 (13/12 21:19): falsos do `run` no e2e e o fato de retirada

- **Questão**: o OpenAPI do `run` mudou (espera `activity`, `activityTitle`, origens novas, `detail`, fatos novos); o simulador do `run` no e2e confere cada resposta contra ele; o painel não tem texto para `run.activity-withdrawn.v1`; falta um spec da execução com atividade (em curso, incidente de efeito incerto e resolução).
- **Opções**: 1) um agente agora com `apps/frontend/backoffice-e2e/**` e só os arquivos de texto da linha do tempo do painel (`src/shared/process/activity-text.ts` e `timeline-text.ts` com os specs deles), enquanto o agente da parte do `process` do 07.5 segue no `process`: ganha a vaga em uso sem cruzar arquivo; perde nada. 2) deixar para o fim: perde tempo, e o e2e de fechamento acharia a divergência só lá.
- **Escolhida**: 1.
- **Por quê**: as listas não se cruzam, e o e2e precisa estar pronto antes da validação de fechamento.
- **Fonte**: retorno do interpretador (valores novos e fato de retirada); retorno do painel da execução (formatos assumidos).

### 07.16 (13/12 21:20): revisão de segurança agora

- **Questão**: o plano pede a revisão do conector HTTP pelo agente `security` antes de concluir; o código do worker, das conexões e da infra já está pronto; dois agentes ainda editam (`process` do 07.5 e e2e do `run`), sem tocar nesses arquivos.
- **Opções**: 1) abrir agora o agente `security` (somente leitura) sobre o conector HTTP (SSRF, redirecionamento, proxy, `HTTP_PRIVATE_ALLOWLIST`), os segredos (Secrets Manager, log, resposta, histórico do Temporal), o IAM do worker e do `process` e as rotas de conexões (permissão, `If-Match`): ganha os achados cedo, com tempo de corrigir na causa; perde nada (leitura não disputa arquivo). 2) no fim: perde tempo de correção.
- **Escolhida**: 1, com a terceira vaga.
- **Por quê**: o risco mais sensível da entrega é a SSRF (plano, "Riscos"); achado corrigido na causa antes do PR é regra do repositório.
- **Fonte**: plano da 07 (07.16 e "Riscos"); rule `agent-orchestration`.

### 07.5: escolhas do agente da parte do `process`, lidas em 13/12 às 21:24

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-process2.md`, decisões P1 a P13 (cada uma com as opções no arquivo).

- **P1**: o esquema do catálogo vira os campos da porta `ActivityTypes` no `ActivityShapes`, na partida; campo fora do recorte impede o serviço de subir.
- **P2**: as regras da lib entram no `GraphValidator` numa etapa própria, com a ordem anotada na `NOTE` dele.
- **P3**: as regras dos campos antigos ficam de fora no bloco que executa atividade (`ActivityIssues.runsActivity(Node)`), no `StepFieldRules`, no `DataRules` e no `NodeRules`.
- **P4**: os avisos de sistema, destinatário e canal ficam de fora nesses blocos; o catálogo de nós ainda os marca como esperados (pendência da lib, decidida na entrada seguinte).
- **P5**: as expressões da entrada passam pela mesma conferência de CEL dos `dataInputs`, com o código `activity-input-expression` e `itemId` igual ao nome do campo.
- **P6**: a conexão é conferida na publicação e também na validação do rascunho, com o problema no nível do bloco (canvas interno entra no resumo `inner-issues`). Por quê: o editor vê antes o que a publicação recusaria. O ADR 0044 foi ajustado às 21:24 para dizer isso.
- **P7**: `VersionConnections.of(Graph, ActivityTypes)` devolve os ids distintos dos usos, também dos canvas internos, e o mesmo conjunto vai ao índice de uso.
- **P8**: a simulação usa `RunLevel.of(..., activities)`.
- **P9**: validador, porta de conexões e função agrupados no record `GraphCheck`, para o `PublishVersion` ficar no limite de parâmetros do Sonar (`java:S107`).
- **P10 e P11**: testes que mudaram de expectativa (semântica 3 e catálogo versão 5): `VersionsResourceTest` (2), `NodeTypesResponseTest` (golden na versão 5), `NodeRulesTest.warnsAMessageWithoutRecipientOrChannel` e 7 fixtures de `ValidationParityTest`, cada um com o porquê no arquivo de origem; testes novos em `ActivityValidationTest` (10), `ActivityBlocksResourceTest` (2), `ConnectionUsageTest` (3), `SimulationTest` (2) e `ClasspathActivityCatalogTest` (4).
- **P12 e P13**: o OpenAPI não muda (sem `quarkusBuild`); validação numa rodada só.

Conferência: P6 vai além do pedido e é aceita (o editor mostra antes o que a publicação recusaria). Validação do agente: `:process-core:test` (347) e `:process:test` (261), sem falha.

### 07.5 (13/12 21:24): sobras do 07.5 (catálogo de nós, golden do e2e, problemas por linha no editor)

- **Questão**: ficaram três sobras: o catálogo de nós da lib marca `system`, `recipient` e `channel` como esperados nos blocos de atividade (o golden `node-types.json` segue isso); a cópia do golden no e2e; e o editor mostra os problemas do `process` na lista geral, e não junto da linha da entrada (`itemId` = nome do campo).
- **Opções**: 1) resolver as três no 07.16, num agente só (lib com os três campos opcionais, golden regerado e copiado para o e2e, `itemIssue` nas linhas da entrada do editor), depois que o agente do e2e do `run` terminar: ganha o comportamento coerente com a validação e o editor apontando a linha; perde uma rodada pequena a mais. 2) deixar: perde coerência entre o catálogo e a validação, e o editor fica sem o problema por linha que a lib já entrega.
- **Escolhida**: 1.
- **Por quê**: as três são consequência direta do 07.5 e pequenas; sem elas, o catálogo diria "esperado" para o que a validação ignora.
- **Fonte**: retorno da parte do `process` (P4 e pendências 1 a 3); retorno do editor (pendência 5).

### 07.16: achados da revisão de segurança, lidos em 13/12 às 21:30

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-revisao-security.md` (agente `security`, somente leitura): 1 alta, 2 médias e 10 baixas; o agente não escolheu caminho de implementação. Pela rule `github-tracking`, todo achado é corrigido na causa antes do merge, sem aceitar nem suprimir; as escolhas de como corrigir vêm nas entradas abaixo.

### 07.16 (13/12 21:30): achado alto, remetente do e-mail em texto livre com `ses:SendEmail` em `identity/*`

- **Questão**: o destino da conexão de e-mail é o remetente (`FromEmailAddress`), em texto livre, e a role do worker envia por qualquer identidade verificada: quem administra um workspace pode enviar como outro cliente ou como a plataforma.
- **Opções**: 1) remetente fixo da plataforma (SSM `platform/ses/sender-address`, verificado no bootstrap do Floci) e a condição `ses:FromAddress` com esse endereço na role; o destino da conexão de e-mail passa a ser o endereço de resposta (`ReplyToAddresses`), validado como e-mail: ganha nenhuma personificação possível e nenhum recurso novo para administrar; perde: o e-mail sai sempre com o remetente da plataforma. 2) identidades atribuídas a cada workspace, validadas no `process`, com `ses:FromAddress` por workspace (a correção que o revisor citou): ganha remetente por cliente; perde um recurso novo operado por pessoas (atribuição de identidades, com tela, pela rule `frontend-delivery`) e uma política IAM que cresce com os clientes.
- **Escolhida**: 1. O remetente por cliente volta como evolução, com a tela de identidades, quando alguém pedir.
- **Por quê**: corrige a causa (o worker só consegue enviar como a plataforma) sem abrir um recurso novo no meio da entrega.
- **Fonte**: revisão de segurança, achado 1 (`platform/main.tf:84`, `services.auto.tfvars:104`, `ConnectionSettings.java:118-124`, `email/connector.go:79`).

### 07.16 (13/12 21:30): achado médio, segredo mantido quando o destino muda

- **Questão**: o `PATCH` troca o destino e o segredo continua, o que deixa mandar o segredo a um host de quem altera.
- **Opções**: 1) quando a origem (esquema, host, porta) muda numa conexão com segredo, o `PATCH` exige segredo novo (`400 invalid_input` com o campo `secret`) ou `secret: ""`, que tira o segredo; o formulário pede o segredo ao trocar a origem: ganha a causa corrigida de forma explícita; perde um passo a mais ao trocar de host. 2) tirar o segredo sozinho quando a origem muda: ganha nenhum passo; perde: a conexão para de autenticar sem a pessoa perceber.
- **Escolhida**: 1.
- **Por quê**: é a correção do revisor, e a recusa diz à pessoa o que fazer.
- **Fonte**: revisão de segurança, achado 2 (`Connection.java:44-60`, `ChangeConnection.java:64-77`).

### 07.16 (13/12 21:30): achado médio, e-mail para qualquer destinatário e sem limite de taxa

- **Questão**: o destinatário vem dos dados da execução e não há limite de taxa (a capacidade só limita chamadas simultâneas).
- **Opções**: 1) limite de chamadas por minuto em toda conexão (`ratePerMinute`, de 1 a 600, padrão 60), conferido no worker por uma janela de um minuto na tabela dele (escrita condicional, como as vagas; acima do limite é transitório, e o Temporal repete com intervalo crescente) e, na conexão de e-mail, a lista opcional de domínios de destinatário permitidos (`allowedRecipientDomains`; vazia = qualquer um, escolha explícita de quem administra; destinatário fora dela = `ActivityFailed` com `recipient_not_allowed`): ganha a taxa limitada e o controle do destinatário no ponto de quem administra; perde dois campos a mais na conexão, no painel e no e2e. 2) só o limite de taxa: perde o controle do destinatário. 3) só a lista de domínios obrigatória: perde o envio a clientes de domínios variados, que é o uso comum.
- **Escolhida**: 1.
- **Por quê**: a taxa protege a reputação do remetente da plataforma, e a lista deixa o administrador restringir o destino quando o processo pede.
- **Fonte**: revisão de segurança, achado 3 (`email/connector.go:75-87`).

### 07.16 (13/12 21:30): achados baixos

- **Questão**: como tratar os achados 4 a 13.
- **Opções**: 1) corrigir cada um na causa: 4) segredo só com destino `https://`, salvo quando a configuração do ambiente local libera (`%local`/teste); 5) a lista `HTTP_PRIVATE_ALLOWLIST` só com `STAGE=local` explícito (variável que só o Terraform local define), além do `AWS_ENDPOINT_URL`; 6) acrescentar as faixas que faltam (`::/96`, `::ffff:0:0:0/96`, `fec0::/10`, `100::/64`, `2001:db8::/32`, `192.88.99.0/24`, TEST-NET); 7) só as portas 80 e 443 no destino (a lista local continua liberando `host:porta`); 8) `MaxResponseHeaderBytes` e `ResponseHeaderTimeout`; 9) o cabeçalho de idempotência leva o SHA-256 da chave de efeito, e não a chave crua; 10) tirar `secretsmanager:DescribeSecret` da role do `process`; 11) recusar segredo com CR/LF na gravação; 12) logar só o código do erro do SES, sem a mensagem com endereços; 13) limitar a concorrência das leituras do `UsedConnections`: ganha a revisão sem pendência; perde algumas horas. 2) aceitar os baixos: proibido pela rule `github-tracking`.
- **Escolhida**: 1. No 7, porta fora de 80 e 443 recusada na gravação da conexão (`422 invalid_destination`) e no worker.
- **Por quê**: regra do repositório; cada um é pequeno e local.
- **Fonte**: revisão de segurança, achados 4 a 13.

### 07.16 (13/12 21:30): quem corrige o quê

- **Questão**: as correções tocam o worker Go e a infra, o `process` e o painel com o e2e; o agente do e2e do `run` ainda tem `apps/frontend/backoffice-e2e/**`, e o das sobras tem o golden `node-types.json`.
- **Opções**: 1) agora, um agente para o `process` (2, 3 no lado da conexão, 4, 10, 11, 13 e o destino de e-mail como endereço de resposta), sem o golden; quando abrir vaga, um para o worker Go e a infra (1, 3 no worker, 5 a 9 e 12); o painel e o e2e (campos novos e o segredo pedido ao trocar a origem) depois do agente do e2e do `run`: ganha a ordem sem cruzar arquivo; perde nada. 2) tudo num agente só: perde paralelismo.
- **Escolhida**: 1, com o ADR 0044 ajustado por quem orquestra.
- **Por quê**: listas exclusivas (rule `agent-orchestration`).
- **Fonte**: listas dos agentes em andamento.

### 07.5: escolhas do agente das sobras, lidas em 13/12 às 21:33

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-leftovers.md`, decisões L1 a L3, G1, G2 e E1 a E4 (com as opções no arquivo).

- **L1 a L3**: `system`, `recipient` e `channel` opcionais nos dois tipos, sem subir a versão do catálogo (a 5 só existe nesta branch); teste novo `activityBlocksDoNotAskForTheSystemTheRecipientOrTheChannel`; no teste existente, só saiu a asserção do `EXPECTED` de `system`, porque o comportamento mudou de propósito.
- **G1 e G2**: o `NodeTypesResponseTest` só compara; o golden foi regerado com `jq` mudando só os três requisitos, conferido pelo próprio teste, e copiado com `cp` para o e2e (a cópia estava sem os três campos novos da versão 5).
- **E1 a E4**: `activity-input-missing` e `activity-input-expression` aparecem junto da linha pelo `itemIssue`, com o `issues` descendo pelas props como no `StepFieldsEditor`; o aviso local de obrigatório vazio vem primeiro; `-unknown` e `-repeated` ficam na lista geral (não têm linha que o editor produza).

Validação do agente: `NodeTypesTest` (14) e `NodeTypesResponseTest` (1); 31 testes do painel; Biome e `tsc` limpos.

### 07.16 (13/12 21:33): correções de segurança do worker Go e da infra

- **Questão**: a vaga do agente das sobras abriu; faltam as correções do worker e da infra (achados 1, 3, 5 a 9 e 12), pelo desenho, seção 9.
- **Opções**: 1) agente agora com `apps/backend/activity-worker/**`, `infra/terraform/**` e `infra/local/**` (identidade do remetente no bootstrap do Floci), com `apply` só no Floci e só dos alvos que mudam (sem recriar o `run-worker`): ganha a vaga em uso; perde nada. 2) esperar: perde tempo.
- **Escolhida**: 1.
- **Por quê**: as listas não se cruzam com o e2e do `run` nem com o `process`.
- **Fonte**: desenho compartilhado, seção 9; entradas das 21:30.

### 07.16 (13/12 21:35): exceção local para porta e segredo em `http://`

- **Questão**: o achado 7 (porta só 80 e 443) sem exceção local impede, no Floci, conexão para `http://mock-api:8080` ou `http://floci:4566`, e o achado 4 já previa liberar segredo em `http://` no local.
- **Opções**: 1) uma propriedade só, `process.connections.local-destinations` (padrão `false`; `true` no `%test` e no stage local do `serverless.yml`, pela variável `PROCESS_CONNECTIONS_LOCAL_DESTINATIONS`, como o `s3PathStyle`), liberando as duas coisas: ganha um interruptor do ambiente local, coerente com a lista do worker; perde: as duas liberações andam juntas. 2) duas propriedades: ganha granularidade sem uso distinto hoje. 3) porta sem exceção: perde o ambiente local com destino de teste.
- **Escolhida**: 1.
- **Por quê**: as duas só fazem sentido no ambiente local, e o worker já tem a trava equivalente (`STAGE=local`).
- **Fonte**: pergunta do agente das correções do `process` às 21:35.

### 07.16 (13/12 21:35): o mesmo padrão sem limite no `CalledVersions`

- **Questão**: o revisor citou o `CalledVersions.java` (linhas 39 e 63) como o mesmo padrão sem limite de concorrência do `UsedConnections`; o `CalledVersions` é anterior à entrega.
- **Opções**: 1) corrigir os dois com `usingConcurrencyOf(4)`: ganha o padrão fechado nos dois; perde: muda código anterior à entrega sem pedido. 2) só o `UsedConnections` (código desta entrega), com o `CalledVersions` na lista do Escoteiro: ganha o escopo do pedido; perde: o padrão fica num ponto antigo até o mantenedor decidir.
- **Escolhida**: 2, contra a recomendação do agente.
- **Por quê**: o `AGENTS.md` da raiz manda reportar, e não incluir, melhoria encontrada pelo caminho; o achado 13 da revisão é sobre o `UsedConnections`.
- **Fonte**: pergunta do agente das correções do `process`; revisão de segurança, achado 13.

### 07.14 e 07.17: escolhas do agente do e2e do `run`, lidas em 13/12 às 21:43

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-e2e-run.md`, decisões E1 a E16 (com as opções no arquivo).

- O roteiro do simulador ganha `wait: { kind: 'activity' }`, com o título vindo do catálogo e o nome da conexão do estado das conexões; o falso grava `run.activity-started.v1` com a `effectKey` `<ws>/<run>/<ativação>/<n>`.
- `runs.activities.complete`, `fail` e `withdraw` gravam `run.activity-completed.v1`, abrem `activity-failed` ou `uncertain-effect` (com `detail`) e gravam `run.activity-withdrawn.v1`; `retry` reabre com `n + 1`, `confirm` grava os valores nos dados; `detail` é `null` nas outras origens.
- Texto da retirada (`activityWithdrawnText`) no painel, com 3 testes.
- Spec novo `src/process-run-activity.spec.ts` com 6 testes (executando e resultado, painel do bloco, retirada na linha do tempo, efeito incerto com `confirm`, `retry` com a marca, falha sem segredo com o motivo).
- Fora da simulação, anotado no `AGENTS.md` do e2e: `unknown_activity` e `connection_not_found` antes de a atividade sair, e a pausa que espera a atividade.
- E16: o spec ficou com 333 linhas; proposta de dividir as intervenções num segundo arquivo (decidida abaixo).

Validação do agente: o simulador conferido contra o OpenAPI do `run` com o `loadOpenApiContract` do e2e (40 conferências, 0 falhas); Biome em 21 arquivos; `tsc` do e2e; 40 testes de `activity-text` e `timeline-text`; `check-instructions` ok.

### 07.17 (13/12 21:43): o spec de 333 linhas

- **Questão**: o `process-run-activity.spec.ts`, novo nesta entrega, passou de 300 linhas (rule `file-size-limits`).
- **Opções**: 1) dividir agora as intervenções num segundo arquivo (`process-run-activity-incidents.spec.ts`), pelo mesmo agente: ganha o limite respeitado; perde poucos minutos. 2) deixar: perde a rule num arquivo novo.
- **Escolhida**: 1. Os dois arquivos antigos acima do teto (`incident-resolution.ts`, `step-forms.ts`) e a frase errada do `AGENTS.md` do e2e sobre o `child-failed` ficam como achados do Escoteiro.
- **Por quê**: a regra vale para código novo ou alterado; o que já existia só muda a pedido.
- **Fonte**: retorno do agente do e2e do `run` (E16 e Escoteiro).

Resultado da divisão (lido às 21:46, E17 do retorno do e2e do `run`): `process-run-activity.spec.ts` (129 linhas: cartão, diagrama e retirada) e `process-run-activity-incidents.spec.ts` (171 linhas: as três intervenções), com os ajudantes comuns em `src/support/process-activity.ts` (150 linhas); os seis testes iguais; `effectKeyOf` passou a ler o workspace do mundo simulado para o apoio não importar o `session-test.ts`. Validação: Biome, `tsc` do e2e e `check-instructions`.

### 07.16 (13/12 21:46): a documentação agora, fora dos arquivos em edição

- **Questão**: falta a documentação do 07.16; os agentes de segurança editam `apps/backend/process/**`, `apps/backend/activity-worker/**`, `infra/terraform/**` e `infra/local/**`.
- **Opções**: 1) um agente de documentação agora, com `docs/**` (guias e índice), o `AGENTS.md` da raiz (tabela de escopos), `.agents/README.md`, `apps/backend/AGENTS.md`, a skill `skill-go`, a rule `github-tracking` e o `.github/labeler.yml` (label `area:activity-worker`), o `.github/workflows/sonar.yml` (o `go test` do worker precisa do `contracts:sync-go` antes), o `README.md` e o `AGENTS.md` do painel e o README do `process-graph`; o README do `process`, a tag do `activity-worker` e o `infra/terraform/README.md` ficam para depois dos agentes de segurança: ganha a vaga em uso; perde uma volta pequena no fim. 2) documentação toda no fim: perde tempo.
- **Escolhida**: 1. A label nova no GitHub é criada por quem orquestra, depois de a rule e o `labeler.yml` a terem.
- **Por quê**: as listas não se cruzam; a rule `github-tracking` manda a label entrar primeiro na Configuração e no `labeler.yml`.
- **Fonte**: pendências dos retornos (Go D18, editor, BFF, lib, interpretador); rule `github-tracking`.

### 07.16: escolhas do agente da documentação, lidas em 13/12 às 21:56

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-docs.md`, 13 decisões (com as opções no arquivo; a D3 foi registrada depois da edição, por lapso de ordem que o próprio agente anotou).

- `AGENTS.md` da raiz (199 linhas, abaixo do teto de 200): abertura, estrutura e a linha do `activity-worker` na tabela de escopos; `.agents/README.md` com o escopo novo.
- `apps/backend/AGENTS.md` e a skill `skill-go`: `service-go --type=worker` (só container, sem `serverless.yml`), a estrutura do worker Go e as duas imagens.
- `github-tracking` e `.github/labeler.yml`: label `area:activity-worker`.
- `.github/workflows/sonar.yml`: passo `pnpm exec nx run contracts:sync-go` antes do `go test` com cobertura, com `WHY:` acima; actions seguem fixadas por SHA.
- Guias `imagens-de-container.md`, `servico-serverless.md` e `backoffice-api.md`; `AGENTS.md` e `README.md` do painel; README do `process-graph` (semântica 3 e a porta `ActivityTypes`).

Validação do agente: `check-instructions` (14 escopos, 20 rules, 20 skills, 3 agentes) e `lint-actions.sh` com 0; Biome nos `.md` e nos dois YAML. Pendências tratadas nas entradas seguintes: a label no GitHub (criada às 21:56 por quem orquestra, cor `D4C5F9` como as outras de área), os campos novos da conexão na tela e o rótulo do destino de e-mail (rodada do painel), a frase sobre a permissão da lista de conexões (os dois `GET` aceitam `processes:read` desde as 16:11: corrigir o texto), a tag `scope:activity-worker` (depois do agente de segurança do worker) e os textos que ficaram velhos fora da lista dele (`README.md` da raiz, `skill-code-standards`, `skill-architecture-patterns`, `docs/architecture/overview.md`, ADR 0008), conferidos um a um no fechamento: o que ficou velho por causa da 07 é atualizado; o que já era velho antes vai para o Escoteiro.

### 07.16: escolhas do agente das correções de segurança do `process`, lidas em 13/12 às 21:57

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-fix-sec-process.md`, decisões S1 a S12 (com as opções no arquivo).

- **S1**: uma propriedade só, `process.connections.local-destinations`, ligada no `%test` e no stage local, libera a porta fora de 80 e 443 e o segredo em `http://` (decisão das 21:35).
- **S2**: o agente corrigiu o `CalledVersions` antes de ler a decisão das 21:35 e desfez a mudança depois dela; conferido às 21:57: o arquivo está igual ao `HEAD` (`git status` sem ele; `Uni.join().all(reads).andFailFast()` nas linhas 39 e 63). Fica para o Escoteiro.
- **S3 a S12**: destino de e-mail como endereço de resposta, validado como e-mail; troca de origem com segredo exige segredo novo ou `secret: ""` (`400 invalid_input`, `fields` `secret`); `ratePerMinute` (1 a 600, padrão 60) e `allowedRecipientDomains` (até 20, só no e-mail) no `POST`, no `PATCH`, nas respostas (inclusive a da máquina) e na tabela, com `DestinationPolicy`, `HttpOrigin` e `RecipientDomains` no domínio; segredo só com `https://` e porta só 80 ou 443 (`422 invalid_destination`); `DescribeSecret` fora do `serverless.yml`; caractere de controle no segredo recusado (exceto tabulação); `UsedConnections` com `usingConcurrencyOf(4)`; `invalid_input` com `fields` no padrão do `BoardError`; OpenAPI regravado.

Conferência: S2 seguiu a decisão das 21:35 depois de desfeita. Validação do agente: `:process-core:test` (413) e `:process:test` (272), sem falha, na segunda rodada (a primeira falhou na compilação de um fake de teste que virou classe anônima). Proposta para o worker: comparar o domínio do destinatário pela parte depois do `@`, em minúsculas, com igualdade exata.

### 07.16 (13/12 21:57): painel, e2e e `run-worker` com os campos novos da conexão

- **Questão**: a tela "Conexões" não edita `ratePerMinute` nem `allowedRecipientDomains`, chama o destino de e-mail de "remetente" e não pede o segredo ao trocar a origem; o falso das conexões no e2e não tem os campos; o `run-worker` não leva os dois campos à entrada da atividade; os textos do painel e do guia dizem que a lista de conexões exige `workspace:manage` (desde as 16:11, os `GET` aceitam `processes:read`).
- **Opções**: 1) dois agentes agora: um com o painel (`administracao/conexoes`, `shared/api/connection-*`, os textos da permissão no `AGENTS.md` e no `README.md` do painel e no `docs/guides/backoffice-api.md`) e o e2e (falso e specs das conexões); outro com o `run-worker` (documento da conexão e entrada da atividade, com teste): ganha as duas frentes em paralelo, sem cruzar com o agente de segurança do worker; perde nada. 2) um agente só para tudo: perde paralelismo e mistura duas linguagens.
- **Escolhida**: 1. Pela rule `frontend-delivery`, os campos novos de um recurso operado por pessoas entram na tela na mesma entrega.
- **Por quê**: as listas não se cruzam.
- **Fonte**: retornos das correções do `process` (pendências) e da documentação (pendências 2 a 4).

### 07.16: escolhas do agente das correções de segurança do worker e da infra, lidas em 13/12 às 21:58

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-fix-sec-worker.md`, decisões F1 a F17 (com as opções no arquivo).

- **F1, F2 e F11**: a janela por minuto conta depois de ocupar a vaga, para a repetição por falta de vaga não gastar a taxa; sem `ratePerMinute`, vale 60; janela atrás da porta `core.RateWindow`, adaptador `dynamo.Rates`, com retenção curta.
- **F3 e F12**: destinatário conferido pelo domínio exato depois do `@`, em minúsculas, sem subdomínio, com um endereço só no `to`; conexão de e-mail sem destino é recusa.
- **F4**: o log do SES leva só o código do erro e o id da requisição.
- **F5 e F15**: porta pública fora de 80 e 443 recusada; nove faixas novas no guard.
- **F6**: a `HTTP_PRIVATE_ALLOWLIST` só com `STAGE=local` e com o `AWS_ENDPOINT_URL` em loopback ou `floci`.
- **F7**: o achado 4 no worker (recusar segredo em `http://`) não foi feito, por não estar no briefing (decidido na entrada seguinte).
- **F8 a F10 e F13**: identidade de endereço verificada pelo seed novo `infra/local/init/floci/04-ses.sh` (no Floci 2.6.0, a de domínio não envia); remetente na variável `ses_sender_address` da plataforma (padrão `no-reply@process-platform.local`) e no SSM `platform/ses/sender-address`; o `task_permissions` ganhou o campo opcional `conditions`, e o `ses:SendEmail` do worker exige `ses:FromAddress` igual ao remetente (a política do `run-worker` não muda); `SES_SENDER_ADDRESS` obrigatória na partida.
- **F14**: cabeçalho da resposta com teto de 64 KiB e espera de 20 s.
- **F16 e F17**: `apply` só dos alvos do worker no `services` (1 adicionado, 2 alterados, 1 destruído, sem o `run-worker`) e da chave nova na plataforma; o `plan` preso à tag `sha-77b2168-dirty-fab5ede5cbb5`, porque outros agentes mexem nos arquivos do hash.

Conferência: compatível com as decisões das 21:30. Validação do agente: `pnpm nx test activity-worker`; `go test -race -tags integration ./...` contra o Floci (janela: 3 réplicas com limite 7, passam exatamente 7; pelo `Runner`, taxa 3: 3 concluem e 2 voltam `rate_limited`); `task-definition/activity-worker:2` no ar, health 0, poller na `activity-standard`; o `plan` completo do `services` só mostra a diferença de tag do `run-worker`, já conhecida.

### 07.16 (13/12 21:58): segredo em `http://` também no worker

- **Questão**: recusar no worker o envio de segredo para destino `http://` fora da lista local (F7).
- **Opções**: 1) não: o `process` é a porta de entrada do dado e já recusa segredo sem `https://` fora do ambiente local, e o worker só lê conexões gravadas por ele: ganha uma regra num lugar só; perde a segunda barreira se alguém gravar a tabela por fora do `process`. 2) sim, também no worker: ganha a segunda barreira; perde a mesma regra em dois serviços e duas linguagens, com a exceção local repetida.
- **Escolhida**: 1.
- **Por quê**: a tabela do `process` só é gravada por ele (ADR 0030: cada serviço é dono dos próprios dados), e a revisão pediu a recusa na gravação.
- **Fonte**: revisão de segurança, achado 4; retorno do worker, F7.

### 07.16 (13/12 21:58): repetição de `rate_limited`

- **Questão**: com 5 tentativas e intervalos de 1 a 8 s, uma rajada acima da taxa esgota as tentativas dentro do mesmo minuto e vira incidente `activity-failed`.
- **Opções**: 1) o worker devolve a falha transitória `rate_limited` com `NextRetryDelay` até o início da janela seguinte (opção da `ApplicationError` do SDK Go), para cada tentativa cair num minuto novo: ganha a taxa respeitada sem esgotar as tentativas numa rajada, sem mudar o catálogo; perde: a atividade espera até um minuto por tentativa. 2) mais tentativas e intervalo maior no catálogo para todas as falhas: perde: muda a política das outras falhas transitórias. 3) o worker espera dentro da atividade: perde a vaga presa durante a espera.
- **Escolhida**: 1, pelo agente do worker, que confere a opção no SDK v1.53.0 antes.
- **Por quê**: corrige só o caso da janela, sem tocar a política das outras falhas.
- **Fonte**: retorno do worker, pendência 3.

### 07.16 (13/12 22:00): texto da recusa de permissão nas conexões

- **Questão**: o `forbidden` de `shared/api/connection-errors.ts` diz "Você não tem permissão para administrar as conexões deste espaço.", usado pela tela e pelo editor; a leitura aceita `processes:read`, então "administrar" fica errado para quem só lê.
- **Opções**: 1) texto neutro "Você não tem permissão para esta operação nas conexões deste espaço.", com o agente do painel trocando só a asserção do texto em `processos/use-activity-choices.spec.tsx` e `processos/properties/activity-fields.spec.tsx` (fora da lista dele, sem outro agente em `processos/`): ganha a mensagem certa nos dois usos; perde nada. 2) "ver": errado na escrita. 3) "ver ou alterar": impreciso para quem vê e não altera.
- **Escolhida**: 1.
- **Por quê**: vale para leitura e escrita, e a troca nos specs é só da string.
- **Fonte**: pergunta do agente do painel às 21:59.

Resultado do atraso do `rate_limited` (lido às 22:00, F18 do retorno do worker): o `NextRetryDelay` existe no `go.temporal.io/sdk` v1.53.0 (`ApplicationErrorOptions`, `temporal.NewApplicationErrorWithOptions`; servidor 1.24.2 ou mais novo, o local é 1.32.2); o atraso é calculado no núcleo (`core.ActivityError.RetryAfter`: tempo até o fim da janela mais 1 s) e o entrypoint só o copia; as outras falhas transitórias seguem a política (atraso 0). Validação: `pnpm nx test activity-worker` (`core` 100%, demais pacotes de 92,3% a 100%). A imagem com o atraso sai no 07.15.

### 07.16 (13/12 22:04): o kit de teste do editor com os campos novos da conexão

- **Questão**: com `ratePerMinute` e `allowedRecipientDomains` obrigatórios no tipo da conexão do painel, o literal `testConnection` de `processos/activity-choices-test-kit.ts` deixa de compilar.
- **Opções**: 1) o agente do painel acrescenta `ratePerMinute: 60` e `allowedRecipientDomains: []` nesse literal, além das duas asserções já liberadas: ganha o `tsc` e os specs do editor verdes pela mesma mudança; perde nada (ninguém mais em `processos/`). 2) campos opcionais no tipo: perde o contrato que o `process` sempre devolve.
- **Escolhida**: 1.
- **Por quê**: correção mecânica causada pela mudança dele.
- **Fonte**: pergunta do agente do painel às 22:03.

### 07.16: escolhas do agente do painel e do e2e dos campos novos da conexão, lidas em 13/12 às 22:17

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-ui-conn2.md`, decisões C1 a C15 (com as opções no arquivo).

- Tela: "Chamadas por minuto" (1 a 600, padrão 60) em toda conexão; na de e-mail, "Endereço para respostas" (com a ajuda sobre o remetente da plataforma) e "Domínios de destinatário permitidos" (caixa de várias linhas, até 20; vazia = qualquer um); ao trocar a origem de uma conexão com segredo, o formulário aponta o campo "Segredo" antes de enviar; o `400` com `fields.secret` aparece no campo; o aviso do `422 invalid_destination` traz o motivo do serviço; `connection-form-inputs.tsx` e `connection-draft-problems.ts` divididos pelo limite de 300 linhas.
- Textos da permissão corrigidos no `README.md` e no `AGENTS.md` do painel e no `docs/guides/backoffice-api.md` (escrita com `workspace:manage`; os dois `GET` também com `processes:read`); `forbidden` neutro (decisão das 22:00) e o kit do editor (decisão das 22:04), com as duas asserções e as duas linhas do literal (C15).
- e2e: o falso guarda e valida os campos novos e as regras novas na ordem de recusa do serviço; os ajudantes da tela foram para `src/support/connections-screen.ts`; `connections.spec.ts` ajustado e `connection-security.spec.ts` novo (4 testes, inclusive o segredo pedido ao trocar a origem).

Validação do agente: 133 testes em 12 specs (conexões, `connection-*` e os dois do editor); `tsc` do painel (`tsconfig.json`) e do e2e sem erro; Biome limpo; falso contra o OpenAPI regravado com o mesmo Ajv estrito (15 conferências) e as regras do falso exercitadas (20); `check-instructions` ok. Achados do Escoteiro: a tabela não mostra as chamadas por minuto nem os domínios; o formato do domínio é conferido só pelo serviço.

### 07.16: escolhas do agente do `run-worker` (campos novos da conexão), lidas em 13/12 às 22:19

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-run-conn.md`, 7 decisões (com as opções no arquivo).

- `ConnectionDocument` lê `ratePerMinute` (`Integer`) e `allowedRecipientDomains` (`List<String>`); ausentes ficam nulos.
- `ConnectionView` e `RunActivityCalls.callOf` levam os dois campos à entrada, com `NON_NULL` e `NON_EMPTY` (como o `omitempty` do Go): ausente ou lista vazia não vai.
- Marcador, fila e histórico de replay intocados (a mudança só acrescenta campos à entrada); o replay rodou contra o `activities.json` anterior e passou.
- Testes: `ConnectionDocumentTest` (novo), `EmailSendActivity` e o `FakeActivityWorker` servindo `email.send.v1`, dois testes novos no `InterpreterWorkflowActivitiesTest`; dois testes só ganharam os argumentos novos do construtor.

Validação do agente: `:run-worker:spotlessApply :run-worker:test` (255 testes, 0 falhas; `RecordedHistoriesReplayTest` passou).

### 07.16 (13/12 22:20): textos velhos fora da lista do agente da documentação

- **Questão**: o agente da documentação apontou textos que mencionam os serviços ou o gerador sem o `activity-worker`: `README.md` da raiz (linha 35), `skill-code-standards` (linha 71), `docs/architecture/overview.md` (linha 116), ADR 0008 (linha 64) e `skill-architecture-patterns` (linha 38, "hoje nenhum serviço tem imagem", já errado antes da 07 por causa do `run-worker`).
- **Opções**: 1) atualizar os que ficaram velhos por causa da 07 (o worker na lista de serviços, o `--type=worker`, o worker só container no ADR 0008) e, onde a frase "nenhum serviço tem imagem" passaria a contradizer o parágrafo que cita o `activity-worker` (`overview.md` e a skill de arquitetura), corrigi-la junto: ganha documentação coerente com a entrega; perde: toca uma frase que já estava errada antes. 2) atualizar só a lista de serviços e deixar a frase velha para o Escoteiro: perde: o parágrafo diria ao mesmo tempo que o worker tem imagem e que nenhum serviço tem.
- **Escolhida**: 1, por quem orquestra, com a tag `scope:activity-worker` no `project.json` do worker (decisão das 15:52).
- **Por quê**: a rule `process-enforcement` manda a documentação descrever o que está em vigor, e a frase velha ficaria contraditória com o texto novo.
- **Fonte**: retorno da documentação (pendências 5 e 6); as linhas citadas, lidas às 22:19.

### 07.15 a 07.17 (13/12 22:20): validação de lote antes da implantação

- **Questão**: todo o código da entrega está escrito; falta a validação dos alvos do CI, que é de quem orquestra, uma vez por lote (rule `agent-orchestration`), antes de implantar no Floci.
- **Opções**: 1) agora, em sequência e um alvo por chamada pelo `heavy-run` com a trava e sem daemon do Gradle: `pnpm nx affected -t lint`, `-t test`, `-t typecheck`, `-t build`, `pnpm format:check`, `pnpm nx sync:check` e o `spotlessCheck` dos projetos Java; depois a implantação e o smoke (07.15) e o e2e no fim (07.17): ganha a implantação sobre código validado; perde tempo de máquina antes do smoke. 2) implantar antes e validar depois: perde: uma falha de lote obrigaria a reimplantar.
- **Escolhida**: 1, com cada falha corrigida na causa e só o alvo que falhou rodado de novo.
- **Por quê**: ordem da rule `process-enforcement` (lint, testes e build, um depois do outro).
- **Fonte**: `AGENTS.md` da raiz ("Comandos de validação"); `uptime` e `free -m` às 22:20.

### 07.15 a 07.17 (13/12 22:36): `format:check` com a fixture de JSON quebrado

- **Questão**: a validação de lote passou em `lint` (12 projetos), `test` (246 tarefas), `typecheck` (3) e `build` (26); o `pnpm format:check` acusou 3 erros: o `README.md` do `activity-worker` sem formatar e a fixture `apps/backend/process/src/test/resources/activity-catalog-broken/sample.do.v1.json`, JSON quebrado de propósito (o `ClasspathActivityCatalogTest` prova que o catálogo recusa entrada que não se lê). O catálogo exige que o arquivo se chame `<chave>.json`, então renomear mudaria o que o teste prova.
- **Opções**: 1) excluir do Biome só a pasta dessa fixture (`!apps/backend/process/src/test/resources/activity-catalog-broken` no `biome.json`, como as exclusões que já existem) e formatar o README: ganha o teste intacto e a exclusão mínima; perde uma linha no `biome.json`. 2) gerar o arquivo quebrado em tempo de teste: perde: o catálogo lê do classpath, e montar um classpath temporário complica o teste. 3) `formatWithErrors`: perde: vale para o repositório inteiro.
- **Escolhida**: 1.
- **Por quê**: a menor mudança que mantém o caso de teste.
- **Fonte**: `/tmp/claude-1000/s/090869415733/scratchpad/batch-format.log`; `ClasspathActivityCatalog.java` (linha 100); `biome.json` (linhas 13 a 38).

### 07.15 (13/12 22:37): implantação no Floci e smoke

- **Questão**: falta implantar no Floci o `process`, o `run-worker` (interpretador novo, com `promote`), o `activity-worker` (imagem com as correções de segurança), o BFF (rotas novas) e rodar o smoke de um processo com atividade HTTP e e-mail; o `apply` completo do `services` agora pode recriar o `run-worker` com a imagem nova; o destino HTTP do smoke precisa estar na `HTTP_PRIVATE_ALLOWLIST` do local.
- **Opções**: 1) um agente com a infra (`infra/terraform/**`, para a lista local do worker), os scripts e alvos de smoke (`apps/backend/run/worker/scripts/**` e o `project.json` dele) e permissão de implantar só no Floci: imagens publicadas, `apply` completo do `services`, `promote` do `run-worker`, `deploy` do `process` e do BFF, e um smoke novo (conexão HTTP para um destino interno do Floci, conexão de e-mail, processo publicado com `automated-task` `http.request.v1` e `send-message` `email.send.v1`, execução até o fim e a mensagem na caixa `/_aws/ses` com o endereço de resposta): ganha o passo inteiro com quem tem o contexto de infra; perde nada. 2) quem orquestra faz tudo: perde contexto principal.
- **Escolhida**: 1. Se o Floci travar pela escrita lenta (o diário do PITR da 06), o agente para e relata, sem zerar o estado local (decisão do mantenedor).
- **Por quê**: o deploy no Floci é o padrão do repositório, e zerar o Floci é destrutivo.
- **Fonte**: plano da 07 (07.15); handoff da sessão anterior (Floci com escrita lenta).

### 07.15: escolhas do agente da implantação e do smoke, lidas em 13/12 às 22:58

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-deploy.md`, decisões P1 a P8 (com as opções no arquivo).

- **P1**: smoke novo `apps/backend/run/worker/scripts/smoke-activities.sh` (alvo `smoke:activities` do `run-worker`), porque o `smoke-journey.sh` fica em `apps/backend/run/scripts`, fora da lista dele.
- **P2 e P4**: tag `sha-77b2168-dirty-b151965ff2c7` fixada nos dois push, no `plan` (`-var image_tag`, plano salvo) e no `promote`.
- **P3**: `HTTP_PRIVATE_ALLOWLIST = "floci:4566"` no registro local do worker (alias `floci` conferido na rede `process-platform-floci`).
- **P5**: `apply` completo do `services` (2 adicionados, 2 alterados, 2 destruídos: só as tasks e os serviços dos dois workers); `run-worker:9` e `activity-worker:3`; `promote` com a versão nova corrente; o replan dá `No changes`.
- **P6**: uma linha de comando e um parágrafo no README do `run`.
- **P7**: a primeira rodada do smoke falhou por erro do próprio script (não esperava a linha do tempo, que chega pela outbox); corrigido o script.
- **P8**: o `process:smoke` deu 116 conferências ok e 1 falha (`smoke-local.sh:323` espera a semântica 2), e o `smoke-journey.sh:567` tem a mesma conferência; fora da lista dele, não editou.

Resultado: `pnpm nx deploy process` e `pnpm nx deploy backoffice-bff` no Floci com saída 0; `pnpm nx smoke:activities run-worker` com saída 0 (execução `completed` em 24 s, `status` 200 e o corpo do destino nos dados da etapa, `messageId` gravado, 2 `activity-started` e 2 `activity-completed`, efeitos `done` na tabela do worker, mensagem em `/_aws/ses` com `Source` `no-reply@process-platform.local`, `To` e `Reply-To` certos e o `Id` igual ao `messageId`); `run-worker:smoke` ok, com o workflow `PINNED` na versão nova; nenhuma lentidão do Floci. Pendências anotadas: o `image-tag.sh` passa a calcular outra tag quando a árvore muda (o `apply` sem `-var image_tag` quebraria até o commit, como na 03 e na 06); 11 execuções de testes antigos ficaram `Running` na versão anterior do `run-worker`, sem worker, como o ADR 0029 descreve para `PINNED` no ambiente local.

### 07.15 (13/12 22:58): a semântica esperada nos smoke do `process` e da jornada

- **Questão**: o `smoke-local.sh` (linha 323) e o `smoke-journey.sh` (linha 567) conferem que a versão publicada nasce com a semântica 2; desde o 07.5 ela é 3. Nenhum dos dois publica bloco de atividade (`rg` sem `automated-task` nem `send-message`).
- **Opções**: 1) trocar a expectativa para 3 nos dois e rodar de novo o `process:smoke`; a jornada não roda de novo, porque a conferência é a mesma e ela é longa no Floci: ganha os smoke coerentes com a mudança de propósito; perde a jornada sem nova rodada (limite anotado). 2) rodar a jornada também: ganha a prova completa; perde tempo de máquina por uma linha idêntica à do `process`.
- **Escolhida**: 1.
- **Por quê**: o comportamento mudou de propósito (semântica 3, ADR 0044); a expectativa antiga ficou errada por desenho.
- **Fonte**: retorno do agente da implantação (P8); `rg -c 'automated-task|send-message'` nos dois scripts às 22:58.

### 07.17 (13/12 23:07): conferência pela tela no navegador, com o Floci

- **Questão**: o e2e completo passou (247 testes em 6,3 min, saída 0, com os 12 specs novos das conexões, do editor e da execução com atividade); falta a conferência pela tela com o Floci: configurar conexão, publicar processo com e-mail, ver a mensagem na caixa local, simular resposta perdida e resolver.
- **Opções**: 1) um agente, como no 06.13: painel na 3000 e BFF local na 4020 contra o Floci, navegador pelo Playwright, workspace próprio da conferência e capturas no scratchpad; a resposta perdida simulada por um destino interno que responda 5xx a um `POST` (efeito incerto para atividade sem repetição segura) e, se nenhum destino já liberado servir, um container de teste temporário na rede `process-platform-floci`, liberado só pela lista local e removido no fim: ganha o percurso completo pela tela sem gastar o contexto principal; perde: o destino de teste pode pedir um `apply` com alvo do worker. 2) quem orquestra conduz o navegador: perde contexto principal.
- **Escolhida**: 1, sem zerar o estado do Floci e sem mudar código; qualquer achado volta a quem orquestra.
- **Por quê**: precedente do 06.13; a rule `frontend-delivery` pede o recurso conferido pela tela.
- **Fonte**: `/tmp/claude-1000/s/090869415733/scratchpad/e2e-full.log`; plano da 06 (Registro do 06.13); `apps/frontend/backoffice/README.md` (seção "Sessão").

### 07.17 (13/12 23:30): a API do `run` desatualizada no Floci

- **Questão**: na conferência pela tela, o `GET /runs/{runId}` responde 500 para a execução com incidente de atividade (`UnrecognizedPropertyException: Unrecognized field "detail"` em `RunParts$IncidentEntry`): a Lambda `run-local-handler` é de 13/12 às 09:01, de antes da 07; o 07.15 implantou `process`, `run-worker`, `activity-worker` e BFF, mas não o `run` (API) nem o `run-consumer`, que leem o `run-persistence` alterado.
- **Opções**: 1) quem orquestra roda agora `pnpm nx deploy run` e `pnpm nx deploy run-consumer` no Floci, e o agente da tela refaz o passo da resposta perdida: ganha o percurso completo e corrige a lacuna do 07.15; perde nada. 2) registrar o passo como bloqueado: perde a conferência pela tela do efeito incerto.
- **Escolhida**: 1. A lacuna do 07.15 fica anotada: a implantação de uma entrega que muda uma lib de persistência implanta todos os serviços que a usam.
- **Por quê**: deploy no Floci é o padrão do repositório, e a falha é de implantação, não de código.
- **Fonte**: mensagem do agente da tela às 23:29 (log `/aws/lambda/run-local-handler`, requestId `ZWVNSI7NYL3P7G5IA5ZVM3XEJZ`).

### 07.17: conferência pela tela, lida em 13/12 às 23:48

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-tela.md` (passos, achados A1 a A9, decisões D1 a D11) e 33 capturas em `/tmp/claude-1000/s/090869415733/scratchpad/07-tela/`.

- Percurso pela tela, painel na 3000 e BFF local na 4020 contra o Floci, workspace "Conferência 07" com `ana@example.com`: conexões (vazio, HTTP com segredo, e-mail com endereço para respostas, edição das chamadas por minuto, segredo nunca exibido nem devolvido pelo BFF); editor com `http.request.v1` e `email.send.v1`, campos do resultado e versão publicada com `semantics` 3; vínculo e movimento do cartão; execução concluída com HTTP 200 e a mensagem no SES com remetente `no-reply@process-platform.local` e o `ReplyTo` certo; efeito incerto (destino de teste `conf07-alvo` respondendo 5xx, liberado só pela lista local num `apply` com alvo): "confirmar" com status, corpo e observação fechou a execução sem chamar o destino de novo (um único `POST`); "repetir" só habilitou com a marca e repetiu uma vez; "Executando: Requisição HTTP" na página da execução.
- Ambiente desfeito pelo agente: lista local de volta a `floci:4566` (revisão 5, mesmo conteúdo da 3), container de teste removido, BFF, painel e navegador parados; ficam no Floci o workspace da conferência e um e-mail a mais (D7).
- O agente anotou que apagou com `rmdir`, e não com `trash`, uma pasta vazia que a própria captura criou em `~/.playwright-mcp`, fora da política de exclusão; relatado ao mantenedor.

### 07.17 (13/12 23:48): achados da conferência pela tela

- **Questão**: A1 (o seletor de espaço do cabeçalho só mostra o espaço novo depois de recarregar), A2 (a tabela de conexões não mostra as chamadas por minuto), A3 (com atividade escolhida, o editor ainda mostra os campos de texto livre antigos, como "Destinatário" e "Canal", ao lado da entrada da atividade), A5 (`string(etapas.consultar.status)` dá "200.0", porque o número é decimal na CEL), A7 (o estado vazio de "Intervenções" não cita a atividade automática), A8 (a observação do "repetir" não aparece em lugar nenhum), A9 (a seção do cartão não relê sozinha durante a atividade).
- **Opções**: 1) corrigir na entrega o que a 07 introduziu e engana quem usa: A3 (esconder os campos de texto livre quando o bloco tem atividade na semântica 3; eles seguem no documento para as versões antigas) e A7 (texto do vazio com a atividade automática); deixar no Escoteiro o que já existia antes (A1, A8) ou é melhoria (A2, A5: o ADR 0019 define número decimal, e `string(int(...))` dá "200"); A9 segue o desenho até o tempo real da 08 (ADR 0043): ganha a tela coerente com a entrega sem crescer o escopo; perde: A2 e A5 ficam para depois. 2) corrigir tudo: perde: mexe em código anterior e em decisões de outros ADRs.
- **Escolhida**: 1. A3 revê o D5 do editor (campos antigos visíveis como descrição), porque a conferência mostrou que confundem.
- **Por quê**: o `AGENTS.md` da raiz manda reportar, e não incluir, a melhoria encontrada pelo caminho; A3 e A7 são consequência direta da 07.
- **Fonte**: retorno da conferência pela tela (A1 a A9).

### 07.17: escolhas do agente dos achados A3 e A7, lidas em 13/12 às 23:53

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-ui-fix.md`, 8 decisões (com as opções no arquivo).

- **A3**: com atividade escolhida (`activityType` não vazio num tipo que usa atividade, o mesmo critério do `ActivityBlocks.runsActivity`, sem depender do catálogo carregado), o editor esconde Sistema, Operação, Entradas e Saídas esperadas na tarefa automatizada e Destinatário, Canal e Conteúdo ou modelo no envio de mensagem; sem atividade, ficam como antes; nada é apagado do documento. Os avisos desses campos vêm do `process`, que já os dispensa no bloco de atividade. `properties/block-fields.tsx` e o spec novo `block-fields-activity.spec.tsx` (6 testes).
- **A7**: o vazio de "Intervenções" passa a citar a atividade automática que falhou ou ficou com o efeito incerto; asserção nova no `incident-list.spec.tsx`.
- e2e sem mudança: os usos de "Destinatário" e "Sistema" no `process-editor-reference.spec.ts` são em blocos sem atividade.

Validação do agente: 5 specs (51 testes), `tsc` do painel, Biome. O README do `process` (linha 73, campos antigos "só como descrição" no bloco com atividade) continua certo, porque descreve o documento, e fica como está.

## Fechamento (13/12 23:55)

Conferência do relatório contra a sessão e os retornos dos agentes: cada retorno lido (inventários, `process`, Go nas rodadas 1 a 3, tela "Conexões" nas duas rodadas, editor, lib do grafo, BFF e e2e, parte do `process` do 07.5, interpretador, painel da execução, e2e do `run`, sobras, revisão de segurança, correções do `process` e do worker, documentação, campos novos da conexão, `run-worker`, implantação e smoke, conferência pela tela e achados A3 e A7) tem a entrada própria, com a origem; as escolhas de quem orquestra têm entrada no momento em que foram feitas, com os horários corrigidos ao relógio quando a primeira anotação saiu adiantada. Pendem do mantenedor: a autorização de commit, push e PR, e os achados do Escoteiro listados no relato final da sessão.

PR aberto em 14/12 às 08:46: [#37](https://github.com/mateusmacedo/process-platform/pull/37), 18 commits por projeto, sem rodapé de atribuição (regra global do mantenedor), merge a cargo do mantenedor.

## Fase de correção do PR #37

### PR #37 (14/12 08:59): alerta alto do CodeQL na expressão do e-mail

- **Questão**: o CodeQL acusou 1 alerta alto novo ("Polynomial regular expression used on uncontrolled data") em `ConnectionSettings.java:142`: a expressão `^[^\s@]+@[^\s@]+\.[^\s@]+$` é ambígua (o `.` cabe nas duas classes) e pode retroceder de forma polinomial em entradas como `!@!.` seguido de muitos `!.`.
- **Opções**: 1) expressão sem ambiguidade, `^[^\s@]+@[^\s@.]+(?:\.[^\s@.]+)+$` (os rótulos do domínio não contêm ponto, então cada caractere só cabe num lugar), com teste da entrada patológica: ganha a causa corrigida e um domínio mais estrito (sem ponto no começo, no fim ou repetido); perde nada. 2) conferência à mão, sem expressão: ganha nenhuma expressão; perde legibilidade. 3) só o teto de tamanho que já existe: perde: o CodeQL continua acusando, e o teto não muda a classe do problema.
- **Escolhida**: 1.
- **Por quê**: a rule `github-tracking` manda corrigir o achado na causa; a expressão sem ambiguidade é linear.
- **Fonte**: verificação `CodeQL` do PR #37 (anotação em `ConnectionSettings.java:142`); `ConnectionSettings.java` (linhas 40 e 41).

### PR #37 (14/12 09:07): as 36 issues abertas do SonarCloud

- **Questão**: o gate do SonarCloud está `OK` (cobertura nova 97,2%, duplicação 0,2%, sem hotspot), mas o PR tem 36 issues abertas: 13 `go:S1313` (IPs escritos no guard contra SSRF, `internal/httpcall/guard.go`), 2 `docker:S8431` (`tag@digest` no `Dockerfile` do worker), 6 `java:S5778` (lambdas de teste com mais de uma chamada que lança), `java:S1479` (`EventBodies`, 32 casos no `switch`), `java:S2629` (argumento de log calculado sempre, `InterpreterWorkflow.java:1559`), `java:S8786` (a expressão do e-mail, já corrigida no `f2c66142`), 2 `go:S3776` (complexidade de testes), 3 `go:S1192` (literais repetidos no DynamoDB), `go:S1135` (TODO em `call.go:25`), 3 `typescript:S5906`, `typescript:S6582` e `typescript:S7776`. A rule `github-tracking` manda corrigir todo achado na causa antes do merge; a rule `ci-quality` proíbe marcar ou suprimir, com a única exceção da `docker:S8431`.
- **Opções**: 1) corrigir na causa cada issue, menos as 2 `docker:S8431`, que a exceção da `ci-quality` (ADR 0015) cobre: a regra é desligada no perfil de qualidade de Docker que o mantenedor cria na #33, como no `run-worker`, e o `tag@digest` fica pela rule `security`; ganha o PR sem achado escondido; perde algumas horas. 2) corrigir só as que pesam no gate: proibido pela `github-tracking`.
- **Escolhida**: 1.
- **Por quê**: regra do repositório; as duas de Docker já têm decisão do mantenedor.
- **Fonte**: `get_project_quality_gate_status` e `search_sonar_issues_in_projects` (PR 37) às 09:05; `.agents/rules/ci-quality.md` (linha 42).

### PR #37 (14/12 09:07): os IPs escritos do guard contra SSRF (`go:S1313`)

- **Questão**: o guard do conector HTTP lista as faixas reservadas como texto (`"10.0.0.0/8"` e as outras); o Sonar acusa cada IP escrito. Trocar o texto por bytes só para o Sonar não ver seria contorno, proibido pela `github-tracking`.
- **Opções**: 1) `github.com/doyensec/safeurl` v0.2.6 (Doyensec, consultoria de segurança; Apache-2.0; 117 estrelas; publicada em 30/11/2026): cliente HTTP que confere o IP no `Dial`, depois da resolução, contra a lista das faixas reservadas da IANA (todas as nossas e mais Teredo, ORCHID, SRv6 e NAT64), com portas, esquemas, transporte e redirecionamento configuráveis; a lista sai do nosso código, e a lista local (`HTTP_PRIVATE_ALLOWLIST`) continua do nosso lado, antes da resolução: ganha a lista mantida por quem cuida de segurança e menos código nosso; perde uma dependência a mais. 2) `code.dny.dev/ssrf` v0.3.0 (MIT, 11 estrelas, 07/2026): função `Control` gerada do registro da IANA, encaixe direto no nosso `Dialer`; perde: pouco reconhecida. 3) `projectdiscovery/networkpolicy` v0.1.62 (MIT, 33 estrelas): política de rede mais ampla do que o caso pede. 4) mover a lista para configuração: perde: a lista de segurança fica sujeita a erro de configuração, e o texto só muda de lugar.
- **Escolhida**: 1, pela rule `reuse-before-build` (a solução reconhecida e mantida antes de código nosso); o comportamento combinado (portas 80 e 443, sem proxy, sem seguir redirecionamento, limites de cabeçalho e de corpo, recusa antes de sair como falha permanente) continua testado.
- **Por quê**: corrige a causa (lista nossa de faixas) com a solução mais reconhecida das três.
- **Fonte**: `proxy.golang.org` e `gh api repos/...` às 09:06; o código da `safeurl` v0.2.6 (`ip.go`, `config.go`, `client.go`) lido no cache do Go.

### PR #37 (14/12 09:07): quem corrige o quê

- **Questão**: as correções tocam o Go do worker, o Java (`run-worker`, `run-core`, `run-persistence`, `process`) e o TypeScript (painel e e2e).
- **Opções**: 1) três agentes com listas exclusivas (Go; Java; TypeScript), cada um rodando uma vez só os testes do que mudou, e quem orquestra roda o lote, envia e acompanha o CI: ganha as três frentes em paralelo; perde nada. 2) um agente só: perde tempo.
- **Escolhida**: 1.
- **Por quê**: rule `agent-orchestration`.
- **Fonte**: lista das 36 issues.

Resultado das issues de TypeScript (lido às 09:10, `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-sonar-ts.md`): `toBeUndefined()` nos três `S5906` do e2e, `!connection?.secretConfigured` no `S6582` (mesma tabela-verdade) e `CODES_WITH_SERVICE_DETAIL` como `ReadonlySet` com `.has()` no `S7776`; nenhuma expectativa mudou. Validação do agente: Biome, `tsc` do painel e do e2e e os specs das conexões (saída 0); os specs do e2e rodam no CI.

### PR #37 (14/12 09:11): `java:S1479` no `EventBodies` e o segundo `S2629`

- **Questão**: o `switch` do `EventBodies` é sobre o `RunFact` selado, com 32 records diretos; o Java 21 não tem padrão sem nome (`case A _, B _`), e dividir o `switch` só no `run-persistence` perde a exaustividade conferida pelo compilador. O agente de Java achou também um segundo `java:S2629` no `InterpreterWorkflow` (linha 1608, `detail.code().orElse(null)`), que estava entre as 36 issues na parte da lista que veio cortada.
- **Opções**: 1) `RunFact.AboutIncident` passa a `sealed interface AboutIncident extends RunFact` (os 5 records de incidente já a implementam; o `IncidentItems` com `instanceof` segue igual) e o `EventBodies` trata `case AboutIncident about -> incident(about)` com um `switch` interno exaustivo de 5 casos: ganha 28 casos fora e 5 dentro, exaustividade nos dois níveis e o mesmo JSON; perde: um arquivo do `run-core` a mais na lista do agente. 2) só no `run-persistence`, com `default` que lança: perde: fato de incidente novo compila e só falha na execução. 3) mapa de tradutores por classe: perde a exaustividade e pede conversões.
- **Escolhida**: 1, com o `RunFact.java` na lista do agente; o segundo `S2629` corrigido junto.
- **Por quê**: corrige a causa sem trocar a garantia do compilador por uma falha em tempo de execução.
- **Fonte**: pergunta do agente de Java às 09:11.

### PR #37 (14/12 09:18): correções de Go e as duas divergências do agente

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-sonar-go.md`, decisões D1 a D8. O guard próprio saiu: `guard.go` monta o cliente da `safeurl` v0.2.6 (http e https, portas 80 e 443, IPv6 ligado, sem redirecionamento, transporte com `Proxy` nulo, `ResponseHeaderTimeout` e `MaxResponseHeaderBytes`), com o `DialContext` envolvido para manter a discagem de 10 s (a `safeurl` disca sem prazo) e o desvio da `HTTP_PRIVATE_ALLOWLIST` por `host:porta` antes da resolução; erros da `safeurl` viram `CallRefused`; nenhum IP no código de produção; 31 destinos internos testados pelo conector. `S3776`: testes divididos em ajudantes; `S1192`: constantes com nome; `S1135`: não havia TODO (o Sonar casou a palavra "todo" do português; a frase virou "cada chamador"). Validação do agente: `pnpm nx test activity-worker` (`core` 100%, `httpcall` 98,4%, `cmd` 92,3%), `pnpm nx lint activity-worker`, `check-instructions`.

- **Questão**: a `safeurl` confere a porta antes do IP (destino interno em porta fora de 80 e 443 recebe a mensagem da porta, com o mesmo código e o mesmo desfecho), e a lista local decide dentro do `DialContext` de um cliente só, e não num segundo cliente.
- **Opções**: 1) aceitar as duas: o desfecho é o mesmo (recusa permanente antes de sair) e o endereço comparado é o que o `net/http` disca; ganha nenhuma volta a mais; perde nada. 2) reverter para dois clientes e conferir o IP antes da porta: perde código a mais sem mudança de comportamento.
- **Escolhida**: 1, com a revisão do agente `security` antes do envio, como o `AGENTS.md` do `activity-worker` pede para mudança no conector HTTP.
- **Por quê**: comportamento igual ao combinado; a revisão de segurança cobre o risco de troca do guard.
- **Fonte**: retorno do agente de Go (D3 e D4); `apps/backend/activity-worker/AGENTS.md`.

### PR #37 (14/12 09:28): segunda revisão de segurança (troca pela `safeurl`)

Origem: `/tmp/claude-1000/s/090869415733/scratchpad/07-revisao-security-2.md`. Sem achado crítico, alto ou médio: a lista local não deixa passar endereço interno fora dela (casamento exato com o endereço que o `net/http` disca), a `safeurl` confere cada IP tentado no `Control` antes do `connect` (sem rebinding), o `SetTransport` preserva `Proxy` nulo e os limites, esquema e credencial são recusados antes, o IPv6 ligado não abre faixa interna conhecida e a lista da biblioteca é superconjunto da anterior.

- **Questão**: três observações: (1, baixa, futuro) o IPv6 global da própria VPC passaria no filtro, se a VPC tiver IPv6 (hoje não tem, no Terraform); (2, baixa, teste) `connector_test.go:213` é recusado pela porta e não prova mais a recusa pelo IP de um nome (a prova continua em `guard_test.go:18`); (3, informativa) os códigos `destination_blocked` e o de destino inalcançável deixam quem administra conexões sondar nomes internos de DNS nas portas 80 e 443 (o revisor recomendou aceitar como risco).
- **Opções**: 1) (1) gatilho de revisão no ADR 0044 (VPC com IPv6: o CIDR dela vai do SSM para o bloqueio da `safeurl`), sem código agora; (2) o teste passa a provar a recusa pela porta, com o nome certo; (3) corrigir na causa: nome que não resolve (`IsNotFound`) passa a ser recusa permanente com o mesmo código e a mesma mensagem do destino interno, sem diferença de desfecho; falhas temporárias de DNS seguem transitórias: ganha o oráculo fechado sem mudança de arquitetura; perde: erro de digitação no host vira incidente na hora, e não depois das tentativas. 2) aceitar o (3) como risco: proibido pela `github-tracking` (achado de revisão corrigido na causa).
- **Escolhida**: 1.
- **Por quê**: corrige cada ponto no tamanho dele, sem aceitar risco.
- **Fonte**: segunda revisão de segurança (achados 1 a 3).

Resultado das issues de Java (lido às 09:33, `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-sonar-java.md`, D1 a D6): `S2629` nas linhas 1559 e 1608 com `if (log.isWarnEnabled())`, sem tipo novo no workflow (o logger do Temporal devolve `false` no replay); `S5778` com só a chamada que lança dentro da lambda; `S1479` com `sealed interface AboutIncident extends RunFact` (os 5 records implementam só ela, para não abrir um `java:S1939` por supertipo redundante) e o `switch` de fora com 28 casos mais um interno exaustivo de 5, com o mesmo JSON. Validação do agente: `run-persistence` 101, `run-core` 211, `run-worker` 255 (com o replay), `process-core` 417 e `process` 272 testes, sem falha.

### PR #37 (14/12 10:07): o oráculo de DNS nas portas fora de 80 e 443

- **Questão**: o agente dos ajustes fechou o oráculo nas portas 80 e 443 (nome que não resolve vira a mesma recusa permanente, `destination_blocked`, com a mensagem do destino interno), mas a `safeurl` confere a porta depois de resolver o nome: em outra porta, a mensagem da porta (nome que resolve) ainda se distingue da neutra (nome que não resolve).
- **Opções**: 1) conferir a porta da URL no conector antes de discar (fora da lista local), com a mesma recusa da porta para qualquer nome: ganha o oráculo fechado em todas as portas; perde nada. 2) deixar como está: perde: o oráculo continua fora de 80 e 443.
- **Escolhida**: 1, pelo mesmo agente.
- **Por quê**: completa a correção decidida às 09:28, sem mudar o desfecho.
- **Fonte**: retorno do agente dos ajustes da revisão às 10:07 (`/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-sec2-fix.md`).

Resultado dos ajustes da segunda revisão (lido às 10:10, `/tmp/claude-1000/s/090869415733/scratchpad/07-retorno-sec2-fix.md`, D1 a D9): o teste da porta renomeado (`TestExecuteRecusaDestinoInternoForaDasPortas80E443PelaPorta`); nome que não resolve (`IsNotFound`, sem `IsTemporary` nem `IsTimeout`) sai como `CallRefused` com `destination_blocked` e a mesma mensagem neutra do destino interno; falha temporária de DNS segue `CallNotSent` (`destination_unreachable`); a porta da URL é conferida no `dialer` antes de qualquer resolução (fora de 80 e 443, a mesma recusa para qualquer nome, sem consultar o DNS), com a lista local liberando o `host:porta` dela e o `Control` da `safeurl` mantido como defesa em profundidade. Validação do agente: `pnpm nx test activity-worker` e `pnpm nx lint activity-worker` (o `httpcall` com 98,6% de cobertura); o `AGENTS.md` do worker atualizado por quem orquestra.

### PR #37 (14/12 10:42): gate do SonarCloud reprovado na segunda rodada

- **Questão**: depois do envio das correções, o gate do PR reprovou em duas condições: confiabilidade nova C, por um `java:S5998` na expressão nova do e-mail (`(?:\.[^\s@.]+)+`: grupo repetido que pode estourar a pilha do motor de expressões do Java com entrada grande), e cobertura nova de 58,6%. A cobertura caiu porque, no job da análise, o `@nx/gradle` estourou o limite de 10 minutos ao montar o grafo (`@nx/gradle timed out after 10 minutes during createNodes`), os projetos Java sumiram do `nx show projects --affected` (`java=` vazio) e nenhum teste Java rodou com cobertura (`No coverage report can be found` no importador do JaCoCo); na primeira rodada do PR a lista veio cheia e o gate passou com 97,2%.
- **Opções**: 1) e-mail sem expressão regular: um `@` só, parte local não vazia, domínio com pelo menos dois rótulos não vazios separados por ponto e nenhum espaço, conferido num laço linear; a cobertura volta na rodada nova disparada pelo commit, e, se o estouro do grafo do Gradle se repetir, ele é investigado na causa: ganha o defeito corrigido sem expressão nenhuma; perde nada. 2) outra expressão: perde: troca um achado por outro. 3) marcar o `S5998`: proibido pela `ci-quality`.
- **Escolhida**: 1.
- **Por quê**: a regra só cai com a expressão fora, e o critério do endereço é o mesmo.
- **Fonte**: `get_project_quality_gate_status` e `search_sonar_issues_in_projects` (PR 37, confiabilidade) às 10:41; log do job "Análise" (run `49295572946`).

### PR #37 (14/12 11:06): merge e a #33 na milestone 07

- **Questão**: na rodada nova, todas as verificações passaram, o gate do SonarCloud voltou a `OK` (cobertura nova 97,2%, confiabilidade A), restaram só as 2 `docker:S8431` da exceção do mantenedor e o CodeQL ficou sem alerta; o PR estava `CLEAN`, com 26 commits. O merge por rebase entrou na `main` em `e68de42b`, a #10 fechou e o Project marcou a #10 e o PR como `Done`. A milestone 07 ficou com a #33 aberta (achados do PR #32, que a 06 tinha movido para a 07).
- **Opções**: 1) mover a #33 para a milestone da próxima entrega do cronograma, `09 Gestão de acesso`, e fechar a milestone 07, como a 06 fez: ganha a milestone fechada com a entrega (rule `github-tracking`); perde nada. 2) manter a milestone 07 aberta até a #33: perde a regra (a milestone fecha com a issue da entrega).
- **Escolhida**: 1.
- **Por quê**: precedente da 06 (relatório da 06, fechamento) e a rule `github-tracking`.
- **Fonte**: `gh pr merge 37 --rebase` e `gh pr view 37` às 11:05; `gh api .../milestones?state=open` às 11:06.

Pós-merge (14/12 11:06 a 11:10): status update `ON_TRACK` publicado no Project 6 (01/12 a 31/12); `main` local em `e68de42b`; a branch local foi apagada antes da conferência do `git cherry` (a sequência de comandos parou no `pull` com rebase, recusado pelo `.vscode/settings.json` alterado, e o `git branch -D` seguinte rodou mesmo assim); conferido logo depois: `git cherry -v origin/main dcc4027e` sem nenhum commit faltando. Este registro fica sem commit na `main`, para a branch da próxima entrega, como na 05 e na 06.
