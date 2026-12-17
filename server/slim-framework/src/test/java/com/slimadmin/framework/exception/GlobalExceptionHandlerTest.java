package com.slimadmin.framework.exception;

import com.slimadmin.framework.i18n.I18nConfig.I18nHelper;
import com.slimadmin.framework.web.R;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler createHandler() {
        I18nHelper i18n = mock(I18nHelper.class);
        when(i18n.msg(anyString(), anyString())).thenAnswer(inv -> inv.getArgument(1));
        return new GlobalExceptionHandler(i18n);
    }

    @Test
    void asyncDisconnectAndTimeoutShouldReturnNullWithoutWritingJson() {
        GlobalExceptionHandler handler = createHandler();
        assertNull(handler.handleAsyncDisconnect(new AsyncRequestNotUsableException("aborted")));
        assertNull(handler.handleAsyncDisconnect(new AsyncRequestTimeoutException()));
    }

    @Test
    void ioExceptionOnSseOrClientAbortShouldReturnNull() {
        GlobalExceptionHandler handler = createHandler();
        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse resp = mock(HttpServletResponse.class);
        when(resp.getContentType()).thenReturn("text/event-stream;charset=UTF-8");

        assertNull(handler.handleIoException(
                new IOException("你的主机中的软件中止了一个已建立的连接。"), req, resp));

        HttpServletRequest normalReq = mock(HttpServletRequest.class);
        HttpServletResponse normalResp = mock(HttpServletResponse.class);
        assertNull(handler.handleIoException(new IOException("Broken pipe"), normalReq, normalResp));
    }

    @Test
    void nonClientAbortIoExceptionOnNormalRequestShouldReturnJson500() {
        GlobalExceptionHandler handler = createHandler();
        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse resp = mock(HttpServletResponse.class);
        when(req.getHeader(HttpHeaders.ACCEPT)).thenReturn(MediaType.APPLICATION_JSON_VALUE);

        ResponseEntity<?> entity = handler.handleIoException(new IOException("disk full"), req, resp);
        assertNotNull(entity);
        assertEquals(MediaType.APPLICATION_JSON, entity.getHeaders().getContentType());
        assertInstanceOf(R.class, entity.getBody());
        assertEquals(500, ((R<?>) entity.getBody()).getCode());
    }

    @Test
    void unknownExceptionOnCommittedSseResponseShouldReturnNull() {
        GlobalExceptionHandler handler = createHandler();
        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse resp = mock(HttpServletResponse.class);
        when(resp.isCommitted()).thenReturn(true);

        assertNull(handler.handleUnknown(new IllegalStateException("stream closed"), req, resp));
    }
}
