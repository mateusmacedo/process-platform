# Decisões de arquitetura (ADRs)

Cada ADR registra **uma** decisão que o time precisa entender daqui a seis meses: o contexto que a motivou, o que foi decidido e o que isso custa. Decisão sem registro vira folclore.

## Como numerar

- Quatro dígitos, em sequência: `0001`, `0002`, `0003`…
- Arquivo `NNNN-slug-em-kebab-case.md`, por exemplo `0007-observabilidade.md`.
- O número é do ADR para sempre. **Nunca reutilize nem renumere**: se duas branches criarem o mesmo número, quem fizer o merge depois pega o próximo livre antes de abrir o PR.
- Para trocar uma decisão por outra, abra um ADR novo e marque o antigo como `Substituído por 00NN`.

## ADR descreve o que está em vigor

Definição do mantenedor (02/12/2026): um ADR reflete a decisão **em vigor** e o estado atual do repositório, e não um registro histórico.

- Quando a decisão evolui, ou quando o repositório muda algo que o ADR cita (caminho, nome de projeto, versão, serviço, ferramenta), o texto do ADR é atualizado **na mesma entrega**. O histórico fica no git.
- O campo `Data` continua sendo a data em que a decisão foi tomada.
- Decisão que deixou de valer por inteiro não é reescrita para parecer atual: ela ganha o status `Substituído por 00NN` (ou `Rejeitado`), apontando o ADR que vale.

## Status possíveis

| Status        | Significado                                       |
| ------------- | ------------------------------------------------- |
| `Proposto`    | Em discussão; ainda não vale como regra.          |
| `Aceito`      | Decidido e em vigor.                              |
| `Substituído` | Trocado por outro ADR (cite o número).            |
| `Rejeitado`   | Avaliado e descartado; fica o registro do porquê. |

## Como criar um ADR

1. Copie o [`TEMPLATE.md`](./TEMPLATE.md) para `NNNN-slug.md` com o próximo número livre.
2. Preencha **Contexto**, **Decisão** e **Consequências**. Seja curto: uma página basta.
3. Adicione a linha na tabela abaixo.
4. Abra o PR junto com a mudança que a decisão provoca, quando houver.

## Índice

| ADR                                                                               | Título                                                                           | Status                                                      |
| --------------------------------------------------------------------------------- | -------------------------------------------------------------------------------- | ----------------------------------------------------------- |
| [0001](./0001-nx-pnpm-ts-solution.md)                                             | Nx 24 com pnpm no setup TypeScript solution                                      | Aceito                                                      |
| [0002](./0002-floci-ambiente-aws-local.md)                                        | Floci como único ambiente AWS virtualizado local                                 | Aceito                                                      |
| [0003](./0003-coreui-free-no-backoffice-nextjs.md)                                | CoreUI Free 5.x no backoffice Next.js                                            | Aceito                                                      |
| [0004](./0004-serverless-e-terraform.md)                                          | Serverless Framework v4 e Terraform: quem é dono de quê                          | Aceito                                                      |
| [0005](./0005-angular-no-setup-ts-solution.md)                                    | Angular no setup TypeScript solution                                             | Proposto                                                    |
| [0006](./0006-next-16-4-6-e-allowed-dev-origins.md)                               | Next.js 16.4.6 por segurança e o efeito do `allowedDevOrigins`                   | Aceito                                                      |
| [0007](./0007-lint-e-formatacao-biome-eslint-minimo.md)                           | Lint e formatação híbridos, Biome e ESLint mínimo                                | Aceito                                                      |
| [0008](./0008-adapters-de-runtime.md)                                             | Adapters de runtime para portabilidade Lambda, ECS, EKS e EC2                    | Aceito                                                      |
| [0009](./0009-camadas-e-ordem-de-implantacao.md)                                  | Camadas, fronteiras e ordem de implantação                                       | Aceito, regra entre serviços em parte substituída pelo 0024 |
| [0010](./0010-versionamento-e-publicacao-no-github.md)                            | Versionamento e publicação no GitHub com nx release                              | Aceito                                                      |
| [0011](./0011-estrutura-profissional-do-terraform.md)                             | Terraform enxuto e evolutivo                                                     | Aceito                                                      |
| [0012](./0012-instrucoes-de-ia-por-projeto.md)                                    | Instruções de IA por projeto                                                     | Aceito, estrutura de pastas alterada pelo 0026              |
| [0013](./0013-analise-sonarqube-cloud.md)                                         | Análise do SonarQube Cloud com a cobertura dos testes                            | Aceito                                                      |
| [0014](./0014-meta-de-seguranca-a-antecipa-https-e-logs-do-alb.md)                | A meta de segurança A antecipa o HTTPS e os access logs do ALB                   | Aceito                                                      |
| [0015](./0015-metas-de-qualidade-e-gate-obrigatorio.md)                           | Metas de qualidade e gate obrigatório do SonarQube                               | Aceito                                                      |
| [0016](./0016-react-flow-no-editor-de-processos.md)                               | React Flow no editor de processos                                                | Aceito                                                      |
| [0017](./0017-diagrama-da-execucao-em-processos-execucao.md)                      | Diagrama da execução em `/processos/execucao`                                    | Aceito                                                      |
| [0018](./0018-contrato-openapi-e-mock-da-api-do-backoffice.md)                    | Contrato OpenAPI por documento inteiro e mock Mockoon da API                     | Substituído pelos 0023, 0028, 0030, 0031 e 0037             |
| [0019](./0019-dados-entre-etapas-e-expressoes-em-cel.md)                          | Dados entre etapas e expressões em CEL                                           | Aceito                                                      |
| [0020](./0020-relacao-entre-cards-de-quadros-diferentes.md)                       | Relação entre cards de quadros diferentes, gravada nos dois                      | Aceito, gravação substituída pelo 0038                      |
| [0021](./0021-identidade-com-cognito-e-servico-access.md)                         | Identidade com Cognito, BFF em Go e serviço access                               | Aceito                                                      |
| [0022](./0022-mutiny-no-nucleo-dos-servicos-java.md)                              | Mutiny no núcleo dos serviços Java                                               | Aceito                                                      |
| [0023](./0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)          | API do painel pelo BFF e barreira de login no servidor                           | Aceito                                                      |
| [0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md)                | Consulta entre serviços e operações por mensagem                                 | Aceito                                                      |
| [0025](./0025-serverless-como-guardrail-e-excecoes-por-ganho-demonstrado.md)      | Serverless como guardrail e exceções por ganho demonstrado                       | Aceito                                                      |
| [0026](./0026-apps-agrupados-em-backend-e-frontend.md)                            | Apps agrupados em backend e frontend                                             | Aceito                                                      |
| [0027](./0027-linguagens-do-backend-de-processos.md)                              | Linguagens do backend de processos                                               | Aceito                                                      |
| [0028](./0028-retirada-do-motor-e-do-localstorage-do-painel-por-etapas.md)        | Retirada do motor e do localStorage do painel por etapas                         | Aceito                                                      |
| [0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)                       | Motor de execução: Temporal auto-hospedado                                       | Aceito                                                      |
| [0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)                   | Fronteira dos serviços de quadros e processos                                    | Aceito                                                      |
| [0031](./0031-contratos-entre-linguagens.md)                                      | Contratos entre linguagens                                                       | Aceito                                                      |
| [0032](./0032-outbox-eventos-e-idempotencia.md)                                   | Outbox, eventos e idempotência                                                   | Aceito                                                      |
| [0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)             | Isolamento por workspace e autorização nos serviços                              | Aceito                                                      |
| [0034](./0034-lib-java-do-corpo-de-erro-http.md)                                  | Lib Java do corpo de erro HTTP e gerador de lib Java                             | Aceito                                                      |
| [0035](./0035-campos-por-tipo-de-cartao-como-recorte-de-json-schema.md)           | Campos por tipo de cartão como recorte de JSON Schema                            | Aceito                                                      |
| [0036](./0036-anexos-do-cartao-no-s3-pelo-bff.md)                                 | Anexos do cartão no S3, pelo BFF                                                 | Aceito                                                      |
| [0037](./0037-modelo-de-dominio-do-board.md)                                      | Modelo de domínio do board: comandos, fatos e políticas                          | Aceito                                                      |
| [0038](./0038-relacao-entre-cartoes-nas-duas-pontas-numa-transacao.md)            | Relação entre cartões gravada nas duas pontas numa transação                     | Aceito                                                      |
| [0039](./0039-modelagem-simulacao-e-publicacao-de-processos.md)                   | Modelagem, simulação e publicação de processos no `process`                      | Aceito                                                      |
| [0040](./0040-topologia-de-mensagens-da-execucao.md)                              | Topologia de mensagens da execução de processos                                  | Aceito                                                      |
| [0041](./0041-listas-laco-declarado-e-para-cada.md)                               | Listas, laço declarado e "para cada" nos processos                               | Aceito                                                      |
| [0042](./0042-espera-por-vaga-na-coluna.md)                                       | Espera por vaga na coluna do marco                                               | Aceito                                                      |
| [0043](./0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md) | Controle da execução: sinais, temporizador, pausa, incidentes e execuções filhas | Aceito                                                      |
| [0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md)                | Atividades automáticas e conectores no worker Go                                 | Aceito                                                      |
| [0045](./0045-tempo-real-do-painel-por-sse-no-bff.md)                             | Tempo real do painel por SSE no BFF, com registro de mudanças nos donos          | Aceito                                                      |
| [0046](./0046-exclusao-de-workspace-e-evento-do-access.md)                        | Exclusão de workspace e o evento do `access`                                     | Aceito                                                      |
| [0047](./0047-automacoes-configuraveis-no-quadro.md)                              | Automações configuráveis no quadro                                               | Aceito                                                      |
| [0048](./0048-servico-de-integracoes-webhooks-e-entrada-externa.md)               | Serviço de integrações: webhooks de saída e entrada externa                      | Aceito, com decisões em aberto                              |
| [0049](./0049-migracao-de-execucoes-entre-versoes.md)                             | Migração de execuções entre versões                                              | Aceito                                                      |
| [0050](./0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)                    | Ambiente de desenvolvimento inteiro no Floci                                     | Aceito                                                      |
| [0051](./0051-pilha-local-de-observabilidade.md)                                  | Pilha local de observabilidade                                                   | Aceito                                                      |
| [0052](./0052-traces-http-com-opentelemetry-nos-servicos.md)                      | Traces HTTP com OpenTelemetry nos serviços                                       | Aceito                                                      |
| [0053](./0053-arquivos-do-formulario-no-s3.md)                                    | Arquivos do formulário no S3, guardados pelo `task`                              | Aceito                                                      |
| [0054](./0054-conferencia-de-campo-por-api-externa.md)                            | Conferência de um campo do formulário por API externa                            | Aceito                                                      |
| [0055](./0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md)             | Traces nas mensagens: link e `traceparent` no envelope                           | Aceito                                                      |
| [0056](./0056-traces-no-temporal.md)                                              | Traces no Temporal                                                               | Aceito                                                      |
| [0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md)                     | Eventos, mensagens, sinais, erros e escalações                                   | Aceito                                                      |
| [0058](./0058-diretorio-do-espaco-e-candidatos-da-tarefa.md)                      | Diretório do espaço no `access` e candidatos da tarefa                           | Aceito                                                      |
| [0059](./0059-colaboracao-participantes-fluxos-de-mensagem-e-parceiros.md)        | Colaboração, participantes, fluxos de mensagem e parceiros                       | Aceito                                                      |
| [0060](./0060-eventos-de-borda.md)                                                | Eventos de borda                                                                 | Aceito                                                      |
| [0062](./0062-eventos-intermediarios-e-de-fim.md)                                 | Eventos intermediários e de fim                                                  | Aceito                                                      |
| [0063](./0063-inicio-por-evento-decisao-por-evento-e-dados-na-chamada.md)         | Início por evento, decisão por evento e dados na chamada                         | Aceito                                                      |
| [0064](./0064-importacao-de-contratos-e-operacao-guiada.md)                       | Importação de contratos e atividade guiada pela operação                         | Aceito                                                      |
| [0065](./0065-operacao-assistida-e-porta-de-inferencia.md)                        | Operação assistida e porta de inferência                                         | Aceito                                                      |
| [0066](./0066-access-no-ecs.md)                                                   | O access no ECS, atrás de uma API privada                                        | Aceito                                                      |
| [0067](./0067-agentes-operadores.md)                                              | Agentes operadores                                                               | Aceito                                                      |
