package com.ruoyi.web.controller.ponynotes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.mapper.AdminAuthMapper;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 权限模块（对齐后台原型 #/admins 与 #/roles）：
 *   管理员   —— 后台账号、所属角色、启停；
 *   角色权限 —— 角色、成员数、权限摘要，以及按菜单/按钮授权的勾选树。
 *
 * 数据全部读写 RuoYi 自己的权限表（MySQL 主库），不造假数据：
 *   改角色权限就是改 sys_role_menu，改完对应账号下次登录生效（RuoYi 登录时生成路由）。
 */
@RestController
@RequestMapping("/xmbj/auth")
public class AdminAuthController extends BaseController
{
    @Autowired
    private AdminAuthMapper adminAuthMapper;

    /* ------------------------------ 管理员 ------------------------------ */

    @PreAuthorize("@ss.hasPermi('system:user:list')")
    @GetMapping("/admins")
    public TableDataInfo admins(@RequestParam(required = false) String keyword,
                                @RequestParam(required = false) String status)
    {
        startPage();
        List<Map<String, Object>> rows = adminAuthMapper.selectAdminList(keyword, status);
        for (Map<String, Object> row : rows)
        {
            Object names = row.get("roleNames");
            if (names == null || StringUtils.isEmpty(String.valueOf(names)))
            {
                row.put("roleNames", "未分配角色");
                row.put("roleEmpty", true);
            }
        }
        return getDataTable(rows);
    }

    @PreAuthorize("@ss.hasPermi('system:user:list')")
    @GetMapping("/admins/stats")
    public AjaxResult adminStats(@RequestParam(required = false) String keyword,
                                 @RequestParam(required = false) String status)
    {
        return AjaxResult.success(adminAuthMapper.selectAdminStats(keyword, status));
    }

    /** 分配角色：先清空再按提交的顺序重建绑定 */
    @PreAuthorize("@ss.hasPermi('system:user:edit')")
    @Log(title = "权限管理", businessType = BusinessType.UPDATE)
    @PostMapping("/admins/assign")
    public AjaxResult assignRoles(@RequestBody Map<String, Object> body)
    {
        Long userId = toLong(body.get("userId"));
        if (userId == null)
        {
            return AjaxResult.error("缺少账号");
        }
        adminAuthMapper.deleteUserRoles(userId);
        Object ids = body.get("roleIds");
        if (ids instanceof List)
        {
            for (Object id : (List<?>) ids)
            {
                Long roleId = toLong(id);
                if (roleId != null)
                {
                    adminAuthMapper.insertUserRole(userId, roleId);
                }
            }
        }
        return AjaxResult.success("角色已更新，账号下次登录生效");
    }

    /** 启用 / 停用：status 0 正常 / 1 停用；不允许停用自己 */
    @PreAuthorize("@ss.hasPermi('system:user:edit')")
    @Log(title = "权限管理", businessType = BusinessType.UPDATE)
    @PostMapping("/admins/status")
    public AjaxResult adminStatus(@RequestParam Long userId, @RequestParam String status)
    {
        if (userId != null && userId.equals(SecurityUtils.getUserId()) && "1".equals(status))
        {
            return AjaxResult.error("不能停用当前登录的账号");
        }
        int rows = adminAuthMapper.updateAdminStatus(userId, status);
        return rows > 0 ? AjaxResult.success("1".equals(status) ? "已停用" : "已启用") : AjaxResult.error("操作失败");
    }

    @PreAuthorize("@ss.hasPermi('system:user:add')")
    @Log(title = "权限管理", businessType = BusinessType.INSERT)
    @PostMapping("/admins/create")
    public AjaxResult createAdmin(@RequestBody Map<String, Object> body)
    {
        String userName = trim(body.get("userName"));
        String nickName = trim(body.get("nickName"));
        String password = trim(body.get("password"));
        if (StringUtils.isEmpty(userName) || StringUtils.isEmpty(nickName))
        {
            return AjaxResult.error("账号与姓名不能为空");
        }
        if (StringUtils.isEmpty(password))
        {
            return AjaxResult.error("请设置登录密码");
        }
        if (adminAuthMapper.countByUserName(userName) > 0)
        {
            return AjaxResult.error("账号已存在");
        }
        Map<String, Object> admin = new HashMap<>();
        admin.put("deptId", body.get("deptId"));
        admin.put("userName", userName);
        admin.put("nickName", nickName);
        admin.put("email", trim(body.get("email")));
        admin.put("phone", trim(body.get("phone")));
        admin.put("remark", trim(body.get("remark")));
        admin.put("password", SecurityUtils.encryptPassword(password));
        admin.put("createBy", SecurityUtils.getUsername());
        adminAuthMapper.insertAdmin(admin);
        Long userId = toLong(admin.get("userId"));
        Object ids = body.get("roleIds");
        if (userId != null && ids instanceof List)
        {
            for (Object id : (List<?>) ids)
            {
                Long roleId = toLong(id);
                if (roleId != null)
                {
                    adminAuthMapper.insertUserRole(userId, roleId);
                }
            }
        }
        return AjaxResult.success("账号已创建");
    }

    /* ------------------------------ 角色权限 ------------------------------ */

    @PreAuthorize("@ss.hasPermi('system:role:list')")
    @GetMapping("/roles")
    public AjaxResult roles(@RequestParam(required = false) String keyword)
    {
        List<Map<String, Object>> rows = adminAuthMapper.selectRoleList(keyword);
        for (Map<String, Object> row : rows)
        {
            row.put("summary", buildSummary(row));
        }
        return AjaxResult.success(rows);
    }

    @PreAuthorize("@ss.hasPermi('system:role:list')")
    @GetMapping("/roles/stats")
    public AjaxResult roleStats()
    {
        return AjaxResult.success(adminAuthMapper.selectRoleStats());
    }

    /** 权限树：菜单 + 按钮，供前端 el-tree 勾选 */
    @PreAuthorize("@ss.hasPermi('system:role:query')")
    @GetMapping("/roles/menuTree")
    public AjaxResult menuTree(@RequestParam(required = false) Long roleId)
    {
        List<Map<String, Object>> flat = adminAuthMapper.selectAllMenus();
        Map<Long, Map<String, Object>> index = new LinkedHashMap<>();
        List<Map<String, Object>> roots = new ArrayList<>();
        for (Map<String, Object> m : flat)
        {
            Map<String, Object> node = new LinkedHashMap<>();
            Long id = toLong(m.get("menuId"));
            node.put("id", id);
            node.put("label", m.get("menuName"));
            node.put("type", m.get("menuType"));
            node.put("perms", m.get("perms"));
            node.put("children", new ArrayList<Map<String, Object>>());
            index.put(id, node);
        }
        for (Map<String, Object> m : flat)
        {
            Long id = toLong(m.get("menuId"));
            Long parentId = toLong(m.get("parentId"));
            Map<String, Object> node = index.get(id);
            Map<String, Object> parent = parentId == null ? null : index.get(parentId);
            if (parent == null)
            {
                roots.add(node);
            }
            else
            {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> children = (List<Map<String, Object>>) parent.get("children");
                children.add(node);
            }
        }
        Map<String, Object> data = new HashMap<>();
        data.put("tree", roots);
        data.put("checked", roleId == null ? new ArrayList<Long>() : adminAuthMapper.selectRoleMenuIds(roleId));
        return AjaxResult.success(data);
    }

    /** 保存角色权限：整棵勾选结果覆盖写 sys_role_menu */
    @PreAuthorize("@ss.hasPermi('system:role:edit')")
    @Log(title = "角色权限", businessType = BusinessType.UPDATE)
    @PostMapping("/roles/{roleId}/menus")
    public AjaxResult saveRoleMenus(@PathVariable Long roleId, @RequestBody Map<String, Object> body)
    {
        adminAuthMapper.deleteRoleMenus(roleId);
        int saved = 0;
        Object ids = body.get("menuIds");
        if (ids instanceof List)
        {
            for (Object id : (List<?>) ids)
            {
                Long menuId = toLong(id);
                if (menuId != null)
                {
                    adminAuthMapper.insertRoleMenu(roleId, menuId);
                    saved++;
                }
            }
        }
        return AjaxResult.success("已保存 " + saved + " 项权限，相关账号下次登录生效");
    }

    @PreAuthorize("@ss.hasPermi('system:role:query')")
    @GetMapping("/roles/{roleId}/members")
    public AjaxResult roleMembers(@PathVariable Long roleId)
    {
        return AjaxResult.success(adminAuthMapper.selectRoleMembers(roleId));
    }

    @PreAuthorize("@ss.hasPermi('system:role:add')")
    @Log(title = "角色权限", businessType = BusinessType.INSERT)
    @PostMapping("/roles/create")
    public AjaxResult createRole(@RequestBody Map<String, Object> body)
    {
        String roleName = trim(body.get("roleName"));
        String roleKey = trim(body.get("roleKey"));
        if (StringUtils.isEmpty(roleName) || StringUtils.isEmpty(roleKey))
        {
            return AjaxResult.error("角色名称与权限字符不能为空");
        }
        if (adminAuthMapper.countByRoleName(roleName, roleKey) > 0)
        {
            return AjaxResult.error("角色名称或权限字符已存在");
        }
        Map<String, Object> role = new HashMap<>();
        role.put("roleName", roleName);
        role.put("roleKey", roleKey);
        role.put("roleSort", body.get("roleSort") == null ? 99 : body.get("roleSort"));
        role.put("remark", trim(body.get("remark")));
        role.put("createBy", SecurityUtils.getUsername());
        adminAuthMapper.insertRole(role);
        Long roleId = toLong(role.get("roleId"));
        Object ids = body.get("menuIds");
        if (roleId != null && ids instanceof List)
        {
            for (Object id : (List<?>) ids)
            {
                Long menuId = toLong(id);
                if (menuId != null)
                {
                    adminAuthMapper.insertRoleMenu(roleId, menuId);
                }
            }
        }
        return AjaxResult.success("角色已创建");
    }

    @PreAuthorize("@ss.hasPermi('system:role:edit')")
    @PostMapping("/roles/{roleId}/status")
    public AjaxResult roleStatus(@PathVariable Long roleId, @RequestParam String status)
    {
        int rows = adminAuthMapper.updateRoleStatus(roleId, status);
        return rows > 0 ? AjaxResult.success("1".equals(status) ? "已停用" : "已启用") : AjaxResult.error("操作失败");
    }

    /* ------------------------------ 内部方法 ------------------------------ */

    /**
     * 权限摘要：用真实的授权情况拼一句话。
     *   全部菜单都在 → 「全部菜单 + 全部操作」
     *   有授权      → 「分组1 / 分组2 · N 项操作权限」
     *   没有授权    → 「未分配权限」
     */
    private String buildSummary(Map<String, Object> row)
    {
        String roleKey = String.valueOf(row.getOrDefault("roleKey", ""));
        int menuCount = toInt(row.get("menuCount"));
        int opCount = toInt(row.get("opCount"));
        int allGroups = toInt(row.get("allGroups"));
        Object groups = row.get("groupNames");
        String groupText = groups == null ? "" : String.valueOf(groups);

        if ("admin".equals(roleKey) || (allGroups > 0 && countGroups(groupText) >= allGroups))
        {
            return "全部菜单 + 全部操作（含撤回、退款、权限配置）";
        }
        if (menuCount == 0 || groupText.isEmpty())
        {
            return "未分配权限";
        }
        String head = groupText.replace(" / ", " / ");
        return opCount > 0 ? head + " · " + opCount + " 项操作权限" : head + " · 只读";
    }

    private int countGroups(String text)
    {
        return text.isEmpty() ? 0 : text.split(" / ").length;
    }

    private static String trim(Object v)
    {
        return v == null ? null : String.valueOf(v).trim();
    }

    private static Long toLong(Object v)
    {
        if (v == null || StringUtils.isEmpty(String.valueOf(v)))
        {
            return null;
        }
        try
        {
            return Long.valueOf(String.valueOf(v).trim());
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    private static int toInt(Object v)
    {
        if (v == null)
        {
            return 0;
        }
        try
        {
            return Integer.parseInt(String.valueOf(v).trim());
        }
        catch (NumberFormatException e)
        {
            return 0;
        }
    }
}
