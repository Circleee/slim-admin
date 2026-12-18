# SlimAdmin 后端运行态瘦镜像（本地先通过 mvn package 打包生成 app.jar 后再构建）
FROM eclipse-temurin:17-jre-jammy

ENV TZ=Asia/Shanghai \
    LANG=C.UTF-8 \
    JDK_JAVA_OPTIONS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

WORKDIR /app

# 创建非 root 运行用户，并预先准备好本地附件与 Debezium CDC 位点持久化目录
RUN groupadd -r -g 1001 slim \
    && useradd -r -u 1001 -g slim -d /app -s /usr/sbin/nologin slim \
    && mkdir -p /app/uploads /app/data/cdc \
    && chown -R slim:slim /app

COPY --chown=slim:slim app.jar /app/app.jar

USER slim

EXPOSE 2929

HEALTHCHECK --interval=15s --timeout=5s --start-period=45s --retries=5 \
    CMD curl -fsS http://127.0.0.1:2929/api/actuator/health >/dev/null || exit 1

# 使用 exec 数组形式确保 docker stop 发送的 SIGTERM 直达 Java 进程，触发 Spring Boot 优雅停机
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
