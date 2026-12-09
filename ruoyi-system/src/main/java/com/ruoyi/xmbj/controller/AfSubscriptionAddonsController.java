package com.ruoyi.xmbj.controller;

import java.math.BigDecimal;
import java.util.List;
import javax.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.xmbj.domain.AfSubscriptionAddons;
import com.ruoyi.xmbj.service.IAfSubscriptionAddonsService;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.common.core.page.TableDataInfo;

@RestController
@RequestMapping("/xmbj/subscriptionAddons")
public class AfSubscriptionAddonsController extends BaseController
{
    /** 表上的 CHECK 约束只允许这两个值，前端下拉也是这两个，先在服务端挡住其它取值 */
    private static final String TYPE_STORAGE = "storage";

    private static final String TYPE_AI_TOKEN = "ai_token";

    @Autowired
    private IAfSubscriptionAddonsService afSubscriptionAddonsService;

    @PreAuthorize("@ss.hasPermi('xmbj:subscriptionAddons:list')")
    @GetMapping("/list")
    public TableDataInfo list(AfSubscriptionAddons afSubscriptionAddons)
    {
        startPage();
        List<AfSubscriptionAddons> list = afSubscriptionAddonsService.selectAfSubscriptionAddonsList(afSubscriptionAddons);
        return getDataTable(list);
    }

    /**
     * KPI 统计。前端原来用「当前页 10 条」去算已激活/存储包/AI 包数量，
     * 与同屏的「总数」（后端 total，全量）口径不一致，超过一页就会自相矛盾。
     */
    @PreAuthorize("@ss.hasPermi('xmbj:subscriptionAddons:list')")
    @GetMapping("/stats")
    public AjaxResult stats()
    {
        return success(afSubscriptionAddonsService.selectAddonStats());
    }

    @PreAuthorize("@ss.hasPermi('xmbj:subscriptionAddons:export')")
    @Log(title = "订阅补充包", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, AfSubscriptionAddons afSubscriptionAddons)
    {
        List<AfSubscriptionAddons> list = afSubscriptionAddonsService.selectAfSubscriptionAddonsList(afSubscriptionAddons);
        ExcelUtil<AfSubscriptionAddons> util = new ExcelUtil<AfSubscriptionAddons>(AfSubscriptionAddons.class);
        util.exportExcel(response, list, "订阅补充包数据");
    }

    @PreAuthorize("@ss.hasPermi('xmbj:subscriptionAddons:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") String id)
    {
        Long addonId = parseId(id, "补充包 ID");
        AfSubscriptionAddons addon = afSubscriptionAddonsService.selectAfSubscriptionAddonsById(addonId);
        if (addon == null)
        {
            throw new ServiceException("补充包不存在或已被删除");
        }
        return success(addon);
    }

    @PreAuthorize("@ss.hasPermi('xmbj:subscriptionAddons:add')")
    @Log(title = "订阅补充包", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody AfSubscriptionAddons afSubscriptionAddons)
    {
        validate(afSubscriptionAddons, true);
        return toAjax(afSubscriptionAddonsService.insertAfSubscriptionAddons(afSubscriptionAddons));
    }

    @PreAuthorize("@ss.hasPermi('xmbj:subscriptionAddons:edit')")
    @Log(title = "订阅补充包", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody AfSubscriptionAddons afSubscriptionAddons)
    {
        if (afSubscriptionAddons == null || afSubscriptionAddons.getId() == null)
        {
            throw new ServiceException("缺少补充包 ID");
        }
        AfSubscriptionAddons old = afSubscriptionAddonsService.selectAfSubscriptionAddonsById(afSubscriptionAddons.getId());
        if (old == null)
        {
            throw new ServiceException("补充包不存在或已被删除");
        }
        validate(afSubscriptionAddons, false);
        return toAjax(afSubscriptionAddonsService.updateAfSubscriptionAddons(afSubscriptionAddons));
    }

    @PreAuthorize("@ss.hasPermi('xmbj:subscriptionAddons:remove')")
    @Log(title = "订阅补充包", businessType = BusinessType.DELETE)
	@DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable("ids") String ids)
    {
        Long[] addonIds = parseIds(ids);
        // af_user_addons.addon_id 是 ON DELETE RESTRICT：用户买过的包物理删除会直接抛外键错误，
        // 先数一遍引用量，给出「已售出，请改为未激活」的明确提示
        for (Long addonId : addonIds)
        {
            AfSubscriptionAddons addon = afSubscriptionAddonsService.selectAfSubscriptionAddonsById(addonId);
            if (addon == null)
            {
                throw new ServiceException("补充包不存在或已被删除：" + addonId);
            }
            int used = afSubscriptionAddonsService.countUserAddonsByAddonId(addonId);
            if (used > 0)
            {
                throw new ServiceException("补充包「" + (addon.getAddonNameCn() == null ? addon.getAddonCode() : addon.getAddonNameCn())
                        + "」已被 " + used + " 条购买记录引用，不能删除；请把「是否激活」改为未激活，App 端即不再展示");
            }
        }
        return toAjax(afSubscriptionAddonsService.deleteAfSubscriptionAddonsByIds(addonIds));
    }

    private Long parseId(String raw, String label)
    {
        if (raw == null || !raw.matches("^\\d{1,19}$"))
        {
            throw new ServiceException(label + " 不合法");
        }
        return Long.valueOf(raw);
    }

    private Long[] parseIds(String raw)
    {
        if (raw == null || raw.trim().isEmpty())
        {
            throw new ServiceException("请选择要删除的补充包");
        }
        String[] parts = raw.split(",");
        Long[] ids = new Long[parts.length];
        for (int i = 0; i < parts.length; i++)
        {
            ids[i] = parseId(parts[i].trim(), "补充包 ID");
        }
        return ids;
    }

    /**
     * 字段校验。表上有 addon_code 非空+唯一、addon_name/addon_name_cn 非空、addon_type CHECK 约束，
     * 原来一个都不挡，违反时把 PostgreSQL 的约束名、失败行全部字段和服务器 jar 路径一起返回给前端。
     */
    private void validate(AfSubscriptionAddons addon, boolean isNew)
    {
        if (addon == null)
        {
            throw new ServiceException("补充包信息不能为空");
        }
        if (addon.getAddonCode() == null || addon.getAddonCode().trim().isEmpty())
        {
            throw new ServiceException("补充包代码不能为空");
        }
        addon.setAddonCode(addon.getAddonCode().trim());
        if (!addon.getAddonCode().matches("^[a-z0-9_]{2,50}$"))
        {
            throw new ServiceException("补充包代码只能由小写字母、数字和下划线组成，长度 2-50");
        }

        if (addon.getAddonName() == null || addon.getAddonName().trim().isEmpty())
        {
            throw new ServiceException("补充包英文名称不能为空");
        }
        if (addon.getAddonNameCn() == null || addon.getAddonNameCn().trim().isEmpty())
        {
            throw new ServiceException("补充包中文名称不能为空");
        }
        addon.setAddonName(addon.getAddonName().trim());
        addon.setAddonNameCn(addon.getAddonNameCn().trim());
        if (addon.getAddonName().length() > 100 || addon.getAddonNameCn().length() > 100)
        {
            throw new ServiceException("补充包名称不能超过 100 个字符");
        }

        if (addon.getAddonType() == null || addon.getAddonType().trim().isEmpty())
        {
            throw new ServiceException("补充包类型不能为空");
        }
        String type = addon.getAddonType().trim();
        if (!TYPE_STORAGE.equals(type) && !TYPE_AI_TOKEN.equals(type))
        {
            throw new ServiceException("补充包类型只能是「存储」或「AI 令牌」");
        }
        addon.setAddonType(type);

        BigDecimal price = addon.getPriceYuan();
        if (price == null)
        {
            throw new ServiceException("价格不能为空");
        }
        if (price.compareTo(BigDecimal.ZERO) < 0)
        {
            throw new ServiceException("价格不能为负数");
        }
        if (price.compareTo(new BigDecimal("99999999.99")) > 0)
        {
            throw new ServiceException("价格超出可录入范围");
        }
        if (price.scale() > 2)
        {
            throw new ServiceException("价格最多保留两位小数");
        }

        // 配额：存储包必须有容量，AI 包必须至少给一项次数，否则 App 上会出现「买了但什么也没到账」
        if (TYPE_STORAGE.equals(type))
        {
            if (addon.getStorageGb() == null || addon.getStorageGb() <= 0)
            {
                throw new ServiceException("存储包必须填写大于 0 的存储空间（GB）");
            }
            addon.setAiChatCount(null);
            addon.setAiImageCount(null);
        }
        else
        {
            boolean noChat = addon.getAiChatCount() == null || addon.getAiChatCount() <= 0;
            boolean noImage = addon.getAiImageCount() == null || addon.getAiImageCount() <= 0;
            if (noChat && noImage)
            {
                throw new ServiceException("AI 令牌包至少要填写 AI 对话次数或 AI 生图次数其中一项");
            }
            if (!noChat && addon.getAiChatCount() > 100000000)
            {
                throw new ServiceException("AI 对话次数超出可录入范围");
            }
            if (!noImage && addon.getAiImageCount() > 100000000)
            {
                throw new ServiceException("AI 生图次数超出可录入范围");
            }
            addon.setStorageGb(null);
        }

        if (addon.getIsActive() == null)
        {
            addon.setIsActive(Boolean.TRUE);
        }

        AfSubscriptionAddons same = afSubscriptionAddonsService.selectAfSubscriptionAddonsByAddonCode(addon.getAddonCode());
        if (same != null && (isNew || !same.getId().equals(addon.getId())))
        {
            throw new ServiceException("补充包代码「" + addon.getAddonCode() + "」已存在，请更换");
        }
    }
}
