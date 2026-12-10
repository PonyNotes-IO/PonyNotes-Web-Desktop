package com.ruoyi.web.util;

import com.ruoyi.common.utils.StringUtils;

import javax.servlet.http.HttpServletRequest;

/**
 * 限流用的客户端 IP 解析。
 *
 * 为什么不用 IpUtils.getIpAddr：
 * 若依的 IpUtils 优先读 X-Forwarded-For，并取逗号分隔里的**第一个**。
 * 而本项目的 nginx 是 `proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;`（追加语义），
 * 客户端自己带一条 `X-Forwarded-For: 1.2.3.4` 就会被追加到最左边，
 * IpUtils 会把伪造值当成真实来源，ip 维度限流形同虚设。
 *
 * nginx 同时写了 `proxy_set_header X-Real-IP $remote_addr;`（覆盖语义，客户端伪造会被冲掉），
 * 所以这里以 X-Real-IP 为准，缺失时退回 remoteAddr（本地直连、或未经过 nginx 的场景）。
 */
public class ClientIpUtils
{
    private ClientIpUtils()
    {
    }

    public static String resolve(HttpServletRequest request)
    {
        if (request == null)
        {
            return "unknown";
        }
        String realIp = request.getHeader("X-Real-IP");
        if (StringUtils.isNotEmpty(realIp) && !"unknown".equalsIgnoreCase(realIp))
        {
            return realIp.trim();
        }
        String remote = request.getRemoteAddr();
        if ("0:0:0:0:0:0:0:1".equals(remote))
        {
            return "127.0.0.1";
        }
        return remote == null ? "unknown" : remote;
    }
}
