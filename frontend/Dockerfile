# syntax=docker/dockerfile:1
# Web server khi deploy: build giao diện rồi phục vụ bằng Caddy (cấu hình: deploy/Caddyfile).

FROM node:22-alpine AS build
WORKDIR /workspace
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM caddy:2.10-alpine
COPY --from=build /workspace/dist /srv
