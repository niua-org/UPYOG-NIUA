package org.upyog.family.support;

import java.net.Socket;

/**
 * Probes whether optional local infrastructure for integration-style Spring Boot tests is reachable.
 */
public final class IntegrationInfrastructure {

    private IntegrationInfrastructure() {
    }

  public static boolean isPostgresAvailable() {
    return isPortOpen("127.0.0.1", 5432);
  }

  public static boolean isRedisAvailable() {
    return isPortOpen("127.0.0.1", 6379);
  }

  public static boolean isStartupInfrastructureAvailable() {
    return isPostgresAvailable() && isRedisAvailable();
  }

  private static boolean isPortOpen(String host, int port) {
    try (Socket socket = new Socket(host, port)) {
      return socket.isConnected();
    } catch (Exception ignored) {
      return false;
    }
  }
}