package com.ruoyi.xmbj.mapper;

import java.util.List;

import com.ruoyi.common.annotation.DataSource;
import com.ruoyi.common.enums.DataSourceType;
import com.ruoyi.xmbj.domain.AfUserWorkspace;
import com.ruoyi.xmbj.domain.AfWorkspace;
import com.ruoyi.xmbj.domain.vo.AfWorkspaceVo;

/**
 * 空间数据访问
 *
 * 只保留查询：af_workspace 是 20+ 张 App 表的 FK 父表（全部 ON DELETE CASCADE），
 * 后台没有对应的新增/改名/删除界面，写方法已移除。
 */
@DataSource(DataSourceType.SLAVE)
public interface AfWorkspaceMapper 
{
    public AfWorkspace selectAfWorkspaceByWorkspaceId(String workspaceId);

    public List<AfWorkspace> selectAfWorkspaceList(AfWorkspace afWorkspace);

    public List<AfWorkspaceVo> selectAfWorkspaceVoList(AfWorkspace afWorkspace);

    List<AfUserWorkspace> selectAfUserWorkspaceList(AfUserWorkspace afUserWorkspace);

    /**
     * 空间汇总（未删除口径）：总数、个人空间、团队空间、已初始化、未初始化、多人空间、已删除
     *
     * @return 汇总结果
     */
    public java.util.Map<String, Object> selectWorkspaceStats();
}
