#!/usr/bin/env bash
# Cria e desfaz, no Floci, a distribuição de teste da #259. Uso: distribution.sh up|down
#
# NOTE: a origem privada pede, no container do Floci, FLOCI_SERVICES_CLOUDFRONT_ALLOWED_PRIVATE_ORIGIN_HOSTS com o nome
# do balanceador (parâmetro platform/alb/dns-name do SSM).
set -euo pipefail
export AWS_ENDPOINT_URL=http://localhost:4566 AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_REGION=us-east-1 AWS_PAGER=''
E="${TMPDIR:-/tmp}/gh-259"; mkdir -p "$E"
SSM=/process-platform/local/us-east-1; BUCKET=process-platform-local-prova-cloudfront; PORT=8089
ssm() { aws ssm get-parameter --name "$SSM/$1" --query Parameter.Value --output text; }
# WHY: cada regra do painel é repetida com a exigência do cabeçalho que só a distribuição manda.
up() {
  local lb panel host; lb=$(ssm platform/alb/arn); panel=$(ssm platform/alb/panel-listener-arn); host=$(ssm platform/alb/dns-name)
  local rules; rules=$(aws elbv2 describe-rules --listener-arn "$panel" --output json)
  aws elbv2 create-listener --load-balancer-arn "$lb" --protocol HTTP --port $PORT --default-actions 'Type=fixed-response,FixedResponseConfig={StatusCode=404,ContentType=text/plain,MessageBody=prova}' --query 'Listeners[0].ListenerArn' --output text > "$E/listener"
  jq -c '.Rules[]|select(.IsDefault|not)' <<<"$rules" | while read -r r; do
    aws elbv2 create-rule --listener-arn "$(cat "$E/listener")" --priority "$(jq -r .Priority <<<"$r")" \
      --conditions "$(jq -c '[{Field:"path-pattern",PathPatternConfig:{Values:(.Conditions[]|select(.Field=="path-pattern")|(.PathPatternConfig.Values // .Values))}},{Field:"http-header",HttpHeaderConfig:{HttpHeaderName:"x-origin-verify",Values:["prova"]}}]' <<<"$r")" \
      --actions "$(jq -c '[.Actions[]|{Type,Order:(.Order//1)}+(if .ForwardConfig then {ForwardConfig:{TargetGroups:.ForwardConfig.TargetGroups}} else {TargetGroupArn} end)]' <<<"$r")" >/dev/null
  done
  aws s3api create-bucket --bucket $BUCKET >/dev/null; printf 'entregue pelo s3\n' > "$E/s3.txt"
  aws s3api put-public-access-block --bucket $BUCKET --public-access-block-configuration BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true
  aws s3api put-object --bucket $BUCKET --key proof-s3/ola.txt --body "$E/s3.txt" --content-type text/plain >/dev/null
  aws cloudfront create-origin-access-control --origin-access-control-config Name=prova,SigningProtocol=sigv4,SigningBehavior=always,OriginAccessControlOriginType=s3 --query OriginAccessControl.Id --output text > "$E/oac"
  jq -n --arg host "$host" --arg bucket "$BUCKET.s3.us-east-1.amazonaws.com" --arg oac "$(cat "$E/oac")" --argjson port $PORT '
    def custom($id;$policy): {Id:$id,DomainName:$host,OriginPath:"",CustomHeaders:{Quantity:1,Items:[{HeaderName:"x-origin-verify",HeaderValue:"prova"}]},CustomOriginConfig:{HTTPPort:$port,HTTPSPort:3000,OriginProtocolPolicy:$policy,OriginSslProtocols:{Quantity:1,Items:["TLSv1.2"]},OriginReadTimeout:30,OriginKeepaliveTimeout:5}};
    def all: {Quantity:7,Items:["GET","HEAD","OPTIONS","PUT","POST","PATCH","DELETE"],CachedMethods:{Quantity:2,Items:["GET","HEAD"]}};
    def behavior($o): {TargetOriginId:$o,ViewerProtocolPolicy:"redirect-to-https",AllowedMethods:all,Compress:true,CachePolicyId:"4135ea2d-6df8-44a3-9df3-4b5a84be39ad",OriginRequestPolicyId:"216adef6-5c7f-47e4-b989-5492eafa07d3"};
    {CallerReference:"prova-259",Comment:"prova da GH-259",Enabled:true,HttpVersion:"http2",
     Origins:{Quantity:3,Items:[custom("alb-http";"http-only"),custom("alb-https";"https-only"),{Id:"s3",DomainName:$bucket,OriginPath:"",OriginAccessControlId:$oac,S3OriginConfig:{OriginAccessIdentity:""}}]},
     DefaultCacheBehavior:behavior("alb-http"),
     CacheBehaviors:{Quantity:2,Items:[
       (behavior("alb-https")+{PathPattern:"/health/backoffice"}),
       (behavior("s3")+{PathPattern:"/proof-s3/*",CachePolicyId:"658327ea-f89d-4fab-a63d-7e88639e58f6"}|del(.OriginRequestPolicyId))]},
     ViewerCertificate:{CloudFrontDefaultCertificate:true}}' > "$E/dist.json"
  aws cloudfront create-distribution --distribution-config "file://$E/dist.json" --query 'Distribution.[Id,ARN,DomainName,Status]' --output text | tee "$E/dist"
  local id arn; read -r id arn _ < "$E/dist"
  aws s3api put-bucket-policy --bucket $BUCKET --policy "$(jq -nc --arg r "arn:aws:s3:::$BUCKET/*" --arg a "$arn" '{Version:"2012-10-17",Statement:[{Effect:"Allow",Principal:{Service:"cloudfront.amazonaws.com"},Action:"s3:GetObject",Resource:$r,Condition:{StringEquals:{"AWS:SourceArn":$a}}}]}')"
  echo "https://$id.cloudfront.localhost.floci.io:4566"
}
down() {
  local id tag; read -r id _ < "$E/dist"
  tag=$(aws cloudfront get-distribution-config --id "$id" --query ETag --output text)
  aws cloudfront get-distribution-config --id "$id" --query DistributionConfig --output json | jq '.Enabled=false' > "$E/off.json"
  tag=$(aws cloudfront update-distribution --id "$id" --if-match "$tag" --distribution-config "file://$E/off.json" --query ETag --output text)
  aws cloudfront delete-distribution --id "$id" --if-match "$tag"
  tag=$(aws cloudfront get-origin-access-control --id "$(cat "$E/oac")" --query ETag --output text)
  aws cloudfront delete-origin-access-control --id "$(cat "$E/oac")" --if-match "$tag"
  aws elbv2 delete-listener --listener-arn "$(cat "$E/listener")"
  aws s3api delete-object --bucket $BUCKET --key proof-s3/ola.txt; aws s3api delete-bucket --bucket $BUCKET
  echo desfeito
}
"$1"
