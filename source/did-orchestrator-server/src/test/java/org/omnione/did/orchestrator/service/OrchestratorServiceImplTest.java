package org.omnione.did.orchestrator.service;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.omnione.did.base.property.BlockchainProperties;
import org.omnione.did.base.property.DatabaseProperties;
import org.omnione.did.base.property.ServicesProperties;

import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class OrchestratorServiceImplTest {
    private static final String LSS_JAR = "/srv/orchestrator/jars/LSS/did-ledger-service-server-3.0.0.jar";

    @Test
    void identifiesOnlyTheConfiguredLedgerServiceProcess() {
        assertTrue(OrchestratorServiceImpl.isLedgerServiceCommand(
                new String[]{"-jar", LSS_JAR, "--server.port=8098"}, LSS_JAR, "8098"));
        assertFalse(OrchestratorServiceImpl.isLedgerServiceCommand(
                new String[]{"-jar", "/srv/orchestrator/jars/Issuer/did-issuer-server-3.0.0.jar", "--server.port=8098"},
                LSS_JAR, "8098"));
        assertFalse(OrchestratorServiceImpl.isLedgerServiceCommand(
                new String[]{"-jar", LSS_JAR, "--server.port=8091"}, LSS_JAR, "8098"));
        assertFalse(OrchestratorServiceImpl.isLedgerServiceCommand(
                new String[]{"-Djar=" + LSS_JAR, "--server.port=8098"}, LSS_JAR, "8098"));
    }

    private OrchestratorServiceImpl ledgerService(int port) {
        ServicesProperties services = new ServicesProperties();
        services.setServer(Map.of());
        services.setJarPath("/jars");
        BlockchainProperties properties = new BlockchainProperties();
        BlockchainProperties.LedgerService ledgerService = new BlockchainProperties.LedgerService();
        ledgerService.setJarPath("/jars");
        ledgerService.setFile("lss-test.jar");
        ledgerService.setPort(port);
        properties.setLedgerService(ledgerService);
        return new OrchestratorServiceImpl(services, properties, new DatabaseProperties()) {
            @Override
            public String getServerIp() {
                return "127.0.0.1";
            }
        };
    }

    @Test
    void reportsUpWhenLedgerServiceBecomesHealthy(@TempDir Path directory) throws Exception {
        Files.createDirectories(directory.resolve("jars"));
        Path scripts = Files.createDirectories(directory.resolve("shells/LSS"));
        Files.writeString(scripts.resolve("start.sh"), "exit 0\n");

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/actuator/health", exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders(200, -1);
            }
        });
        server.start();
        String previousUserDir = System.getProperty("user.dir");
        try (var driver = mockStatic(DriverManager.class)) {
            Connection connection = mock(Connection.class);
            PreparedStatement statement = mock(PreparedStatement.class);
            ResultSet result = mock(ResultSet.class);
            driver.when(() -> DriverManager.getConnection("jdbc:postgresql://localhost:0/postgres", null, null))
                    .thenReturn(connection);
            when(connection.prepareStatement(anyString())).thenReturn(statement);
            when(statement.executeQuery()).thenReturn(result);
            when(result.next()).thenReturn(true);

            System.setProperty("user.dir", directory.toString());
            OrchestratorServiceImpl service = ledgerService(server.getAddress().getPort());
            assertEquals("UP", service.requestStartupLedgerService().getStatus());
        } finally {
            System.setProperty("user.dir", previousUserDir);
            server.stop(0);
        }
    }

    @Test
    void stopsTheManagedLedgerServiceProcess(@TempDir Path directory) throws Exception {
        Path jar = directory.resolve("jars/LSS/lss-test.jar");
        Files.createDirectories(jar.getParent());
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, SleepingLedgerService.class.getName());
        String className = SleepingLedgerService.class.getName().replace('.', '/') + ".class";
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar), manifest);
             InputStream source = getClass().getClassLoader().getResourceAsStream(className)) {
            output.putNextEntry(new JarEntry(className));
            source.transferTo(output);
            output.closeEntry();
        }

        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", jar.toString(), "--server.port=" + port).start();
        String previousUserDir = System.getProperty("user.dir");
        try {
            System.setProperty("user.dir", directory.toString());
            OrchestratorServiceImpl service = ledgerService(port);
            assertEquals("DOWN", service.requestShutdownLedgerService().getStatus());
            assertFalse(process.isAlive());
        } finally {
            System.setProperty("user.dir", previousUserDir);
            if (process.isAlive()) {
                process.destroyForcibly();
            }
            process.waitFor();
        }
    }

    public static class SleepingLedgerService {
        public static void main(String[] args) throws InterruptedException {
            Thread.sleep(30_000);
        }
    }
}
