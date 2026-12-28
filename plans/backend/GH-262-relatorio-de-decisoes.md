# GH-262: relatório de decisões

Relatório da milestone `Login e acesso ao painel` (issues #262 a #266), no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-262-login-e-acesso-ao-painel.md](./GH-262-login-e-acesso-ao-painel.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                       | Escolha                                                                                                                                                          |
| ---------------- | ----------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 28/12/2026 09:05 | Ambiente local                | O "not found" do `pnpm nx dev backoffice` não pode se repetir; a conta `admin` nasce a cada subida, sem comando manual; senha mínima de 8, e não 12              |
| 28/12/2026 09:28 | Tela de login                 | Tela própria do painel, com o fluxo completo; milestone e issues antes do código                                                                                 |
| 28/12/2026       | Escopo                        | O da descrição da milestone 34, com o que fica fora                                                                                                              |
| 28/12/2026 09:48 | Critério das escolhas (meta)  | Seguir até o fim pelo caminho de mais maturidade, robustez, desempenho, qualidade e segurança, acima de velocidade e simplicidade, com registro                  |
| 28/12/2026 10:22 | Até onde seguir sem perguntar | Até a `main`: commit, push, PR e merge com os checks verdes e o Sonar em A                                                                                       |
| 28/12/2026 13:11 | Sair da worktree              | Sim, até o fim da entrega: atualizar o checkout principal, preservando o `.serena/project.yml`, implantar no Floci e remover as worktrees GH-262 e GH-263 no fim |

As horas de 09:05 e 09:28 vêm da nota de continuidade da sessão `jarvis`.

## Escolhidas pelo critério da meta

### 1. Um plano só para as cinco issues

- **Opções**: um plano por issue, como no tema Observabilidade; um plano para a milestone.
- **Escolhida**: um plano para a milestone, com o nome da primeira issue.
- **Por quê**: as issues 263 a 265 mudam a mesma porta, o mesmo adaptador e a mesma tela. Planos separados repetiriam o desenho e poderiam divergir.

### 2. Três PRs: a #262, depois as #263 a #265 juntas, depois a #266

- **Opções**: um PR por issue; tudo num PR só; três PRs.
- **Escolhida**: três PRs.
- **Por quê**: a #262 está pronta e a rule `local-ci-first` manda enviar o que está pronto. As três do meio são uma frente só. A #266 retira o caminho antigo e depende da prova com o código já na `main`.

### 3. A mudança do `.serena/project.yml` fica fora

- **Opções**: levar junto com a #262; descartar; deixar no checkout principal.
- **Escolhida**: deixar no checkout principal, sem commit.
- **Por quê**: o diff é só recuo de lista e comentário, com cara de regravação automática da ferramenta. Não é da issue, e descartar mudança que não é minha não me cabe.

### 4. Fluxo administrativo de senha, e não o público

- **Opções**: `USER_PASSWORD_AUTH`, protegido só pelo segredo do client; `ADMIN_USER_PASSWORD_AUTH`, protegido pelo segredo e por permissão IAM; SRP no BFF.
- **Escolhida**: `ADMIN_USER_PASSWORD_AUTH`.
- **Por quê**: a issue pede o fluxo "só para o BFF", e só a permissão IAM garante isso: quem tiver o segredo do client, mas não a role do BFF, não consegue testar senhas. A documentação da AWS trata esse fluxo como o do servidor. O SRP evita mandar a senha ao provedor, mas a tela já a entrega ao BFF, e o ganho não existe aqui. Custo: a role do BFF ganha três ações no ARN do pool.
- **Fonte**: sonda no Floci e a referência de `AuthFlow` do SDK da AWS.

### 5. Módulo do Cognito no SDK da AWS para Go

- **Opções**: o módulo `cognitoidentityprovider` do SDK v2; chamadas HTTP escritas à mão.
- **Escolhida**: o módulo do SDK.
- **Por quê**: o BFF já usa o mesmo SDK (`config` e `secretsmanager`), que assina os pedidos, tipa os erros e tem prazo e retentativa. Escrever isso à mão é o que a rule `process-enforcement` proíbe.

### 6. A regra da senha é conferida no BFF antes de chamar o provedor

- **Opções**: deixar só o provedor recusar; conferir antes, com a regra vinda do mesmo Terraform.
- **Escolhida**: conferir antes, e o provedor continua sendo quem decide.
- **Por quê**: no Floci, uma senha fora da regra gasta o código, e a pessoa teria de pedir outro. A regra sai do módulo `cognito` pelo SSM, então a tela, o BFF e o provedor não divergem.

### 7. Recuperar a senha encerra as sessões abertas

- **Opções**: manter as sessões, como o provedor faz; encerrar todas.
- **Escolhida**: encerrar todas.
- **Por quê**: quem recupera a senha pode estar tirando um invasor da conta, e a sonda mostrou que o refresh token antigo continua valendo. O access token já emitido vale até vencer, limite que o ADR 0021 já aceita.

### 8. Conta desativada mantém a mensagem própria

- **Opções**: a mesma mensagem de senha errada; mensagem própria, como a issue pede.
- **Escolhida**: mensagem própria.
- **Por quê**: é critério de aceite confirmado, e trocar um item do escopo cabe ao mantenedor. Custo que fica registrado: o provedor responde "desativada" mesmo com a senha errada, então a mensagem revela que a conta existe.

### 9. O ambiente local é recriado a partir dos volumes

- **Opções**: `infra-local:reset`, do zero; subir o container do Floci sobre os volumes que ficaram.
- **Escolhida**: subir sobre os volumes.
- **Por quê**: a limpeza do Docker feita pelo mantenedor às 09:42 removeu containers e imagens, e não os volumes nomeados. Os serviços voltaram sozinhos a partir do registro de imagens do Floci, com os dados e o estado do Terraform em dia.

### 10. Qual login vale é configuração do BFF, e a tela pergunta a ele

- **Opções**: variável pública do painel (`NEXT_PUBLIC_*`); configuração só no BFF, que a entrega à tela numa rota.
- **Escolhida**: só no BFF (`SIGN_IN_MODE`, `panel` ou `provider`), lida pela tela em `GET /auth/sign-in`.
- **Por quê**: variável pública entra no pacote do navegador no build, então voltar atrás pediria outra imagem do painel, e os dois lados poderiam divergir. No BFF, a volta é uma troca de configuração. A mesma resposta leva a regra da senha. Custo: a tela faz um pedido antes de mostrar o formulário.
- **Detalhe**: com `provider`, as rotas de senha respondem 404. Com `panel`, as rotas antigas continuam de pé até a #266.

### 11. A regra da senha viaja em dois parâmetros simples

- **Opções**: um JSON num parâmetro; o BFF consultar o provedor na partida; dois parâmetros, o mínimo e a lista de tipos de caractere.
- **Escolhida**: dois parâmetros (`password-min-length` e `password-required-characters`), no formato de lista por vírgula que o contrato SSM já usa.
- **Por quê**: o JSON pede escape em `serverless.yml` e em variável de ambiente. Consultar o provedor daria ao BFF mais uma permissão e mais uma forma de falhar na partida.

### 12. O passo da senha temporária fica num cookie próprio de 10 minutos

- **Opções**: devolver a sessão do desafio à tela; guardá-la em cookie `HttpOnly`, com os 3 minutos padrão do provedor, 10 ou 15 (o máximo).
- **Escolhida**: cookie `HttpOnly`, `SameSite=Strict`, com 10 minutos no cookie e no app client.
- **Por quê**: a issue pede o cookie, e o JavaScript da página não precisa ver o desafio. Três minutos é pouco para escolher uma senha. Dez é o prazo que a tentativa de login já usa no BFF. O cookie não precisa de assinatura, porque o provedor amarra a sessão à pessoa e ao client.

### 13. Chamada que não pode repetir sai sem retentativa

- **Opções**: a retentativa padrão do SDK em tudo; desligá-la onde o efeito não é repetível.
- **Escolhida**: sem retentativa em trocar a senha temporária, pedir o código e definir a senha nova. Entrar e encerrar as sessões mantêm a do SDK.
- **Por quê**: se a resposta se perde depois de o provedor aplicar a troca, a repetição volta como código ou sessão inválida, e a pessoa veria erro numa troca que deu certo. No pedido de código, a repetição mandaria dois e-mails.

### 14. O trace das chamadas ao provedor usa a biblioteca que o `activity-worker` já usa

- **Opções**: span escrito à mão; o cliente HTTP instrumentado do BFF; `otelaws` com os atributos e a mensagem do erro descartados.
- **Escolhida**: `otelaws`, com o mesmo descarte do `activity-worker`.
- **Por quê**: é o vizinho que o guia de observabilidade manda copiar, e dá o nome da operação. O descarte é necessário porque a mensagem de validação da AWS pode citar o valor recebido, e aqui ele seria o usuário digitado.

### 15. As rotas de entrar entram no OpenAPI do BFF

- **Opções**: manter `/auth/*` fora do contrato, como hoje; incluir só as rotas novas; incluir todas.
- **Escolhida**: só as novas, com o endereço `/` declarado no próprio caminho.
- **Por quê**: são as que trocam JSON com a tela, e o e2e passa a conferir a simulação contra elas. `login` e `callback` são redirecionamentos e saem na #266.

### 16. Três telas com endereço próprio

- **Opções**: uma tela só, que troca de estado; um endereço por tarefa.
- **Escolhida**: `/entrar`, `/entrar/nova-senha` e `/entrar/recuperar-senha`.
- **Por quê**: o Perfil precisa de um link direto para a recuperação, o botão Voltar funciona como a pessoa espera, e a barreira do servidor já libera tudo que fica sob `/entrar`.

### 17. O que responder quando a senha pode já ter trocado

- **Opções**: tratar a falha como as outras; responder sucesso e só registrar no log; dizer à pessoa o que aconteceu de fato.
- **Escolhida**: dizer o que aconteceu. Na recuperação, a resposta traz `otherSessionsEnded`: `false` quando a senha trocou e o provedor não confirmou o fim das outras sessões, com log de erro. Nas duas trocas, se o provedor não responde (502), o texto da tela avisa que a senha pode já valer e manda tentar entrar com a nova antes de recomeçar. O texto do passo vencido também cobre os dois casos.
- **Por quê**: a troca não tem volta e o código ou o passo já foi gasto. Mandar "entre de novo com a senha temporária" seria errado se a troca tivesse valido, e dizer "as outras sessões foram encerradas" sem confirmação seria falso num fluxo de segurança.
- **Origem**: revisão do desenho antes do código.

### 18. Os códigos de erro são uma lista fechada no contrato

- **Opções**: citar os códigos no texto das respostas, como nas rotas de hoje; uma lista fechada (`AuthErrorCode`) conferida por teste.
- **Escolhida**: a lista fechada. Um teste do BFF compara o que ele emite com ela, e a simulação do e2e recusa código fora dela.
- **Por quê**: no texto, o BFF poderia emitir um nome e a tela esperar outro sem nada acusar.

### 19. O `access` deixa de depender do `userInfo` do provedor

- **Achado**: o token de quem entra por API só traz o escopo `aws.cognito.signin.user.admin`, e a AWS diz que ele não basta para o `userInfo`. O `access` exige o `userInfo` em todo pedido (`user-info-required=true`). No Floci o login novo passaria; numa conta AWS, toda pessoa receberia 401.
- **Opções**: uma Lambda no provedor que acrescenta o escopo ao token; o BFF mandar o ID token junto; o `access` ler o perfil pela administração do pool, que ele já usa.
- **Escolhida**: a administração do pool, atrás de uma porta do núcleo. O perfil é lido só no cadastro da pessoa e no `GET /me`; nos outros pedidos vale o que está gravado.
- **Por quê**: a Lambda seria mais uma peça só para contornar o escopo, e com plano pago do Cognito. O ID token não existe nas chamadas que um serviço faz ao `access` com o token da pessoa. O adaptador do pool já existe, com permissão restrita ao ARN, e troca uma chamada de rede por pedido por uma por abertura do painel. Custo: a role do `access` ganha `AdminGetUser`.
- **Efeito aceito**: no `/me`, se o provedor não responde, a pessoa já cadastrada segue com o nome e o e-mail gravados. O `userInfo` da AWS também recusava na hora um access token revogado; agora ele vale até vencer, limite que o ADR 0021 já aceita. A pessoa desativada continua recusada a cada pedido, porque essa conferência é do próprio `access`.
- **Limite da prova**: o Floci não reproduz a recusa do escopo; a prova na AWS fica para quando existir conta.
- **Fonte**: documentação da AWS, "Scopes, M2M, and resource servers"; `apps/backend/access/src/main/resources/application.properties` e `Caller.java`.

### 20. Renovar e sair continuam pelos endereços OAuth

- **Opções**: renovar pela API do provedor (`REFRESH_TOKEN_AUTH`); manter `/oauth2/token` e `/oauth2/revoke`.
- **Escolhida**: manter.
- **Por quê**: a AWS documenta o refresh token emitido pela API como aceito no `/oauth2/token` de um pool com domínio, e o nosso tem. A sonda no Floci confirmou renovar e revogar. É código que já existe e não depende do provedor.
- **Fonte**: documentação da AWS, "Refresh tokens".

### 21. O passo da senha temporária cabe em até dois cookies

- **Questão**: a referência da API diz que a `Session` do desafio pode ter até 4.096 caracteres. O navegador recusa um cookie acima de 4.096 bytes, contando o nome, e o passo ainda leva o usuário e a codificação.
- **Opções**: um cookie só, contando com o tamanho visto na prática (cerca de 1.000 caracteres): mais simples, e a troca da senha temporária para de funcionar, sem aviso, se o provedor aumentar a sessão; guardar o passo no servidor: não tem limite, e pede um banco que o BFF não tem; dividir em até dois cookies: cobre o máximo da API, com um pouco mais de código.
- **Escolhida**: dividir em até dois cookies. Acima do máximo da API, a resposta é a falha do provedor, com log de erro.
- **Por quê**: cobre o limite documentado sem criar estado no servidor. O teste usa a sessão de 4.096 caracteres.
- **Fonte**: `API_AdminRespondToAuthChallenge` (Cognito), campo `Session`: "Minimum length of 20. Maximum length of 4096".

### 22. A recusa do pedido de código aparece na medida com status 204

- **Questão**: quem pede o código para uma conta inexistente, desativada, sem e-mail confirmado ou ainda com a senha temporária recebe a mesma resposta 204 de quem recebe o e-mail. A medida `RequestRefusals` conta só pedido respondido com erro, e a operação ficaria sem ver essas recusas.
- **Opções**: só o log: a recusa não aparece nos painéis; uma medida nova: mais um nome para a mesma coisa; a mesma medida, com o motivo em `code` e o status 204 que a pessoa recebeu.
- **Escolhida**: a mesma medida, com o motivo e o status 204.
- **Por quê**: a issue #264 pede que o log e a medida mostrem a recusa, e a consulta que já existe passa a mostrá-la. O navegador não recebe o motivo.
- **Fonte**: `apps/backend/backoffice-bff/cmd/backoffice-bff/refusals.go`; critérios da issue #264.

### 23. A redefinição da senha não para no meio quando o navegador desiste

- **Questão**: definir a senha nova são duas chamadas, trocar a senha e encerrar as sessões. Se a pessoa fecha a aba entre as duas, o pedido é cancelado e as sessões de quem sabia a senha antiga continuam abertas.
- **Opções**: seguir o cancelamento do pedido, como as outras rotas; concluir as duas chamadas, cada uma com o prazo de 5 s, mesmo sem ninguém esperando a resposta.
- **Escolhida**: concluir as duas.
- **Por quê**: encerrar as sessões é a parte que protege a conta, e ela não pode depender de a aba continuar aberta. O prazo de cada chamada limita o tempo gasto.
- **Fonte**: decisão 7; `context.WithoutCancel`, da biblioteca padrão do Go.

### 24. O contexto do trace não vai ao provedor

- **Questão**: a biblioteca que mede as chamadas da AWS pode pôr o id do trace no pedido enviado.
- **Opções**: mandar o contexto, para juntar com um trace do outro lado; não mandar.
- **Escolhida**: não mandar, com teste.
- **Por quê**: o provedor não devolve trace nenhum, e o ADR 0052 já diz que nenhum contexto vai à AWS. O teste impede que uma mudança futura o ligue sem querer.
- **Fonte**: [ADR 0052](../../docs/adr/0052-traces-http-com-opentelemetry-nos-servicos.md); `aws_tracing_test.go`.

### 25. Onde ficam o cliente e os textos de erro das telas

- **Questão**: em que pasta do painel mora a chamada às rotas de entrar.
- **Opções**: `src/shared/api`, como as outras chamadas; dentro de `src/app/entrar`, junto das telas.
- **Escolhida**: `src/shared/api`.
- **Por quê**: o `AGENTS.md` do painel só deixa chamar o servidor dali.
- **Fonte**: retorno do agente `tela`, decisão 1 ([tela.md](./GH-262-levantamento/retornos/tela.md)).

### 26. Depois de entrar, a página carrega de novo

- **Questão**: como ir da tela de entrar para o painel e para a senha nova.
- **Opções**: o roteador do Next, sem recarregar; carga completa da página.
- **Escolhida**: carga completa nos dois casos.
- **Por quê**: a sessão nasce no cookie, e a barreira do servidor precisa lê-lo num pedido novo. Um mecanismo só para os dois passos.
- **Fonte**: retorno do agente `tela`, decisão 2.

### 27. Conta e código não vão para o endereço

- **Questão**: como levar a conta de um passo ao outro na recuperação.
- **Opções**: no endereço da página, que sobrevive a recarregar; na memória da tela.
- **Escolhida**: na memória da tela.
- **Por quê**: o endereço fica no histórico e em logs. O custo é voltar ao primeiro passo se a pessoa recarregar.
- **Fonte**: retorno do agente `tela`, decisão 3.

### 28. A tela confere a senha nova antes de enviar

- **Questão**: quem diz que a senha está fora da regra.
- **Opções**: só o servidor; a tela também, com a regra que o servidor informa.
- **Escolhida**: a tela também, com o mesmo resultado do servidor, inclusive na lista de símbolos.
- **Por quê**: a pessoa vê o que falta enquanto digita, e o código do e-mail não é gasto à toa (no Floci ele se perde quando a senha é recusada). O servidor continua decidindo.
- **Fonte**: retorno do agente `tela`, decisões 4 e 6; sonda no Floci, no plano.

### 29. Com o login pela página do provedor, as telas de senha avisam

- **Questão**: o que mostrar em `/entrar/nova-senha` e `/entrar/recuperar-senha` quando a configuração é `provider`.
- **Opções**: redirecionar para `/entrar`; dizer onde a senha é cuidada, com o link.
- **Escolhida**: dizer, com o link.
- **Por quê**: quem abriu o endereço guardado entende o que mudou, em vez de cair numa tela que não pediu.
- **Fonte**: retorno do agente `tela`, decisão 5.

### 30. O e2e usa o login novo por padrão

- **Questão**: qual modo a simulação do e2e assume.
- **Opções**: `provider`, sem mexer nos testes antigos; `panel`, o caminho novo.
- **Escolhida**: `panel`, com testes próprios para o `provider`. O cookie é gravado no mesmo ponto do login da simulação.
- **Por quê**: o caminho padrão da plataforma é o que precisa de mais teste.
- **Fonte**: retorno do agente `tela`, decisões 7 e 8.

### 31. As telas de senha são abertas para quem não tem sessão

- **Questão**: o agente achou que o painel mandava `/entrar/nova-senha` e `/entrar/recuperar-senha` de volta para `/entrar`, porque só reconhecia o endereço exato. O arquivo estava fora da lista dele.
- **Opções**: trocar os endereços por estados de uma tela só; reconhecer tudo o que começa com `/entrar/`.
- **Escolhida**: reconhecer o que começa com `/entrar/`, como o `proxy.ts` já faz no servidor.
- **Por quê**: mantém a decisão 16 e deixa as duas barreiras com a mesma regra. A comparação é pelo caminho completo, então `/entrar-outro` continua protegido.
- **Fonte**: retorno do agente `tela`, "Bloqueio aberto"; `use-bff-session.ts` e `proxy.ts`.

### 32. A tela diz quando as outras sessões não foram encerradas

- **Questão**: o servidor informa `otherSessionsEnded: false` quando a senha mudou, mas o provedor não confirmou o fim das sessões.
- **Opções**: ignorar o campo; avisar na tela.
- **Escolhida**: avisar, com o pedido de falar com quem administra o espaço.
- **Por quê**: quem troca a senha por suspeita de invasão precisa saber que a proteção não se completou.
- **Fonte**: retorno do agente `tela`, decisão 9; decisão 23.

### 33. Só a recusa garante que a senha não trocou

- **Questão**: em que falhas a tela diz que a senha nova pode já valer.
- **Opções**: só no 502 e sem resposta; também nos outros erros do servidor e na resposta que não dá para ler.
- **Escolhida**: também neles. A recusa (`4xx`) mantém o texto do motivo.
- **Por quê**: só a recusa prova que nada mudou. Nos outros casos, mandar recomeçar sem avisar faria a pessoa pedir códigos à toa.
- **Fonte**: retorno do agente `tela`, decisão 11; decisão 17.

### 34. Código de erro sem texto reprova o teste do painel

- **Questão**: como garantir que todo código do contrato tenha texto na tela.
- **Opções**: teste de unidade que lê o OpenAPI do BFF; só o e2e.
- **Escolhida**: teste de unidade. O contrato entra nas entradas do `test` do painel e nas dependências do e2e, para uma mudança só no contrato rodar os dois.
- **Por quê**: roda sem navegador e falha no PR que esquece o texto. É o padrão que o BFF já usa para os contratos dos serviços. Sem a entrada, o cache do Nx daria o teste por feito.
- **Fonte**: retorno do agente `tela`, decisão 12 e "Fora da minha lista"; `apps/backend/backoffice-bff/project.json`; `nx show project backoffice`, com a entrada na lista do `test`.

### 35. Código de erro desconhecido usa a mensagem da resposta

- **Questão**: o que mostrar quando chega um código que o painel não conhece.
- **Opções**: um texto fixo; a mensagem da resposta, com o código do atendimento.
- **Escolhida**: a mensagem da resposta.
- **Por quê**: é como as outras telas fazem, e leva o código que o suporte usa para achar o pedido.
- **Fonte**: retorno do agente `tela`, decisão 10.

### 36. A pessoa não troca o próprio e-mail, e o `access` só usa e-mail confirmado

- **Achado**: o token do login por senha traz o escopo `aws.cognito.signin.user.admin`, que o login pela página não trazia. Com ele a pessoa pode mudar os próprios atributos no provedor. O e-mail estava entre os que o app client escreve, e a troca vale na hora, sem confirmação. O convite acha a pessoa pelo e-mail: quem pusesse no próprio cadastro o endereço de alguém ainda sem conta entraria no espaço no lugar dela, com o papel do convite.
- **Opções**: exigir a confirmação do e-mail novo no provedor; tirar o e-mail dos atributos que o app client escreve; aceitar no `access` só e-mail confirmado; as duas últimas juntas.
- **Escolhida**: as duas últimas juntas. Sem e-mail confirmado, o cadastro mantém o último confirmado, e o log avisa.
- **Por quê**: a AWS manda tirar da escrita o atributo que decide acesso, e nenhuma tela troca o e-mail hoje. A conferência no `access` protege também se outro app client ou outro provedor deixar o e-mail aberto.
- **Prova**: num pool descartável do Floci, a pessoa trocou o próprio e-mail na hora, mesmo com a restrição, e ele ficou sem a marca de confirmado. No ambiente local, quem segura é o `access`, com teste. A restrição do provedor não foi provada na AWS: o guia diz que todo app client escreve os atributos obrigatórios do pool, e o nosso usa o e-mail para entrar sem marcá-lo como obrigatório.
- **Fonte**: guia do Cognito, "Attribute permissions and scopes", e `UserAttributeUpdateSettings` (documentação da AWS); sonda de 28/12/2026; `InvitePerson.include`; `DynamoPeople.findByEmail`; `infra/terraform/modules/cognito/main.tf`.

### 37. `GET /me` é o único lugar que relê o perfil

- **Questão**: como o `/me` atualiza o perfil sem ler o provedor duas vezes no primeiro acesso.
- **Opções**: identificar e depois sincronizar (lê duas vezes no cadastro); tirar a ativação dos convites para outra classe; a identificação receber a atualização como passo.
- **Escolhida**: a identificação recebe a atualização como passo.
- **Por quê**: mantém a ordem de antes (recusa, atualização, convites) com uma leitura do provedor, sem classe a mais.
- **Fonte**: retorno do agente `acesso`, decisão 1.

### 38. Provedor sem resposta no `/me` não derruba quem já tem cadastro

- **Opções**: seguir só quando o provedor está fora; seguir também quando ele não conhece a pessoa.
- **Escolhida**: seguir nos dois casos, com o perfil gravado e a falha no log. Gravação que falha continua sendo erro.
- **Por quê**: nos dois o provedor não deu o perfil, e o gravado serve. O log separa a anomalia ("não conhece quem acabou de entrar") da queda.
- **Fonte**: retorno do agente `acesso`, decisões 2 e 3.

### 39. O mesmo adaptador lê o perfil e administra as pessoas

- **Opções**: classe nova; o adaptador do Cognito com as duas portas.
- **Escolhida**: o mesmo adaptador.
- **Por quê**: é o único lugar do serviço que conhece o Cognito, e já tem o cliente, o prazo e a tradução das falhas. As portas continuam separadas no núcleo.
- **Fonte**: retorno do agente `acesso`, decisão 4.

### 40. O contrato do `access` diz as duas respostas novas do primeiro acesso

- **Achado**: quem ainda não tem cadastro recebe `503` com o provedor fora e `404` se ele não conhece a identidade. Antes era `401`, e o contrato não dizia nada disso.
- **Opções**: documentar em todas as rotas; só no `GET /me`; deixar como está.
- **Escolhida**: só no `GET /me`.
- **Por quê**: é a primeira chamada de quem entra pelo painel, e as outras rotas só chegam a esse caso sem passar por ela.
- **Fonte**: retorno do agente `acesso`, "Consequências para quem orquestra"; `MeResource`.

### 41. Identidade apagada no provedor encerra a sessão

- **Achado**: o `access` passou a responder `404` a quem o provedor não conhece mais, onde antes era `401`. O BFF tratava o `404` como falha, e a sessão ficaria aberta, com erro, até o token vencer.
- **Opções**: deixar como falha; tratar como sessão que acabou.
- **Escolhida**: sessão que acabou, só para esse código. Outro `404` continua sendo falha, e o `503` mantém a sessão com a autorização indisponível.
- **Por quê**: é o comportamento de antes. O BFF tenta renovar uma vez, o provedor recusa, e a pessoa volta para `/entrar`, sem laço.
- **Fonte**: `internal/access/client.go` e `internal/core/session.go`; revisão antes do envio.

### 42. Senha de teste gerada a cada rodada

- **Achado**: na primeira esteira do PR #269, tudo passou menos a análise do Sonar, com 17 achados, 13 deles em código de teste. O que derrubava a nota de segurança era uma senha escrita no kit de teste das telas de entrar.
- **Opções**: trocar o nome da constante; gerar a senha a cada rodada.
- **Escolhida**: gerar. A senha cumpre a regra e nasce de um identificador aleatório.
- **Por quê**: trocar o nome só calaria a ferramenta, o que a rule `ci-quality` proíbe. Os outros 16 foram corrigidos na causa: captura de log e leitura de pedido que os testes já tinham, uma preparação só por classe, testes longos divididos e o evento atual do React.
- **Fonte**: análise do Sonar no PR #269, em 28/12/2026; rule `ci-quality`.

### 43. Renovar e encerrar a sessão passam para a API do provedor

- **Passo**: 6.3.
- **Achado**: o desenho dizia que renovar e sair seguiam pelo adaptador OAuth. Sem o login por código, o app client do painel fica sem nenhum fluxo OAuth, e a renovação dependeria de um endereço desses fluxos.
- **Opções**:
  1. Manter `/oauth2/token` e `/oauth2/revoke`. Ganha: nada muda. Perde: o app client continua com um fluxo OAuth só para isso, e o critério de aceite pede só os fluxos que o BFF usa.
  2. `GetTokensFromRefreshToken` e `RevokeToken`. Ganha: um caminho só com o provedor, e a chamada usa o segredo do client, sem permissão IAM nova. Perde: mais uma troca nesta parte.
  3. `AdminInitiateAuth` com `REFRESH_TOKEN_AUTH`. Perde: pede o hash com o nome da pessoa, que o BFF não guarda, e não aceita rotação.
- **Escolhida**: 2, com a rotação do refresh token desligada, como hoje.
- **Por quê**: o guia da AWS indica essa operação sem rotação, e a versão do SDK em uso a tem. No Floci ela renovou, revogou e recusou o token revogado.
- **Cuidado**: a pessoa apagada volta como `UserNotFoundException`, e não como recusa. Ela precisa encerrar a sessão. Limite, falha do provedor e prazo mantêm a sessão.
- **Fonte**: guia do Cognito, "Refresh tokens"; `API_GetTokensFromRefreshToken`; SDK `cognitoidentityprovider` v1.83.0; sondas de 28/12/2026.

### 44. Sair termina na tela de entrar

- **Opções**: seguir pela página de sair do provedor; revogar a sessão no BFF e ir para `/entrar`.
- **Escolhida**: a segunda. `POST /auth/logout` passa a responder `204`, sem endereço.
- **Por quê**: a página de sair existe para apagar o cookie do provedor, e no login por senha ele não existe.
- **Fonte**: `cmd/backoffice-bff/auth.go`; desenho da parte 6.

### 45. Roteiros de conferência entram por senha, com o client do painel

- **Opções**: login novo, com o client do painel; um client só dos roteiros.
- **Escolhida**: o login novo. O `cognito-code-login.sh` vira `cognito-password-login.sh`, com a mesma saída.
- **Por quê**: os roteiros passam a conferir o caminho que as pessoas usam, e não nasce outro client com permissão de entrar por senha.
- **Fonte**: critério da issue #266; 12 roteiros e 3 guias citam o arquivo.

### 46. O domínio do provedor fica

- **Opções**: retirar o domínio junto com a página; manter o domínio e retirar só o tema.
- **Escolhida**: manter o domínio.
- **Por quê**: os clients de máquina do `task`, do `integration` e do `activity-worker` pegam token por ele.
- **Fonte**: `serverless.yml` dos três serviços, que leem `platform/cognito-user-pool/oauth-base-url`.

### 47. Conferir na `main` antes de retirar, e de novo depois

- **Opções**: conferir só no fim; conferir antes e repetir no código final.
- **Escolhida**: as duas vezes. A retirada é escrita na branch, e só entra na `main` depois da primeira conferência.
- **Por quê**: a primeira prova o que substitui o login antigo enquanto ainda há volta por configuração. A segunda prova renovar e sair, que mudam de caminho.
- **Voltar atrás depois da retirada**: reverter o PR da #266 e implantar de novo o BFF e o ambiente do painel. Não há dado a desfazer.
- **Fonte**: revisão do desenho em 28/12/2026; critérios de aceite da #266.

### 48. O que o agente do BFF escolheu na retirada

- **Passo**: 6.3.
- **Escolhas, com a alternativa que ficou de fora**:
  1. O entrypoint registra a renovação recusada, num auxiliar comum às quatro rotas (`refuseEndedSession`). De fora: registrar no núcleo, que não loga, ou no adaptador, que não sabe qual rota trata o erro.
  2. A linha leva a operação e o código da API. De fora: só o nome do evento, que não separa token vencido de pessoa apagada.
  3. O smoke do BFF entra por `POST /auth/sign-in`. De fora: o `cognito-password-login.sh`, que não passaria pelo BFF.
  4. O cookie continua `SameSite=Lax`. De fora: `Strict`, que mudaria o comportamento de quem chega por um link.
  5. O segredo do client errado, na renovação, é tratado como falha de configuração, e a sessão é mantida.
- **Limite**: o texto da recusa por segredo errado (item 5) espera a primeira conta na AWS. O Floci não serve de prova: com um token válido, ele renovou mesmo com o segredo errado (sonda de 28/12/2026, num user pool descartável). Só o `RevokeToken` confere o segredo ali, com `UnauthorizedException: Invalid client secret`. Se o texto da AWS não citar o segredo, a sessão acaba na renovação; quem tenta entrar de novo também é recusado, porque a entrada usa o mesmo segredo.
- **Fonte**: `plans/backend/GH-262-levantamento/retornos/retirada-bff.md`.

### 49. O que o agente do painel escolheu na retirada

- **Passo**: 6.3.
- **Escolhas, com a alternativa que ficou de fora**:
  1. O formulário de `/entrar` aparece direto. De fora: esperar o `GET /auth/sign-in`, de onde a tela não usa mais nada. As telas de senha nova seguem lendo a regra da senha ali.
  2. "Entrar de novo" leva a `/entrar`, com o caminho de volta. De fora: retirar o botão, que o aviso de sessão encerrada usa.
  3. Sair leva a `/entrar` mesmo quando o BFF não responde, como antes.
  4. O sair do teste de ponta a ponta é simulado na fixture da sessão. De fora: o motor do OpenAPI, porque essa rota fica fora do contrato.
  5. Os nomes `SignInOptions` e `SignInOptionsGate` ficam. De fora: renomear, porque eles seguem o nome do contrato do BFF.
- **Correção depois do retorno**: ele manteve o texto do erro `not_found`, "A forma de entrar mudou". O contrato do BFF deixou de ter esse erro nas rotas de entrar, e o texto e o teste dele saíram.
- **Fonte**: `plans/backend/GH-262-levantamento/retornos/retirada-painel.md`.

### 50. A mudança do client é provada antes num user pool descartável

- **Passo**: 6.4.
- **Opções**: aplicar direto no ambiente local depois do merge; ensaiar antes num pool à parte.
- **Escolhida**: ensaiar, com o módulo da `main` aplicado primeiro e o da branch por cima.
- **Por quê**: trocar o client por engano mudaria o id e o segredo dele, e todas as sessões cairiam.
- **Resultado**: um recurso alterado no lugar, nenhum recriado; o segundo plano não acusou diferença; o client ficou só com os fluxos de senha e de renovação. O pool foi destruído.
- **Fonte**: saída do Terraform no Floci, em 28/12/2026, às 13:40.

### 51. Os roteiros dos serviços rodam antes do merge

- **Passo**: 6.2.
- **Opções**: rodar só no fim, com o código na `main`; rodar já na branch, contra o que está no ar.
- **Escolhida**: rodar já na branch, um por vez, e repetir no fim.
- **Por quê**: o client de hoje já aceita a entrada por senha, então o defeito de um roteiro aparece antes do merge e sai no mesmo PR.
- **O que apareceu**:
  1. O roteiro do `process` esperava 23 tipos de nó no catálogo, e ele tem 25 desde a entrega 13. Não vem do login, mas o critério da #266 pede todos os roteiros passando. A contagem foi corrigida, igual ao teste do serviço.
  2. O do `integration` pede o `integration-consumer` implantado com o receptor local liberado (`WEBHOOK_LOCAL_ALLOWLIST`). É a preparação que o próprio roteiro descreve, feita na conferência final.
  3. O da jornada do `run` termina os 49 pontos em 4 minutos e leva mais de 10 na limpeza, que apaga um item por vez. Fica como está; o limite de tempo da conferência final sobe.
- **Fonte**: `apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/NodeTypesResourceTest.java`; saídas dos roteiros de 28/12/2026.

### 52. Conflito com a imagem de produção do painel

- **Passo**: 6.4.
- **Questão**: o PR #268 entrou antes e mudou a leitura do nome do painel nas mesmas telas.
- **Escolhida**: rebase sobre a `main`, com a leitura nova do nome e sem o caminho do provedor. O teste do nome no título, que morava num caso retirado, passou para o caso do formulário.
- **Fonte**: PR #268; `apps/frontend/backoffice/src/app/entrar/sign-in-card.spec.tsx`.

### 53. O formulário de entrar só aparece com a página ativa

- **Passo**: 6.4, primeira esteira depois do rebase.
- **Questão**: o teste de ponta a ponta que recupera a senha e entra falhou nas três tentativas. Sem a leitura das opções (decisão 49, item 1), o formulário passou a vir no HTML do servidor. O que se digita antes de o React ativar a página fica na tela e não chega ao envio.
- **Prova**: num teste com o HTML do servidor, os campos preenchidos antes da ativação aparecem na tela, e o pedido sai com usuário e senha vazios.
- **Opções**:
  1. Mostrar o formulário só com a página ativa, com `useIsClient`. Ganha: é o comportamento de antes da retirada, e nenhum dado se perde. Perde: um instante de "Carregando…".
  2. Mostrar os campos desligados até a ativação. Ganha: a tela não muda de forma. Perde: o gerenciador de senhas do navegador pula campo desligado.
  3. Ler os campos direto do formulário no envio. Ganha: aceita o que foi digitado antes. Perde: o envio antes da ativação ainda recarrega a página, e o campo de senha é dividido com as outras telas.
  4. Fazer o teste esperar. Fora: esconderia o defeito.
- **Escolhida**: 1.
- **Por quê**: é a única que cobre digitar e enviar cedo demais, com o recurso que o painel já tem. As telas de senha nova não têm o problema, porque esperam a regra da senha.
- **Teste**: no painel, o HTML do servidor não traz campo; no navegador, entrar com os scripts atrasados.
- **Fonte**: esteira do PR #270 em `788c1cc2f`; `apps/frontend/backoffice/src/shared/hooks/use-is-client.ts`.

### 54. A tarefa antiga do painel é parada à mão na conferência final

- **Passo**: 6.2, implantação da `main` com o PR #270 no Floci.
- **Questão**: quatro dos 18 pontos falharam na primeira volta. O painel que respondia era o de antes, com a definição de tarefa 10. A tarefa nova, com a definição 11, caía e voltava, porque o `next dev` recusa abrir a mesma pasta duas vezes, e o Floci sobe a nova antes de parar a antiga, mesmo com 0 e 100 por cento no serviço. Além disso, com a carga da máquina em 15, a consulta ao `access` passou dos 10 s de limite do BFF.
- **Opções**:
  1. Parar a tarefa antiga com `ecs stop-task` e repetir a conferência inteira com a carga abaixo de 8. Ganha: prova o código final, no painel certo. Perde: o defeito continua para a próxima troca de definição, até a correção.
  2. Corrigir o módulo `dev-server-ecs` aqui. Ganha: fecha a causa. Perde: a sessão `jarvis` já muda o mesmo módulo no PR #271, e as duas mudanças se cruzariam.
  3. Aceitar os 14 pontos que passaram. Fora: a tela conferida não era a do código final.
- **Escolhida**: 1, com a causa entregue à sessão `jarvis`, que a corrige no PR #271.
- **Por quê**: cada arquivo tem um dono só, e a conferência não espera a correção.
- **Resultado**: um painel no ar, com a definição 11, e os 18 pontos passaram.
- **Fonte**: registro do Floci de 28/12/2026, das 15:24 às 15:33; registro do BFF, `authorization_lookup_failed` às 15:29; mensagens das sessões às 15:36 e às 15:43.

### 55. Dois roteiros de conferência corrigidos no fechamento

- **Passo**: 6.2.
- **Questão**: com o código final no ar, o roteiro do BFF esperava 20 tipos de nó no catálogo, e hoje são 25; o do quadro leu o registro da automação antes de o serviço gravá-lo.
- **Opções**:
  1. Corrigir os dois no PR de fechamento. Ganha: o critério de aceite da #266 pede os roteiros de todos os serviços passando. Perde: mais dois arquivos no PR.
  2. Repetir o do quadro até passar e deixar o do BFF para outra issue. Fora: o critério ficaria sem prova, e a corrida voltaria.
- **Escolhida**: 1. O do quadro espera o registro com o mesmo limite de 30 s da espera que ele já tinha.
- **Por quê**: o serviço aplica as ações e só depois grava a execução, de propósito, porque o registro leva o resultado delas. A espera é do roteiro, e não do serviço.
- **Fonte**: `RunAutomations.java` (`actionsOf` e `recordExecution`); `smoke-local.sh` do `board` e do `backoffice-bff`.

### 56. A #266 fica aberta até a conferência final

- **Passo**: 6.4.
- **Questão**: o PR #270 levava `Closes #266`, que a regra do repositório exige, e o merge fechou a issue antes da conferência final.
- **Opções**:
  1. Reabrir a #266 e fechá-la com o PR de fechamento. Ganha: a issue só fecha com cada critério provado. Perde: um fechamento e uma reabertura no histórico dela.
  2. Abrir outra issue para o fechamento. Fora: seria a mesma entrega em duas issues.
- **Escolhida**: 1.
- **Por quê**: a rule `scope-confirmation` só dá a entrega por concluída com cada item provado.
- **Fonte**: `.agents/rules/scope-confirmation.md`; `.agents/rules/github-tracking.md`.

### 57. A lista de tarefas pelo BFF estourou o tempo uma vez e foi repetida

- **Passo**: 6.2, primeira volta do roteiro do BFF.
- **Questão**: às 15:37, `GET /panel-api/v1/workspaces/{workspaceId}/tasks` respondeu 502 em 10.000 ms, o limite do BFF para chamar um serviço. Era a primeira chamada ao `task` depois de um tempo parado, e a carga da máquina, medida quatro minutos antes, era de 8,29. Partida fria da função com a máquina ocupada é a leitura mais provável, e não foi medida no `task`.
- **Opções**:
  1. Repetir o roteiro inteiro uma vez, com a máquina calma, e registrar as duas voltas. Ganha: separa disputa de máquina de defeito. Perde: não muda o que acontece numa próxima partida fria.
  2. Aquecer as funções antes do roteiro. Fora: esconderia o que uma pessoa pode ver no ambiente local.
  3. Aumentar o limite de 10 s do BFF. Fora do escopo: muda a espera de todas as rotas, e pede medição própria.
- **Escolhida**: 1. Às 15:59, com a carga perto de 3, a mesma rota respondeu 200 em 80 ms, e os 66 pontos do roteiro passaram em 131 s.
- **Fica para o mantenedor**: o limite de 10 s contra a partida fria das funções Java, visto também no `access` às 15:29 (decisão 54). No painel, a pessoa vê a mensagem de erro com o botão de tentar de novo.
- **Fonte**: registro do BFF, `task_relay_failed` e `request_completed`; saída do `uptime`.

### 58. O roteiro de prova do worker entra na conferência

- **Passo**: 6.2.
- **Questão**: a lista de roteiros saiu dos arquivos `smoke*.sh`. O `prove-start.sh` do `run-worker` tem outro nome, entra com a mesma senha e também mudou no PR #270.
- **Opções**:
  1. Rodá-lo antes de fechar a #266. Ganha: o critério fala dos roteiros de todos os serviços, e todos os que mudaram ficam provados. Perde: mais uma volta no Floci depois de liberá-lo para a sessão `jarvis`.
  2. Deixá-lo de fora, porque é teste de integração, e não roteiro. Fora: a mudança do PR #270 nele ficaria sem prova.
- **Escolhida**: 1, pela trava e com aviso à outra sessão. Os 28 testes passaram.
- **Fonte**: `git grep` do `cognito-password-login.sh`; `apps/backend/run/worker/README.md`.
