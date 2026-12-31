# ADR 0027: Linguagens do backend de processos

- **Status**: Aceito
- **Data**: 2026-12-01

## Contexto

As regras de quadro, de modelagem e publicação de processos, de execução e de tarefas rodam hoje no navegador, em cerca de 24 mil linhas de TypeScript do painel `apps/frontend/backoffice`. A plataforma vai levar essas regras para o backend, uma capacidade por vez, e precisa decidir em que linguagem cada parte mora.

O repositório já tem as duas bases possíveis no backend: o serviço `access`, em Java 21 com Quarkus, Mutiny no núcleo ([ADR 0022](./0022-mutiny-no-nucleo-dos-servicos-java.md)), arquitetura hexagonal, Gradle, JaCoCo e Spotless; e o `backoffice-bff`, em Go. O painel é TypeScript com Next.js.

## Decisão

- **Java 21 com Quarkus** em todo o domínio do backend de processos: quadros, modelagem e publicação, validação do grafo, simulação, comparação de revisões, a tradução do grafo para o motor de execução, projeções e notificações. O formato dessa tradução depende do motor e fica no ADR do motor de execução.
- **Go** só nos workers de atividades automáticas e nos conectores.
- **TypeScript** só no painel e no e2e dele.

Alternativas que ficaram de fora:

- TypeScript no backend: reaproveitaria o validador e o compilador do editor, mas destoa do objetivo enterprise e de escala e do padrão que o `access` já estabeleceu.
- Go no domínio: o repositório já tem no `access` a base Java do domínio, com os padrões de núcleo, testes e cobertura que o resto vai seguir.

## Consequências

- **Ganhos**: o domínio inteiro segue um só conjunto de padrões (o do `access`), com o mesmo build, a mesma cobertura e as mesmas rules de serviço Java. Os workers em Go ficam pequenos e separados do domínio.
- **Custos e riscos**: o editor do painel deixa de reaproveitar validador e compilador; a validação do grafo no painel passa a chamar o backend. Java, Go e painel passam a compartilhar contratos (comandos, eventos e atividades), que precisam de uma fonte única de esquemas.
- **No repositório**: saiu o que previa serviço de backend em TypeScript: a skill `skill-nestjs-patterns` e a rule `services-typescript` de `apps/backend`, o gerador `service-ts` do `tools/serverless`, a inferência e a validação de serviço TypeScript no mesmo plugin (a linguagem `typescript`, o indicador `tsconfig.json` e a regra do runtime `nodejs*` do `pre-deploy`), a dependência `@types/aws-lambda` e a exclusão `!tag:stack:ts` do grupo de release `services-git-tag`. Serviço novo nasce dos geradores `service-java` e `service-go`.
- **Gatilho de revisão**: um conector ou worker que só exista no ecossistema Java, ou uma regra de domínio que precise rodar no navegador sem rede.

## Adendo de 17/12/2026: webhook de saída em Java

O entregador de webhook de saída do serviço `integration` ([ADR 0048](./0048-servico-de-integracoes-webhooks-e-entrada-externa.md)) fica em Java. Ele entrega notificações de eventos da plataforma a sistemas de fora, por inscrição do workspace. Não executa atividade de processo e não é conector do catálogo do `process` ([ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md)). Por isso a regra "Go só nos workers de atividades automáticas e nos conectores" não o alcança, e o gatilho de revisão acima não é acionado por ele.

## Adendo de 31/12/2026: executor dos agentes em Java

O executor dos agentes operadores, o `agent-worker`, é um consumidor de fila em Java com Quarkus, e não um conector em Go ([ADR 0067](./0067-agentes-operadores.md)). Ele não executa atividade do processo: recebe um pedido do `task`, chama o modelo pela lib de inferência, que usa o LangChain4j ([ADR 0065](./0065-operacao-assistida-e-porta-de-inferencia.md)), e responde por mensagem. Escrevê-lo em Go exigiria refazer a porta e os adaptadores. O resto da decisão continua igual.
