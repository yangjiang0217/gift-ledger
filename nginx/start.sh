#!/bin/sh
# 容器启动入口：自签名证书缺失时自动生成，再前台启动 nginx
set -e

CERT_DIR="/etc/nginx/cert"
FULLCHAIN="${CERT_DIR}/fullchain.pem"
PRIVKEY="${CERT_DIR}/privkey.pem"

# 证书里的域名/标识；不填时用通用名，浏览器仍会提示"不受信任"，属自签名固有行为
# 可写多个域名，逗号分隔（如 b760m.local,b760m），全部写进 SAN，CN 取第一个
DOMAINS="${DOMAIN:-gift-ledger.local}"
# 可写多个地址，逗号或空格分隔（如 10.50.0.121,10.0.0.121），逐个写进 SAN
EXTRA_IPS="${SERVER_IP:-}"
CN="${DOMAINS%%,*}"

mkdir -p "${CERT_DIR}"

if [ ! -f "${FULLCHAIN}" ] || [ ! -f "${PRIVKEY}" ]; then
    echo "[cert] 未找到证书，开始生成自签名证书：CN=${CN}"

    # 现代浏览器只认 subjectAltName，不认 CN，必须显式写入 SAN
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
    echo "[cert] SAN=${SAN}"

    openssl req -x509 -nodes -days 3650 -newkey rsa:2048 \
        -keyout "${PRIVKEY}" \
        -out "${FULLCHAIN}" \
        -subj "/C=CN/O=GiftLedger/CN=${CN}" \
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
