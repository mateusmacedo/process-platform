# Programa: backend de quadros e processos

Índice mestre e protocolo de continuidade. Criado em 01/12/2026.

## Objetivo

Levar as regras de quadro, modelagem, execução e tarefas, que hoje rodam no navegador (cerca de 24 mil linhas de TypeScript em `apps/backoffice/src`), para um backend em Java com Quarkus, com AWS Step Functions Standard como motor, executado no Floci. Cada capacidade passa para o backend de ponta a ponta (API, rota no BFF e tela) e, na mesma entrega, sai do painel. O alvo é a proposta `docs/proposals/proposta-backend-kanban-processos-v0.md`, ajustada pelas decisões D1 e D2 abaixo.

## Como retomar numa sessão nova

1. Leia este índice inteiro, em especial "Decisões pendentes" e a tabela de entregas.
2. Abra o plano da entrega `em andamento` (ou a primeira `não iniciada` cujas dependências estão `concluída`).
3. No plano, ache o primeiro passo `- [ ]` e leia o "Registro" no fim do arquivo: ele diz o que foi feito, em qual commit e qual validação passou.
4. Confira o estado real antes de agir: `git status`, `git branch --show-current` e `git log --oneline -5`. O que o Registro diz e o que o git mostra precisam bater.
5. Confira o Floci: `pnpm nx status infra-local` (e `pnpm nx up infra-local` se estiver fora do ar). Passos de infra pedem também `pnpm nx run infra-local:local:provision`.
6. Confira a carga da máquina (`uptime`, `free -m`) e rode de novo a validação do último passo concluído, um alvo por vez, antes de seguir.
7. Ao terminar um passo: marque `- [x]` no plano e acrescente uma linha no "Registro" com data, o que foi feito, o commit (se o mantenedor pediu commit) e a validação que passou. Atualize o estado da entrega na tabela abaixo.
8. Decisão pendente que bloqueia o passo: pare, apresente a pendência ao mantenedor com a recomendação e espere. Não decida sozinho.

O progresso fica **só nos planos**: checkbox por passo e o "Registro" de cada arquivo. Documentação permanente (`docs/`, READMEs, código) **não cita** arquivos de `plans/` (rule global de arquivos efêmeros e `docs/README.md`); toda decisão durável vira ADR em `docs/adr/` dentro do próprio passo.

## Entregas

| #   | Arquivo                                                                                        | Objetivo                                                                                       | Depende de     | Estado       |
| --- | ---------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------- | -------------- | ------------ |
| 00  | [00-fundacao.md](./00-fundacao.md)                                                             | Provar o Floci, escrever os ADRs, criar o serviço vazio, os dados e o contrato `/v1` inicial   | -              | não iniciada |
| 01  | [01-quadro-e-cartoes.md](./01-quadro-e-cartoes.md)                                             | Quadros, colunas, cartões, tipos, movimentos com WIP atômico e histórico no backend            | 00             | não iniciada |
| 02  | [02-modelagem-e-publicacao.md](./02-modelagem-e-publicacao.md)                                 | Rascunho, catálogo de nós, validação, simulação, comparação e publicação com ASL no backend    | 00             | não iniciada |
| 03  | [03-execucao-e-vinculo.md](./03-execucao-e-vinculo.md)                                         | Vínculo versionado, início transacional, outbox, Step Functions e marcos: percurso completo    | 01, 02         | não iniciada |
| 04  | [04-tarefas-humanas.md](./04-tarefas-humanas.md)                                               | Caixa de tarefas da pessoa logada, assumir, atribuir por pessoa ou papel, prazo e expiração    | 03             | não iniciada |
| 05  | [05-paralelismo-capacidade-colecoes.md](./05-paralelismo-capacidade-colecoes.md)               | Aguardando vaga com retentativa e reconciliador, iteração por coleção e laço com limite        | 03             | não iniciada |
| 06  | [06-sinais-pausa-intervencoes-subprocessos.md](./06-sinais-pausa-intervencoes-subprocessos.md) | Sinais, temporizador real, pausa em ponto seguro, intervenções, pai-filho e compensação        | 03             | não iniciada |
| 07  | [07-atividades-e-conectores.md](./07-atividades-e-conectores.md)                               | Workers Go, catálogo versionado de atividades, conectores com credencial do workspace          | 03, 06         | não iniciada |
| 08  | [08-consultas-tempo-real-operacao.md](./08-consultas-tempo-real-operacao.md)                   | Projeções, tempo real (SSE ou WebSocket), timeline, recuperação, observabilidade e permissões  | 03 (e 04 a 07) | não iniciada |
| 09  | [09-gestao-de-acesso.md](./09-gestao-de-acesso.md)                                             | Perfil, telas do provedor, administração de pessoas e grupos, convite, exclusões e desativação | -              | não iniciada |
| 10  | [10-automacoes-e-integracoes.md](./10-automacoes-e-integracoes.md)                             | Automações por quadro (gatilho, condição em CEL, ações), webhooks de saída e entrada externa   | 01, 03, 07     | não iniciada |
| 11  | [11-migracao-de-execucoes.md](./11-migracao-de-execucoes.md)                                   | Migração explícita e autorizada de execuções entre versões, com análise, mapa e lote auditado  | 03, 05, 06     | não iniciada |

**Ordem e por quê.** Fundação primeiro (00), porque sem a prova do Floci a escolha do motor (H1) não se sustenta. Depois o quadro (01) e a modelagem (02), que são independentes entre si e são as duas metades que o percurso completo (03) liga. A 03 fecha a entrega 1 da proposta (seção 9) e assume **toda** a execução que o motor do navegador faz hoje (paridade dos 18 tipos de nó, P07), porque uma execução roda inteira num motor ou no outro. A 04 completa a caixa de tarefas. A 05 e a 06 trazem as capacidades que o painel não tem (aguardando vaga, coleções, sinais, intervenções). A 07 depende da 06 porque "resultado incerto" vira intervenção. A 08 fecha as entregas 3 e 4 da proposta e audita permissões em tudo. A 11 entra depois da 06 (precisa da pausa em ponto seguro, do `run.lifecycle` e, da 05, das coleções e da espera por vaga para saber o que não migrar), e a 10 depois da 07 (reaproveita conectores, proteção de destino e credenciais do workspace). Recomendação: as duas antes da 08 (ordem 06, 11, 07, 10, 08), para a auditoria de permissões e o tempo real da 08 já cobrirem as rotas e telas delas; se o mantenedor preferir a 08 antes, cada uma já traz a própria matriz de permissões (10.18 e 11.14) e usa o tempo real da 08 quando ele existir. A 09 só mexe no `access`, no BFF, no Cognito e na administração do painel: não depende de nenhuma outra e pode ser feita a qualquer momento, intercalada entre entregas, mas nunca com outra entrega em andamento ao mesmo tempo (uma entrega por vez).

**Tamanho estimado** (passos): 00: 25 (com o 00.8b), 01: 30, 02: 24, 03: 32, 04: 17, 05: 15, 06: 18, 07: 17, 08: 22, 09: 17, 10: 24, 11: 21 (262 no total). As maiores são a 03, a 01, a 00, a 02 e a 10. Cada passo termina num estado testável e commitável.

**Nomes.** Os planos usam os nomes recomendados na P02: serviço `workflow` (projetos Nx `workflow` e `workflow-core`) e worker Go `activity-worker`. Se o mantenedor escolher outros, troque em todos os planos antes de começar a 00.

## Decisões tomadas

- **D1 (01/12/2026)**: Java com Quarkus em todo o domínio do backend, inclusive modelagem e publicação, validação do grafo, simulação, comparação de revisões, compilador para Amazon States Language, projeções e notificações. Go só nos workers de atividades automáticas e conectores. TypeScript só no painel. Motivo: objetivo enterprise e escala, e o repositório já tem Quarkus com Mutiny, hexagonal, Gradle, JaCoCo e Spotless no `access`. Consequência aceita: o editor não reaproveita validador nem compilador; a validação no painel passa a chamar o backend.
- **D2 (01/12/2026)**: o motor de processos e o modo `localStorage` do painel são retirados por etapas. Quando o backend assume uma capacidade, o painel deixa de executar aquela regra e passa a só chamar a API, na mesma entrega. Isso muda, na entrega certa (01), a regra "os dois modos precisam continuar funcionando" do `apps/backoffice/AGENTS.md` (seção "API do painel") e o que depende dela (flag `NEXT_PUBLIC_PANEL_API`, `panel-api-relay` do e2e, mock). O código removido fica no histórico do git.
- **Anteriores, que continuam valendo (01/12/2026)**: o aviso "instant navigation" do Next fica como está; dados locais podem ser destruídos e recriados (beta); o `/me` do `access` traz todos os workspaces para quem administra a plataforma; o painel fala com serviços só pelo BFF.

## Hipóteses revisáveis

- **H1**: o motor é AWS Step Functions Standard. O primeiro passo do programa (00.1 a 00.8b) prova no Floci 2.4.0 que ele **executa** o que a proposta usa. Se algo não executar, a lacuna é registrada e uma alternativa é apresentada ao mantenedor antes de seguir (contorno `WORKAROUND(floci-<versão>)` desligável, ou outro motor).
- **H2**: "proposta anterior" é o levantamento dos 10 itens de 01/12/2026, usado como "Estado atual" de cada plano.
- **H3**: os planos moram em `plans/backend/`, porque o repositório não tem convenção própria e a regra global do mantenedor manda planos para `plans/`.

## Decisões pendentes do mantenedor

Cada uma com a recomendação e a entrega que ela bloqueia. O detalhe e os trade-offs estão no plano indicado.

| ID  | Pendência                                                                                          | Recomendação                                                                                                                                      | Bloqueia              |
| --- | -------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------- |
| P01 | Fronteira de serviço: um Quarkus modular ou serviços separados                                     | Um serviço modular, com os contextos `board`, `process`, `run` e `task` como pastas                                                               | 00                    |
| P02 | Nomes do serviço e do worker                                                                       | `workflow` e `workflow-core`; `activity-worker` em Go                                                                                             | 00                    |
| P03 | Como o serviço novo conhece o ID interno da pessoa e as permissões (dono é o `access`)             | Consultar o `access` com prazo e cache curto, como o ADR 0024 permite; a projeção por eventos vira alternativa                                    | 01                    |
| P04 | Workspace na rota                                                                                  | `/v1/workspaces/{workspaceId}/...` nas coleções; recurso com ID global e workspace conferido no item                                              | 00                    |
| P05 | E2E com backend real e CI sem Floci                                                                | E2E de tela no CI com o BFF simulado no navegador e respostas validadas contra o OpenAPI; suíte de integração contra o Floci por entrega          | 01                    |
| P06 | Execuções do navegador entre a 01 e a 03 (hoje moram no documento do quadro)                       | Campos de transição opacos no quadro e no cartão, removidos na 03                                                                                 | 01                    |
| P07 | Escopo de execução da 03: paridade com os 18 tipos de nó do painel ou só o subconjunto da proposta | Paridade, com a semântica atual (etapas automáticas concluídas por pessoa) e pausa por bloqueio de decisões                                       | 03                    |
| P08 | Biblioteca CEL em Java                                                                             | Apresentar `cel-java` do Google (`dev.cel`) e a do projeto Nessie; recomendar a do Google após conferir                                           | 02                    |
| P09 | Onde a CEL é avaliada na execução                                                                  | Lambda avaliadora em Java seguida de `Choice`, sem traduzir CEL para JSONata                                                                      | 03                    |
| P10 | Validador de JSON Schema em Java                                                                   | Apresentar `networknt/json-schema-validator` e `erosb/json-sKema`; escolher após conferir                                                         | 00                    |
| P11 | Onde moram os esquemas de eventos, comandos e atividades                                           | Projeto Nx `contracts` em `packages/contracts`, com cópia gerada para o módulo Go                                                                 | 00                    |
| P12 | Handlers Lambda não HTTP em Quarkus (Streams, SQS, agenda); o gerador só tem `http`                | Decidir depois do spike 00.14                                                                                                                     | 01 (se P03 = A) ou 03 |
| P13 | Campos por tipo de cartão                                                                          | Subconjunto tipado alinhado ao ADR 0019 (texto, número, data, sim ou não, lista de opções)                                                        | 01                    |
| P14 | Permissões novas no catálogo do `access`                                                           | Acrescentar `processes:publish` e `executions:manage`                                                                                             | 02                    |
| P15 | O que é "grupo" na atribuição de tarefa                                                            | O papel do workspace faz o papel de grupo; nada de grupo novo no provedor                                                                         | 04                    |
| P16 | Autenticação do WebSocket com cookie `HttpOnly` (só vale se a P34 incluir WebSocket)               | Bilhete de uso único emitido pelo BFF e conferido por um authorizer; com SSE pelo BFF, a P16 cai                                                  | 08                    |
| P17 | Telas do provedor (domínio e tema do Cognito) com a lacuna do Floci                                | Domínio e tema no Terraform; no Floci, criação por convite ou administração, lacuna documentada                                                   | 09                    |
| P18 | OpenAPI do serviço: gerado do código ou escrito antes                                              | Gerado do código e versionado, como no `access`                                                                                                   | 00                    |
| P19 | Idempotência: implementação própria ou Powertools for AWS Lambda (Java)                            | Própria, gravada na mesma transação da mudança                                                                                                    | 01                    |
| P20 | Destino do `backoffice-mock`, da flag e do `panel-api-relay`                                       | Rotas `/boards` saem na 01, `/process-definitions` na 02; o projeto do mock sai no fim da 02                                                      | 01                    |
| P21 | Dono das máquinas de estado e segredos criados pelo serviço em tempo de execução                   | Dado de aplicação do serviço, com prefixo próprio, role e limites do Terraform; ADR novo                                                          | 02                    |
| P22 | Anexos do cartão (hoje dentro do documento, até 500 KB cada)                                       | S3 com envio e leitura pelo BFF, sem URL pré-assinada no navegador                                                                                | 01                    |
| P23 | Sonda do Floci versionada no repositório ou só na sessão                                           | Versionar como target `probe` do `infra-local`, para repetir a cada atualização do Floci                                                          | 00                    |
| P24 | Simulação: interpretador do grafo em Java ou execução da ASL com respostas controladas             | Interpretador puro no núcleo, com teste de equivalência contra a ASL no Floci                                                                     | 02                    |
| P25 | Ligação de volta não declarada no grafo                                                            | A publicação recusa e sugere o laço declarado                                                                                                     | 05                    |
| P26 | Tipo de dado lista nas etapas (o ADR 0019 só tem número, sim ou não e texto)                       | Lista de valores de tipo simples, com tamanho máximo, por ADR novo                                                                                | 05                    |
| P27 | Semântica nova de temporizador, espera por evento, subprocesso e atividade em versões antigas      | Vale só para versões publicadas depois; as anteriores mantêm a da época                                                                           | 06                    |
| P28 | Limite de concorrência agregado por destino de conector                                            | Fila por destino com `maximumConcurrency` vezes a concorrência local                                                                              | 07                    |
| P29 | Primeiros conectores                                                                               | HTTP (com proteção de destino) e e-mail pelo SES                                                                                                  | 07                    |
| P30 | Identidade das integrações e permissão das conexões                                                | Conexões com `workspace:manage`; sistemas externos com credencial de cliente do provedor, por ADR                                                 | 07                    |
| P31 | Formato das métricas                                                                               | EMF dentro dos logs JSON, sem painéis em Terraform até o gatilho do ADR 0011                                                                      | 08                    |
| P32 | Excluir espaço que tem dados no `workflow`                                                         | Exclusão lógica com evento `workspace.deleted.v1`; o `workflow` arquiva ao consumir                                                               | 09                    |
| P33 | Mecanismo do convite                                                                               | Convite por e-mail do provedor e membro pendente ligado no primeiro login                                                                         | 09                    |
| P34 | Transporte de tempo real: WebSocket, SSE ou os dois                                                | SSE servido pelo BFF na mesma origem, com o cookie e sem bilhete, lendo o feed de mudanças do `workflow`; WebSocket só se precisar de ida e volta | 08 (prova na 00.8b)   |
| P35 | Escopo da automação: quadro ou workspace                                                           | Por quadro na primeira versão, com `boards:update`; o modelo guarda o escopo para o workspace depois                                              | 10                    |
| P36 | Linguagem da condição das automações                                                               | CEL do ADR 0019, com a biblioteca da P08, avaliada no consumidor em Java                                                                          | 10                    |
| P37 | Limite da cadeia de automações e proteção contra laço                                              | Profundidade máxima 5 no envelope do evento; automação não reage ao próprio efeito                                                                | 10                    |
| P38 | Autenticação da entrada de sistemas externos                                                       | Credencial de cliente do provedor (alinhada à P30); chave com HMAC só para quem não fala OAuth, por ADR                                           | 10                    |
| P39 | Destino das seis regras fixas do quadro e migração das ligadas                                     | Reações viram modelos de automação; barreiras ficam como política do movimento; sem migrador (dados locais recriados)                             | 10                    |
| P40 | Entrega e assinatura dos webhooks de saída                                                         | Conector HTTP do `activity-worker` com fila própria; HMAC-SHA256 sobre identificador, instante e corpo, sem dependência nova                      | 10                    |
| P41 | Agendas das automações                                                                             | Uma agenda do EventBridge Scheduler por automação, criada pelo `workflow` sob a P21                                                               | 10                    |
| P42 | Escopo da primeira versão da migração                                                              | Fora: execuções com ramo paralelo, coleção ou execução filha em curso (não migráveis, com motivo)                                                 | 11                    |
| P43 | Tarefas humanas abertas na migração                                                                | Reemitir na execução nova com responsável e prazo originais; a antiga fecha como superada                                                         | 11                    |
| P44 | Permissão da migração                                                                              | `executions:migrate` nova no catálogo do `access`, separada de `executions:manage`                                                                | 11                    |
| P45 | Pontos de retomada permitidos na migração                                                          | Só nós de espera (tarefa, aprovação, sinal, temporizador, espera por vaga)                                                                        | 11                    |
| P46 | Identidade da execução migrada                                                                     | `runId` novo ligado à antiga, com a reserva do cartão passada na mesma transação                                                                  | 11                    |
| P47 | Dados incompatíveis com o esquema da versão de destino                                             | Recusar na análise, sem transformação, na primeira versão                                                                                         | 11                    |

## Regras que valem para todo o programa

- Uma entrega por vez, de ponta a ponta, com a tela: API, rota no BFF e página na mesma entrega (`.agents/rules/frontend-delivery.md`).
- API por comandos: toda escrita é um comando sobre um recurso (ex.: `POST /v1/cards/{id}/moves`), com `Idempotency-Key`, e edição de atributo com `If-Match`; o painel deixa de gravar o documento inteiro (entrega 01).
- O painel fala com serviços só pelo BFF, e nenhuma tela abre sem sessão (`.agents/rules/login-required.md`, ADR 0023).
- Um dono por recurso (Terraform ou Serverless) e contrato só pelo SSM canônico `/playground/<stage>/<região>/<domínio>/<recurso>/<atributo>` (`AGENTS.md` da raiz, ADR 0004 e ADR 0009).
- Decisão de arquitetura vira ADR em `docs/adr/` junto da mudança (`.agents/rules/process-enforcement.md`).
- Dependência nova é apresentada antes de adotar, com evidência conferida (`.agents/rules/process-enforcement.md`), e entra com os locks e o `gradle/verification-metadata.xml` (`apps/services/.agents/rules/services-java.md`).
- Pacotes por contexto e camada hexagonal, um caso de uso por classe com `execute`, Mutiny onde há I/O (`services-java.md`, ADR 0022).
- Cobertura acima de 90% em linhas e ramos (`.agents/rules/testing-conventions.md`).
- Validação um alvo por vez, via `~/.claude/bin/heavy-run '<comando>'`; nada em paralelo (`process-enforcement.md`, regra global de recursos).
- Build nativo do Quarkus um por vez, com `./gradlew --stop` depois (`services-java.md`).
- O Floci é o único ambiente AWS; nenhuma configuração aponta para conta real (`AGENTS.md` da raiz, ADR 0002).
- O que é roadmap não é escrito como se existisse (`AGENTS.md` da raiz).
- Commit e push só com pedido do mantenedor; mensagens em Conventional Commits em inglês, `scope` = projeto Nx (`AGENTS.md` da raiz).

## Fontes

- Proposta: `docs/proposals/proposta-backend-kanban-processos-v0.md`.
- ADRs: `docs/adr/0004`, `0008`, `0009`, `0018`, `0019`, `0020`, `0021`, `0022`, `0023`, `0024`.
- Instruções: `AGENTS.md`, `apps/services/AGENTS.md`, `apps/backoffice/AGENTS.md`, `infra/terraform/AGENTS.md`.
- Rules: `.agents/rules/{frontend-delivery,login-required,process-enforcement,testing-conventions,instruction-scope,security,performance,error-handling}.md`, `apps/services/.agents/rules/{services-java,services-go,services-bff,services-errors}.md`.
- Guias: `docs/guides/servico-serverless.md`, `docs/guides/ordem-de-implantacao.md`, `docs/guides/backoffice-api.md`, `docs/architecture/overview.md`.
- Referência viva de serviço Java: `apps/services/access/README.md`.

## Registro

- 01/12/2026: planos criados.
- 01/12/2026: regra entre serviços revista pelo mantenedor (ADR 0024: consulta sim, operação só por mensagem); P03 passa a recomendar consultar o `access`.
- 01/12/2026: incluídos, a pedido do mantenedor, SSE como alternativa na 08 (P34), as entregas 10 (automações e integrações) e 11 (migração de execuções), e o princípio de API por comandos.
