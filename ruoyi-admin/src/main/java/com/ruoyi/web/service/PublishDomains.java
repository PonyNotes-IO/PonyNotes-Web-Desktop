package com.ruoyi.web.service;

import java.util.Locale;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.regex.Pattern;

import com.ruoyi.system.domain.SysConfig;

/** 系统参数中每组仅接受完整主机名，不允许通配符、协议、路径或端口。 */
public final class PublishDomains
{
    public static final String PREFIX = "publish.links.";
    public static final String TRUSTED = PREFIX + "trusted.";
    public static final String BLOCKED = PREFIX + "blocked.";
    private static final Pattern HOST = Pattern.compile("(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z][a-z0-9-]{1,62}");

    private PublishDomains() {}

    public static Set<String> parse(String value)
    {
        Set<String> hosts = new LinkedHashSet<>();
        if ("-".equals(value.trim())) return hosts;
        for (String entry : value.split("[,，;；\\s]+"))
        {
            if (entry.isEmpty()) continue;
            String host = entry.toLowerCase(Locale.ROOT);
            if (host.length() > 253 || !HOST.matcher(host).matches())
            {
                throw new IllegalArgumentException("请填写完整域名，如 blog.csdn.net；多个域名用逗号分隔，清空请填 -");
            }
            hosts.add(host);
        }
        if (hosts.isEmpty()) throw new IllegalArgumentException("清空域名组请填 -");
        return hosts;
    }

    public static String validate(SysConfig row)
    {
        String key = row.getConfigKey();
        if (!key.startsWith(PREFIX)) return null;
        if (!key.matches("publish\\.links\\.(trusted|blocked)\\.[a-zA-Z0-9_-]+"))
        {
            return "键名应为 publish.links.trusted.分组名 或 publish.links.blocked.分组名，分组名使用英文、数字、横线或下划线";
        }
        try { parse(row.getConfigValue()); }
        catch (IllegalArgumentException e) { return e.getMessage(); }
        return null;
    }
}
