FROM nginx:alpine

RUN apk add --no-cache curl bash
RUN curl https://get.acme.sh | sh

ENV PATH="/root/.acme.sh:${PATH}"

COPY start.sh /start.sh
RUN chmod +x /start.sh

CMD ["/start.sh"]
