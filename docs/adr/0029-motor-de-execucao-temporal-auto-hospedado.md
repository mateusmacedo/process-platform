# ADR 0029: Motor de execução: Temporal auto-hospedado

- **Status**: Aceito
- **Data**: 2026-12-02

## Contexto

O backend de processos ([ADR 0027](./0027-linguagens-do-backend-de-processos.md)) precisa de um motor que execute o grafo de cada processo publicado: tarefa humana, ramos paralelos, coleção com teto de concorrência, temporizador, sinal correlacionado, subprocesso com versão fixa, versões convivendo, pausa, intervenção (mover ou repetir um passo), migração de versão, início idempotente e reentrega sem efeito duplicado. O padrão da plataforma é serverless, e exceção a esse guardrail só entra por ganho demonstrado, com os seis itens do [ADR 0025](./0025-serverless-como-guardrail-e-excecoes-por-ganho-demonstrado.md).

Uma prova comparativa rodou o mesmo cenário (doze itens) em AWS Step Functions Standard e Lambda durable functions, no Floci 2.6.0, e em Operaton (Quarkus com Postgres) e Temporal, em container local; Restate foi avaliado só pela documentação. Resumo, em "nativo", "com código nosso" ou "não cobre":

| Item                                                                   | Step Functions   | Durable functions                     | Operaton                                      | Temporal                                                |
| ---------------------------------------------------------------------- | ---------------- | ------------------------------------- | --------------------------------------------- | ------------------------------------------------------- |
| Tarefa humana, ramos com junção, temporizador                          | nativo           | nativo                                | nativo (temporizador depende do job executor) | nativo                                                  |
| Coleção com teto de concorrência                                       | nativo           | nativo                                | código nosso                                  | código nosso (~20 linhas)                               |
| Sinal correlacionado                                                   | nativo por token | nativo por callback                   | nativo                                        | nativo por update; correlação por chave em código nosso |
| Subprocesso com versão fixa; versão nova com execução antiga em espera | nativo           | nativo                                | nativo                                        | nativo (Worker Versioning) e versão do grafo na entrada |
| Pausar e retomar                                                       | código nosso     | nativo na AWS (fora do Floci)         | nativo                                        | experimental; por sinal, ~5 linhas                      |
| Mover ou repetir um passo                                              | código nosso     | repetir nativo; mover em código nosso | nativo                                        | repetir nativo (reset); mover em código nosso           |
| Migrar execução em espera para a versão nova                           | código nosso     | código nosso                          | nativo                                        | código nosso (~20 linhas, continue-as-new)              |
| Início idempotente; reentrega                                          | nativo           | nativo                                | código nosso                                  | nativo                                                  |
| Simulação sem efeitos                                                  | a conferir       | nativa (runner local do SDK)          | código nosso                                  | nativa (`TestWorkflowEnvironment`, tempo saltado)       |
| Isolamento por workspace                                               | código nosso     | código nosso                          | nativo (tenant)                               | nativo (namespace) ou por atributo de busca             |
| Escala a zero                                                          | sim              | sim                                   | não (JVM e Postgres)                          | não (servidor, banco e workers)                         |

O Temporal rodou o cenário inteiro com um workflow interpretador genérico do grafo, de cerca de 360 linhas em Java, e o replay de 19 históricos reais não acusou falha de determinismo. O servidor usou de 60 a 128 MiB e partiu em menos de 1 s; um worker Java, de 146 a 213 MiB. A mesma lógica rodou com a extensão comunitária `quarkus-temporal` 4.0.1, que exige o Quarkus 4 (o repositório está no 3.40.1.2).

## Decisão

- **Motor**: Temporal (servidor MIT, SDK Java Apache-2.0), **auto-hospedado**. É uma exceção ao guardrail serverless, aceita pelo mantenedor com os seis itens abaixo.
- **Execução do grafo**: um workflow interpretador genérico, em Java, lê o grafo publicado (carregado por atividade, que fica no histórico) e o executa; o produto não gera uma definição por processo. Publicar uma versão é gravar o grafo imutável; a execução fica presa à versão do grafo com que começou, e o código do interpretador é versionado pelo Worker Versioning do Temporal.
- **Portas**: o núcleo fala com o motor pela porta `ExecutionEngine` (iniciar, sinalizar, consultar, pausar, retomar, intervir e migrar), escrita na língua do domínio; o SDK do Temporal fica só nos adaptadores. A porta de publicação de definições no motor deixa de existir: a publicação é do domínio de modelagem.
- **Onde mora** (dono único pelo [ADR 0004](./0004-serverless-e-terraform.md), camadas pelo [ADR 0009](./0009-camadas-e-ordem-de-implantacao.md)):
  - banco do Temporal (Postgres): Terraform, L2, com `prevent_destroy`;
  - servidor do Temporal em container (ECS, caminho do [ADR 0008](./0008-adapters-de-runtime.md)): Terraform, L4, publicando o endereço no SSM canônico (`/playground/<stage>/<região>/temporal/...`);
  - um **namespace por ambiente** e os atributos de busca (inclusive `workspaceId`), criados com o servidor, pelo Terraform;
  - workers (o interpretador em Java e as atividades em Go, pelo ADR 0027) em container, porque consultam o servidor o tempo todo; quais APIs HTTP continuam em Lambda é decidido pelo spike de handlers não HTTP e pela entrega de execução;
  - no ambiente local, o servidor do Temporal em container ao lado do Floci, que continua sendo o único emulador de AWS.
- **O que nasce em tempo de execução** é dado de aplicação: execuções e agendas vivem no banco do Temporal, sempre com `workspaceId`, e todo pedido confere o workspace no serviço (rotas e chaves do banco já começam por ele). Segredos de conectores cadastrados pelas pessoas são criados pelo serviço no Secrets Manager, com prefixo por workspace; a role e o limite desse prefixo vêm do Terraform, e o segredo sai junto com o conector ou o workspace.

### Os seis itens da exceção (ADR 0025)

1. **O que deixa de ser construído**: espera de tarefa humana, temporizadores, sinais e updates, início idempotente, subprocesso com versão, versionamento do código, pausa, reset, histórico e simulação. Ficam conosco o interpretador do grafo, o teto de concorrência, a correlação por chave de negócio e a migração entre versões do grafo.
2. **Custo com a plataforma ociosa**: nada escala a zero. Servidor, banco e workers ficam ligados mesmo sem cartão em execução. Valores em dinheiro: a conferir antes do primeiro deploy na AWS.
3. **Operação que entra**: atualização do servidor (com migração de schema), backup do banco, monitoração, workers antigos mantidos até drenar as execuções presas a uma versão, e os incidentes por nossa conta.
4. **Crescimento**: réplicas do servidor e dos workers, e o banco redimensionado à mão; o número de shards do histórico é fixado na criação e não muda depois.
5. **Alternativa mais próxima do padrão**: o Temporal Cloud tira o servidor e o banco da nossa operação, com o mesmo SDK e o mesmo código de workflow; preço e limites por namespace estão a conferir. Container sob demanda não serve, porque temporizadores e esperas pedem o servidor ligado. Lambda durable functions ficaram como a opção serverless mais próxima (sem exceção), com a migração de versão em código nosso.
6. **Como voltar atrás**: o motor está atrás da porta `ExecutionEngine`. Trocar de motor é escrever outro adaptador e drenar as execuções abertas, ou recriá-las no outro motor a partir do cursor e das variáveis, como a migração entre versões já faz; o histórico sai em JSON.

Alternativas que ficaram de fora: Step Functions (mais código nosso em pausa, intervenção e migração, e uma definição gerada por versão de processo); Lambda durable functions (recomendadas na prova por serem serverless, sem exceção; o mantenedor escolheu o Temporal); Operaton (JVM e Postgres sempre ligados, sem teto de concorrência nem idempotência nativos); Restate (licença BSL no servidor, avaliado só em papel).

## Consequências

- **Ganhos**: o domínio ganha pausa, intervenção, migração e simulação com pouco código; o interpretador único serve a todos os processos, e o histórico de cada execução é auditável e reproduzível.
- **Custos e riscos**: servidor, banco e workers sempre ligados e operados por nós; o isolamento entre workspaces dentro do motor depende do filtro por `workspaceId` no serviço; a pausa nativa do Temporal ainda é experimental. A integração com o Quarkus é decidida na entrega que liga o motor: o SDK puro no Quarkus 3.40.1.2 ou a subida para o Quarkus 4, que a `quarkus-temporal` exige.
- **Gatilho de revisão**: o custo ou a operação do servidor passar do que a exceção justifica (aí o Temporal Cloud ou as Lambda durable functions voltam à mesa), a pausa nativa sair do experimental, ou a necessidade de isolamento por namespace por workspace.
