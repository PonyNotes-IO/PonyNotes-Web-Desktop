package com.ruoyi.web.controller.ponynotes;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.xmbj.domain.AfSubscriptionPlans;
import com.ruoyi.xmbj.mapper.AdminMemberMapper;
import com.ruoyi.xmbj.mapper.AfSubscriptionPlansMapper;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.enums.BusinessType;

/**
 * 会员模块：会员列表（对齐后台原型 #/members）与会员套餐（#/plans）。
 *
 * 会员列表的写操作全部落在测试库 af_user_subscriptions：
 *   续费 —— 从「今天与原到期日中较晚者」加一个周期，状态改回 active；
 *   关闭 —— 置 canceled 并记录取消时间；
 *   手动开通 —— 插入一条新订阅。
 */
@RestController
@RequestMapping("/xmbj/member")
public class AdminMemberController extends BaseController
{
    @Autowired
    private AdminMemberMapper adminMemberMapper;

    @Autowired
    private AfSubscriptionPlansMapper plansMapper;

    /* ------------------------------ 会员列表 ------------------------------ */

    @PreAuthorize("@ss.hasPermi('xmbj:member:list')")
    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String keyword,
                              @RequestParam(required = false) String status)
    {
        startPage();
        List<Map<String, Object>> rows = adminMemberMapper.selectMemberList(keyword, status);
        return getDataTable(rows);
    }

    @PreAuthorize("@ss.hasPermi('xmbj:member:list')")
    @GetMapping("/stats")
    public AjaxResult stats(@RequestParam(required = false) String keyword,
                            @RequestParam(required = false) String status)
    {
        return AjaxResult.success(adminMemberMapper.selectMemberStats(keyword, status));
    }

    /** 续费：billingType = monthly / yearly */
    @PreAuthorize("@ss.hasPermi('xmbj:member:renew')")
    @Log(title = "会员管理", businessType = BusinessType.UPDATE)
    @PostMapping("/renew")
    public AjaxResult renew(@RequestParam Long id,
                            @RequestParam(defaultValue = "monthly") String billingType)
    {
        int rows = adminMemberMapper.renewSubscription(id, billingType);
        return rows > 0 ? AjaxResult.success("续费成功") : AjaxResult.error("续费失败，订阅记录不存在");
    }

    /** 关闭会员 */
    @PreAuthorize("@ss.hasPermi('xmbj:member:cancel')")
    @Log(title = "会员管理", businessType = BusinessType.UPDATE)
    @PostMapping("/cancel")
    public AjaxResult cancel(@RequestParam Long id)
    {
        int rows = adminMemberMapper.cancelSubscription(id);
        return rows > 0 ? AjaxResult.success("已关闭会员") : AjaxResult.error("关闭失败，订阅记录不存在");
    }

    /** 手动开通 */
    @PreAuthorize("@ss.hasPermi('xmbj:member:open')")
    @Log(title = "会员管理", businessType = BusinessType.INSERT)
    @PostMapping("/open")
    public AjaxResult open(@RequestParam Long uid,
                           @RequestParam Long planId,
                           @RequestParam(defaultValue = "monthly") String billingType)
    {
        if (uid == null || uid <= 0 || planId == null || planId <= 0)
        {
            throw new ServiceException("会员用户或套餐参数不正确");
        }
        // 已有生效中的会员就走「续费」，不要叠一条新订阅：
        // 叠出来的两条同套餐同到期日，列表上就是两行一模一样的数据，运营无法分辨。
        if (adminMemberMapper.countEffectiveByUid(uid) > 0)
        {
            return AjaxResult.error("该用户已有生效中的会员，请用「续费」延长有效期，不要重复开通");
        }
        int rows = adminMemberMapper.insertSubscription(uid, planId, billingType);
        return rows > 0 ? AjaxResult.success("开通成功") : AjaxResult.error("开通失败");
    }

    /* ------------------------------ 会员套餐 ------------------------------ */

    /** 套餐列表：按 id 倒序（新建的排前面，对应原型的「排序」列） */
    @PreAuthorize("@ss.hasPermi('xmbj:plans:list')")
    @GetMapping("/plans")
    public AjaxResult plans(@RequestParam(required = false) String keyword,
                            @RequestParam(required = false) String status)
    {
        List<AfSubscriptionPlans> all = plansMapper.selectAfSubscriptionPlansList(new AfSubscriptionPlans());
        List<AfSubscriptionPlans> list = new ArrayList<>();
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();
        for (AfSubscriptionPlans p : all)
        {
            if (!kw.isEmpty())
            {
                String name = (p.getPlanNameCn() == null ? "" : p.getPlanNameCn())
                        + (p.getPlanName() == null ? "" : p.getPlanName())
                        + (p.getPlanCode() == null ? "" : p.getPlanCode());
                if (!name.toLowerCase().contains(kw))
                {
                    continue;
                }
            }
            if ("on".equals(status) && !Integer.valueOf(1).equals(p.getIsActive()))
            {
                continue;
            }
            if ("off".equals(status) && Integer.valueOf(1).equals(p.getIsActive()))
            {
                continue;
            }
            list.add(p);
        }
        list.sort(Comparator.comparing(AfSubscriptionPlans::getId, Comparator.nullsLast(Comparator.naturalOrder())).reversed());
        return AjaxResult.success(list);
    }

    /** 上下架：isActive = 1 上架 / 0 下架 */
    @PreAuthorize("@ss.hasPermi('xmbj:plans:edit')")
    @PostMapping("/plans/toggle")
    public AjaxResult toggle(@RequestParam Long id, @RequestParam Integer isActive)
    {
        // 原实现把任意整数都当「非 1 即下架」，传 5 也会返回「已下架」并且真的改库，
        // 前端一旦算错一个值就会静默下架套餐，先卡住取值范围
        if (isActive == null || (isActive != 0 && isActive != 1))
        {
            throw new ServiceException("上下架状态只能为 0（下架）或 1（上架）");
        }
        AfSubscriptionPlans plan = plansMapper.selectAfSubscriptionPlansById(id);
        if (plan == null)
        {
            throw new ServiceException("套餐不存在或已被删除");
        }
        // 只回写 is_active：原实现拿整条实体 update，会把并发期间别人改过的价格/容量一起覆盖回去
        AfSubscriptionPlans patch = new AfSubscriptionPlans();
        patch.setId(id);
        patch.setIsActive(isActive);
        int rows = plansMapper.updateAfSubscriptionPlans(patch);
        return rows > 0 ? AjaxResult.success(isActive == 1 ? "已上架" : "已下架") : AjaxResult.error("操作失败");
    }

    /** 新建 / 编辑套餐：带 id 为编辑，不带为新建 */
    @PreAuthorize("@ss.hasAnyPermi('xmbj:plans:add,xmbj:plans:edit')")
    @PostMapping("/plans/save")
    public AjaxResult save(@RequestBody AfSubscriptionPlans plan)
    {
        validatePlan(plan);
        int rows;
        if (plan.getId() == null)
        {
            rows = plansMapper.insertAfSubscriptionPlans(plan);
        }
        else
        {
            rows = plansMapper.updateAfSubscriptionPlans(plan);
        }
        return rows > 0 ? AjaxResult.success("保存成功") : AjaxResult.error("保存失败");
    }

    /**
     * 套餐字段校验。价格、容量、配额会直接决定 App 上的售价与权益，
     * 原来一个都不校验：负价、年付小于月付、容量负数都能存进去，App 端照原样展示。
     */
    private void validatePlan(AfSubscriptionPlans plan)
    {
        if (plan == null)
        {
            throw new ServiceException("套餐信息不能为空");
        }
        if (plan.getPlanNameCn() == null || plan.getPlanNameCn().trim().isEmpty())
        {
            throw new ServiceException("套餐名称不能为空");
        }
        // plan_name 是 NOT NULL，不校验就会把 PostgreSQL 约束错误和完整 SQL 抛到前端
        if (plan.getPlanName() == null || plan.getPlanName().trim().isEmpty())
        {
            throw new ServiceException("英文名称不能为空");
        }
        plan.setPlanNameCn(plan.getPlanNameCn().trim());
        plan.setPlanName(plan.getPlanName().trim());
        if (plan.getPlanNameCn().length() > 100 || plan.getPlanName().length() > 100)
        {
            throw new ServiceException("套餐名称不能超过 100 个字符");
        }

        if (plan.getPlanCode() == null || plan.getPlanCode().trim().isEmpty())
        {
            // 编辑时必须沿用原编码，否则每次保存都会生成一个新编码，已购用户就对不上套餐了
            if (plan.getId() != null)
            {
                AfSubscriptionPlans old = plansMapper.selectAfSubscriptionPlansById(plan.getId());
                if (old == null)
                {
                    throw new ServiceException("套餐不存在或已被删除");
                }
                plan.setPlanCode(old.getPlanCode());
            }
            else
            {
                plan.setPlanCode("custom_" + System.currentTimeMillis());
            }
        }
        else
        {
            plan.setPlanCode(plan.getPlanCode().trim());
            if (!plan.getPlanCode().matches("^[a-z0-9_]{2,50}$"))
            {
                throw new ServiceException("套餐编码只能由小写字母、数字和下划线组成，长度 2-50");
            }
            AfSubscriptionPlans same = plansMapper.selectByPlanCode(plan.getPlanCode());
            if (same != null && !same.getId().equals(plan.getId()))
            {
                throw new ServiceException("套餐编码「" + plan.getPlanCode() + "」已存在，请更换");
            }
        }

        if (plan.getIsActive() == null)
        {
            plan.setIsActive(1);
        }
        if (plan.getIsActive() != 0 && plan.getIsActive() != 1)
        {
            throw new ServiceException("上下架状态只能为 0（下架）或 1（上架）");
        }

        checkMoney("月付价", plan.getMonthlyPriceYuan());
        checkMoney("年付价", plan.getYearlyPriceYuan());
        if (plan.getMonthlyPriceYuan() != null && plan.getYearlyPriceYuan() != null
                && plan.getMonthlyPriceYuan().compareTo(BigDecimal.ZERO) > 0
                && plan.getYearlyPriceYuan().compareTo(plan.getMonthlyPriceYuan()) < 0)
        {
            throw new ServiceException("年付价不能低于月付价");
        }

        // 容量与配额约定：-1 表示不限，-1024 是历史数据里「不限」的旧写法，两者都保留
        checkQuota("云空间（GB）", plan.getCloudStorageGb() == null ? null : plan.getCloudStorageGb().longValue());
        checkQuota("成员上限", plan.getWorkspaceMemberLimit());
        checkQuota("协作空间上限", plan.getCollaborativeWorkspaceLimit());
        checkQuota("版本历史保留天数", plan.getVersionHistoryDays());
        checkQuota("每月 AI 对话次数", plan.getAiChatCountPerMonth());
        checkQuota("每月 AI 生图次数", plan.getAiImageGenerationPerMonth());
        checkQuota("页面访客编辑者上限", plan.getPagePermissionGuestEditors());
    }

    private void checkMoney(String label, BigDecimal value)
    {
        if (value == null)
        {
            return;
        }
        BigDecimal max = new BigDecimal("99999999.99");
        if (value.compareTo(BigDecimal.ZERO) < 0)
        {
            throw new ServiceException(label + "不能为负数");
        }
        if (value.compareTo(max) > 0)
        {
            throw new ServiceException(label + "超出可录入范围");
        }
        if (value.scale() > 2)
        {
            throw new ServiceException(label + "最多保留两位小数");
        }
    }

    /** 配额字段：允许 -1（不限）/ -1024（历史「不限」写法）或非负整数 */
    private void checkQuota(String label, Long value)
    {
        if (value == null)
        {
            return;
        }
        if (value == -1L || value == -1024L)
        {
            return;
        }
        if (value < 0)
        {
            throw new ServiceException(label + "不能为负数（不限请填 -1）");
        }
        if (value > 100000000L)
        {
            throw new ServiceException(label + "超出可录入范围");
        }
    }
}
