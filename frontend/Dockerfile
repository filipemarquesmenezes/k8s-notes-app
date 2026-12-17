FROM nginx:1.27-alpine

ENV BACKEND_URL=http://notes-api:8080
ENV NGINX_ENVSUBST_FILTER=^BACKEND_URL$

COPY default.conf.template /etc/nginx/templates/default.conf.template
COPY index.html styles.css app.js /usr/share/nginx/html/

EXPOSE 8080
