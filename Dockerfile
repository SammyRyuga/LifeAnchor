FROM debian:bookworm-slim AS whisper-build
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates curl cmake g++ make \
    && rm -rf /var/lib/apt/lists/*
RUN apt-get update && apt-get install -y --no-install-recommends git && rm -rf /var/lib/apt/lists/*

WORKDIR /src
RUN curl --fail --show-error --silent --location --retry 3 \
    https://codeload.github.com/ggml-org/whisper.cpp/tar.gz/refs/tags/v1.7.6 \
    | tar -xz --strip-components=1
RUN cmake -S . -B build -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF \
      -DGGML_NATIVE=OFF -DWHISPER_BUILD_TESTS=OFF \
    && cmake --build build --target whisper-server --parallel 3

FROM debian:bookworm-slim AS model
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates curl \
    && rm -rf /var/lib/apt/lists/*
RUN curl --fail --show-error --silent --location --retry 3 \
    "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.en.bin?download=true" \
    -o /base.en.bin \
    && echo "137c40403d78fd54d454da0f9bd998f78703390c  /base.en.bin" | sha1sum -c -

FROM debian:bookworm-slim AS speech
RUN apt-get update && apt-get install -y --no-install-recommends libgomp1 libstdc++6 \
    && rm -rf /var/lib/apt/lists/*
COPY --from=whisper-build /src/build/bin/whisper-server /usr/local/bin/whisper-server
COPY --from=model /base.en.bin /models/base.en.bin
USER nobody
ENTRYPOINT ["whisper-server", "--host", "0.0.0.0", "--port", "8080", "--model", "/models/base.en.bin", "--language", "en", "--no-gpu", "--threads", "3", "--no-context", "--suppress-nst"]

FROM node:22-bookworm-slim AS web
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg espeak-ng \
    && rm -rf /var/lib/apt/lists/* \
    && mkdir /data && chown node:node /data
WORKDIR /app
COPY app/ ./
COPY site/ /site/
USER node
CMD ["node", "server.mjs"]
