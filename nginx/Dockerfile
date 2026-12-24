FROM nginx:alpine

# openssl 用于容器内生成自签名证书；curl 供健康检查使用
RUN apk add --no-cache openssl curl tzdata \
    && cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime \
    && echo "Asia/Shanghai" > /etc/timezone

COPY start.sh /start.sh
RUN chmod +x /start.sh

EXPOSE 443

CMD ["/start.sh"]
