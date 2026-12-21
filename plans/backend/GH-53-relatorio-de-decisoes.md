# GH-53: relatório de decisões

Relatório da issue transversal [#53](https://github.com/mateusmacedo/process-platform/issues/53), "Toda a infraestrutura no Floci, nada no host, nem em desenvolvimento", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-53-infra-so-no-floci.md](./GH-53-infra-so-no-floci.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                       | Escolha                                                                                                          |
| ---------------- | ----------------------------- | ---------------------------------------------------------------------------------------------------------------- |
| 20/12/2026 17:00 | Onde sobe a infraestrutura    | Toda no Floci; nada no host, nem em desenvolvimento, agora e nos desenvolvimentos futuros                        |
| 20/12/2026 20:49 | Quando atuar na #53           | Em seguida à #57                                                                                                 |
| 20/12/2026 21:00 | Como seguir com a #57 e a #53 | Seguir até as duas entrarem na `main`, pelos caminhos recomendados, registrando tudo pela rule `decision-report` |

- **Definição** (20/12/2026, antes das 17:00, quando a issue foi aberta): "toda a infraestrutura sobe no Floci, e nada sobe no host, nem em desenvolvimento. O pedido é garantir isso agora e nos desenvolvimentos futuros" (texto da issue #53, aberta às 17:00). A mensagem original não ficou na nota de continuidade; opções não registradas na fonte.
- **Plano para revisão** (20/12/2026, 17:01): o rascunho com os passos 0 a 8 e as decisões D1 a D5, com recomendação provisória, foi para a revisão do mantenedor, sem comentário até 20:49. Fonte: `plan-for-review.md` da sessão anterior, gravado às 17:01.
- **Atuar na #53** (20/12/2026, 20:49, mensagem do mantenedor, sem menu): "em seguinda atual sobre https://github.com/mateusmacedo/process-platform/issues/53". Opções não apresentadas. Leitura: começar a #53 depois da #57.
- **Seguir até a `main` pelos caminhos recomendados** (20/12/2026, 21:00, mensagem do mantenedor, sem menu): "seguir até finalizar a entrega ambas na main adotando os caminhos recomendados registrando tudo como manda a regra do projeto". Opções não apresentadas. Leitura: as decisões D1 a D5 do rascunho e as que surgirem passam a ser escolhas do assistente, registradas abaixo no momento de cada uma; o pedido autoriza o commit, o push, o PR e o merge da #53 na `main`. Não cobre force push, mudar limites do `heavy-run` nem apagar dados do ambiente (o `infra-local:reset` ou a remoção de volumes do Docker, que a política de exclusão manda confirmar).

## Escolhidas pelo assistente, pelo caminho recomendado

Cada entrada traz a questão, as opções com o que cada uma ganha e perde, a escolhida, o porquê e a fonte.

### Tipo e nome da branch (20/12/2026, 22:04)

- **Questão**: a issue tem a label `Improvement`, que o tooling liga ao prefixo `perf/`.
- **Opções**: 1) `feat/`, como na GH-39, também `Improvement` e de infraestrutura; ganha: o tipo diz o que a mudança é; perde: o prefixo não casa com a label. 2) `perf/`; perde: a mudança não é de desempenho. 3) `chore/`; perde: a mudança tem efeito no ambiente.
- **Escolhida**: 1, `feat/GH-53-infra-only-on-floci`, numa worktree nova a partir da `origin/main` com a #57 (`9dcdf5590`).
- **Fonte**: [relatório da GH-39](./GH-39-relatorio-de-decisoes.md), "Tipo e nome da branch".

### Critério do inventário (20/12/2026, 21:30, retorno de agente)

- **Questão**: o que conta como "sobe no host" no inventário (agente `Explore`, somente leitura, na `main` de `312d5bffd`).
- **Opções** (escolha do agente, registrada ao ler o retorno): 1) container que o próprio Floci cria pelo `docker.sock` (Lambda, RDS, tarefas do ECS, console) conta como Floci; o que o tooling do repositório sobe no host ou no Docker do host não conta; 2) todo container no Docker do host conta como fora. A opção 2 tiraria o próprio Floci do ar.
- **Escolhida**: 1. Pelo critério, sobem algo no host: `backoffice:dev`, `start` e `serve-static` (porta 3000), `watch-deps`, `backoffice-bff:serve` (4020), o `backoffice-bff:smoke` (o binário na 4021), o `integration:smoke` (receptor HTTP em Python na 18080), `quarkusDev`, `quarkusRun` e `quarkusRemoteDev` dos 12 projetos Java, o modo dev do `run-worker`, o `docker:run` dos dois workers, os geradores que criam `docker:run` e o `invoke-local` do plugin `nx-serverless`. Clientes que rodam e saem: o `temporal-cli.sh` (`docker run --rm`), o `flociTest`, os smokes, o Playwright e o Vitest.
- **Fonte**: retorno do agente, com arquivo e linha de cada item.

### Fatos que pesam no desenho (20/12/2026, 22:04)

- **BFF**: a Lambda do `backoffice-bff` não serve `/access/*` nem o canal de tempo real (SSE); os dois só existem no modo HTTP (`apps/backend/backoffice-bff/serverless.yml`, nota das rotas; `README.md`, "Canal de tempo real", "Onde roda"; [ADR 0045](../../docs/adr/0045-tempo-real-do-painel-por-sse-no-bff.md)). O painel falando só com a Lambda do API Gateway perderia a gestão de acesso e o tempo real.
- **Painel**: não tem imagem, repositório no ECR nem serviço no ECS; acha o BFF pelo rewrite de `/auth`, `/access` e `/panel-api` para o `BFF_URL` (`apps/frontend/backoffice/next.config.js`). A origem `http://localhost:3000` é o `backoffice/panel/base-url` do contrato, usado no callback e no logout do Cognito e no `PUBLIC_BASE_URL` do BFF.
- **Floci 2.6.0** (documentação crua da tag, `docs/services/ecs.md` e `elb.md`): a tarefa ECS monta pasta do host com `FLOCI_SERVICES_ECS_HOST_VOLUME_ROOTS` (lista de pastas liberadas); a porta de uma tarefa `awsvpc` só chega ao host com `FLOCI_SERVICES_ECS_PUBLISH_AWSVPC_PORTS_TO_HOST=true`, que vale para todas as tarefas, com uma tarefa por porta fixa; o listener do ALB abre dentro do container do Floci em qualquer porta, publicada no compose, e repassa WebSocket. A documentação não diz se o ALB repassa resposta em fluxo (SSE) sem buffer.

### Leitura do agente `architecture` (20/12/2026, 22:18, retorno de agente)

- **Pedido**: validar o desenho de partida (BFF em modo HTTP no ECS do Floci, sem ALB, com nome no Cloud Map; painel em `next dev` numa tarefa ECS com o repositório montado, atrás de um listener HTTP do ALB na 3000; dono do listener; ADR).
- **Retorno, com as fontes que ele citou**: (1) o BFF no ECS é Terraform em L4, mesmo binário, Lambda segue como destino (ADR 0004, 0008, 0009); o Cloud Map entra como opção desligada do `service-ecs`, no padrão do `temporal-server`; o env `services` cobraria os `*/api/base-url` antes das APIs existirem na ordem de implantação, então o BFF pede um env próprio de L4, aplicado depois dos deploys, como o `temporal`; o `parameter_host` troca o endereço em todas as variáveis, e o BFF precisa do endereço do navegador no `OIDC_ISSUER` e no logout e do da rede dos containers no resto; o SG dos serviços só aceita o ALB, e a ligação painel para BFF pede regra entre serviços em L1. (2) Listener HTTP com forward é o `terraform:S5332` que o ADR 0014 fechou; recomendação dele: HTTPS na 3000 com o certificado de `localhost` do L1, com a origem em `https://localhost:3000`; o painel em `next dev` não é artefato de L3 e fica como modo de desenvolvimento num ADR novo; o Fargate real provavelmente recusa volume do host ([NÃO VERIFICADO] pelo agente), então um módulo local à parte, e não opções no `service-ecs`; o `/` responde redirecionamento, falta o path de saúde. (3) Listener em L1 e regra em L4 pelo `service-route`, que hoje fixa listener e path. (4) ADR novo ("ambiente de desenvolvimento inteiro no Floci"), mudando os ADRs 0045, 0008, 0023, 0021, 0006, 0009, 0004 e, se o HTTP ficar, o 0014. Riscos: o `reuseExistingServer` do Playwright reutilizaria o painel do Floci; o SSE pelo ALB sem prova; o registro morto do Cloud Map; o `node_modules` do host com imagem glibc.
