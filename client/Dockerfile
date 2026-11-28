FROM node:26.13.1-alpine AS build
WORKDIR /app
RUN npm install --global --ignore-scripts pnpm@12.16.1
COPY package.json pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile --ignore-scripts
COPY . .
RUN pnpm build

FROM nginx:1.30-alpine
COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY nginx-lanyard.inc /etc/nginx/lanyard.inc
