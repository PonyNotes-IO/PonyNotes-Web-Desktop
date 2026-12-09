package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.ruoyi.system.mapper.QiniuCapacityHistoryMapper;
import com.ruoyi.system.domain.QiniuCapacityHistory;
import com.ruoyi.system.service.IQiniuCapacityHistoryService;

@Service
public class QiniuCapacityHistoryServiceImpl implements IQiniuCapacityHistoryService
{
    @Autowired
    private QiniuCapacityHistoryMapper qiniuCapacityHistoryMapper;

    @Override
    public QiniuCapacityHistory selectQiniuCapacityHistoryById(Long historyId)
    {
        return qiniuCapacityHistoryMapper.selectQiniuCapacityHistoryById(historyId);
    }

    @Override
    public List<QiniuCapacityHistory> selectQiniuCapacityHistoryList(QiniuCapacityHistory qiniuCapacityHistory)
    {
        return qiniuCapacityHistoryMapper.selectQiniuCapacityHistoryList(qiniuCapacityHistory);
    }

    @Override
    public int insertQiniuCapacityHistory(QiniuCapacityHistory qiniuCapacityHistory)
    {
        return qiniuCapacityHistoryMapper.insertQiniuCapacityHistory(qiniuCapacityHistory);
    }

    @Override
    public int updateQiniuCapacityHistory(QiniuCapacityHistory qiniuCapacityHistory)
    {
        return qiniuCapacityHistoryMapper.updateQiniuCapacityHistory(qiniuCapacityHistory);
    }

    @Override
    public int deleteQiniuCapacityHistoryById(Long historyId)
    {
        return qiniuCapacityHistoryMapper.deleteQiniuCapacityHistoryById(historyId);
    }

    @Override
    public int deleteQiniuCapacityHistoryByIds(Long[] historyIds)
    {
        return qiniuCapacityHistoryMapper.deleteQiniuCapacityHistoryByIds(historyIds);
    }

    @Override
    public QiniuCapacityHistory selectByRecordDate(String recordDate)
    {
        return qiniuCapacityHistoryMapper.selectByRecordDate(recordDate);
    }

    @Override
    public List<QiniuCapacityHistory> selectRecentHistory(int months)
    {
        return qiniuCapacityHistoryMapper.selectRecentHistory(months);
    }

    @Override
    public List<QiniuCapacityHistory> selectHistoryByDateRange(Date startDate, Date endDate)
    {
        return qiniuCapacityHistoryMapper.selectHistoryByDateRange(startDate, endDate);
    }

    @Override
    public boolean recordCapacityHistory(Long capacityBytes, Long fileCount, Double usageRate)
    {
        try
        {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
            // 容器是 UTC 时区，不指定时区会让「当天」比北京时间晚 8 小时错位，
            // 01:00 前的采集会记到前一天
            sdf.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Shanghai"));
            String recordDate = sdf.format(new Date());

            QiniuCapacityHistory history = new QiniuCapacityHistory();
            history.setRecordDate(recordDate);
            history.setCapacityBytes(capacityBytes);
            history.setFileCount(fileCount);
            // 未配置桶配额时 usageRate 为 null，new BigDecimal(null) 会抛 NPE 导致整条记录写不进去；
            // 利用率算不出来就存 0，至少把容量和文件数留下来
            history.setUsageRate(usageRate == null
                    ? BigDecimal.ZERO
                    : new BigDecimal(usageRate).setScale(2, RoundingMode.HALF_UP));

            BigDecimal capacityTb = new BigDecimal(capacityBytes)
                    .divide(new BigDecimal(1024 * 1024 * 1024 * 1024), 2, RoundingMode.HALF_UP);
            history.setCapacityTb(capacityTb);

            qiniuCapacityHistoryMapper.insertQiniuCapacityHistory(history);
            return true;
        }
        catch (Exception e)
        {
            return false;
        }
    }
}
