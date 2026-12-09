package com.ruoyi.xmbj.mapper;

import java.util.List;
import com.ruoyi.common.annotation.DataSource;
import com.ruoyi.common.enums.DataSourceType;
import com.ruoyi.xmbj.domain.AfSubscriptionAddons;

@DataSource(DataSourceType.SLAVE)
public interface AfSubscriptionAddonsMapper 
{
    public AfSubscriptionAddons selectAfSubscriptionAddonsById(Long id);

    public AfSubscriptionAddons selectAfSubscriptionAddonsByAddonCode(String addonCode);

    public List<AfSubscriptionAddons> selectAfSubscriptionAddonsList(AfSubscriptionAddons afSubscriptionAddons);

    public int insertAfSubscriptionAddons(AfSubscriptionAddons afSubscriptionAddons);

    public int updateAfSubscriptionAddons(AfSubscriptionAddons afSubscriptionAddons);

    public int deleteAfSubscriptionAddonsById(Long id);

    public int deleteAfSubscriptionAddonsByIds(Long[] ids);

    AfSubscriptionAddons selectById(Long addonId);

    List<AfSubscriptionAddons> selectByIds(String addonId);

    int deleteById(Long id);

    int insert(AfSubscriptionAddons addon);

    List<AfSubscriptionAddons> selectAddonsByType(String type);

    List<AfSubscriptionAddons> selectActiveAddons();

    /** 该补充包被多少个用户购买记录引用（决定能不能物理删除） */
    int countUserAddonsByAddonId(Long addonId);

    /** 全量统计：总数 / 已激活 / 存储包 / AI 包（KPI 不能拿当前页数据算） */
    java.util.Map<String, Object> selectAddonStats();
}