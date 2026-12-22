# GH-110. O nome do template sai do repositório e do ambiente local

Estado: entregue pelo PR [#111](https://github.com/mateusmacedo/process-platform/pull/111), que fecha esta issue; o fim dela fica no comentário de fechamento da issue | Issue: [#110](https://github.com/mateusmacedo/process-platform/issues/110) (transversal, milestone `Processo e ferramentas`) | Depende de: nada | Relatório: [GH-110-relatorio-de-decisoes.md](./GH-110-relatorio-de-decisoes.md)

## Objetivo

O projeto se chama `process-platform`. O nome do template de onde ele nasceu sai de tudo: código, recursos, contratos, ferramentas, documentação e planos. Ficam só as referências de origem.

## Estado atual (com evidência)

Contado na `main` em `e1da9afa4`, em 22/12/2026:

- 16.753 linhas com o nome do template em 2.507 arquivos; 2.260 deles são `.java`, todos numa pasta com o nome.
- 16.055 ocorrências são do pacote Java; fora dos `.java`, as outras formas somam 535 linhas em 211 arquivos.
- O pacote também é a origem (`source`) dos eventos de domínio (`OutboxPublisher`). As regras do barramento filtram só pelo `detail-type` (`infra/terraform/modules/event-bus/main.tf`).

## Mapa dos nomes

| Onde                                                            | Nome novo                                                                     |
| --------------------------------------------------------------- | ----------------------------------------------------------------------------- |
| Pacote Java, pastas, grupo do Gradle, origem dos eventos        | `dev.processplatform`, `dev/processplatform`                                  |
| Projeto raiz do Gradle, perfil do formatador, projeto do Serena | `process-platform`                                                            |
| Prefixo do SSM e `LOCAL_APP`                                    | `/process-platform/<stage>/<região>/...`                                      |
| Tabelas, filas, buckets, ALB, cluster, barramento, banco        | `process-platform-<stage>-<recurso>`                                          |
| Repositórios do ECR e imagens                                   | `process-platform-<projeto>` e `process-platform/<projeto>`                   |
| Segredos                                                        | `process-platform/<stage>/...`                                                |
| Servidor de recursos e escopos do Cognito                       | `process-platform-services/...`                                               |
| Domínios locais                                                 | `process-platform.local` e `local.process-platform.internal`                  |
| Namespace do Temporal                                           | `process-platform-<stage>`                                                    |
| Compose, rede e namespace dos containers do Floci               | `process-platform-infra-local`, `process-platform-floci` e `process-platform` |
| Namespace das métricas (EMF)                                    | `ProcessPlatform`                                                             |
| `$id` dos contratos                                             | `urn:process-platform:contracts:<nome>.v<n>`                                  |
| Nome exibido                                                    | `Process Platform`                                                            |

## Escopo

1. Troca por script único, do mais específico ao mais geral, com `git mv` das pastas Java.
2. Prosa reescrita à mão onde o nome era substantivo comum.
3. Checagem no `pnpm lint` e no CI que impede o nome antigo de voltar.
4. Ambiente do Floci recriado com os nomes novos.
5. O que impedia a subida num ambiente limpo: o bootstrap do Floci com `--no-deps`, o gateway do smoke do `integration` lido da rede e o pool do Cognito achado pelo nome nos testes de integração dele.

## Fora de escopo

- As referências de origem: o `README.md` da raiz e o ADR 0026, que dizem de qual template o repositório nasceu.
- O imutável: histórico do git, issues e PRs fechados.
- O que fica fora do repositório: a pasta do checkout na máquina e a configuração global do mantenedor.

## Validação

- `git grep -niI` e os caminhos versionados só devolvem as referências de origem.
- `pnpm format:check`, `pnpm lint`, `typecheck`, `test`, `build`, `fmt`, `validate`, `spotlessCheck` e `gofmt`, um por vez.
- Floci do zero, na ordem do [guia de implantação](../../docs/guides/ordem-de-implantacao.md): plataforma, imagens, dados, Temporal, deploy dos serviços, provisionamento e painel; depois os smokes, os testes de integração contra o Floci e o e2e.
- Nenhum container ou rede com o nome antigo; os volumes e as imagens antigos saem depois da confirmação do mantenedor, com cópia de segurança.

## Riscos e como voltar atrás

- **Dados do Floci**: recriar os recursos perde os dados locais. Backup antes, fora do repositório.
- **Texto composto em execução**: um nome montado por partes pode escapar da busca. A varredura e os smokes cobrem.
- **Voltar atrás**: reverter o PR e recriar o ambiente do Floci.
