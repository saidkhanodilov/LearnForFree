# ---- build: C++ inspector + Spring Boot jar --------------------------------
FROM eclipse-temurin:25-jdk AS build
RUN apt-get update && apt-get install -y --no-install-recommends cmake g++ make && rm -rf /var/lib/apt/lists/*
WORKDIR /src

COPY native native
RUN cmake -S native -B native/build -DCMAKE_BUILD_TYPE=Release \
      -DCMAKE_EXE_LINKER_FLAGS="-static-libstdc++ -static-libgcc" \
 && cmake --build native/build \
 && (cd native/build && ctest --output-on-failure)

COPY backend/gradlew backend/settings.gradle backend/build.gradle backend/
COPY backend/gradle backend/gradle
RUN cd backend && ./gradlew --no-daemon dependencies > /dev/null
COPY backend/src backend/src
RUN cd backend && ./gradlew --no-daemon bootJar

# ---- runtime ----------------------------------------------------------------
FROM eclipse-temurin:25-jre
RUN useradd --system --uid 10001 lff
WORKDIR /app
COPY --from=build /src/native/build/lff-inspect /app/lff-inspect
COPY --from=build /src/backend/build/libs/learnforfree-1.0.0.jar /app/app.jar
ENV LFF_INSPECTOR_PATH=/app/lff-inspect \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
USER lff
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
