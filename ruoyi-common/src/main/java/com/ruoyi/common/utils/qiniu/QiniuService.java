package com.ruoyi.common.utils.qiniu;

import com.qiniu.common.QiniuException;
import com.qiniu.storage.BucketManager;
import com.qiniu.storage.Configuration;
import com.qiniu.storage.Region;
import com.qiniu.storage.model.FileInfo;
import com.qiniu.storage.model.FileListing;
import com.ruoyi.common.config.QiniuConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class QiniuService
{
    @Autowired
    private QiniuConfig qiniuConfig;

    @Autowired
    private QiniuUtils qiniuUtils;

    public QiniuStorageInfo getStorageInfo() throws QiniuException
    {
        if (!qiniuConfig.isEnabled())
        {
            throw new RuntimeException("七牛云服务未启用");
        }

        QiniuStorageInfo info = new QiniuStorageInfo();
        long totalCount = 0;
        long totalSize = 0;

        String marker = null;
        String prefix = "";
        int limit = 1000;
        // 全量列举是按 1000 个对象一次翻页的，对象量很大时这里会连续发起上百次请求。
        // 加个页数上限兜底，避免 marker 异常时死循环把线程占死。
        int maxPages = 500;
        int page = 0;

        Configuration cfg = new Configuration(getRegion(qiniuConfig.getRegion()));
        BucketManager bucketManager = new BucketManager(
            com.qiniu.util.Auth.create(qiniuConfig.getAccessKey(), qiniuConfig.getSecretKey()),
            cfg
        );

        do
        {
            FileListing fileListing = bucketManager.listFiles(qiniuConfig.getBucket(), prefix, marker, limit, null);
            if (fileListing == null || fileListing.items == null)
            {
                break;
            }

            FileInfo[] items = fileListing.items;
            if (items != null && items.length > 0)
            {
                for (FileInfo item : items)
                {
                    totalCount++;
                    totalSize += item.fsize;
                }
            }

            marker = fileListing.marker;
            page++;
        }
        while (marker != null && !marker.isEmpty() && page < maxPages);

        info.setFileCount(totalCount);
        info.setSpaceSize(totalSize);
        info.setBucket(qiniuConfig.getBucket());
        info.setDomain(qiniuConfig.getDomain());

        /*
          total-capacity 是人工填的「桶配额」，七牛并不提供这个数字。
          原实现在未配置时兜底成 16777216000000000（约 16 PB），于是页面永远是
          「配额 16.00 PB / 利用率 0.00% / 充足」，即使桶已经快满也不会告警 ——
          假的配额比没有配额更危险。这里改成：没配置就返回 null，页面显示「未配置」。
         */
        Long totalCapacity = qiniuConfig.getTotalCapacity();
        if (totalCapacity != null && totalCapacity > 0)
        {
            long remainingCapacity = totalCapacity - totalSize;
            double usageRate = (double) totalSize / totalCapacity * 100;

            info.setTotalCapacity(totalCapacity);
            info.setRemainingCapacity(remainingCapacity > 0 ? remainingCapacity : 0L);
            info.setUsageRate(Math.round(usageRate * 100.0) / 100.0);
        }

        // 容器默认时区是 UTC，直接用 SimpleDateFormat 会让「更新于」比北京时间早 8 小时
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        sdf.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Shanghai"));
        info.setLastUpdateTime(sdf.format(new java.util.Date()));

        return info;
    }

    public List<FileInfo> getFileList(String prefix, int limit) throws QiniuException
    {
        if (!qiniuConfig.isEnabled())
        {
            throw new RuntimeException("七牛云服务未启用");
        }

        // 七牛单次列举最多返回 1000 条；limit 不做上下界约束时，前端传 0 或负数会拿到不可预期的结果
        int safeLimit = limit;
        if (safeLimit < 1)
        {
            safeLimit = 1;
        }
        if (safeLimit > 1000)
        {
            safeLimit = 1000;
        }

        Configuration cfg = new Configuration(getRegion(qiniuConfig.getRegion()));
        BucketManager bucketManager = new BucketManager(
            com.qiniu.util.Auth.create(qiniuConfig.getAccessKey(), qiniuConfig.getSecretKey()),
            cfg
        );

        FileListing fileListing = bucketManager.listFiles(qiniuConfig.getBucket(), prefix, null, safeLimit, null);

        List<FileInfo> fileList = new ArrayList<>();
        if (fileListing != null && fileListing.items != null)
        {
            for (FileInfo item : fileListing.items)
            {
                fileList.add(item);
            }
        }

        return fileList;
    }

    // 说明：这里原本还有一个 deleteFile(key)，只被 /system/qiniu/file/delete 使用。
    // 那个接口要求 system:qiniu:remove 权限点，而该点从未在 sys_menu 里建过，
    // 意味着它对所有非超管角色恒 403；对超管则能直接从生产桶里物理删对象（不可恢复）。
    // 后台页面也没有删除入口，属于「没人用、一用就出事」的能力，随接口一并移除。

    private Region getRegion(String region)
    {
        switch (region)
        {
            case "z0":
                return Region.huadong();
            case "z1":
                return Region.huabei();
            case "z2":
                return Region.huanan();
            case "na0":
                return Region.beimei();
            case "as0":
                return Region.xinjiapo();
            default:
                return Region.autoRegion();
        }
    }
}
