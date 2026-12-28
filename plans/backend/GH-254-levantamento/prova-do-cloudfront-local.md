# Roteiro da prova do CloudFront do Floci (#259)

Fonte: `docs/services/cloudfront.md` do repositório do Floci, tag 2.7.0, lida em 28/12/2026.

## O que a documentação promete

- A resposta da origem sai em fluxo; a que chega em pedaços continua em pedaços. WebSocket passa sem configuração.
- Não há cache: todo pedido vai à origem. Invalidação e política de cache são só API.
- `Set-Cookie` da origem sempre chega ao navegador.
- POST, PUT, PATCH e DELETE vão à origem própria com o corpo. Ao S3, só com URL assinada (senão 403).
- Origem que resolve para endereço privado é recusada, salvo liberação por nome exato em
  `FLOCI_SERVICES_CLOUDFRONT_ALLOWED_PRIVATE_ORIGIN_HOSTS`.
- HTTPS no nome local da distribuição (`{id}.cloudfront.localhost.floci.io:4566`) pede `FLOCI_TLS_ENABLED=true`.
- Não executa CloudFront Functions nem Lambda@Edge; não tem VPC origins, log em tempo real nem importação de chave.

## O que decide a prova

1. O ALB do Floci tem endereço privado: a origem precisa da liberação por nome, que é variável do compose (recriar o
   Floci, com aviso à outra sessão).
2. A origem do painel é sempre `https://localhost:3000`, e o nome da distribuição é outro. Pelo código, a entrada deve
   passar sem mudar o BFF: a proteção dele (`http.CrossOriginProtection`) aceita o `Sec-Fetch-Site: same-origin` que o
   navegador manda. O desvio de quem chega sem sessão usa o endereço do pedido, então a distribuição precisa repassar o
   `Host` (política `AllViewer`); sem isso, o emulador manda o nome da origem. O anexo vai direto ao S3, de outra origem:
   a prova confere o CORS do bucket.
3. O cabeçalho que a distribuição manda à origem (`Custom Headers`) é o que o ALB usaria para recusar acesso direto.

## Itens, cada um com comando e resultado

- [ ] Distribuição criada pela API, `Deployed`, com S3 (OAC) e ALB como origens
- [ ] S3 direto recusado, pelo CloudFront entregue
- [ ] HTTPS no navegador, certificado e nome
- [ ] `/entrar` 200, tela sem sessão com 307 para o endereço da distribuição
- [ ] Entrar pelo painel: `POST /auth/sign-in`, cookies `__Host-` aceitos e devolvidos
- [ ] Envio de anexo (`PUT` assinado ao S3) e download
- [ ] Tempo real: atraso do primeiro evento e conexão de mais de 60 s
- [ ] `X-Forwarded-Proto`, `Host` e IP que chegam à origem
- [ ] O que só a AWS real prova: cache, invalidação, limite de 60 s da origem, HTTP/2 e 3, functions, WAF
