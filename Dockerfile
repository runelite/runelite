# syntax=docker/dockerfile:1

# Runtime image for the RuneLite client.
#
# The image packages the shaded client jar produced by the Gradle build, so build that first:
#   ./ci/build.sh :client:shadowJar
#   docker build -t runelite .
#
# RuneLite is a desktop (Swing/OpenGL) application, so the container needs a display, e.g. on Linux:
#   docker run --rm -e DISPLAY -v /tmp/.X11-unix:/tmp/.X11-unix runelite

FROM eclipse-temurin:11-jre

# apply security updates the base image may not have picked up yet,
# then install the native libraries required by AWT/Swing and the GPU plugin
RUN apt-get update \
    && apt-get upgrade -y \
    && apt-get install -y --no-install-recommends \
        fontconfig \
        libgl1 \
        libxext6 \
        libxi6 \
        libxrender1 \
        libxtst6 \
    && rm -rf /var/lib/apt/lists/*

RUN useradd --create-home --uid 10001 runelite

COPY runelite-client/build/libs/client-*-shaded.jar /opt/runelite/runelite.jar

USER runelite
WORKDIR /home/runelite

ENTRYPOINT ["java", "-jar", "/opt/runelite/runelite.jar"]
