package dev.musicbridge.fancymenu.smtc;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Collects what one class writes into the log until it is closed. */
public final class TestLog implements AutoCloseable {

    public final List<String> messages = new CopyOnWriteArrayList<>();
    private final Logger logger;
    private final AbstractAppender appender = new AbstractAppender("test", null, null, true, Property.EMPTY_ARRAY) {
        @Override
        public void append(LogEvent event) {
            messages.add(event.getMessage().getFormattedMessage());
        }
    };

    public TestLog(Class<?> source) {
        this.logger = (Logger) LogManager.getLogger(source);
        this.appender.start();
        this.logger.addAppender(this.appender);
    }

    @Override
    public void close() {
        this.logger.removeAppender(this.appender);
        this.appender.stop();
    }
}
