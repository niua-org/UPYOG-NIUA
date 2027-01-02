package org.egov.core.smoke.support;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;
import java.util.logging.StreamHandler;

/** Collects {@link java.util.logging} output from a single logger during tests. */
final class JulLogCapture {

    private JulLogCapture() {
    }

    static String run(Logger logger, Runnable action) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        Handler handler = new StreamHandler(buffer, new SimpleFormatter()) {
            @Override
            public synchronized void publish(LogRecord record) {
                super.publish(record);
                flush();
            }
        };
        handler.setLevel(Level.ALL);
        Level previousLevel = logger.getLevel();
        logger.setLevel(Level.ALL);
        logger.addHandler(handler);
        try {
            action.run();
            handler.flush();
            return buffer.toString(StandardCharsets.UTF_8);
        } finally {
            logger.removeHandler(handler);
            logger.setLevel(previousLevel);
        }
    }
}