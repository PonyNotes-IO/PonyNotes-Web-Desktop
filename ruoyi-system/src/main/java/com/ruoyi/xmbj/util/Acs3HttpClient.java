package com.ruoyi.xmbj.util;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 阿里云 OpenAPI V3 签名（ACS3-HMAC-SHA256）的最小实现。
 *
 * <p>为什么自己写：项目里的 {@code aliyun-java-sdk-core 4.5.10} 只带 V1/V2 签名器
 * （HmacSHA1 / SHA256withRSA），而内容安全 2.0 的 {@code green-cip} 网关只认 V3。
 * 用 SDK 的 {@code CommonRequest} 走 ROA 会返回
 * {@code HTTP 400 Timestamp is mandatory for this action}。
 *
 * <p>而引入 {@code green20220302} SDK 需要 tea-openapi 0.3.10，与项目钉住的 0.2.5
 * 冲突（docmind 依赖它）。所以这里用 JDK 原生能力实现签名 + HTTP，零依赖。
 */
public final class Acs3HttpClient
{
    private static final String ALGORITHM = "ACS3-HMAC-SHA256";

    private static final DateTimeFormatter ACS_DATE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    private Acs3HttpClient()
    {
    }

    /** 调用结果 */
    public static final class Result
    {
        private final int status;

        private final String body;

        public Result(int status, String body)
        {
            this.status = status;
            this.body = body;
        }

        public int getStatus()
        {
            return status;
        }

        public String getBody()
        {
            return body;
        }
    }

    /**
     * 发起一次 V3 签名的 POST 请求。
     *
     * @param host     接入域名，如 green-cip.cn-shanghai.aliyuncs.com（不带 https://）
     * @param uri      请求路径，如 /green/2022-03-02/text/moderation
     * @param action   OpenAPI Action，如 TextModeration
     * @param version  OpenAPI 版本，如 2022-03-02
     * @param body     JSON 请求体
     */
    public static Result post(String host, String uri, String action, String version,
            String accessKeyId, String accessKeySecret, String body,
            int connectTimeout, int readTimeout) throws Exception
    {
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        String contentSha256 = sha256Hex(payload);
        String nonce = UUID.randomUUID().toString();
        String acsDate = ZonedDateTime.now(ZoneOffset.UTC).format(ACS_DATE);

        // 参与签名的请求头，key 必须小写且按字典序
        Map<String, String> headers = new TreeMap<>();
        headers.put("content-type", "application/json");
        headers.put("host", host);
        headers.put("x-acs-action", action);
        headers.put("x-acs-content-sha256", contentSha256);
        headers.put("x-acs-date", acsDate);
        headers.put("x-acs-signature-nonce", nonce);
        headers.put("x-acs-version", version);

        StringBuilder canonicalHeaders = new StringBuilder();
        StringBuilder signedHeaders = new StringBuilder();
        for (Map.Entry<String, String> e : headers.entrySet())
        {
            canonicalHeaders.append(e.getKey()).append(':').append(e.getValue().trim()).append('\n');
            if (signedHeaders.length() > 0)
            {
                signedHeaders.append(';');
            }
            signedHeaders.append(e.getKey());
        }

        String canonicalRequest = "POST\n"
                + uri + "\n"
                + "" + "\n"
                + canonicalHeaders + "\n"
                + signedHeaders + "\n"
                + contentSha256;
        String stringToSign = ALGORITHM + "\n" + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));
        String signature = hmacSha256Hex(accessKeySecret, stringToSign);

        String authorization = ALGORITHM
                + " Credential=" + accessKeyId
                + ",SignedHeaders=" + signedHeaders
                + ",Signature=" + signature;

        HttpURLConnection conn = (HttpURLConnection) new URL("https://" + host + uri).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(connectTimeout);
        conn.setReadTimeout(readTimeout);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("Host", host);
        conn.setRequestProperty("x-acs-action", action);
        conn.setRequestProperty("x-acs-content-sha256", contentSha256);
        conn.setRequestProperty("x-acs-date", acsDate);
        conn.setRequestProperty("x-acs-signature-nonce", nonce);
        conn.setRequestProperty("x-acs-version", version);
        conn.setRequestProperty("Authorization", authorization);

        try (OutputStream os = conn.getOutputStream())
        {
            os.write(payload);
            os.flush();
        }

        int status = conn.getResponseCode();
        InputStream is = status >= 200 && status < 300 ? conn.getInputStream() : conn.getErrorStream();
        String responseBody = "";
        if (is != null)
        {
            try (InputStream in = is)
            {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) != -1)
                {
                    bos.write(buf, 0, n);
                }
                responseBody = new String(bos.toByteArray(), StandardCharsets.UTF_8);
            }
        }
        conn.disconnect();
        return new Result(status, responseBody);
    }

    public static String sha256Hex(byte[] data) throws Exception
    {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return toHex(md.digest(data));
    }

    private static String hmacSha256Hex(String key, String data) throws Exception
    {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return toHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }

    private static String toHex(byte[] bytes)
    {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes)
        {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }
}
