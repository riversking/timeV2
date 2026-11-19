FROM eclipse-temurin:25-jre

WORKDIR /app
RUN useradd --system --create-home --uid 10001 appuser

COPY build/libs/ /app/libs/
RUN cp /app/libs/*.jar /app/app.jar && rm -rf /app/libs && chown -R appuser:appuser /app

USER appuser
ENV TZ=Asia/Shanghai
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError"

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
