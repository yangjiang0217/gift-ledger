#!/bin/sh
# 自签名证书生成脚本（在宿主机执行，一次性）
# 用法：./nginx/gen-cert.sh 域名[,域名2...] [IP[,IP2...]]
# 例：  ./nginx/gen-cert.sh b760m.local,b760m 10.50.0.121,10.0.0.121

set -e

DOMAINS="$1"
EXTRA_IPS="$2"

if [ -z "${DOMAINS}" ]; then
  echo "用法：$0 域名[,域名2...] [IP[,IP2...]]"
  echo "例：  $0 b760m.local,b760m 10.50.0.121,10.0.0.121"
  exit 1
fi

CN="${DOMAINS%%,*}"
CERT_DIR="$(cd "$(dirname "$0")" && pwd)/cert"
mkdir -p "${CERT_DIR}"

# 必须带 subjectAltName，否则现代浏览器（Chrome/Edge/Safari）不认 CN，直接报证书无效
SAN=""
for d in $(echo "${DOMAINS}" | tr ',' ' '); do
  if [ -n "$d" ]; then
    SAN="${SAN:+${SAN},}DNS:${d}"
  fi
done
SAN="${SAN},IP:127.0.0.1"
for ip in $(echo "${EXTRA_IPS}" | tr ',' ' '); do
  if [ -n "$ip" ]; then
    SAN="${SAN},IP:${ip}"
  fi
done

echo "生成自签名证书：CN=${CN} SAN=${SAN} 有效期 3650 天"

openssl req -x509 -nodes -days 3650 -newkey rsa:2048 \
  -keyout "${CERT_DIR}/privkey.pem" \
  -out "${CERT_DIR}/fullchain.pem" \
  -subj "/C=CN/O=GiftLedger/CN=${CN}" \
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
