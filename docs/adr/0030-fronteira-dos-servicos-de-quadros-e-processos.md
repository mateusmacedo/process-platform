# ADR 0030: Fronteira dos serviços de quadros e processos

- **Status**: Aceito
- **Data**: 2026-12-02

## Contexto

O backend de quadros e processos ([ADR 0027](./0027-linguagens-do-backend-de-processos.md)) cobre quatro assuntos com ritmos diferentes: o quadro (colunas, cartões e movimentos), a modelagem e publicação de processos, a execução dos processos no motor ([ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)) e as tarefas humanas. Havia duas formas de organizá-los: um serviço Quarkus modular, com os quatro como contextos e transações do DynamoDB cruzando quadro e execução, ou serviços separados. O mantenedor escolheu serviços separados.

Entre serviços vale o [ADR 0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md): consulta de leitura, sim; operação, só por mensagem.

## Decisão

Quatro serviços Java com Quarkus, cada um com a aplicação e o núcleo em Java puro (`<serviço>` e `<serviço>-core`, como o `access`), e um worker em Go:

| Serviço                | É dono de                                                                                                                                                                                                                                                                                                                                                                                                  |
| ---------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `board`                | Quadros, colunas, cartões, tipos de cartão, movimentos com revisão, limites de WIP e os vínculos entre coluna e processo                                                                                                                                                                                                                                                                                   |
| `process`              | Definições de processo: rascunho com revisão, catálogo de nós, validação do grafo, simulação e versões publicadas (o grafo imutável que o motor lê); catálogo de atividades e conexões do workspace ([ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md)); parceiros do workspace, as empresas e os papéis com que os processos conversam (o `PartnerEntity` e o `PartnerRole` do BPMN) |
| `run`                  | Execuções: início, estado, intervenções, atividades avulsas e migração, pela porta `ExecutionEngine`; hospeda o worker do interpretador do grafo                                                                                                                                                                                                                                                           |
| `task`                 | Tarefas humanas: caixa de tarefas, assumir e decidir                                                                                                                                                                                                                                                                                                                                                       |
| `activity-worker` (Go) | Atividades automáticas e conectores, como atividades do motor; o registro de efeitos e as vagas por conexão ([ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md))                                                                                                                                                                                                                       |

- **Dados**: cada serviço tem a própria tabela e não lê a tabela de outro. Toda chave começa pelo workspace, e toda rota é `/v1/workspaces/{workspaceId}/...`.
- **O que deixa de ser transação comum**: mover um cartão e iniciar a execução não acontecem mais numa transação só. O `board` grava o movimento, a reserva da execução no cartão e o pedido de início (`run.start-requested.v1`) na mesma transação (outbox); o `run` consome o pedido e inicia a execução de forma idempotente, pelo identificador reservado ([ADR 0040](./0040-topologia-de-mensagens-da-execucao.md)). Enquanto a execução não começa, o cartão mostra o início como pendente; se o início falhar, o cartão mostra a falha, em vez de o movimento ser desfeito. O mesmo vale para a tarefa criada pela execução (`run` para `task`) e para a decisão da tarefa (`task` para `run`): sempre por mensagem, com deduplicação. Acréscimo de 26/12/2026 ([ADR 0063](./0063-inicio-por-evento-decisao-por-evento-e-dados-na-chamada.md)): o início também pode partir do `run`, quando ocorre o evento de um vínculo por evento. Ele pede o cartão ao `board`, e a fronteira fica igual: o cartão, o vínculo e a reserva são do `board`, que responde com o mesmo `run.start-requested.v1`.
- **Leitura entre serviços**: o `board` consulta o `run` para mostrar o estado da execução no cartão e o `process` para listar versões publicadas ao vincular uma coluna; o `run` consulta o `process` para carregar o grafo de uma versão. Consulta com prazo curto e sem efeito.
- **BFF**: o `backoffice-bff` ganha um destino por serviço, lido do SSM (`/process-platform/<stage>/<região>/<serviço>/api/base-url`), e encaminha `/panel-api/v1/workspaces/{workspaceId}/...` pelo recurso: quadros, colunas e cartões para o `board`; definições e versões para o `process`; execuções para o `run`; tarefas (inclusive as da pessoa logada) para o `task`. As rotas antigas do mock (`/panel-api/boards` e `/panel-api/process-definitions`) saíram do painel com as duas capacidades ([ADR 0028](./0028-retirada-do-motor-e-do-localstorage-do-painel-por-etapas.md)), e o BFF não as repassa.

Alternativa que ficou de fora: um serviço modular com quatro contextos, que manteria a transação comum entre quadro e execução e um destino só no BFF, mas juntaria num artefato e num deploy assuntos que evoluem em ritmos diferentes.

## Consequências

- **Ganhos**: cada assunto evolui, escala e é implantado sozinho; a fronteira de dados fica explícita (tabela por serviço); o motor fica restrito ao `run`.
- **Custos e riscos**: o início da execução passa a ser eventual, e o cartão precisa mostrar o estado intermediário; quatro serviços para gerar, implantar e observar; o BFF ganha uma tabela de rotas por recurso; o contrato entre serviços (eventos e comandos) precisa de esquema e de versão.
- **Gatilho de revisão**: uma regra de negócio que exija atomicidade entre quadro e execução que a mensagem com deduplicação não resolva.

## Adendo de 17/12/2026: serviço de integrações

A decisão acima lista quatro serviços Java. O [ADR 0048](./0048-servico-de-integracoes-webhooks-e-entrada-externa.md) acrescenta o `integration` (Java com Quarkus, com o `integration-core`), que não consta da tabela. Ele é dono das inscrições de webhook de saída, dos segredos de assinatura, das integrações de entrada externa e dos app clients que cria para cada integração. Tem tabela própria, com chaves que começam pelo workspace, e não lê a tabela de outro serviço. Lê o barramento de domínio e troca mensagens com sistemas de fora; o efeito nos outros serviços sai só por mensagem ([ADR 0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md)). O texto acima não muda.
