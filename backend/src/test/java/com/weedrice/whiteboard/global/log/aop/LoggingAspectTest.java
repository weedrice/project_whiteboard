package com.weedrice.whiteboard.global.log.aop;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LoggingAspectTest {

    private final LoggingAspect aspect = new LoggingAspect();
    private final ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
    private final Logger logger = (Logger) LoggerFactory.getLogger(LoggingAspect.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Level previousLevel = logger.getLevel();
    private final boolean previousAdditivity = logger.isAdditive();

    @BeforeEach
    void captureDebugLogs() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/auth/path-value");
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/api/v1/auth/{id}");
        request.setQueryString("keyword=query-value");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        Signature signature = mock(Signature.class);
        doReturn(LoggingAspectTest.class).when(signature).getDeclaringType();
        when(signature.getName()).thenReturn("handler");
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.getArgs()).thenReturn(new Object[] { "cookie-value", "body-value" });
        appender.start();
        logger.setAdditive(false);
        logger.setLevel(Level.DEBUG);
        logger.addAppender(appender);
    }

    @AfterEach
    void restoreLogging() {
        RequestContextHolder.resetRequestAttributes();
        logger.detachAppender(appender);
        logger.setLevel(previousLevel);
        logger.setAdditive(previousAdditivity);
        appender.stop();
    }

    @Test
    void debugLogsIncludeOnlyRequestMetadata() throws Throwable {
        when(joinPoint.proceed()).thenReturn("response-value");

        assertThat(aspect.logControllerExecution(joinPoint)).isEqualTo("response-value");

        assertSafeDebugOutput();
        assertThat(appender.list.getLast().getFormattedMessage()).contains("[RES]", "GET /api/v1/auth/{id}");
    }

    @Test
    void debugLogsIncludeExceptionTypeOnlyAndRethrowOriginalFailure() throws Throwable {
        IllegalStateException failure = new IllegalStateException("exception-value");
        when(joinPoint.proceed()).thenThrow(failure);

        assertThatThrownBy(() -> aspect.logControllerExecution(joinPoint)).isSameAs(failure);

        assertSafeDebugOutput();
        assertThat(appender.list.getLast().getFormattedMessage()).contains("[ERR]", "IllegalStateException");
    }

    private void assertSafeDebugOutput() {
        assertThat(appender.list).hasSize(2).allSatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.DEBUG);
            assertThat(event.getFormattedMessage()).doesNotContain("cookie-value", "body-value", "query-value",
                    "path-value", "response-value", "exception-value");
            assertThat(event.getThrowableProxy()).isNull();
        });
        assertThat(appender.list.getFirst().getFormattedMessage())
                .contains("[REQ]", "GET /api/v1/auth/{id}", "LoggingAspectTest.handler()", "ArgCount: 2");
    }
}
