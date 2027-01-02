package org.egov.user.smoke;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

final class ContractSmokeSupport {

    private ContractSmokeSupport() {
    }

    static Path moduleRoot() {
        Path cwd = Paths.get("").toAbsolutePath().normalize();
        if (Files.isDirectory(cwd.resolve("src/main/resources"))) {
            return cwd;
        }
        Path nested = cwd.resolve("core-services/egov-user");
        if (Files.isDirectory(nested.resolve("src/main/resources"))) {
            return nested;
        }
        throw new IllegalStateException("Cannot resolve egov-user module root from " + cwd);
    }

    static Path resolveBundledContract(Path moduleRoot) {
        Path inResources = moduleRoot.resolve("src/main/resources/egov-user-contract.yml");
        if (Files.isRegularFile(inResources)) {
            return inResources;
        }
        throw new IllegalStateException("Missing bundled contract at " + inResources);
    }

    static Path resolveDocsContract(Path moduleRoot) {
        Path docs = moduleRoot.getParent().resolve("docs/egov-user-contract.yml");
        if (Files.isRegularFile(docs)) {
            return docs.normalize();
        }
        return null;
    }

    static String readUtf8(Path path) throws IOException {
        return Files.readString(path);
    }
}