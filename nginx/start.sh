#!/bin/bash
set -e

CERT_DIR="/etc/nginx/cert"
FULLCHAIN="${CERT_DIR}/fullchain.pem"
PRIVKEY="${CERT_DIR}/privkey.pem"

mkdir -p "${CERT_DIR}"

# 证书不存在时，通过 DNS 验证申请；不依赖 80 端口
if [ ! -f "${FULLCHAIN}" ] || [ ! -f "${PRIVKEY}" ]; then
  echo "证书不存在，开始 DNS 方式申请证书：${DOMAIN}"
  acme.sh --issue --dns dns_ali -d "${DOMAIN}" \
    --key-file "${PRIVKEY}" \
    --fullchain-file "${FULLCHAIN}"
fi

# 安装证书并设置续期钩子：续期成功后热加载 nginx
acme.sh --installcert -d "${DOMAIN}" \
  --key-file "${PRIVKEY}" \
  --fullchain-file "${FULLCHAIN}" \
  --reloadcmd "nginx -s reload"

# 前台启动 nginx
nginx -g "daemon off;"
