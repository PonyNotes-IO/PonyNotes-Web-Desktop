package com.ruoyi.xmbj.service.impl;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.ruoyi.common.annotation.DataSource;
import com.ruoyi.common.enums.DataSourceType;
import com.ruoyi.xmbj.mapper.AfWorkspaceMapper;
import com.ruoyi.xmbj.domain.AfWorkspace;
import com.ruoyi.xmbj.domain.vo.AfWorkspaceVo;
import com.ruoyi.xmbj.service.IAfWorkspaceService;

/**
 * 空间查询服务（后台只读，不提供写操作）
 */
@Service
@DataSource(DataSourceType.SLAVE)
public class AfWorkspaceServiceImpl implements IAfWorkspaceService 
{
    @Autowired
    private AfWorkspaceMapper afWorkspaceMapper;

    @Override
    @DataSource(DataSourceType.SLAVE)
    public AfWorkspace selectAfWorkspaceByWorkspaceId(String workspaceId)
    {
        return afWorkspaceMapper.selectAfWorkspaceByWorkspaceId(workspaceId);
    }

    @Override
    @DataSource(DataSourceType.SLAVE)
    public List<AfWorkspace> selectAfWorkspaceList(AfWorkspace afWorkspace)
    {
        return afWorkspaceMapper.selectAfWorkspaceList(afWorkspace);
    }

    @Override
    @DataSource(DataSourceType.SLAVE)
    public List<AfWorkspaceVo> selectAfWorkspaceVoList(AfWorkspace afWorkspace)
    {
        return afWorkspaceMapper.selectAfWorkspaceVoList(afWorkspace);
    }

    /**
     * 空间汇总（未删除口径）
     *
     * @return 汇总结果
     */
    @Override
    @DataSource(DataSourceType.SLAVE)
    public java.util.Map<String, Object> selectWorkspaceStats()
    {
        return afWorkspaceMapper.selectWorkspaceStats();
    }
}
