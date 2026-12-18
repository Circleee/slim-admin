# SlimAdmin 前端运行态瘦镜像（本地先通过 pnpm build 生成 dist 后再构建）
# 构建上下文为 docker/ 目录，以便同时打包 web/dist 与 nginx/default.conf
FROM nginx:1.27-alpine

ENV TZ=Asia/Shanghai

COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY web/dist /usr/share/nginx/html

EXPOSE 80

HEALTHCHECK --interval=15s --timeout=3s --start-period=10s --retries=3 \
    CMD wget -qO- http://127.0.0.1/healthz >/dev/null 2>&1 || exit 1

CMD ["nginx", "-g", "daemon off;"]
