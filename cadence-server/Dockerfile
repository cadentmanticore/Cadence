# Deploys cadence-server to Koyeb, SnapDeploy or any Docker host. Only DATABASE_URL is required
# (Neon, Supabase and Prisma Postgres all work); tables are created on first use.
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN DATABASE_URL=postgres://build:build@localhost:5432/build npm run build

FROM node:22-alpine
WORKDIR /app
ENV NODE_ENV=production
COPY --from=build /app ./
EXPOSE 3000
CMD ["npm", "start"]
