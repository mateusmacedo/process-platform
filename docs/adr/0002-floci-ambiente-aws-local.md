# ADR 0002: Floci como único ambiente AWS virtualizado local

- **Status**: Aceito
- **Data**: 2026-11-14

## Contexto

Os serviços do monorepo serão serverless na AWS: Lambda, API Gateway, SQS, SNS, S3, DynamoDB, SSM e afins. Para desenvolver e testar sem conta AWS e sem custo, precisamos de um emulador local. Manter vários ao mesmo tempo (um para filas, outro para funções, outro para tabelas) gera comportamentos divergentes entre si e da nuvem, e cada pessoa acaba com um ambiente diferente.

Queremos uma regra simples: **o que roda no ambiente local roda igual na AWS**.

## Decisão

- Adotar o **Floci** como **único** ambiente AWS virtualizado local: um emulador compatível com a API do LocalStack, no endpoint `http://localhost:4566`, com console web em `http://localhost:4566/_floci/ui`.
- Ele vive em `infra/local`, como o projeto Nx `infra-local`, com os targets `up`, `down`, `reset`, `logs`, `status` e `validate`.
- O `docker-compose.yml` publica a porta só em `127.0.0.1` (o Floci aceita qualquer chamada sem autenticação), fixa as imagens por tag **e** digest e usa uma rede Docker nomeada (`process-platform-floci`), para os containers filhos (Lambda, por exemplo) caírem sempre na mesma rede do Floci.
- Um **bootstrap idempotente** (container `floci-bootstrap`, com AWS CLI) cria os recursos iniciais: buckets S3, filas SQS com DLQ, tabelas DynamoDB mínimas e parâmetros SSM. Novos seeds entram como scripts `NN-nome.sh` em `infra/local/init/floci`.
- Os parâmetros SSM seguem o caminho canônico `/process-platform/local/<região>/<domínio>/<recurso>/<atributo>` (por exemplo `/process-platform/local/us-east-1/backoffice/app/name`), o mesmo formato que a infraestrutura de nuvem deve publicar ([ADR 0004](./0004-serverless-e-terraform.md)).
- Credenciais são fictícias (`test`/`test`), conta `000000000000`, região padrão `us-east-1`.
- **Alcance**: tudo roda no Floci localmente, **inclusive a implantação do frontend** como se fosse na AWS, e os destinos de container do [ADR 0008](./0008-adapters-de-runtime.md) (EC2, ECS e EKS). Segundo a documentação do Floci, as instâncias EC2 são containers Docker, as tasks ECS rodam como containers reais, o EKS sobe clusters k3s, o ALB e o NLB encaminham tráfego, o CloudFront encaminha para as origens e as Lambda Web Functions encaminham requisições. Na versão fixada, a **2.7.0**, os smokes da plataforma, do Temporal e da observabilidade e a sonda `infra-local:probe` passaram. Na 2.6.0 foram conferidos a Lambda atrás do API Gateway (smoke do `access`), o Cognito (smoke da plataforma e do `backoffice-bff`) e o listener HTTPS do ALB com certificado do ACM (smoke do ALB). EC2, ECS e EKS no mesmo ALB foram provados na PoC do [ADR 0008](./0008-adapters-de-runtime.md), conferida no Floci 2.4.0 e ainda não refeita. O CloudFront foi provado na 2.7.0, em 28/12/2026, com uma distribuição de teste na frente do painel compilado: entrada, cookies, comandos, anexo e tempo real passaram ([prova da #259](../../plans/backend/GH-254-levantamento/prova-do-cloudfront-local.md)); hoje ele roda pelo env `edge` do Terraform ([ADR 0009](./0009-camadas-e-ordem-de-implantacao.md)). NLB e Lambda Web Functions vêm só da documentação e **não foram testados**.
- **Plataforma local**: o `envs/local` do Terraform (com o provider apontando para o Floci) cria a plataforma, os dados dos serviços e os serviços de container ([ADR 0011](./0011-estrutura-profissional-do-terraform.md)), e o bootstrap de `infra/local` fica só com o que o Terraform não faz no emulador: os seeds genéricos de S3, SQS, DynamoDB e SSM ([ADR 0004](./0004-serverless-e-terraform.md)).
- Não adicionar nenhum outro emulador AWS ao repositório.
- O mesmo `docker-compose.yml` sobe, ao lado do Floci, o servidor local do Temporal, o motor de execução de processos ([ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)). Ele não emula serviço da AWS e não muda a regra acima: o Floci continua sendo o único emulador.

## Consequências

- **Ganhos**: um único comando (`pnpm nx up infra-local`) deixa o ambiente pronto e igual para todo mundo; configuração de serviço e de stage `local` é a mesma da nuvem, trocando só o endpoint e os valores.
- **Custos**: exige Docker. O Floci monta `/var/run/docker.sock` para criar os containers de Lambda, o que equivale a acesso de root no host: use só em máquina de desenvolvimento.
- **Limites da emulação**: nenhum emulador tem paridade total. Recurso que o Floci não suporta vira **aviso** no bootstrap, sem abortar. Diferenças descobertas devem ser registradas no [guia do ambiente local](../onboarding/local-aws-floci.md). Exemplos já conhecidos: o IAM não é aplicado (uma permissão faltando só aparece na AWS, e um bucket privado responde a quem não assina o pedido); o CloudFormation aceita em silêncio recursos que o Floci não implementa; e o CloudFront não guarda cache, não comprime, não grava o registro de acesso, não redireciona HTTP para HTTPS e não aceita origem em HTTPS com certificado local. A validação final é na AWS, depois que o deploy existir (roadmap).
- **Estado**: por padrão o armazenamento é persistente (volume `floci-data`). `pnpm nx run infra-local:reset` apaga o volume e recria tudo do zero.
- **Gatilho de revisão**: o Floci deixar de ser mantido, ou uma lacuna de paridade bloquear um serviço do roadmap.
