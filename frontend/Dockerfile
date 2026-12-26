# Build the React app, then serve the static files with nginx (DEP-M: the frontend is Dockerized
# and runs separately from the backend).
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN VITE_API_BASE_URL=/api VITE_USE_MOCKS=false npm run build

# nginx.conf uses upstream DNS re-resolution. Refresh the multi-platform digest with each patch upgrade.
FROM nginx:1.30-alpine@sha256:83cc137be6094da4a311e2882a048eb15d463ff06250f4c05dd611d27468bdce
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
