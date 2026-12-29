# GH-254. Painel em modo produção

Estado: em andamento | Issues: [#254](https://github.com/mateusmacedo/process-platform/issues/254) a [#261](https://github.com/mateusmacedo/process-platform/issues/261) (transversal, milestone `Painel em modo produção`) | Relatório: [GH-254-relatorio-de-decisoes.md](./GH-254-relatorio-de-decisoes.md)

## Objetivo

O painel compilado roda no Floci a partir de uma imagem, sem o repositório montado, e troca de versão sem queda. Se a prova do CloudFront passar, os arquivos estáticos vão para o S3 e o CloudFront entra na frente.

O escopo é o que o mantenedor confirmou em 28/12/2026 e está escrito em cada issue. Fora: WAF (o do Floci não filtra tráfego), domínio próprio, AWS real, CSP completa e traces no servidor do painel. Não há tela nova: o tema é de infraestrutura, e as telas de hoje são a prova.

## Estado atual (com evidência)

Conferido na `main` em `6e9a2d3f0`, em 28/12/2026:

- **Pacote standalone**: o `next.config.js` já usa `output: 'standalone'`, e nenhuma imagem o leva. O e2e do CI sobe `backoffice:start` (`next start`).
- **Configuração**: `src/core/config/app-config.ts` lê quatro variáveis `NEXT_PUBLIC_*`, gravadas no JavaScript no build. São lidas por sete arquivos: `layout.tsx`, `client-events-listener.tsx`, `icons/brand.ts`, `inbound-tab.tsx`, `app-sidebar.tsx`, `app-footer.tsx` e `sign-in-card.tsx`.
- **Roteamento do BFF**: o `rewrites` do Next lê `BFF_URL`, que no pacote de produção fica gravada no build. O próprio arquivo diz que, fora do desenvolvimento, quem roteia é a borda.
- **Ambiente local**: o env `backoffice` do Terraform sobe o BFF pelo módulo `service-ecs`, sem balanceador, e o painel pelo `dev-server-ecs`, em `next dev`, com o repositório do host montado ([ADR 0050](../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)).
- **Saúde**: o painel e o BFF escutam na 8080. O módulo `service-ecs` aceita só de 200 a 299 no path de saúde, sem variável para mudar.
- **Rede**: o security group do BFF aceita só o dos serviços de container (env `platform`), e não o do balanceador.
- **Tag da imagem**: o `tools/container/image-tag.sh` calcula a tag por `apps/backend`, `packages` e o Gradle. Mudança no painel sem commit não muda a tag.
- **Tempo real**: o BFF manda um sinal de vida a cada 15 s (`realtime_stream.go`), abaixo do limite de 60 s sem tráfego do ALB.
- **CloudFront**: nunca usado no repositório ([ADR 0002](../../docs/adr/0002-floci-ambiente-aws-local.md)).

## Pacotes

Um PR por pacote, com um `Closes` por issue.

| Pacote | Issues           | Entra quando                                                                            | Pontos |
| ------ | ---------------- | --------------------------------------------------------------------------------------- | ------ |
| 1      | #254, #255, #258 | Já                                                                                      | 11     |
| 2      | #256, #257       | A [#262](https://github.com/mateusmacedo/process-platform/issues/262) estiver na `main` | 13     |
| Prova  | #259             | Na conferência da etapa 1, com o pacote 2 na `main`                                     | 3      |
| 3      | #260, #261       | O mantenedor decidir seguir, com o resultado da #259                                    | 11     |

## Passos

### Pacote 1: o painel sozinho

- [x] 1.1 Prova da #255: um build que mostre se "lido na partida" e "telas pré-montadas" cabem juntos. Se não couberem, a escolha volta ao mantenedor, porque muda o escopo.
- [x] 1.2 #255: os quatro valores lidos na partida, com a validação de hoje, falha na partida quando o ambiente é inválido, `.env.example`, `AGENTS.md` e guia.
- [x] 1.3 #254: `Dockerfile`, `GET /health` fora da barreira de login, UID numérico, encerramento no `SIGTERM`, alvos `docker:build` e `docker:push-floci`, repositório `backoffice` no ECR.
- [x] 1.4 #254: a tag da imagem passa a considerar os arquivos do painel.
- [x] 1.5 #254: o e2e do CI sobe o servidor standalone.
- [x] 1.6 #258: `onRequestError` em JSON, com `level`, `message`, `requestId` e a rota como modelo; teste com token falso.
- [x] 1.7 #258: os cinco cabeçalhos nas telas e nos arquivos estáticos, com teste; `Strict-Transport-Security` nunca enviado para o `localhost`.
- [x] 1.8 #258: alerta no Grafana local para erro do servidor do painel.
- [x] 1.9 Tamanho da imagem e tempo de partida medidos e escritos no guia de imagens.
- [x] 1.10 PR, checks verdes, Sonar em A e merge.

### Pacote 2: no Floci

- [x] 2.1 #256: o painel compilado pelo módulo `service-ecs`; o BFF com target group próprio; `/auth/*`, `/access/*` e `/panel-api/*` direto ao BFF no balanceador.
- [x] 2.2 #256: cada teste de saúde só passa com o próprio serviço, mesmo com IP reaproveitado.
- [x] 2.3 #256: `docker:run backoffice` sobe produção, `dev backoffice` sobe desenvolvimento, um por vez no mesmo endereço, sem apagar dado.
- [x] 2.4 #256: smoke do modo de produção, ADR 0050, rule `floci-only` e guias.
- [x] 2.5 #257: duas cópias, drenagem, `deploymentId` igual à tag da imagem e a versão que atendeu no log.
- [x] 2.6 #257: volta à versão anterior por um comando, sem novo build; efeito do cache do Next por cópia escrito.
- [x] 2.7 PR, checks verdes, Sonar em A e merge.

### Conferência da etapa 1 e prova do CloudFront

- [x] 3.1 Pelo painel compilado, no navegador: entrar, sair, quadro, editor, execução, tarefa, anexo e gestão de acesso; tempo real por mais de 60 s; quem chega sem sessão vai para `/entrar` no endereço público.
- [x] 3.2 Troca de versão com navegação contínua e volta à anterior, com os tempos.
- [x] 3.3 Log no Loki, alerta disparado por erro provocado e tempo de carga dos dois modos.
- [x] 3.4 #259: cada item com resultado e comando. Recomendação de seguir ou parar, para decisão do mantenedor. O ADR 0002 muda com o resultado.

### Pacote 3: a borda

O mantenedor decidiu seguir em 28/12/2026. O código foi provado no Floci antes do PR; a conferência que vale é a do item 4.4, a partir da `main`.

- [x] 4.1 #260: bucket privado no env `data`, envio antes da troca, cache por tipo de arquivo e remoção das versões antigas pelo prazo.
- [x] 4.2 #261: env Terraform da borda (L5), origens, endereços do Cognito, recusa do acesso direto pelo balanceador e limpeza do cache na publicação.
- [x] 4.3 ADRs 0002, 0009 e 0011, visão de arquitetura e ordem de implantação.
- [ ] 4.4 PR, checks verdes, Sonar em A, merge e conferência no Floci.

## Observabilidade

| Issue | A base registra sozinha                                              | O recurso escreve                                         | Prova                                                    |
| ----- | -------------------------------------------------------------------- | --------------------------------------------------------- | -------------------------------------------------------- |
| #254  | stdout da tarefa no CloudWatch e no Loki                             | Linha de partida com versão e ambiente                    | Teste e consulta no Loki                                 |
| #255  | Nada                                                                 | Motivo da recusa quando a configuração é inválida         | Partida com valor errado                                 |
| #256  | Log e trace do BFF, access log do balanceador                        | Nada além do log do painel                                | Loki e Tempo na conferência                              |
| #257  | Eventos do serviço do ECS                                            | Versão que atendeu, em cada linha do painel               | Loki durante a troca                                     |
| #258  | Nada: hoje o erro do servidor do Next sai fora do formato do projeto | Erro em JSON, uma vez, com `requestId`; alerta no Grafana | Erro provocado, teste com token falso e alerta disparado |
| #259  | -                                                                    | -                                                         | -                                                        |
| #260  | Log do comando de publicação                                         | Quantidade enviada, mantida e removida por publicação     | Publicação repetida mostra zero mudanças                 |
| #261  | Access log do balanceador, com a recusa do acesso direto             | Resultado da limpeza do cache                             | Pedido direto recusado e visível no log                  |

## Trabalho em paralelo

A milestone `Login e acesso ao painel` (#262 a #266) está em outra sessão. Combinado em 28/12/2026:

- O conserto da #262 entra na `main` antes do pacote 2.
- `sign-in-card.tsx`: este tema troca só a leitura da configuração; a #263 reescreve a tela. Quem entrar depois refaz a base.
- Balanceador e security group do BFF são deste tema. Módulo `cognito` e código Go do BFF são do outro; na #261 mudam só os endereços de retorno.
- Uma validação pesada por vez, pela trava comum, e aviso antes de subir ou parar o Floci.

## Validação

- Antes do push: a tabela da rule `local-ci-first`. Testes, build, e2e e Sonar no GitHub, desde o rascunho.
- No Floci: uma conferência por etapa, com o código na `main`. A imagem do pacote 1 é construída e medida na máquina antes do PR, porque o CI não a constrói.

## Riscos e como voltar atrás

- **`Strict-Transport-Security` em `localhost`**: vale para o host em todas as portas, e o login do Floci passa por `http://localhost:4566`. Conferir no Chromium, no Firefox e no WebKit antes de fixar.
- **Origem do CloudFront em rede privada**: a documentação do Floci a recusa sem liberação explícita, o que muda o compose. Ela também não diz se o balanceador filtra por cabeçalho, de que a #261 depende. Os dois itens entram na prova da #259.
- **Memória**: duas cópias do painel, mais a observabilidade, na mesma máquina. Medir antes de deixar como padrão.
- **Voltar atrás**: pacotes 1 e 2 por um PR de reversão cada; no ambiente, `pnpm nx dev backoffice` devolve o painel de hoje. Na #261, o `destroy` da borda devolve o endereço anterior. Nenhum passo apaga dado.

## Registro

| Data             | O que foi feito                                                                                        | Commit      | Validação                                                  |
| ---------------- | ------------------------------------------------------------------------------------------------------ | ----------- | ---------------------------------------------------------- |
| 28/12/2026 10:30 | Plano e relatório criados; divisão de arquivos combinada com a sessão da milestone 34; worktree GH-254 | -           | -                                                          |
| 28/12/2026 21:19 | Etapa 1 na `main` e provada no Floci; o mantenedor decidiu seguir com a #260 e a #261                  | `f491d265d` | Relatório, entradas da conferência                         |
| 28/12/2026 22:30 | Pacote 3 escrito e provado no Floci com o código da branch                                             | -           | `format:check`, lint, tipos, `validate` e `terraform test` |
