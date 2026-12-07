FROM mcr.microsoft.com/playwright:v1.50.1-noble
WORKDIR /app
COPY package.json tsconfig.json ./
RUN npm install
COPY src ./src
RUN npm run build
EXPOSE 8090
CMD ["npm", "start"]
