#!/bin/sh
# 容器启动入口：自签名证书缺失时自动生成，再前台启动 nginx
set -e

CERT_DIR="/etc/nginx/cert"
FULLCHAIN="${CERT_DIR}/fullchain.pem"
PRIVKEY="${CERT_DIR}/privkey.pem"

# 证书里的域名/标识；不填时用通用名，浏览器仍会提示"不受信任"，属自签名固有行为
DOMAIN="${DOMAIN:-gift-ledger.local}"
EXTRA_IP="${SERVER_IP:-}"

mkdir -p "${CERT_DIR}"

if [ ! -f "${FULLCHAIN}" ] || [ ! -f "${PRIVKEY}" ]; then
    echo "[cert] 未找到证书，开始生成自签名证书：CN=${DOMAIN}"

    # 现代浏览器只认 subjectAltName，不认 CN，必须显式写入 SAN
    SAN="DNS:${DOMAIN},IP:127.0.0.1"
    if [ -n "${EXTRA_IP}" ]; then
        SAN="${SAN},IP:${EXTRA_IP}"
    fi

    openssl req -x509 -nodes -days 3650 -newkey rsa:2048 \
        -keyout "${PRIVKEY}" \
        -out "${FULLCHAIN}" \
        -subj "/C=CN/O=GiftLedger/CN=${DOMAIN}" \
        -addext "subjectAltName=${SAN}" \
        -addext "basicConstraints=critical,CA:TRUE" \
        -addext "keyUsage=critical,digitalSignature,keyEncipherment,keyCertSign" \
        -addext "extendedKeyUsage=serverAuth"

    chmod 600 "${PRIVKEY}"
    chmod 644 "${FULLCHAIN}"
    echo "[cert] 生成完成：${FULLCHAIN}"
else
    echo "[cert] 使用已有证书：${FULLCHAIN}"
fi

echo "[nginx] 启动 HTTPS 服务（容器 443，宿主 60020）"
exec nginx -g "daemon off;"
