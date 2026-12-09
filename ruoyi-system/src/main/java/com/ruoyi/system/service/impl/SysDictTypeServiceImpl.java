package com.ruoyi.system.service.impl;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.common.constant.UserConstants;
import com.ruoyi.common.core.domain.entity.SysDictData;
import com.ruoyi.common.core.domain.entity.SysDictType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.DictUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.mapper.SysDictDataMapper;
import com.ruoyi.system.mapper.SysDictTypeMapper;
import com.ruoyi.system.service.ISysDictTypeService;

/**
 * 字典 业务层处理
 * 
 * @author ruoyi
 */
@Service
public class SysDictTypeServiceImpl implements ISysDictTypeService
{
    @Autowired
    private SysDictTypeMapper dictTypeMapper;

    @Autowired
    private SysDictDataMapper dictDataMapper;

    /**
     * 项目启动时，初始化字典到缓存
     */
    @PostConstruct
    public void init()
    {
        loadingDictCache();
    }

    /**
     * 根据条件分页查询字典类型
     * 
     * @param dictType 字典类型信息
     * @return 字典类型集合信息
     */
    @Override
    public List<SysDictType> selectDictTypeList(SysDictType dictType)
    {
        return dictTypeMapper.selectDictTypeList(dictType);
    }

    /**
     * 根据所有字典类型
     * 
     * @return 字典类型集合信息
     */
    @Override
    public List<SysDictType> selectDictTypeAll()
    {
        return dictTypeMapper.selectDictTypeAll();
    }

    /**
     * 根据字典类型查询字典数据
     * 
     * @param dictType 字典类型
     * @return 字典数据集合信息
     */
    @Override
    public List<SysDictData> selectDictDataByType(String dictType)
    {
        // 先校验字典类型本身：类型不存在、或已被停用时，不能把选项下发给前端。
        // 原来只按 dict_data.status 过滤，类型停用后下拉框照旧显示全部选项，"停用"形同虚设。
        SysDictType type = dictTypeMapper.selectDictTypeByType(dictType);
        if (StringUtils.isNull(type) || !UserConstants.DICT_NORMAL.equals(type.getStatus()))
        {
            DictUtils.removeDictCache(dictType);
            return null;
        }
        List<SysDictData> dictDatas = DictUtils.getDictCache(dictType);
        if (StringUtils.isNotEmpty(dictDatas))
        {
            return dictDatas;
        }
        dictDatas = dictDataMapper.selectDictDataByType(dictType);
        if (StringUtils.isNotEmpty(dictDatas))
        {
            DictUtils.setDictCache(dictType, dictDatas);
            return dictDatas;
        }
        return null;
    }

    /**
     * 根据字典类型ID查询信息
     * 
     * @param dictId 字典类型ID
     * @return 字典类型
     */
    @Override
    public SysDictType selectDictTypeById(Long dictId)
    {
        return dictTypeMapper.selectDictTypeById(dictId);
    }

    /**
     * 根据字典类型查询信息
     * 
     * @param dictType 字典类型
     * @return 字典类型
     */
    @Override
    public SysDictType selectDictTypeByType(String dictType)
    {
        return dictTypeMapper.selectDictTypeByType(dictType);
    }

    /**
     * 批量删除字典类型信息
     * 
     * @param dictIds 需要删除的字典ID
     */
    @Override
    @Transactional
    public void deleteDictTypeByIds(Long[] dictIds)
    {
        if (dictIds == null || dictIds.length == 0)
        {
            throw new ServiceException("请选择要删除的字典");
        }
        // 先整体校验再删：原来逐条删，遇到不存在的 id 直接 NPE（把
        // "Cannot invoke ... because "dictType" is null" 返回给前端），
        // 而且前面几条已经在没有事务的情况下删掉了，形成半删状态。
        List<SysDictType> waitDelete = new java.util.ArrayList<>(dictIds.length);
        for (Long dictId : dictIds)
        {
            SysDictType dictType = selectDictTypeById(dictId);
            if (StringUtils.isNull(dictType))
            {
                throw new ServiceException("字典不存在或已被删除，请刷新后重试");
            }
            if (dictDataMapper.countDictDataByType(dictType.getDictType()) > 0)
            {
                throw new ServiceException(String.format("%1$s已分配,不能删除", dictType.getDictName()));
            }
            waitDelete.add(dictType);
        }
        for (SysDictType dictType : waitDelete)
        {
            dictTypeMapper.deleteDictTypeById(dictType.getDictId());
            DictUtils.removeDictCache(dictType.getDictType());
        }
    }

    /**
     * 加载字典缓存数据
     */
    @Override
    public void loadingDictCache()
    {
        SysDictData dictData = new SysDictData();
        dictData.setStatus("0");
        Map<String, List<SysDictData>> dictDataMap = dictDataMapper.selectDictDataList(dictData).stream().collect(Collectors.groupingBy(SysDictData::getDictType));
        for (Map.Entry<String, List<SysDictData>> entry : dictDataMap.entrySet())
        {
            DictUtils.setDictCache(entry.getKey(), entry.getValue().stream().sorted(Comparator.comparing(SysDictData::getDictSort)).collect(Collectors.toList()));
        }
    }

    /**
     * 清空字典缓存数据
     */
    @Override
    public void clearDictCache()
    {
        DictUtils.clearDictCache();
    }

    /**
     * 重置字典缓存数据
     */
    @Override
    public void resetDictCache()
    {
        clearDictCache();
        loadingDictCache();
    }

    /**
     * 新增保存字典类型信息
     * 
     * @param dict 字典类型信息
     * @return 结果
     */
    @Override
    public int insertDictType(SysDictType dict)
    {
        checkDictStatus(dict.getStatus());
        checkDictTypeCode(dict.getDictType());
        if (StringUtils.isEmpty(dict.getStatus()))
        {
            dict.setStatus(UserConstants.DICT_NORMAL);
        }
        int row = dictTypeMapper.insertDictType(dict);
        if (row > 0)
        {
            DictUtils.setDictCache(dict.getDictType(), null);
        }
        return row;
    }

    /**
     * 字典类型的状态只允许「0 正常 / 1 停用」。
     * 原来不校验，手工调接口写入 status=9 之后，列表页按「正常」「停用」都筛不出来，
     * 这条字典就成了谁都看不见、但还在影响下拉的隐形数据。
     */
    private void checkDictStatus(String status)
    {
        if (StringUtils.isEmpty(status))
        {
            return;
        }
        if (!UserConstants.DICT_NORMAL.equals(status) && !UserConstants.USER_DISABLE.equals(status))
        {
            throw new ServiceException("字典状态只能是「正常」或「停用」");
        }
    }

    /**
     * 字典类型是一串英文标识，前端所有 dict.type.xxx 都靠它取数，
     * 带空格或中文会直接取不到值（接口能成功，下拉永远是空的）。
     */
    private void checkDictTypeCode(String dictType)
    {
        if (StringUtils.isEmpty(dictType))
        {
            throw new ServiceException("字典类型不能为空");
        }
        if (!dictType.matches("^[a-z][a-z0-9_]{0,99}$"))
        {
            throw new ServiceException("字典类型只能由小写字母、数字、下划线组成，且以字母开头，例如 sys_app_status");
        }
    }

    /**
     * 修改保存字典类型信息
     * 
     * @param dict 字典类型信息
     * @return 结果
     */
    @Override
    @Transactional
    public int updateDictType(SysDictType dict)
    {
        checkDictStatus(dict.getStatus());
        checkDictTypeCode(dict.getDictType());
        SysDictType oldDict = dictTypeMapper.selectDictTypeById(dict.getDictId());
        if (StringUtils.isNull(oldDict))
        {
            throw new ServiceException("字典不存在或已被删除，请刷新后重试");
        }
        dictDataMapper.updateDictDataType(oldDict.getDictType(), dict.getDictType());
        int row = dictTypeMapper.updateDictType(dict);
        if (row > 0)
        {
            // 改了 dict_type 时旧键的缓存必须一起清掉，否则旧类型的效果会一直留在 redis 里
            if (!StringUtils.equals(oldDict.getDictType(), dict.getDictType()))
            {
                DictUtils.removeDictCache(oldDict.getDictType());
            }
            List<SysDictData> dictDatas = dictDataMapper.selectDictDataByType(dict.getDictType());
            DictUtils.setDictCache(dict.getDictType(), dictDatas);
        }
        return row;
    }

    /**
     * 校验字典类型称是否唯一
     * 
     * @param dict 字典类型
     * @return 结果
     */
    @Override
    public boolean checkDictTypeUnique(SysDictType dict)
    {
        Long dictId = StringUtils.isNull(dict.getDictId()) ? -1L : dict.getDictId();
        SysDictType dictType = dictTypeMapper.checkDictTypeUnique(dict.getDictType());
        if (StringUtils.isNotNull(dictType) && dictType.getDictId().longValue() != dictId.longValue())
        {
            return UserConstants.NOT_UNIQUE;
        }
        return UserConstants.UNIQUE;
    }
}
