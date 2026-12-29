# ADR 0050: Ambiente de desenvolvimento inteiro no Floci

- **Status**: Aceito
- **Data**: 2026-12-20

## Contexto

Definição do mantenedor (20/12/2026, issue #53): toda a infraestrutura sobe no Floci, e nada sobe no host, nem em desenvolvimento. O host só roda clientes: CLI, testes e navegador.

Até aqui, o desenvolvimento subia no host o painel (`next dev`, porta 3000), o `backoffice-bff` em modo HTTP (`nx serve`, 4020), o `quarkusDev` dos serviços Java, o `docker:run` dos workers e o `invoke-local` do `nx-serverless`. O painel falava com o BFF por um rewrite do Next, e a Lambda do BFF no API Gateway não serve `/access/*` nem o canal de tempo real por SSE, que só existem no modo HTTP ([ADR 0045](./0045-tempo-real-do-painel-por-sse-no-bff.md)).

Fatos do Floci 2.6.0, conferidos na documentação da tag e numa prova em 20/12/2026:

- Uma tarefa ECS monta pasta do host quando ela está em `FLOCI_SERVICES_ECS_HOST_VOLUME_ROOTS`. A definição Fargate com volume do host é recusada ("Fargate compatible task definitions do not support host volume sourcePath"), como na AWS; com compatibilidade EC2, em `awsvpc`, a tarefa roda sem instância registrada.
- O listener do ALB abre em qualquer porta dentro do container do Floci, e a porta é publicada no compose. O ALB repassa WebSocket, e o SSE passou sem buffer pelo ALB e pelo rewrite do Next (eventos a cada 15 s por 75 s, sem corte aos 30 s).
- Publicar a porta de uma tarefa no host (`FLOCI_SERVICES_ECS_PUBLISH_AWSVPC_PORTS_TO_HOST`) vale para todas as tarefas, com uma tarefa por porta, e os dois workers publicariam a 8080.
- O Cognito confere o `redirect_uri` contra as URLs do app client, e os serviços de domínio conferem o `client_id` do token contra o client do contrato.

O listener HTTP com forward é o achado `terraform:S5332` que o [ADR 0014](./0014-meta-de-seguranca-a-antecipa-https-e-logs-do-alb.md) fechou com HTTPS.

## Decisão

- **O BFF em modo HTTP roda no Floci** como serviço ECS do env `backoffice` (L4, Terraform, [ADR 0004](./0004-serverless-e-terraform.md)), com o mesmo binário da Lambda ([ADR 0008](./0008-adapters-de-runtime.md)) numa imagem distroless. O balanceador leva `/auth/*`, `/access/*` e `/panel-api/*` direto a ele, nos dois modos do painel, e só o balanceador o alcança (security group); ele não tem nome no Cloud Map. A Lambda continua sendo o destino na AWS. As variáveis levam o endereço do navegador onde o navegador usa (o emissor e o logout) e o da rede dos containers onde o servidor chama (o provedor, as APIs e o Secrets Manager).
- **O painel tem dois modos no mesmo endereço, um por vez** (issues #256 e #257), cada um com o seu serviço no ECS; o que está fora do ar fica com zero cópias, e a regra do listener aponta para o ligado:
  - **produção** (`pnpm nx docker:run backoffice`): a imagem compilada, a mesma de todo ambiente, pelo módulo `service-ecs`, com duas cópias, sem o repositório montado;
  - **desenvolvimento** (`pnpm nx dev backoffice`): o `next dev`, com hot reload, no serviço `backoffice-dev`.
- **O que está no ar fica registrado no SSM** (`backoffice/panel-release/{mode,image-tag,previous-image-tag}`), gravado pelo próprio env depois que a troca estabiliza. Aplicar o env sem dizer o modo mantém o que está lá, e a versão anterior sai desse registro.
- **Troca de versão sem pedido perdido**: o ECS sobe as cópias novas antes de tirar as antigas, e a aplicação só termina com a troca estável (se a versão nova não sobe, o ECS volta à anterior e o comando falha). O `deploymentId` do Next é a tag da imagem, a afinidade do balanceador mantém cada navegador na mesma cópia, e cada tarefa entrega os estáticos da versão dela e os da anterior. `pnpm nx docker:rollback backoffice` volta à versão anterior com a imagem que já está no ECR, sem build e sem mexer no BFF.
- **O painel em desenvolvimento roda no Floci**: `next dev` numa tarefa ECS do módulo `dev-server-ecs`, só do ambiente local, com compatibilidade EC2, o repositório do host montado no mesmo caminho e o UID:GID de quem desenvolve, e o hot reload pelo WebSocket. Definição de tarefa nova recria o serviço, porque o `next dev` recusa abrir a mesma pasta duas vezes e o Floci 2.7.0 sobe a tarefa nova com a velha no ar. A imagem é a oficial do Node, fixada por digest e espelhada no ECR do Floci. Esse container é um modo de desenvolvimento, e não um artefato de L3: grava no volume e não segue o contrato de container do [ADR 0008](./0008-adapters-de-runtime.md).
- **A origem do painel é `https://localhost:3000`**: um listener HTTPS do ALB na 3000 (L1), com o certificado autoassinado da plataforma, publicado no host pelo compose; o `backoffice/panel/base-url` do contrato muda junto. As regras do listener são do env `backoffice` (L4). O mesmo listener atende `https://backoffice.localhost:3000`, o nome da borda (`backoffice/edge/base-url`): é a origem pública que o BFF conhece, a que os smokes e o e2e local usam e a única quando a borda opcional está no ar ([ADR 0009](./0009-camadas-e-ordem-de-implantacao.md)).
- **Ordem**: o env `backoffice` vem depois dos deploys das APIs, porque lê o `<serviço>/api/base-url` de cada uma.

Alternativas que ficaram de fora:

- Publicar a porta da tarefa do painel no host: a flag é global e prende uma porta por tarefa; os workers disputariam a 8080.
- Listener HTTP na 3000: reabre o `terraform:S5332` do ADR 0014.
- O painel falando só com a Lambda do BFF: a gestão de acesso e o tempo real param.
- Manter o painel e o BFF no host como exceção: contraria a definição.
- Os dois modos no mesmo serviço do ECS: a troca de um para o outro muda a compatibilidade, o volume e a imagem da tarefa, e o log e a versão anterior se misturam.
- O rewrite do Next até o BFF na produção: põe o painel no caminho do tempo real e dos anexos, que o proxy do Next comprime e corta aos 30 s, e pede o endereço do BFF no build.

## Consequências

- **Ganhos**: nada do desenvolvimento sobe no host; o navegador chega ao painel pelo mesmo caminho da AWS (TLS no ALB); o painel inteiro, com a gestão de acesso e o tempo real, funciona no ambiente local.
- **Custos e riscos**: o certificado autoassinado pede aceite no navegador, no Playwright local e no MCP `next-devtools`; a primeira compilação de uma tela, com o `.next` vazio, leva de 10 a 25 s; o BFF ganha um runtime de container antes da borda (L5), e o ADR 0045 muda nesse ponto; uma tarefa que cai sozinha deixa o registro do Cloud Map até o reinício do Floci e deixa o IP dela no target group, onde outro serviço pode ganhar o mesmo IP: por isso cada serviço atrás do listener da 3000 é conferido num caminho que só ele responde (`/health/backoffice`, `/health/backoffice-bff` e, no modo de desenvolvimento, `/favicon.ico`, que não compila tela), e só o 200 do painel conta; e o modo de desenvolvimento depende da pasta que montou, então a worktree por onde ele subiu não pode sair antes de ele subir por outra (o de produção não monta nada).
- **Limites da troca de versão**: os estáticos guardados são só os da versão atual e os da anterior; a aba parada há duas versões ou mais recarrega a tela na navegação seguinte, como a de uma versão atrás, mas um arquivo que ela pedir antes disso responde 404 e aparece no log. O cache do Next é de cada cópia e nasce vazio: o painel não guarda dado de API no servidor, só as telas montadas no build, iguais em todas as cópias, e por isso duas cópias não divergem.
- **Gatilho de revisão**: a borda (L5) ou o deploy do painel numa conta AWS, que trazem outra origem e outro dono para o caminho do navegador.
