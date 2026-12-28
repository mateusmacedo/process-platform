# GH-262: relatório de decisões

Relatório da milestone `Login e acesso ao painel` (issues #262 a #266), no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-262-login-e-acesso-ao-painel.md](./GH-262-login-e-acesso-ao-painel.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                       | Escolha                                                                                                                                             |
| ---------------- | ----------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------- |
| 28/12/2026 09:05 | Ambiente local                | O "not found" do `pnpm nx dev backoffice` não pode se repetir; a conta `admin` nasce a cada subida, sem comando manual; senha mínima de 8, e não 12 |
| 28/12/2026 09:28 | Tela de login                 | Tela própria do painel, com o fluxo completo; milestone e issues antes do código                                                                    |
| 28/12/2026       | Escopo                        | O da descrição da milestone 34, com o que fica fora                                                                                                 |
| 28/12/2026 09:48 | Critério das escolhas (meta)  | Seguir até o fim pelo caminho de mais maturidade, robustez, desempenho, qualidade e segurança, acima de velocidade e simplicidade, com registro     |
| 28/12/2026 10:22 | Até onde seguir sem perguntar | Até a `main`: commit, push, PR e merge com os checks verdes e o Sonar em A                                                                          |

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
