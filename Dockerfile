FROM golang:1.23-bookworm AS build

RUN apt-get update && apt-get install -y --no-install-recommends cmake g++ && rm -rf /var/lib/apt/lists/*
WORKDIR /src
COPY . .
RUN cmake -S core-engine -B core-engine/build -DCMAKE_BUILD_TYPE=Release \
    && cmake --build core-engine/build --parallel 2
WORKDIR /src/backend/go
RUN go mod download \
    && go test ./... \
    && mkdir -p /out \
    && go build -trimpath -ldflags="-s -w" -o /out/telefam-api ./cmd/telefam-api \
    && cp /src/core-engine/build/libtelefam_engine.so /out/

FROM debian:bookworm-slim AS runtime
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 app \
    && useradd --system --uid 10001 --gid app --home-dir /nonexistent --shell /usr/sbin/nologin app
WORKDIR /app
COPY --from=build --chown=app:app /out/telefam-api /app/telefam-api
COPY --from=build --chown=app:app /out/libtelefam_engine.so /app/libtelefam_engine.so
USER app
ENV PORT=8080
EXPOSE 8080
CMD ["/app/telefam-api"]
