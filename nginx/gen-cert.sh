#!/bin/sh
# 自签名证书生成脚本（在宿主机执行，一次性）
# 用法：./nginx/gen-cert.sh 你的域名 [额外IP]
# 例：  ./nginx/gen-cert.sh gift.example.com 192.168.1.10

set -e

DOMAIN="$1"
EXTRA_IP="$2"

if [ -z "${DOMAIN}" ]; then
  echo "用法：$0 你的域名 [额外IP]"
  echo "例：  $0 gift.example.com"
  exit 1
fi

CERT_DIR="$(cd "$(dirname "$0")" && pwd)/cert"
mkdir -p "${CERT_DIR}"

# 必须带 subjectAltName，否则现代浏览器（Chrome/Edge/Safari）不认 CN，直接报证书无效
SAN="DNS:${DOMAIN}"
if [ -n "${EXTRA_IP}" ]; then
  SAN="${SAN},IP:${EXTRA_IP}"
fi

echo "生成自签名证书：CN=${DOMAIN} SAN=${SAN} 有效期 3650 天"

openssl req -x509 -nodes -days 3650 -newkey rsa:2048 \
  -keyout "${CERT_DIR}/privkey.pem" \
  -out "${CERT_DIR}/fullchain.pem" \
  -subj "/C=CN/O=GiftLedger/CN=${DOMAIN}" \
  -addext "subjectAltName=${SAN}" \
  -addext "basicConstraints=critical,CA:TRUE" \
  -addext "keyUsage=critical,digitalSignature,keyEncipherment,keyCertSign" \
  -addext "extendedKeyUsage=serverAuth"

chmod 600 "${CERT_DIR}/privkey.pem"
chmod 644 "${CERT_DIR}/fullchain.pem"

echo "完成："
echo "  证书：${CERT_DIR}/fullchain.pem"
echo "  私钥：${CERT_DIR}/privkey.pem"
echo "重启 nginx 容器生效：docker compose restart nginx"
