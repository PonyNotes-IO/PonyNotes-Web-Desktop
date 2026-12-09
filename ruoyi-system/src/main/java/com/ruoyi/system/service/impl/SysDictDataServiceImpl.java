package com.ruoyi.system.service.impl;

import java.util.ArrayList;
import java.util.List;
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
import com.ruoyi.system.service.ISysDictDataService;

/**
 * 字典 业务层处理
 * 
 * @author ruoyi
 */
@Service
public class SysDictDataServiceImpl implements ISysDictDataService
{
    @Autowired
    private SysDictDataMapper dictDataMapper;

    @Autowired
    private SysDictTypeMapper dictTypeMapper;

    /**
     * 根据条件分页查询字典数据
     * 
     * @param dictData 字典数据信息
     * @return 字典数据集合信息
     */
    @Override
    public List<SysDictData> selectDictDataList(SysDictData dictData)
    {
        return dictDataMapper.selectDictDataList(dictData);
    }

    /**
     * 根据字典类型和字典键值查询字典数据信息
     * 
     * @param dictType 字典类型
     * @param dictValue 字典键值
     * @return 字典标签
     */
    @Override
    public String selectDictLabel(String dictType, String dictValue)
    {
        return dictDataMapper.selectDictLabel(dictType, dictValue);
    }

    /**
     * 根据字典数据ID查询信息
     * 
     * @param dictCode 字典数据ID
     * @return 字典数据
     */
    @Override
    public SysDictData selectDictDataById(Long dictCode)
    {
        return dictDataMapper.selectDictDataById(dictCode);
    }

    /**
     * 批量删除字典数据信息
     * 
     * @param dictCodes 需要删除的字典数据ID
     */
    @Override
    @Transactional
    public void deleteDictDataByIds(Long[] dictCodes)
    {
        if (dictCodes == null || dictCodes.length == 0)
        {
            throw new ServiceException("请选择要删除的字典数据");
        }
        // 同上：先整体校验，避免不存在的 id 触发 NPE，也避免出现"删了一半"的结果
        List<SysDictData> waitDelete = new ArrayList<>(dictCodes.length);
        for (Long dictCode : dictCodes)
        {
            SysDictData data = selectDictDataById(dictCode);
            if (StringUtils.isNull(data))
            {
                throw new ServiceException("字典数据不存在或已被删除，请刷新后重试");
            }
            waitDelete.add(data);
        }
        for (SysDictData data : waitDelete)
        {
            dictDataMapper.deleteDictDataById(data.getDictCode());
            List<SysDictData> dictDatas = dictDataMapper.selectDictDataByType(data.getDictType());
            DictUtils.setDictCache(data.getDictType(), dictDatas);
        }
    }

    /**
     * 新增保存字典数据信息
     * 
     * @param data 字典数据信息
     * @return 结果
     */
    @Override
    public int insertDictData(SysDictData data)
    {
        checkDictTypeExists(data.getDictType());
        checkEnums(data);
        checkDictValueUnique(data);
        if (StringUtils.isEmpty(data.getStatus()))
        {
            data.setStatus(UserConstants.DICT_NORMAL);
        }
        if (StringUtils.isEmpty(data.getIsDefault()))
        {
            data.setIsDefault("N");
        }
        int row = dictDataMapper.insertDictData(data);
        if (row > 0)
        {
            List<SysDictData> dictDatas = dictDataMapper.selectDictDataByType(data.getDictType());
            DictUtils.setDictCache(data.getDictType(), dictDatas);
        }
        return row;
    }

    /**
     * 修改保存字典数据信息
     * 
     * @param data 字典数据信息
     * @return 结果
     */
    @Override
    public int updateDictData(SysDictData data)
    {
        SysDictData oldData = dictDataMapper.selectDictDataById(data.getDictCode());
        if (StringUtils.isNull(oldData))
        {
            throw new ServiceException("字典数据不存在或已被删除，请刷新后重试");
        }
        checkDictTypeExists(data.getDictType());
        checkEnums(data);
        checkDictValueUnique(data);
        int row = dictDataMapper.updateDictData(data);
        if (row > 0)
        {
            // 数据被搬到另一个字典类型时，原类型的缓存不清会一直留着这条，
            // 前端下拉里就会出现一个"已经从那个字典里删掉"的选项
            if (!StringUtils.equals(oldData.getDictType(), data.getDictType()))
            {
                List<SysDictData> oldDatas = dictDataMapper.selectDictDataByType(oldData.getDictType());
                DictUtils.setDictCache(oldData.getDictType(), oldDatas);
            }
            List<SysDictData> dictDatas = dictDataMapper.selectDictDataByType(data.getDictType());
            DictUtils.setDictCache(data.getDictType(), dictDatas);
        }
        return row;
    }

    /**
     * 字典数据必须挂在一个已存在的字典类型下。
     * 原来不校验，可以给不存在的 dict_type 插入数据，产生永远查不到的孤儿记录
     * （初始化脚本重复执行 + 类型被删，历史库里就是这么攒出重复项和孤儿的）。
     */
    private void checkDictTypeExists(String dictType)
    {
        if (StringUtils.isEmpty(dictType))
        {
            throw new ServiceException("字典类型不能为空");
        }
        SysDictType type = dictTypeMapper.selectDictTypeByType(dictType);
        if (StringUtils.isNull(type))
        {
            throw new ServiceException("字典类型不存在，请先创建字典类型");
        }
    }

    /**
     * 状态 / 默认项 / 展示样式都是枚举，写错值会出现
     * 「页面上看不见、下拉里却还在」或者 Element 标签样式报错的情况。
     */
    private void checkEnums(SysDictData data)
    {
        if (StringUtils.isNotEmpty(data.getStatus())
                && !UserConstants.DICT_NORMAL.equals(data.getStatus())
                && !UserConstants.USER_DISABLE.equals(data.getStatus()))
        {
            throw new ServiceException("字典状态只能是「正常」或「停用」");
        }
        if (StringUtils.isNotEmpty(data.getIsDefault())
                && !"Y".equals(data.getIsDefault()) && !"N".equals(data.getIsDefault()))
        {
            throw new ServiceException("是否默认只能是「是」或「否」");
        }
        if (StringUtils.isNotEmpty(data.getListClass())
                && !java.util.Arrays.asList("", "default", "primary", "success", "info", "warning", "danger")
                        .contains(data.getListClass()))
        {
            throw new ServiceException("展示样式只能是 default / primary / success / info / warning / danger");
        }
    }

    /**
     * 同一个字典类型下，键值不能重复（键值是取值与翻译的唯一标识）
     */
    private void checkDictValueUnique(SysDictData data)
    {
        SysDictData query = new SysDictData();
        query.setDictType(data.getDictType());
        query.setDictValue(data.getDictValue());
        List<SysDictData> exists = dictDataMapper.selectDictDataList(query);
        for (SysDictData item : exists)
        {
            if (!StringUtils.equals(item.getDictValue(), data.getDictValue()))
            {
                continue;
            }
            if (StringUtils.isNull(data.getDictCode()) || !item.getDictCode().equals(data.getDictCode()))
            {
                throw new ServiceException("字典键值「" + data.getDictValue() + "」在该字典下已存在");
            }
        }
    }
}
