package com.ruoyi.framework.config;

import java.util.HashMap;
import java.util.Map;
import javax.servlet.Filter;
import javax.servlet.Servlet;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import com.alibaba.druid.support.http.StatViewServlet;
import com.alibaba.druid.support.http.WebStatFilter;

/**
 * Druid 监控台注册
 *
 * <p>启动类排除了 {@code DruidDataSourceAutoConfigure}（多数据源下避免与自定义 DataSource 冲突），
 * 而 druid-spring-boot-starter 的 StatViewServlet / WebStatFilter 恰好由该自动配置类 @Import 进来，
 * 一并被排除后 /druid/* 就没有任何映射，访问必然 404。这里按同样的配置项手工注册一遍。</p>
 *
 * @author ruoyi
 */
@Configuration
@ConditionalOnProperty(name = "spring.datasource.druid.statViewServlet.enabled", havingValue = "true")
public class DruidMonitorConfig
{
    /** 监控台首页与接口 */
    @Bean
    public ServletRegistrationBean<Servlet> druidStatViewServlet(Environment env)
    {
        ServletRegistrationBean<Servlet> registration = new ServletRegistrationBean<>(new StatViewServlet(), "/druid/*");
        Map<String, String> initParameters = new HashMap<>(8);
        initParameters.put("loginUsername", env.getProperty("spring.datasource.druid.statViewServlet.login-username", "ruoyi"));
        initParameters.put("loginPassword", env.getProperty("spring.datasource.druid.statViewServlet.login-password", "123456"));
        // 允许清空统计数据，与 druid 默认行为保持一致
        initParameters.put("resetEnable", "true");
        registration.setInitParameters(initParameters);
        registration.setName("druidStatViewServlet");
        registration.setLoadOnStartup(1);
        return registration;
    }

    /** 采集 Web 请求与 SQL 关联信息，监控台里的「Web 应用」页依赖它 */
    @Bean
    public FilterRegistrationBean<Filter> druidWebStatFilter(Environment env)
    {
        FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>(new WebStatFilter());
        registration.addUrlPatterns("/*");
        registration.addInitParameter("exclusions",
                env.getProperty("spring.datasource.druid.webStatFilter.exclusions",
                        "*.js,*.gif,*.jpg,*.png,*.css,*.ico,/druid/*"));
        registration.setName("druidWebStatFilter");
        return registration;
    }
}
