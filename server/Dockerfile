FROM node:24-slim
WORKDIR /app
ENV NODE_ENV=production DATABASE_PATH=/data/chess-king.db
COPY package.json package-lock.json ./
RUN npm ci --omit=dev
COPY index.js ./
COPY src ./src
RUN mkdir /data && chown node:node /data
USER node
# Mount a persistent disk here: it holds every account and token balance.
VOLUME /data
EXPOSE 8080
CMD ["node", "index.js"]
