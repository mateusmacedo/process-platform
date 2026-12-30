# ADR 0039: Modelagem, simulação e publicação de processos no `process`

- **Status**: Aceito
- **Data**: 2026-12-08

## Contexto

O serviço `process` recebeu as definições de processo: rascunho com revisão, catálogo de nós, validação do grafo, simulação e versões publicadas ([ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)). Até esta decisão, tudo isso rodava no navegador: a validação no editor do painel, a simulação com o motor do painel e o catálogo gravado como documento inteiro com `If-Match` ([ADR 0018](./0018-contrato-openapi-e-mock-da-api-do-backoffice.md), hoje substituído) ou no `localStorage`; esse código saiu do painel ([ADR 0028](./0028-retirada-do-motor-e-do-localstorage-do-painel-por-etapas.md)).

O motor é o Temporal, com um workflow interpretador genérico que lê o grafo publicado e o executa; o produto não gera uma definição por processo, e o worker do interpretador mora no `run` ([ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)). Três perguntas ficavam abertas:

- **Onde mora a semântica da simulação.** Um simulador separado do interpretador cria duas semânticas para os tipos de nó, que podem divergir.
- **O que é publicar.** Sem compilação para o motor, a operação assíncrona que esperava a criação de uma máquina de estado não tem mais o que esperar.
- **Como o rascunho guarda as revisões.** O editor salva o grafo inteiro, e dois editores podem salvar ao mesmo tempo.

## Decisão

- **Interpretador puro do grafo.** A semântica de execução dos tipos de nó é uma função pura em Java: dado o estado da execução e um acontecimento (início, tarefa concluída, resultado ou falha de atividade, prazo vencido, da tarefa, de uma borda ([ADR 0060](./0060-eventos-de-borda.md)) ou de uma espera de tempo no fluxo ([ADR 0062](./0062-eventos-intermediarios-e-de-fim.md)), mensagem ou sinal recebido), devolve o estado seguinte e os efeitos (tarefas abertas, decisão tomada com a regra que a escolheu, espera, fim, erro por nó). Não faz I/O e não lê relógio nem número aleatório, porque o workflow do Temporal exige determinismo: o relógio de uma borda sai do interpretador como a data ou a duração já calculada, e quem executa a transforma em instante. As expressões CEL são avaliadas por uma porta do núcleo.
- **A simulação usa o interpretador.** O grafo, os tipos de nó e o interpretador moram na lib `process-graph`, e o adaptador da CEL na lib `process-cel` (o que dois serviços compartilham vira lib, `apps/backend/AGENTS.md`); a simulação do `process-core` percorre o interpretador com respostas controladas (dados de exemplo e resultados de atividade dados no pedido), e o workflow do `run` move o mesmo interpretador com atividades e sinais reais. O teste de equivalência entre a simulação e o workflow roda no `TestWorkflowEnvironment` do Temporal, nos testes do `run-worker`, e a leitura do documento da versão (grafo e versões chamadas) mora na lib `process-document`, usada pelo `process` e pelo worker.
- **Publicar é gravar a versão imutável.** A versão guarda o grafo exato, com as definições do processo (`declarations`, [ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md)), o hash SHA-256 do JSON canônico (as definições só entram nele quando há alguma, e a colaboração, com os participantes e os fluxos de mensagem, só quando tem conteúdo ([ADR 0059](./0059-colaboracao-participantes-fluxos-de-mensagem-e-parceiros.md)); por isso o hash do processo sem elas não muda), a revisão do rascunho de origem, o autor e o instante, com número sequencial por processo. A publicação é síncrona: `201` com `Location` da versão, `Idempotency-Key` obrigatório ([ADR 0032](./0032-outbox-eventos-e-idempotencia.md)) e `If-Match` com a revisão corrente do rascunho. Grafo inválido responde `422 invalid_graph` com os erros por nó; revisão já publicada responde `409 revision_already_published`. Desativar tira a versão de novos inícios e a mantém legível. A publicação não toca o motor e não emite evento de integração enquanto não houver consumidor: o `board` e o `run` consultam o `process` (ADR 0030).
- **Rascunho com revisões imutáveis.** Cada gravação do rascunho cria um objeto imutável no S3 por revisão, e o ponteiro da revisão corrente, no DynamoDB, só muda com a condição de que a revisão anterior seja a informada no `If-Match`: revisão velha responde `412` com a corrente, e falta de `If-Match` responde `428`. O histórico de revisões é lido do DynamoDB.
- **Workspace em todas as rotas** ([ADR 0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)), inclusive o catálogo de nós: `/v1/workspaces/{workspaceId}/processes/...` e `/v1/workspaces/{workspaceId}/node-types`.

Alternativas que ficaram de fora:

- Simular rodando o workflow no `TestWorkflowEnvironment` dentro do `process`: semântica do motor, mas o SDK e o servidor de teste do Temporal entrariam no caminho de cada pedido, e o workflow só existe na entrega de execução.
- Um interpretador no `run` e um simulador próprio no `process`, ligados só por um teste de equivalência: duas semânticas para manter.
- Publicação assíncrona (`202` com operação): só fazia sentido com a criação de uma definição no motor.
- Grafo do rascunho num item do DynamoDB: o item tem teto de 400 KB, e as revisões se acumulam.

## Consequências

- **Ganhos**: uma semântica só para a simulação e a execução; a simulação é rápida, sem custo de motor e testável sem I/O; a publicação é uma gravação condicional no próprio serviço, sem dependência do motor no `process`.
- **Custos e riscos**: o interpretador não pode usar relógio, aleatório nem I/O, e isso precisa de teste; a extração para a lib, na entrega de execução, mexe também no `process`; a versão guarda o grafo inteiro, e o hash depende de uma serialização canônica estável.
- **Gatilho de revisão**: um tipo de nó cuja semântica peça I/O durante a interpretação; o grafo passar dos limites do S3 ou do DynamoDB; o primeiro consumidor da publicação (aí entra o evento pela outbox do ADR 0032).

## Adendo (30/12/2026): volta a uma revisão anterior e conjuntos de exemplo

Este adendo estende as revisões imutáveis e a simulação e não altera a decisão acima.

- **Histórico**: a lista é paginada (até 50 por página, com `nextCursor`), e uma revisão é lida com o documento dela. A comparação aceita a revisão como lado, na forma `r<número>`, além de `draft` e do número de uma versão.
- **Volta**: não apaga nem reescreve. `POST .../draft/revisions/{number}/restore`, com `If-Match` e `Idempotency-Key`, grava uma revisão nova com o documento antigo e a marca `restoredFrom`. A revisão que cita o que não existe mais é aceita, porque o rascunho pode estar inválido; a validação mostra o problema e a publicação continua barrada.
- **Conjuntos de exemplo**: o caminho percorrido numa simulação (nome, Início, dados de entrada e respostas) pode ser guardado no `process`, com o mesmo formato que a simulação recebe, que não muda. O valor pode ser dado pessoal: ler e gravar pede `processes:update`, a listagem não traz os valores, e nome e valores não vão para log, medida nem trace.
- **Limites**: até 20 conjuntos vivos por processo, 64 KiB e 200 respostas por conjunto, e nome de 1 a 80 caracteres, único no processo sem diferenciar maiúsculas. O conjunto vence 90 dias depois da última gravação, pelo TTL, e a leitura já pula o vencido. O limite conta os conjuntos vivos; o contador gravado na transação só impede duas criações simultâneas de passarem dele, porque o vencimento apaga o item sem baixar contador.
- **Exclusão do espaço**: o `process` não a consome. Ninguém lê o conjunto de um espaço excluído, porque o `access` não concede permissão nele, e o prazo de 90 dias o remove.
