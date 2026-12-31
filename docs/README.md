# Documentação

Ponto de partida da documentação do monorepo. Tudo aqui é em PT-BR; o código-fonte e as mensagens de commit são em inglês.

## Por onde começar

| Quero…                                                                       | Leia                                                                                                                                                                                                           |
| ---------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Rodar o projeto na minha máquina                                             | [Setup do ambiente local](./onboarding/setup-local.md)                                                                                                                                                         |
| Subir o ambiente AWS local                                                   | [Ambiente AWS local com o Floci](./onboarding/local-aws-floci.md)                                                                                                                                              |
| Entender como as peças se encaixam                                           | [Visão de arquitetura](./architecture/overview.md)                                                                                                                                                             |
| Ver as operações, os cenários de teste e os domínios que cabem na plataforma | [Cenários de negócio, contextos e testes](./architecture/cenarios-e-dominios.md)                                                                                                                               |
| Saber por que uma tecnologia foi escolhida                                   | [Decisões de arquitetura (ADRs)](./adr/README.md)                                                                                                                                                              |
| Criar uma página no painel                                                   | [Guia: nova página no backoffice](./guides/backoffice-nova-pagina.md)                                                                                                                                          |
| Ligar o painel à API e simular os serviços no e2e                            | [Guia: API do backoffice](./guides/backoffice-api.md)                                                                                                                                                          |
| Saber qual permissão cada rota dos serviços exige                            | [Guia: permissões por rota](./guides/permissoes-por-rota.md)                                                                                                                                                   |
| Criar um serviço serverless                                                  | [Guia: serviço serverless](./guides/servico-serverless.md)                                                                                                                                                     |
| Descrever uma mensagem entre serviços (evento ou comando)                    | [`packages/contracts`](../packages/contracts/README.md)                                                                                                                                                        |
| Rodar, cachear e depurar tarefas                                             | [Guia: tarefas do Nx](./guides/nx-tarefas.md)                                                                                                                                                                  |
| Entender a esteira, os limites de recurso e como ajustá-los                  | [Guia: desempenho e recursos](./guides/desempenho-e-recursos.md)                                                                                                                                               |
| Saber em que ordem a infraestrutura é criada e promovida                     | [Guia: ordem de implantação](./guides/ordem-de-implantacao.md)                                                                                                                                                 |
| Versionar e publicar (release)                                               | [Guia: release](./guides/release.md)                                                                                                                                                                           |
| Rodar a análise do Sonar na máquina para investigar um achado                | [Guia: análise local do Sonar](./guides/analise-local-do-sonar.md)                                                                                                                                             |
| Registrar issue e PR e entender os checks do GitHub                          | [Guia: issues, PRs e Project no GitHub](./guides/github.md)                                                                                                                                                    |
| Rodar o Terraform local (plataforma e serviços no Floci)                     | [`infra/terraform`](../infra/terraform/README.md)                                                                                                                                                              |
| Construir e publicar as imagens de container                                 | [Guia: imagens de container](./guides/imagens-de-container.md)                                                                                                                                                 |
| Documentar uma operação de rotina ou de incidente                            | [Modelo de runbook](./runbooks/TEMPLATE.md)                                                                                                                                                                    |
| Subir uma versão do `access` ou voltar à anterior                            | [Runbook: access no ECS](./runbooks/access-no-ecs.md)                                                                                                                                                          |
| Reprocessar a DLQ, os lotes do Streams e as entregas de webhook que falharam | [Runbook: reprocessar a DLQ e as falhas de lote](./runbooks/reprocessar-dlq-e-falhas-de-lote.md)                                                                                                               |
| Entender a operação assistida por IA                                         | [ADR 0065](./adr/0065-operacao-assistida-e-porta-de-inferencia.md), [README do `assistance`](../apps/backend/assistance/README.md) e do [`assistance-consumer`](../apps/backend/assistance/consumer/README.md) |
| Ligar, conferir e desligar o fornecedor do modelo                            | [Guia: fornecedor de inferência](./guides/fornecedor-de-inferencia.md)                                                                                                                                         |
| Pôr pessoas para usar e avaliar a operação assistida                         | [Guia: avaliar a operação assistida](./guides/avaliar-a-operacao-assistida.md)                                                                                                                                 |
| Reprocessar as DLQs da operação assistida                                    | [Runbook: DLQs da operação assistida](./runbooks/dlq-da-operacao-assistida.md)                                                                                                                                 |
| Entender as integrações e os webhooks de saída                               | [ADR 0048: serviço de integrações](./adr/0048-servico-de-integracoes-webhooks-e-entrada-externa.md) e [README do `integration`](../apps/backend/integration/README.md)                                         |
| Ver os traces no ambiente local                                              | [Observabilidade local](./guides/observabilidade-local.md) e [ADR 0051](./adr/0051-pilha-local-de-observabilidade.md)                                                                                          |
| Planejar os logs, as medidas e os traces de um recurso novo                  | [Guia: observabilidade de recurso novo](./guides/observabilidade-de-recurso-novo.md)                                                                                                                           |

## Estrutura

```text
docs/
├── README.md              este índice
├── adr/                   decisões de arquitetura (0001, 0002, ...)
├── architecture/          visão C4 (contexto e containers), roadmap, cenários e domínios
├── guides/                como fazer: página, API do backoffice, permissões por rota, serviço serverless, tarefas do Nx, desempenho, ordem de implantação, release, imagens de container, GitHub, análise local do Sonar
├── onboarding/            setup local e ambiente AWS local
└── runbooks/              procedimentos operacionais (modelo em TEMPLATE.md)
```

## Convenções de documentação

- **Idioma**: PT-BR com acentuação correta. Termos técnicos e identificadores de código ficam como são.
- **Blocos de código** sempre com a linguagem na abertura (`bash`, `ts`, `json`, `yaml`, `text`).
- **Só cite o que existe.** Comandos e caminhos devem funcionar no estado atual do repositório; o que ainda não existe aparece como _roadmap_ ou _em construção_, nunca como fato.
- **Não cite arquivos efêmeros** (rascunhos de plano, estados de pipeline): a documentação aponta só para artefatos que duram.
- **Decisão nova vira ADR**, não parágrafo perdido num guia. Veja o [índice dos ADRs](./adr/README.md).
- **Formatação**: `pnpm format` corrige e `pnpm format:check` verifica (o Biome também cobre o Markdown); o `pre-commit` e o CI usam o mesmo Biome.
- **Operação nova vira runbook**, a partir do [`TEMPLATE.md`](./runbooks/TEMPLATE.md), em `docs/runbooks/<assunto>.md`.

## Outros pontos de entrada

- [`README.md`](../README.md) da raiz: visão geral, stack e início rápido.
- [`AGENTS.md`](../AGENTS.md): convenções e regras críticas para quem trabalha no código, incluindo agentes de IA.
- [`apps/frontend/backoffice/README.md`](../apps/frontend/backoffice/README.md): estrutura do painel e como estendê-lo.
- [`.agents/README.md`](../.agents/README.md): instruções de IA por escopo (`AGENTS.md`, rules, agents e skills de cada projeto; o Claude Code as lê por symlinks em `.claude/`), [ADR 0012](./adr/0012-instrucoes-de-ia-por-projeto.md).
