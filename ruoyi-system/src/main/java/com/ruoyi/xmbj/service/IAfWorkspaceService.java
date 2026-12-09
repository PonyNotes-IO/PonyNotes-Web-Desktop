package com.ruoyi.xmbj.service;

import java.util.List;
import com.ruoyi.xmbj.domain.AfWorkspace;
import com.ruoyi.xmbj.domain.vo.AfWorkspaceVo;

/**
 * 空间查询服务（后台只读）
 */
public interface IAfWorkspaceService 
{
    public AfWorkspace selectAfWorkspaceByWorkspaceId(String workspaceId);

    public List<AfWorkspace> selectAfWorkspaceList(AfWorkspace afWorkspace);

    public List<AfWorkspaceVo> selectAfWorkspaceVoList(AfWorkspace afWorkspace);

    /**
     * 空间汇总（未删除口径）：总数、个人空间、团队空间、已初始化、未初始化、多人空间、已删除
     *
     * @return 汇总结果
     */
    public java.util.Map<String, Object> selectWorkspaceStats();
}
