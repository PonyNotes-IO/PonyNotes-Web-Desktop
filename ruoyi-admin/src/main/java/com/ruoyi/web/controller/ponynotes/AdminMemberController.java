package com.ruoyi.web.controller.ponynotes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.xmbj.domain.AfSubscriptionPlans;
import com.ruoyi.xmbj.mapper.AdminMemberMapper;
import com.ruoyi.xmbj.mapper.AfSubscriptionPlansMapper;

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

    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String keyword,
                              @RequestParam(required = false) String status)
    {
        startPage();
        List<Map<String, Object>> rows = adminMemberMapper.selectMemberList(keyword, status);
        return getDataTable(rows);
    }

    @GetMapping("/stats")
    public AjaxResult stats(@RequestParam(required = false) String keyword,
                            @RequestParam(required = false) String status)
    {
        return AjaxResult.success(adminMemberMapper.selectMemberStats(keyword, status));
    }

    /** 续费：billingType = monthly / yearly */
    @PostMapping("/renew")
    public AjaxResult renew(@RequestParam Long id,
                            @RequestParam(defaultValue = "monthly") String billingType)
    {
        int rows = adminMemberMapper.renewSubscription(id, billingType);
        return rows > 0 ? AjaxResult.success("续费成功") : AjaxResult.error("续费失败，订阅记录不存在");
    }

    /** 关闭会员 */
    @PostMapping("/cancel")
    public AjaxResult cancel(@RequestParam Long id)
    {
        int rows = adminMemberMapper.cancelSubscription(id);
        return rows > 0 ? AjaxResult.success("已关闭会员") : AjaxResult.error("关闭失败，订阅记录不存在");
    }

    /** 手动开通 */
    @PostMapping("/open")
    public AjaxResult open(@RequestParam Long uid,
                           @RequestParam Long planId,
                           @RequestParam(defaultValue = "monthly") String billingType)
    {
        int rows = adminMemberMapper.insertSubscription(uid, planId, billingType);
        return rows > 0 ? AjaxResult.success("开通成功") : AjaxResult.error("开通失败");
    }

    /* ------------------------------ 会员套餐 ------------------------------ */

    /** 套餐列表：按 id 倒序（新建的排前面，对应原型的「排序」列） */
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
    @PostMapping("/plans/toggle")
    public AjaxResult toggle(@RequestParam Long id, @RequestParam Integer isActive)
    {
        AfSubscriptionPlans plan = plansMapper.selectAfSubscriptionPlansById(id);
        if (plan == null)
        {
            return AjaxResult.error("套餐不存在");
        }
        plan.setIsActive(isActive);
        int rows = plansMapper.updateAfSubscriptionPlans(plan);
        return rows > 0 ? AjaxResult.success(isActive == 1 ? "已上架" : "已下架") : AjaxResult.error("操作失败");
    }

    /** 新建 / 编辑套餐：带 id 为编辑，不带为新建 */
    @PostMapping("/plans/save")
    public AjaxResult save(@RequestBody AfSubscriptionPlans plan)
    {
        if (plan.getPlanNameCn() == null || plan.getPlanNameCn().trim().isEmpty())
        {
            return AjaxResult.error("套餐名称不能为空");
        }
        // plan_name 是 NOT NULL，不校验就会把 PostgreSQL 约束错误和完整 SQL 抛到前端
        if (plan.getPlanName() == null || plan.getPlanName().trim().isEmpty())
        {
            return AjaxResult.error("英文名称不能为空");
        }
        if (plan.getPlanCode() == null || plan.getPlanCode().trim().isEmpty())
        {
            plan.setPlanCode("custom_" + System.currentTimeMillis());
        }
        if (plan.getIsActive() == null)
        {
            plan.setIsActive(1);
        }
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
}
