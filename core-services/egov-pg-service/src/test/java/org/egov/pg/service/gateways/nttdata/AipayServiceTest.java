package org.egov.pg.service.gateways.nttdata;

import com.sun.net.httpserver.HttpServer;
import org.junit.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;

public class AipayServiceTest {

    @Test
    public void privateConstructorCoverageTest() throws Exception {
        var constructor = AipayService.class.getDeclaredConstructor();
        assertNotNull(constructor);
        constructor.setAccessible(true);
        assertNotNull(constructor.newInstance());
    }

    @Test
    public void getAtomTokenIdHandlesUnreachableHostTest() {
        String result = AipayService.getAtomTokenId("317156", "enc", "http://127.0.0.1:1/");
        assertEquals("", result);
    }

    @Test
    public void getTransactionStatusHandlesUnreachableHostTest() {
        String result = AipayService.getTransactionStatus("317156", "enc", "http://127.0.0.1:1/");
        assertEquals("", result);
    }

    @Test
    public void getCertificateSkippedRestObjectTest() throws Exception {
        assertNotNull(AipayService.getCertificateSkippedRestObject());
    }

    @Test
    public void getAtomTokenIdReturnsServerBodyTest() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/", exchange -> {
            byte[] body = "merchId=x&encData=y".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
            String result = AipayService.getAtomTokenId("317156", "enc", url);
            assertEquals("merchId=x&encData=y", result);
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void processRefundHandlesUnreachableHostTest() {
        assertEquals("", AipayService.processRefund("317156", "enc", "http://127.0.0.1:1/"));
    }

    @Test
    public void processRefundMalformedUriReturnsEmptyTest() {
        assertEquals("", AipayService.processRefund("317156", "enc", "://bad-uri"));
    }

    @Test
    public void getTransactionStatusReturnsServerBodyTest() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/", exchange -> {
            byte[] body = "encData=abc&merchId=317156".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
            String result = AipayService.getTransactionStatus("317156", "enc", url);
            assertEquals("encData=abc&merchId=317156", result);
        } finally {
            server.stop(0);
        }
    }
}