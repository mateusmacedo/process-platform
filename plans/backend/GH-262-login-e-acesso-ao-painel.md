# GH-262 a GH-266: login e acesso ao painel

Tema da milestone [`Login e acesso ao painel`](https://github.com/mateusmacedo/process-platform/milestone/34), com cinco issues: [#262](https://github.com/mateusmacedo/process-platform/issues/262), [#263](https://github.com/mateusmacedo/process-platform/issues/263), [#264](https://github.com/mateusmacedo/process-platform/issues/264), [#265](https://github.com/mateusmacedo/process-platform/issues/265) e [#266](https://github.com/mateusmacedo/process-platform/issues/266). Um plano só para as cinco, porque dividem o mesmo código. Escolhas: [relatório de decisões](./GH-262-relatorio-de-decisoes.md).

## Objetivo

A pessoa entra, recupera a senha e troca a senha temporária pela tela do próprio painel, em português e no padrão visual dele. O ambiente local sobe sempre, com a conta de administração pronta.

## Escopo confirmado pelo mantenedor (28/12/2026)

- Entrar com o nome da conta ou o e-mail, "esqueci a senha" com código por e-mail e troca da senha temporária.
- A conta `admin` nasce a cada subida do painel local, sem comando manual, e a senha mínima é 8.
- O login pela página do provedor fica disponível por configuração até o novo estar provado.
- Fora: criar conta pela tela, segundo fator, entrada por outro provedor, recuperação por SMS e "continuar conectado".

## O que a sonda no Floci 2.7.0 mostrou (28/12/2026)

Client e pessoas descartáveis, apagados no fim.

| Pergunta                                          | Resposta medida                                                                                                                                                                             |
| ------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| O login por senha gera tokens que servem ao BFF?  | Sim. O refresh token renova no `/oauth2/token` e é revogado no `/oauth2/revoke`, os endereços que o BFF já usa                                                                              |
| O `access` aceita o access token?                 | Os claims que ele confere (`iss`, `client_id`, `token_use`) são os mesmos. O `scope` muda para `aws.cognito.signin.user.admin`, e só a rota de máquina o lê. Falta a prova de ponta a ponta |
| O fluxo administrativo exige o segredo do client? | Sim. Sem `SECRET_HASH`, o Floci recusa. No client sem o fluxo ligado, também                                                                                                                |
| Usuário inexistente e senha errada                | Mesma resposta no login. No pedido e na confirmação do código, o Floci responde `UserNotFoundException`, e a AWS não                                                                        |
| Conta desativada                                  | `User is disabled.`, com a senha certa ou errada                                                                                                                                            |
| Dez senhas erradas seguidas                       | O Floci não bloqueia                                                                                                                                                                        |
| Dez pedidos de código seguidos                    | `LimitExceededException`                                                                                                                                                                    |
| Senha temporária                                  | Desafio `NEW_PASSWORD_REQUIRED`. Senha fora da regra não gasta a sessão do desafio; sessão usada ou falsa é recusada                                                                        |
| Senha fora da regra ao confirmar o código         | O Floci **gasta o código**: o certo é recusado em seguida                                                                                                                                   |
| Texto do e-mail em português                      | O Floci respeita o assunto e o corpo do pool                                                                                                                                                |
| A recuperação encerra as sessões abertas?         | Não. O refresh token antigo continua valendo até o encerramento global                                                                                                                      |

## Desenho

```text
/entrar (painel) -> POST /auth/... (BFF) -> porta de senha -> adaptador do provedor -> Cognito
```

- **Porta nova no núcleo do BFF**, ao lado da que já existe: entrar com senha, trocar a senha temporária, pedir o código e definir a senha nova. O núcleo não conhece o Cognito.
- **Adaptador** com o módulo do Cognito do SDK da AWS para Go, o mesmo SDK que o BFF já usa para o segredo.
- **Fluxo administrativo** (`ADMIN_USER_PASSWORD_AUTH`), com permissão IAM só na role do BFF e só no ARN do pool.
- **Cookies**: os mesmos `HttpOnly` de hoje para a sessão, e um de curta duração para o passo da senha temporária.
- **Regra da senha** num lugar só: o módulo `cognito` a publica no SSM, o BFF a lê, confere antes de chamar o provedor e a entrega à tela.
- **Depois de recuperar a senha**, o BFF encerra as sessões abertas da pessoa.
- **Renovar e sair** seguem pelo adaptador OAuth enquanto os dois caminhos existem. Na parte 6 passam para a API do provedor (decisões 43 e 44).

### Retirada do login antigo (parte 6)

| Onde      | Sai                                                                                                                              | Fica ou entra                                                           |
| --------- | -------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------- |
| BFF       | `/auth/login`, `/auth/callback`, o cookie da tentativa, `SIGN_IN_MODE`, `OIDC_SCOPES`, `OIDC_LOGOUT_URL` e `OIDC_REVOCATION_URL` | Renovar e revogar no adaptador do Cognito; o OIDC só confere o ID token |
| Contrato  | `mode` em `GET /auth/sign-in`; o endereço em `POST /auth/logout`, que passa a `204`                                              | `passwordRule`                                                          |
| Painel    | O link para o provedor, o aviso de senha no provedor e os motivos em `?erro=`                                                    | Sair leva a `/entrar`                                                   |
| Terraform | Fluxos, escopos e endereços OAuth do client do painel; o tema da página                                                          | O domínio, para os clients de máquina                                   |
| Roteiros  | `cognito-code-login.sh`                                                                                                          | `cognito-password-login.sh`, com a mesma saída                          |

**Observabilidade**: somem os sinais da ida e da volta do provedor. Entram, no BFF, uma linha para a renovação recusada e uma para a que falhou, a medida que os vizinhos já usam e o trace das duas chamadas novas.

## Observabilidade

| Camada | O que a base já registra                                                                | O que este trabalho escreve                                                                                                        |
| ------ | --------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------- |
| BFF    | `request_completed`, a medida `RequestRefusals` por `code` e o trace                    | Um evento por desfecho (entrou, recusado, falhou) para entrar, trocar a temporária, pedir o código e definir a senha, com o motivo |
| SDK    | nada                                                                                    | O span da chamada ao provedor, sem usuário nem senha                                                                               |
| Painel | Erros de tela pelo `client-events`                                                      | Nada novo                                                                                                                          |
| Guia   | [observabilidade de recurso novo](../../docs/guides/observabilidade-de-recurso-novo.md) | Onde ver cada sinal na pilha local                                                                                                 |

Usuário digitado, senha e código nunca vão para log, medida, trace nem endereço, com teste que passa valores falsos por cada rota.

## Passos

### Parte 1: ambiente local (#262), PR próprio

- [x] 1.1 Levar o conserto do checkout principal para a branch `fix/GH-262-local-panel-and-admin`.
- [x] 1.2 Provar no Floci cada critério de aceite da issue.
- [x] 1.3 Conferir a base e abrir o PR em rascunho; esteira verde e merge.
- [x] 1.4 Limpar o checkout principal e avisar a sessão `jarvis`.

### Parte 2: entrar pela tela (#263)

- [x] 2.1 Sonda do login por senha no Floci.
- [x] 2.2 ADR 0021 e rules `services-bff` e `login-required`.
- [x] 2.3 Terraform: fluxo no app client, permissão do BFF e regra da senha no SSM.
- [x] 2.4 BFF: porta, adaptador, rota, configuração, OpenAPI, sinais e testes.
- [x] 2.5 Painel: tela `/entrar` com os estados, os temas e o acesso por teclado e leitor de tela.
- [x] 2.6 E2E: entrada, erros e o caminho antigo por configuração.
- [x] 2.7 `access`: nome e e-mail da pessoa pela administração do provedor, porque o token do login por senha não abre o `userInfo`.

### Parte 3: recuperar a senha (#264)

- [x] 3.1 E-mail do código em português no módulo `cognito`.
- [x] 3.2 BFF: pedir o código, definir a senha nova e encerrar as sessões abertas.
- [x] 3.3 Painel: pedir, reenviar, definir a senha e o link do Perfil.
- [x] 3.4 E2E e guia com o endereço do e-mail no Floci.

### Parte 4: primeiro acesso (#265)

- [x] 4.1 BFF: desafio da senha temporária em cookie de curta duração.
- [x] 4.2 Painel: tela de definir a senha.
- [x] 4.3 E2E e a retirada do comando manual do guia.

### Parte 5: entrega das partes 2 a 4, um PR só

- [x] 5.1 Conferir a base e abrir o PR em rascunho; esteira verde e merge.

### Parte 6: aposentar o login antigo (#266), PR próprio

- [x] 6.1 Conferência no Floci pela tela: entrar, recuperar, primeiro acesso, renovar e sair, com os sinais vistos na pilha de observabilidade.
- [x] 6.2 Roteiros de conferência dos serviços pelo caminho novo.
- [x] 6.3 Retirar o caminho antigo do BFF, do painel e do Terraform.
- [x] 6.4 Documentação no estado final, PR, esteira verde e merge.
- [x] 6.5 Fechar as issues e a milestone, com a prova de cada critério.

## Fronteira com a milestone `Painel em modo produção`

A sessão `jarvis` trabalha nela ao mesmo tempo. Combinado em 28/12/2026:

- A #262 entra na `main` antes da #256, que parte do health check e do smoke dela.
- Aqui: o módulo `cognito`, o código Go do BFF e a tela `/entrar`. Lá: a leitura do `appConfig`, o balanceador e o security group do BFF.
- Uma validação pesada por vez, pela trava comum, e aviso antes de subir ou parar o Floci.

## Limites conhecidos

O que o ambiente local não prova, e fica para quando houver uma conta AWS:

- a permissão da role do BFF para as chamadas de administração do provedor;
- o escopo do token do login por senha e a trava que impede a pessoa de trocar o próprio e-mail (decisões 19 e 36);
- a recusa da renovação com o segredo errado: o Floci não confere o segredo nessa chamada, e confere na de revogar;
- o tempo de resposta e a recusa por excesso de pedidos de código, que podem ser diferentes para conta que existe e que não existe.

O que é assim por desenho:

- ninguém troca o próprio e-mail pelo provedor (decisão 36);
- a mensagem de conta desativada diz que a conta existe;
- o token de acesso já emitido vale até vencer, mesmo depois de as sessões serem encerradas.

## Como voltar atrás

- Partes 2 a 5: a configuração religa o login pela página do provedor, sem mudar código.
- Parte 6: reverter o PR dela traz de volta o caminho antigo.

## Registro

- 28/12/2026: plano criado. Não existia plano desta milestone, só os textos das issues.
- 28/12/2026: 1.1 concluído. A regravação automática do `.serena/project.yml` ficou fora.
- 28/12/2026: 2.1 concluído, antes da parte 1 terminar, porque o Floci estava de pé. O resultado está na tabela acima.
- 28/12/2026: 1.2 concluído, no Floci. Com o IP do BFF no grupo de alvos do painel, 100 pedidos em 100 voltaram 200, e o balanceador marcou o intruso como não saudável. O smoke reprovou um endereço que alterna 200 e 404 e aprovou o painel. O apply não mudou nada com a conta no lugar e a refez depois de apagada, desativada e tirada do grupo. A conta entrou pelo painel com `platformAdmin`. Senha de 7 caracteres recusada e de 8 aceita, no pool e no teste do módulo (12 casos).
- 28/12/2026: as issues #262 a #265 estão em andamento no Project; a #266 começa na parte 6.
- 28/12/2026: 1.3 concluído. O PR #267 entrou na `main` com os 13 checks verdes e o Sonar em A, e a #262 fechou.
- 28/12/2026: 2.2, 2.3 e 3.1 concluídos. ADR 0021, ADR 0052, rules e guias no estado novo; `terraform test` do módulo com 14 testes e os dois ambientes válidos.
- 28/12/2026: 2.4, 3.2 e 4.1 concluídos no BFF, com 98,2% de cobertura, inclusive o teste que manda conta, senha e código falsos e procura por eles no log, na medida e no trace.
- 28/12/2026: passo 2.7 acrescentado. A sonda mostrou que o token do login por senha não tem o escopo que o `userInfo` pede, e o `access` dependia dele para o nome da pessoa (decisão 19).
- 28/12/2026: 2.5, 3.3 e 4.2 concluídos no painel, com 98,2% das linhas e 94,7% dos ramos cobertos. O contrato do BFF passou a contar no cache do teste do painel (decisão 34).
- 28/12/2026: 2.6, 3.4 e 4.3 escritos. Os testes de ponta a ponta rodam na esteira do PR, e a prova deles é a do passo 5.1.
- 28/12/2026: achado de segurança na revisão do 2.7. O token do login por senha deixava a pessoa trocar o próprio e-mail e receber o convite de outra. Fechado no `access`, com teste, e no provedor, ainda sem prova na AWS (decisão 36).
- 28/12/2026: 2.7 concluído, com 339 testes no núcleo do `access` e 375 na aplicação. A identidade apagada no provedor volta a encerrar a sessão (decisão 41).
- 28/12/2026: primeira esteira do PR #269: os testes de ponta a ponta passaram de primeira, e só a análise do Sonar reprovou, com 17 achados de estilo, corrigidos numa rodada (decisão 42).
- 28/12/2026: 5.1 concluído. O PR #269 entrou na `main` com os 13 checks verdes, o Sonar em A, nenhum achado aberto e 97,8% de cobertura no código novo. As issues #263 a #265 fecharam.
- 28/12/2026: parte 6 iniciada, na branch `refactor/GH-266-retire-provider-sign-in`, com as decisões 43 a 47.
- 28/12/2026: 6.1 concluído, com a `main` em `7f02d824a` no Floci. Os 18 pontos do roteiro passaram pela tela: barreira do login, entrar por nome e por e-mail, primeiro acesso por convite, renovar, recuperar a senha com queda do outro aparelho, sair com o cookie guardado recusado e pessoa apagada. No Loki, uma linha por desfecho; no Tempo, uma chamada ao provedor por pedido; no Prometheus, os pedidos por rota. Nenhuma senha, código ou nome nos registros.
- 28/12/2026: 6.3 concluído na branch (decisões 48 a 50). Checagens locais verdes: formatação, lint, tipos, testes do BFF, compilação do `access` e os ambientes do Terraform.
- 28/12/2026: a primeira esteira da retirada, depois do rebase sobre o PR #268, achou um defeito de verdade: o que se digitava antes de a página ficar ativa não chegava ao envio. Corrigido e coberto por teste (decisão 53).
- 28/12/2026: 6.4 concluído. O PR #270 entrou na `main` às 15:19, com os 13 checks verdes, o Sonar em A, nenhum achado aberto e 100% de cobertura no código novo.
- 28/12/2026: 1.4 concluído. O checkout principal está na `main`, só com a alteração alheia do `.serena/project.yml`; as worktrees das #262 e #263 foram para a lixeira, e a sessão `jarvis` acompanhou cada passo.
- 28/12/2026: conferência final com o código do PR #270 no Floci. O client do painel só tem `ALLOW_ADMIN_USER_PASSWORD_AUTH` e `ALLOW_REFRESH_TOKEN_AUTH`, sem fluxo OAuth e sem endereço de volta; `/auth/login` e `/auth/callback` respondem 404. A primeira volta falhou em quatro pontos, com o painel antigo ainda no ar (decisão 54); na segunda, os 18 passaram. No Loki, uma linha por desfecho, inclusive a renovação recusada; no Tempo, as chamadas de entrar, trocar, recuperar, renovar e revogar; no Prometheus, os pedidos por rota.
- 28/12/2026: 6.2 concluído. Os 12 roteiros dos sete serviços e do worker passaram no código final, um por vez, com 554 pontos: `backoffice-bff`, `process`, `integration`, `access` (dois), `board`, `task` e `run` (base, jornada, migração e os dois do worker). Dois roteiros foram corrigidos (decisão 55). Numa primeira volta, o do BFF teve uma chamada ao `task` que estourou o limite de 10 s, e passou na repetição (decisão 57). O `prove-start.sh` do worker, que também entra com senha, passou com 28 testes (decisão 58). O `cognito-smoke.sh` e o smoke do ambiente do painel também passaram, e o `integration-consumer` voltou a ficar sem endereço local liberado.
- 28/12/2026: 6.5: a #266 fecha com o PR de fechamento, com a prova de cada critério na issue, e a milestone 34 fecha em seguida.
