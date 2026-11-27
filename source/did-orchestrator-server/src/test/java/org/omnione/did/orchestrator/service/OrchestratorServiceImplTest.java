package org.omnione.did.orchestrator.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.omnione.did.base.property.BlockchainProperties;
import org.omnione.did.base.property.DatabaseProperties;
import org.omnione.did.base.property.ServicesProperties;

import java.io.InputStream;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
            ServicesProperties services = new ServicesProperties();
            services.setServer(Map.of());
            services.setJarPath("/jars");
            BlockchainProperties properties = new BlockchainProperties();
            BlockchainProperties.LedgerService ledgerService = new BlockchainProperties.LedgerService();
            ledgerService.setJarPath("/jars");
            ledgerService.setFile("lss-test.jar");
            ledgerService.setPort(port);
            properties.setLedgerService(ledgerService);
            System.setProperty("user.dir", directory.toString());
            OrchestratorServiceImpl service = new OrchestratorServiceImpl(services, properties, new DatabaseProperties()) {
                @Override
                public String getServerIp() {
                    return "127.0.0.1";
                }
            };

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
