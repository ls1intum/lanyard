# One image: the application server serves the web client's static build and the API.

FROM node:26.14.0-alpine@sha256:454d0b047f8c94058fee4e5c4c05c6ff84eb61989321c334cbb6f343f295a9eb AS client
WORKDIR /client
RUN npm install --global --ignore-scripts pnpm@12.16.1
COPY client/package.json client/pnpm-lock.yaml client/pnpm-workspace.yaml ./
RUN pnpm install --frozen-lockfile --ignore-scripts
COPY client/ ./
# The web client shows the commit in its footer; the build context has no .git folder.
ARG GIT_COMMIT=unknown
RUN pnpm build

FROM eclipse-temurin:25-jdk@sha256:eb239215d8ac266fa3bee3a79b24274dcfb53ce7e762d24d2147685435b1aaec AS server
WORKDIR /server
COPY server/gradle gradle
COPY server/gradlew server/*.gradle.kts server/gradle.lockfile server/settings-gradle.lockfile ./
COPY server/src src
COPY --from=client /client/dist /client-dist
# The build context has no .git folder, so the commit comes in as an argument; the server records it at each start.
ARG GIT_COMMIT=unknown
RUN --mount=type=cache,target=/root/.gradle ./gradlew bootJar --no-daemon --warning-mode fail \
    -PwebClientDist=/client-dist -PgitCommit="$GIT_COMMIT"
RUN java -Djarmode=tools -jar build/libs/lanyard.jar extract --layers --destination /server/layers

# Only the executable JAR, for release downloads: docker buildx build --target jar --output type=local,dest=out .
FROM scratch AS jar
COPY --from=server /server/build/libs/lanyard.jar /lanyard.jar

FROM eclipse-temurin:25-jre@sha256:4ed132f6832e9804b123e89a849a7b4502756ae64a4ee08ebab939d9d5d0a9fa
WORKDIR /app
COPY --from=server /server/layers/dependencies/ ./
COPY --from=server /server/layers/spring-boot-loader/ ./
COPY --from=server /server/layers/snapshot-dependencies/ ./
COPY --from=server /server/layers/application/ ./
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/lanyard.jar"]
