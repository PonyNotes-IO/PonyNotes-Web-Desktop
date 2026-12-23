package com.ruoyi.web.service.impl;

import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.system.service.ISysPaymentService;
import com.ruoyi.xmbj.api.Urls;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.AbstractClientHttpRequest;
import org.springframework.http.client.ClientHttpResponse;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/** Offline check: only the authenticated Cloud UUID can reach the payment query. */
public class PaymentIdentityCheck {
    private static final String USER = "48f922aa-39ed-4356-942d-000000000001";
    private static final String DATA = "\"data\":{\"uuid\":\"" + USER + "\"}";

    public static void main(String[] args) throws Exception {
        check(200, "{\"code\":0," + DATA + "}", 0);
        check(200, "{\"code\":0," + DATA + "}", 0, "https://cloud.test/tenant/", "Bearer offline-test");
        check(200, "{\"code\":0," + DATA + "}", 401, Urls.API_HOST, "Bearer ");
        check(200, "{\"code\":0," + DATA + "}", 401, Urls.API_HOST, "Bearer Bearer offline-test");
        check(401, "denied", 401);
        check(200, "{\"code\":1024," + DATA + "}", 401);
        check(200, "{\"code\":0,\"data\":{\"uuid\":\"invalid\"}}", 502);
        check(200, "{" + DATA + "}", 502);
        check(503, "offline", 502);
        System.out.println("Payment identity checks passed");
    }

    private static void check(int status, String body, int expectedError) throws Exception {
        check(status, body, expectedError, Urls.API_HOST, "offline-test");
    }

    private static void check(int status, String body, int expectedError, String cloudUrl, String token) throws Exception {
        PaymentIdentity identity = new PaymentIdentity((uri, method) -> new AbstractClientHttpRequest() {
            public URI getURI() { return uri; }
            public String getMethodValue() { return method.name(); }
            protected OutputStream getBodyInternal(HttpHeaders headers) { return new ByteArrayOutputStream(); }
            protected ClientHttpResponse executeInternal(HttpHeaders headers) {
                if (!uri.toString().equals(cloudUrl.replaceAll("/+$", "") + "/api/user/profile") || method != HttpMethod.GET
                        || !"Bearer offline-test".equals(headers.getFirst(HttpHeaders.AUTHORIZATION))) {
                    throw new AssertionError("Wrong profile request");
                }
                return new ClientHttpResponse() {
                    public HttpStatus getStatusCode() { return HttpStatus.valueOf(status); }
                    public int getRawStatusCode() { return status; }
                    public String getStatusText() { return getStatusCode().getReasonPhrase(); }
                    public HttpHeaders getHeaders() {
                        HttpHeaders response = new HttpHeaders();
                        response.setContentType(MediaType.APPLICATION_JSON);
                        return response;
                    }
                    public InputStream getBody() { return new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)); }
                    public void close() { }
                };
            }
        }, cloudUrl);
        PaymentServiceImpl service = new PaymentServiceImpl();
        set(service, "paymentIdentity", identity);
        int[] reads = {0};
        set(service, "paymentService", Proxy.newProxyInstance(ISysPaymentService.class.getClassLoader(),
                new Class<?>[]{ISysPaymentService.class}, (proxy, method, values) -> {
                    if (!method.getName().equals("myPaymentList") || !USER.equals(values[0])) {
                        throw new AssertionError("Wrong account");
                    }
                    reads[0]++;
                    return Collections.emptyList();
                }));
        try {
            service.myPaymentList(token);
            if (expectedError != 0 || reads[0] != 1) throw new AssertionError("Unexpected payment query");
        } catch (ServiceException e) {
            if (e.getCode() != expectedError || reads[0] != 0) throw new AssertionError(e);
        }
    }

    private static void set(PaymentServiceImpl service, String name, Object value) throws Exception {
        Field field = PaymentServiceImpl.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(service, value);
    }
}
