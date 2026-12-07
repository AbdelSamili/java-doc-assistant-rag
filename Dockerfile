# Backend Spring Boot (et ingestion, même image). Construction en deux étapes :
#   1. build Maven (JDK 21), tests exclus : ils tournent dans « mvn clean verify » et dans la CI ;
#   2. image d'exécution JRE 21, utilisateur non root.
# Le corpus, l'index et les modèles ONNX (data/) ne sont JAMAIS copiés dans l'image : docker-compose.yml les monte
# en volume (voir .dockerignore).

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package \
    && cp target/java-doc-assistant-*.jar /build/app.jar

# JRE Ubuntu (glibc) : ONNX Runtime et les tokenizers DJL embarquent des bibliothèques natives glibc (pas d'Alpine).
FROM eclipse-temurin:21-jre
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 app \
    && useradd --system --uid 10001 --gid app --create-home --home-dir /home/app app \
    && mkdir -p /app/data /app/cache \
    && chown -R app:app /app/cache
WORKDIR /app
COPY --from=build --chown=app:app /build/app.jar /app/app.jar
USER app
# HOME inscriptible : DJL y extrait sa bibliothèque native de tokenizer (~/.djl.ai).
ENV HOME=/home/app \
    GENERATION_CACHE_DIR=/app/cache \
    JAVA_OPTS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
