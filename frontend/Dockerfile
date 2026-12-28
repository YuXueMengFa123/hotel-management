ARG NODE_IMAGE=docker.m.daocloud.io/library/node:22-bookworm-slim
ARG NGINX_IMAGE=docker.m.daocloud.io/library/nginx:alpine

FROM ${NODE_IMAGE} AS build

ARG NPM_REGISTRY=https://registry.npmmirror.com
WORKDIR /app

ENV NPM_CONFIG_REGISTRY=${NPM_REGISTRY} \
    NPM_CONFIG_AUDIT=false \
    NPM_CONFIG_FUND=false

# package-lock.json is currently ignored by the frontend .gitignore, so use
# npm install. Keep this stage self-contained for local Docker builds.
COPY package.json ./
RUN npm install

COPY . .
RUN npm run build:prod

FROM ${NGINX_IMAGE}

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 80
