package com.ruoyi.xmbj.domain;

/**
 * 内容审核结果。
 */
public class AuditResult
{
    /** 阿里云原始建议：pass / review / block */
    private String suggestion;

    /** 归一化风险等级：none / low / medium / high */
    private String riskLevel;

    /** 命中标签，如 normal / porn / politics / abuse */
    private String label;

    /** 命中说明 */
    private String reason;

    /** 提供方：aliyun / mock */
    private String provider;

    /** 原始响应（JSON 字符串，落库存 jsonb） */
    private String rawResponse;

    /** 置信度 0-100 */
    private Double rate;

    public boolean isPass()
    {
        return "pass".equalsIgnoreCase(suggestion);
    }

    public String getSuggestion()
    {
        return suggestion;
    }

    public void setSuggestion(String suggestion)
    {
        this.suggestion = suggestion;
    }

    public String getRiskLevel()
    {
        return riskLevel;
    }

    public void setRiskLevel(String riskLevel)
    {
        this.riskLevel = riskLevel;
    }

    public String getLabel()
    {
        return label;
    }

    public void setLabel(String label)
    {
        this.label = label;
    }

    public String getReason()
    {
        return reason;
    }

    public void setReason(String reason)
    {
        this.reason = reason;
    }

    public String getProvider()
    {
        return provider;
    }

    public void setProvider(String provider)
    {
        this.provider = provider;
    }

    public String getRawResponse()
    {
        return rawResponse;
    }

    public void setRawResponse(String rawResponse)
    {
        this.rawResponse = rawResponse;
    }

    public Double getRate()
    {
        return rate;
    }

    public void setRate(Double rate)
    {
        this.rate = rate;
    }
}
