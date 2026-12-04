# syntax=docker/dockerfile:1
# ---------- Build de l'application React (Vite)
FROM node:22-alpine AS build
WORKDIR /app
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
# URL de l'API Gateway vue par le NAVIGATEUR (donc localhost, pas le nom du conteneur)
ARG VITE_API_URL=http://localhost:8888
ENV VITE_API_URL=$VITE_API_URL
RUN npm run build

# ---------- Service des fichiers statiques
FROM nginx:1.27-alpine
COPY frontend/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 3000
