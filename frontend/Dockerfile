# Stage 1: Build Angular application
FROM node:24-alpine AS builder

WORKDIR /app

COPY package*.json ./
RUN npm ci

COPY . .
RUN npm run build -- --configuration=production

# Stage 2: Serve with Nginx (non-root)
FROM nginx:1.27-alpine AS runner

# Create dedicated non-root user
RUN addgroup -g 1001 -S appuser && adduser -u 1001 -S appuser -G appuser

# Copy custom Nginx configuration
COPY nginx.conf /etc/nginx/conf.d/default.conf

# Copy compiled application assets
COPY --from=builder /app/dist/truelabel-web/browser /usr/share/nginx/html

# Copy and set entrypoint script
COPY docker-entrypoint.sh /docker-entrypoint.sh
RUN chmod +x /docker-entrypoint.sh

# Permissions for non-root execution
RUN touch /var/run/nginx.pid && \
    chown -R appuser:appuser /usr/share/nginx/html /var/cache/nginx /var/log/nginx /var/run/nginx.pid /etc/nginx/conf.d

USER appuser

EXPOSE 8080

ENTRYPOINT ["/docker-entrypoint.sh"]
CMD ["nginx", "-g", "daemon off;"]
