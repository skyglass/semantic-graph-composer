# The workspace studio's image: its executable jar on a pinned Java runtime, run as a user without rights.
# Built by the installation test from target/; tag it with the studio's version for the chart's image.tag.
FROM docker.io/library/eclipse-temurin:21-jre-noble@sha256:c862c5db428391582017756c09c9940070d33932830a4f6cc37ac2785077b52e
COPY workspace-studio.jar /opt/workspace-studio/workspace-studio.jar
USER 1000
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/opt/workspace-studio/workspace-studio.jar"]
