# GH-285 a GH-294: agentes operadores

Estado: em andamento desde 31/12/2026, na branch `fix/GH-323-concurrent-edits` (pacote 1: #323, #324, #327 e #286) | Issue mãe: [#285](https://github.com/mateusmacedo/process-platform/issues/285) (milestone [`Agentes operadores`](https://github.com/mateusmacedo/process-platform/milestone/36)) | Depende de: operação assistida ([#275](https://github.com/mateusmacedo/process-platform/issues/275)), pela ordem aprovada | Relatório: [GH-285-relatorio-de-decisoes.md](./GH-285-relatorio-de-decisoes.md)

Origem: [proposta de agentes operadores](./ai-operator/proposta-agentes-operadores.md), de 28/12/2026, escrita sobre a revisão `7f02d82`.

## Objetivo

A empresa entrega uma tarefa a uma pessoa ou a um agente identificado, transfere a responsabilidade durante o trabalho e sabe quem produziu cada resultado. A etapa, o prazo, os dados exigidos e o critério de conclusão continuam sendo do processo.

## O que o mantenedor definiu (29/12/2026)

- **Fornecedores (10:48)**: "deve inicialmente suportar os modelos as openai e anthropic, isso que dizer que novos providers entram evolutivamente em cima da mesma abstração, especializando para o provider concreto."
- **Aprovação (10:56)**: "aprovado, implementação vai ser feita depois; criar milestone, issues e escrever os plans".
- **LangChain4j (10:58)**: "de forma alguma vamos criar algo proprio para o papel do langchain4j".
- **Arquitetura (11:05)**: "não deve mudar a arquitetura de execução".
- **Executor (11:22)**: consumidor de fila em Java com Quarkus e LangChain4j, fora do motor, com adendo ao ADR 0027.
- **Abstração (11:32)**: "TEMOS A DEFINIÇÃO DE ABSTRAÇÃO EM CIMA DO LANGCHAIN ISSO NÃO MUDA". A porta e os adaptadores, um por fornecedor, são nossos e ficam em cima do LangChain4j.
- **Lib compartilhada (11:47)**: a porta de inferência e os adaptadores ficam numa lib só, em `packages/`, usada por este recurso e pela operação assistida.

As recomendações aprovadas com o plano são as entradas 1 a 11 do relatório; a 6 foi substituída pelas definições de 10:58 em diante.

## Partes

| Parte | Issue                                                               | O que entrega                                             | Tipo    | Prioridade | Pontos | Depende de | Plano                                                                                  |
| ----- | ------------------------------------------------------------------- | --------------------------------------------------------- | ------- | ---------- | -----: | ---------- | -------------------------------------------------------------------------------------- |
| 1     | [#286](https://github.com/mateusmacedo/process-platform/issues/286) | Cadastro do agente no espaço (AG-01)                      | Feature | P1         |      8 | nada       | [01-cadastro-do-agente.md](./GH-285-partes/01-cadastro-do-agente.md)                   |
| 2     | [#287](https://github.com/mateusmacedo/process-platform/issues/287) | Política de agente na etapa (AG-01)                       | Feature | P1         |     13 | 1          | [02-politica-na-etapa.md](./GH-285-partes/02-politica-na-etapa.md)                     |
| 3     | [#288](https://github.com/mateusmacedo/process-platform/issues/288) | Posse por pessoa ou agente (AG-02)                        | Feature | P1         |      8 | 1          | [03-posse-da-tarefa.md](./GH-285-partes/03-posse-da-tarefa.md)                         |
| 4     | [#289](https://github.com/mateusmacedo/process-platform/issues/289) | Encaminhar, assumir e pedir ajuda (AG-02)                 | Feature | P1         |     13 | 2 e 3      | [04-encaminhar-e-retomar.md](./GH-285-partes/04-encaminhar-e-retomar.md)               |
| 5     | [#290](https://github.com/mateusmacedo/process-platform/issues/290) | Autoria nos eventos e no histórico (AG-03)                | Feature | P1         |     13 | 3          | [05-autoria-nos-eventos.md](./GH-285-partes/05-autoria-nos-eventos.md)                 |
| 6     | [#291](https://github.com/mateusmacedo/process-platform/issues/291) | Executor com respostas determinísticas (AG-03)            | Feature | P1         |     13 | 4 e 5      | [06-executor.md](./GH-285-partes/06-executor.md)                                       |
| 7     | [#292](https://github.com/mateusmacedo/process-platform/issues/292) | Suspensão e recuperação (AG-03)                           | Feature | P1         |      8 | 6          | [07-suspensao-e-recuperacao.md](./GH-285-partes/07-suspensao-e-recuperacao.md)         |
| 8     | [#293](https://github.com/mateusmacedo/process-platform/issues/293) | Fornecedores reais pela lib e modo supervisionado (AG-04) | Feature | P2         |      8 | 7          | [08-fornecedores-e-supervisao.md](./GH-285-partes/08-fornecedores-e-supervisao.md)     |
| 9     | [#294](https://github.com/mateusmacedo/process-platform/issues/294) | Autonomia delimitada, piloto e reversão (AG-05)           | Tests   | P2         |      8 | 8          | [09-autonomia-piloto-e-reversao.md](./GH-285-partes/09-autonomia-piloto-e-reversao.md) |
| Total |                                                                     |                                                           |         |            |     92 |            |                                                                                        |

Os pontos vêm da comparação com issues já feitas (#228, com 13; #124 e #10, com 8 cada), e não de medida. A parte 8 caiu de 13 para 8 com a lib compartilhada, porque os adaptadores já vêm prontos da #277.

### Correções da Maturidade do produto que entram junto

Só entra o que afeta os agentes: definição do mantenedor de 31/12/2026, às 13:19 (entrada 64 do relatório), que reduziu a escolha das 11:05 (entrada 23).

| Correção                                                                                                             | O que entra                                                                         | Entra antes da parte |
| -------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------- | -------------------- |
| [#323](https://github.com/mateusmacedo/process-platform/issues/323) edição simultânea                                | Inteira                                                                             | 1                    |
| [#324](https://github.com/mateusmacedo/process-platform/issues/324) registro de mudanças só do que a pessoa pode ler | Inteira                                                                             | 3                    |
| [#327](https://github.com/mateusmacedo/process-platform/issues/327) escritas simultâneas                             | Inteira                                                                             | 3                    |
| [#329](https://github.com/mateusmacedo/process-platform/issues/329) evento, lote e gravação sem registro             | Só o barramento: fila de falha, nova tentativa, idade da mensagem, alerta e reenvio | 6, dentro da #291    |
| [#344](https://github.com/mateusmacedo/process-platform/issues/344) hierarquia na conclusão dos cartões              | Só a barreira da etapa delegada na automação                                        | 9, dentro da #294    |

Saíram a [#348](https://github.com/mateusmacedo/process-platform/issues/348) (migração) e a [#355](https://github.com/mateusmacedo/process-platform/issues/355) (acabamento do painel), que não afetam os agentes.

## Desenho

```text
pessoa -> painel -> BFF -> task: "Encaminhar ao agente"
  task: confere a política da versão e, numa gravação só, troca o titular,
        aumenta a geração, registra a concessão e grava o pedido de trabalho na outbox
  barramento -> fila do executor -> agent-worker (Java, Quarkus e LangChain4j)
  agent-worker: lê no task só os campos da política, com credencial própria
                chama o modelo pelo adaptador do fornecedor do agente (OpenAI ou Anthropic), da lib de inferência
                responde por mensagem, numa fila em que só ele escreve
  task: confere origem, concessão, geração, revisão dos dados, prazo e a citação literal
        grava a contribuição ou a conclusão, com o agente como autor
  task -> run (Temporal): a decisão segue pelo caminho de hoje, e o motor avança
```

- **A execução não muda.** A etapa do agente é uma tarefa humana do processo. O `run` e o Temporal a abrem e recebem a decisão como hoje, e o `activity-worker` não é tocado. O agente entra pela posse da tarefa, no `task`.
- **Porta e adaptadores numa lib só, em cima do LangChain4j.** A lib de inferência de `packages/` tem a porta e um adaptador por fornecedor (OpenAI e Anthropic), que a especializa para o fornecedor concreto, mais o determinístico dos testes. Ela nasce na operação assistida (#276 e #277), e o executor a usa, sem porta nem adaptador próprio de fornecedor. Cada adaptador é escrito em cima do LangChain4j, e nenhum fala direto com a API nem com o SDK do fornecedor: nada próprio faz o papel da biblioteca. Fornecedor novo é um adaptador novo na lib, uma vez para os dois recursos. O que a biblioteca não cobrir volta ao mantenedor.
- **Quatro donos**, como na proposta: o `access` guarda a identidade do agente; o catálogo guarda o perfil versionado; o `process` guarda a política da etapa, fixada na publicação; e o `task` guarda a concessão de cada posse.
- **A autoridade é a interseção** do perfil publicado, das permissões vigentes, da política da etapa, da concessão ativa e do estado da tarefa. Sem confirmação de autorização, a execução do agente é bloqueada, e a tarefa volta a pessoas.
- **Três números, três problemas**: a revisão dos dados diz o que o agente usou; a geração diz a qual posse o resultado pertence; a revisão da tarefa protege a gravação disputada.
- **Leitores antes dos produtores.** Os consumidores e o painel aprendem a ler o agente antes de qualquer serviço produzir uma decisão dele, com um fato só por decisão.

## Observabilidade

| Camada         | O que a base já registra                                      | O que este trabalho escreve                                                                                                     |
| -------------- | ------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------- |
| `access`       | Pedido concluído, recusas por código e as linhas do diretório | Linha de criação, alteração e suspensão do agente, sem dado pessoal                                                             |
| `process`      | Pedido concluído, recusas e a linha da publicação             | A publicação diz que a versão tem política de agente; medida das recusas da política                                            |
| `task`         | Fatos da tarefa, recibos, disputas de gravação e medidas      | Tipo do titular nos fatos; linha e medida de encaminhamento, retomada, devolução e recusa de resultado, com o motivo            |
| `agent-worker` | Nada                                                          | Uma linha por concessão (agente, perfil, versão do modelo, custo, duração e resultado); trace do pedido à decisão; filas e DLQs |
| Mensagens      | Trace e medidas por tipo de mensagem                          | O tipo de autor nas medidas e o elo entre a decisão do agente e o avanço da execução                                            |
| Painel         | Erros de tela pelo `client-events`                            | Nada além das telas novas                                                                                                       |
| Pilha local    | Os painéis de tarefas, mensagens, acesso e execuções          | O painel dos agentes, o alerta de suspensão sem confirmação e o das filas do executor                                           |

O texto da justificativa, a chave do fornecedor e o token nunca vão para log, medida, trace nem endereço, com teste. A fonte do que a base registra é o [guia da observabilidade de recurso novo](../../docs/guides/observabilidade-de-recurso-novo.md).

## O que só o mantenedor fornece

- **Antes da parte 8**: as contas, as chaves e o teto de gasto, que são os mesmos da #277, e uma amostra de justificativas já revisada por uma pessoa.
- **Antes da parte 9**: o aceite da avaliação; a tolerância de erro, definida pela equipe responsável; a autorização para enviar a justificativa aos fornecedores; e o espaço, a supervisora e as pessoas do piloto.

## Fora

Distribuição automática por fila, outras ferramentas para o agente, perfil que atua em várias etapas, outros fornecedores de modelo, e aprovação, escolha de saída, alteração do processo ou chamada externa feitas pelo agente.

## Como começar, quando o mantenedor mandar

1. Conferir o estado real: `git status`, a `main` em dia, a milestone 36, as issues #285 a #294 e se a operação assistida (#275) terminou.
2. Abrir a worktree e a branch da parte 1 (`feat/GH-286-...`, em `.claude/worktrees/`) e levar para ela estes arquivos de plano, que estão sem commit no checkout principal.
3. No primeiro commit, pôr a linha deste trabalho na seção "Trabalho transversal" do [índice](./README.md) e a entrada no "Registro" dele.
4. Passar a #285 e a #286 para `In Progress`, com o `Start date`, e publicar o status update do Project com as datas.
5. Escrever o ADR dos agentes, com os adendos aos ADRs 0027 e 0033, e seguir os passos da [parte 1](./GH-285-partes/01-cadastro-do-agente.md).

## Conferido no código em 29/12/2026 (`main` em `4dcfaefb8`)

- Os 17 arquivos de código que a proposta cita não mudaram desde `7f02d82`.
- O motor é o Temporal, e quem conduz cada execução é o interpretador do `run-worker`, em Java (ADR 0029). Em Go só existem o `activity-worker` e o `backoffice-bff`.
- `task`, `run` e `board` só conhecem autor pessoa ou sistema (`Actor`). No `run`, qualquer valor diferente de `system` vira pessoa (`InboxMessage.java`, no adaptador de fila do worker).
- A posse é a pessoa e a hora (`TaskClaim`), e a herança da migração a copia (`HumanTask.inherit`). Tirar a tarefa de alguém são dois comandos, reatribuir e assumir.
- A decisão da tarefa vai para `run`, `board` e `integration` (`infra/terraform/envs/local/data/main.tf`). As filas só aceitam mensagens das regras do barramento (`infra/terraform/modules/sqs-queue/main.tf`).
- O gerador `service-java` tem os tipos `http`, `dynamodb-stream` e `worker`; os dois últimos pedem um serviço com API.
- O BOM do Quarkus 3.40.1.2 traz `quarkus-langchain4j` 1.13.4 e `langchain4j` 1.19.3, com os módulos da OpenAI e da Anthropic. Nenhum deles é dependência do repositório hoje.
- **A conferir na execução**: saída da função do Floci para a internet, política de fila por role no Floci, build nativo com o LangChain4j, e tempo e custo de uma triagem.

## Registro

- 29/12/2026: proposta lida e conferida contra a `main`. Plano revisto e aprovado pelo mantenedor às 10:56. Às 10:58 ele vetou qualquer coisa própria no papel do LangChain4j e, às 11:22, escolheu o executor em Java com LangChain4j, fora do motor. Milestone 36, issue mãe #285 e partes #286 a #294 criadas pelo `issue-create.mjs`, todas em `Todo`, com mãe, dependências e Project; a #293 teve os campos e a dependência completados depois de uma falha do script. Plano, relatório e os nove arquivos de parte gravados no checkout principal, sem commit. Nenhum código escrito.
- 29/12/2026: às 11:32, o mantenedor apontou que o texto criado desde 11:23 trocava a porta com um adaptador por fornecedor por "um adaptador só". A abstração por porta e adaptadores fica em cima do LangChain4j e não muda. A #285, a #293, este plano e a parte 8 foram corrigidos (entrada 20 do relatório).
- 29/12/2026: às 11:47, o mantenedor escolheu a lib única de inferência em `packages/`, usada pelos dois recursos. A #291 e a #293 passaram a usar a lib, que nasce na #276 e na #277, e a #293 caiu de 13 para 8 pontos (entrada 22 do relatório).
- 31/12/2026: às 11:03, o mantenedor mandou começar, com a operação assistida ainda aberta e a cargo da sessão jarvis. Às 11:05, escolheu levar as sete correções da Maturidade do produto, cada uma antes da parte que depende dela.
- 31/12/2026: às 11:04, as chaves dos fornecedores ficaram para depois, e às 11:09 saiu a autorização de commit, push, PR e merge com tudo verde. A base foi conferida de novo na `d53da60bb`, em três leituras por área ([retornos](./GH-285-levantamento/retornos/)), que valem sobre a seção "Conferido no código em 29/12/2026". Mudou: o LangChain4j e a lib de inferência já existem; o catálogo tem 21 permissões; o `access` roda no ECS e exige chave de repetição; a parte 7 precisa de uma fila de entrada no `access`; o executor precisa parar em espaço excluído; e a política pede ordem de entrega (`task`, `run`, `process`, painel). O passo 1.1 segue aberto até o ADR.
- 31/12/2026: às 11:22, o mantenedor gravou as chaves dos fornecedores. As partes 8 e 9 deixam de esperar por elas e seguem a ordem das dependências.
- 31/12/2026: passo 1.1 concluído, com o [ADR 0067](../../docs/adr/0067-agentes-operadores.md) no índice e os adendos aos ADRs 0027 e 0033. As decisões 31 a 36 do relatório fecharam o que bloqueava o começo. O pacote 1 está dividido por serviço, com o contrato da revisão escrito antes do código.
- 31/12/2026: passo 1.2 concluído: esquema do perfil, perfil `purpose-triage.v1` e índice dos publicados em `packages/contracts/agent-profiles`, conferidos pelo `check-contracts` (58 testes; 32 esquemas, 410 exemplos, 4 atividades e 1 perfil).
- 31/12/2026: a sobrescrita sem aviso do `access` (#323) foi reproduzida na `main`: os 8 testes de `ConcurrentEditTest` falham sobre a `d53da60bb`.
- 31/12/2026: as outras correções também foram reproduzidas na `main`: `task` (8 testes, #323 e #324), `board` e as libs dele (6, #323 e #327) e `run` (1, #327: o sinal repetido depois do recomeço era aplicado de novo). Com o código novo, os testes de `access`, `task`, `board` e `run` passam; nove falhas da primeira rodada eram dos próprios testes novos e foram corrigidas neles.
- 31/12/2026: às 13:19, o mantenedor limitou as correções da Maturidade do produto ao que afeta os agentes. Saíram a #348 e a #355; a #329 e a #344 entram só na parte que afeta (entrada 64 do relatório).
- 31/12/2026: passos 1.3 a 1.8 concluídos: cadastro do agente no `access` e na lib `agent-profiles`, sete rotas no BFF, seção "Agentes" na página do espaço, recusas, linhas de log e documentação. Os testes de `agent-profiles`, `access-core`, `access` e `access-consumer` passam com a cobertura exigida; o e2e fica com a esteira.
- 31/12/2026: às 13:31, o mantenedor pediu a entrega primeiro e o teste pago só no fim. Combinado com a sessão jarvis: uma rodada só para a #277 e a #293, no mesmo teto de US$ 20, ainda intacto, com um livro-caixa único (entrada 65 do relatório).
