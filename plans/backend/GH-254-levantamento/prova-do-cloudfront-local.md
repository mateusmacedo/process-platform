# Prova do CloudFront do Floci (#259)

Feita em 28/12/2026, no Floci 2.7.0, com o painel compilado e o BFF que já estavam no ar. A distribuição de teste foi apagada no fim.

## Conclusão

O painel inteiro funciona atrás do CloudFront do Floci: entrada, cookies, comandos, anexo e tempo real. O que ele não imita é a proteção e o ganho da borda: cache, redirecionamento para HTTPS, recusa do acesso direto ao bucket e HTTPS até a origem. Isso só se prova na AWS.

**Recomendação**: seguir com a #260 e a #261, com os limites da seção "O que muda nas issues seguintes". A decisão é do mantenedor.

## Resultado por item

| Item                                  | Resultado  | O que se viu                                                                                                   |
| ------------------------------------- | ---------- | -------------------------------------------------------------------------------------------------------------- |
| Distribuição criada pela API          | Passou     | `Deployed` na hora, com o S3 (OAC) e o balanceador como origens                                                |
| S3 pela distribuição                  | Passou     | 200 com o conteúdo; `POST` recusado com 403                                                                    |
| S3 direto recusado                    | **Falhou** | 200 sem assinatura: o Floci não aplica IAM nem política de bucket                                              |
| HTTPS no nome da distribuição         | Passou     | Com `FLOCI_TLS_ENABLED=true`: certificado aceito pela autoridade do Floci, nome coberto, HTTP/2                |
| HTTP redirecionado para HTTPS         | **Falhou** | 200 em HTTP, com `redirect-to-https` configurado; o código do Floci não trata essa opção                       |
| Tela sem sessão                       | Passou     | `/quadro` responde 307 para `/entrar` no endereço da distribuição                                              |
| Entrada e cookies `__Host-`           | Passou     | Entrar, usar e sair pelo navegador, sem mudar o BFF                                                            |
| `POST`, `PUT` e os demais comandos    | Passou     | Quadro, cartões, execução e tarefa criados pela tela                                                           |
| Anexo                                 | Passou     | Envio direto ao S3 e download do mesmo arquivo                                                                 |
| Tempo real                            | Passou     | Canal aberto por 135 s, 9 batimentos, maior silêncio de 15 s, aviso entre 0,3 s e 2,0 s                        |
| Editor, oito telas e gestão de acesso | Passou     | Sem falha com os serviços aquecidos                                                                            |
| Balanceador só atende a distribuição  | Passou     | Sem o cabeçalho combinado, ou com o valor errado: 403. Com ele: 200                                            |
| Origem em HTTPS                       | **Falhou** | 502: o cliente do CloudFront só confia nas autoridades públicas, e `FLOCI_TLS_EXTRA_CA_PATH` não vale para ele |

Falhas vistas no caminho e que não são da distribuição: respostas 500 e 502 do `process`, que partia a frio porque as instâncias dele tinham sido paradas para liberar memória. A jornada passou quando ele aqueceu.

## O que a prova não mostrou junto

A jornada com sessão passou com o HTTPS terminado pelo roteiro de teste, e não pelo Floci. O HTTPS do Floci foi provado à parte, só nas telas sem sessão. Motivo: `FLOCI_TLS_ENABLED=true` muda o endereço base para `https` e, com ele, o emissor do Cognito. O BFF confere o emissor e recusa a entrada enquanto o parâmetro do SSM disser `http`.

## O que só a AWS real prova

- Cache na borda, invalidação e entrega global. No Floci todo pedido vai à origem.
- Redirecionamento para HTTPS, origem em HTTPS e recusa do bucket ao acesso direto.
- O limite de tempo da origem com o canal de tempo real. Aqui, o batimento de 15 s ficou abaixo dos 30 s configurados.
- HTTP/3, CloudFront Functions, WAF e domínio próprio.

## O que muda nas issues seguintes

- **#260**: "O bucket recusa leitura direta" não se prova no Floci. O teste do Terraform confere a política e o bloqueio público, e a recusa fica para a AWS.
- **#261**: o endereço de entrada muda e o TLS do Floci precisa ficar ligado. O emissor vem de um lugar só (`issuer_base_url`, no env `platform`), publicado no SSM. Trocá-lo pede aplicar o `platform`, aplicar o `backoffice` e implantar de novo os serviços. Falta provar que eles buscam as chaves do Cognito em `https` com a autoridade do Floci.
- **#261**: a liberação da origem privada (`FLOCI_SERVICES_CLOUDFRONT_ALLOWED_PRIVATE_ORIGIN_HOSTS`) entra no `docker-compose.yml`. Ela pede o nome do balanceador, que muda quando ele é recriado.
- **#261**: a origem é HTTP no Floci e HTTPS na AWS. A diferença fica numa variável do env.
- **#261**: "Limpeza do cache na publicação" vira uma chamada de API sem efeito visível aqui.

## Como repetir

A distribuição e o terminador estão em [`prova-do-cloudfront-local/`](./prova-do-cloudfront-local/).

1. Libere a origem. Num compose extra, ponha no serviço `floci` a variável `FLOCI_SERVICES_CLOUDFRONT_ALLOWED_PRIVATE_ORIGIN_HOSTS` com o valor do parâmetro `/process-platform/local/us-east-1/platform/alb/dns-name`, e recrie o container com os dois arquivos.
2. Crie a distribuição e abra o terminador, que mostra o endereço:

   ```bash
   bash plans/backend/GH-254-levantamento/prova-do-cloudfront-local/distribution.sh up
   node plans/backend/GH-254-levantamento/prova-do-cloudfront-local/tls-terminator.mjs 9443
   ```

3. Confira cada item, com `H` igual ao nome mostrado, em minúsculas e sem a porta:

   ```bash
   curl -sk -o /dev/null -w '%{http_code} %{redirect_url}\n' "https://$H:9443/quadro"
   curl -sk "https://$H:9443/proof-s3/ola.txt"
   curl -s http://localhost:4566/process-platform-local-prova-cloudfront/proof-s3/ola.txt
   curl -s -o /dev/null -w '%{http_code}\n' "http://$H:4566/entrar"
   curl -sk -o /dev/null -w '%{http_code}\n' "https://$H:9443/health/backoffice"
   ```

   A última linha é a origem em HTTPS, e a resposta esperada é 502. A jornada é feita no navegador, em `https://$H:9443`.

4. Para o HTTPS do próprio Floci, recrie o container também com `FLOCI_TLS_ENABLED=true` e confira o certificado:

   ```bash
   curl -s http://localhost:4566/_floci/ca.pem -o /tmp/gh-259/ca.pem
   curl -s --cacert /tmp/gh-259/ca.pem -o /dev/null -w '%{http_code} HTTP/%{http_version}\n' "https://$H:4566/entrar"
   ```

5. Desfaça com `distribution.sh down` e recrie o Floci sem o compose extra.

Fontes: `docs/services/cloudfront.md`, `docs/configuration/tls.md` e o código do CloudFront do Floci, na tag 2.7.0.
