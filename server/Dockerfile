# EcoQuest online server. Build from the repository root (render.yaml does this):
#   docker build -f server/Dockerfile -t ecoquest-server .
# It reuses the game's account rules (src/com/ecoquest/data) and JSON helper (src/com/ecoquest/net).

FROM eclipse-temurin:21-jdk AS build
WORKDIR /build

# PostgreSQL JDBC driver, checked against its published hash so a tampered download fails the build.
ARG PGJDBC_VERSION=42.7.15
ARG PGJDBC_SHA256=9776fca62dfc84f312d5c1aff9791f6f3cf56d518a8eca4a3a8dca7a95ef8881
ADD https://repo1.maven.org/maven2/org/postgresql/postgresql/${PGJDBC_VERSION}/postgresql-${PGJDBC_VERSION}.jar lib/postgresql.jar
# ADD saves remote files readable by root only; the server runs as a normal user.
RUN echo "${PGJDBC_SHA256}  lib/postgresql.jar" | sha256sum -c - && chmod 644 lib/postgresql.jar

COPY server/src server/src
COPY src/com/ecoquest/data src/com/ecoquest/data
COPY src/com/ecoquest/net src/com/ecoquest/net
RUN javac --release 21 -encoding UTF-8 -d out -cp lib/postgresql.jar -sourcepath server/src:src \
        server/src/com/ecoquest/server/EcoQuestServer.java

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/out out
COPY --from=build /build/lib/postgresql.jar lib/postgresql.jar
RUN useradd --system --no-create-home ecoquest
USER ecoquest

# Render's free instance has 512 MB of memory; keep the heap well under it.
ENV JAVA_OPTS="-Xmx256m -XX:+UseSerialGC -XX:TieredStopAtLevel=1"
EXPOSE 8080
CMD ["sh", "-c", "exec java $JAVA_OPTS -cp out:lib/postgresql.jar com.ecoquest.server.EcoQuestServer"]
