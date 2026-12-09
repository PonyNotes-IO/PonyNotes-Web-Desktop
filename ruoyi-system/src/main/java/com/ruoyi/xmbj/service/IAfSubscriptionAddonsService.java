package com.ruoyi.xmbj.service;

import java.util.List;
import com.ruoyi.xmbj.domain.AfSubscriptionAddons;

public interface IAfSubscriptionAddonsService 
{
    public AfSubscriptionAddons selectAfSubscriptionAddonsById(Long id);

    public AfSubscriptionAddons selectAfSubscriptionAddonsByAddonCode(String addonCode);

    public List<AfSubscriptionAddons> selectAfSubscriptionAddonsList(AfSubscriptionAddons afSubscriptionAddons);

    public int insertAfSubscriptionAddons(AfSubscriptionAddons afSubscriptionAddons);

    public int updateAfSubscriptionAddons(AfSubscriptionAddons afSubscriptionAddons);

    public int deleteAfSubscriptionAddonsByIds(Long[] ids);

    public int deleteAfSubscriptionAddonsById(Long id);

    /** 该补充包被多少条用户购买记录引用 */
    public int countUserAddonsByAddonId(Long addonId);

    /** 全量统计（总数 / 已激活 / 存储包 / AI 包） */
    public java.util.Map<String, Object> selectAddonStats();
}
