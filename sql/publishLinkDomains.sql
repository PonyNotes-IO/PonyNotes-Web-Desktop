-- 后台：系统 → 参数设置。重跑只补缺失组，不覆盖管理员修改。
SET NAMES utf8mb4;
START TRANSACTION;
UPDATE sys_menu SET visible='0' WHERE component='system/config/index' AND perms='system:config:list';
INSERT INTO sys_config(config_name,config_key,config_value,config_type,create_by,create_time,remark)
SELECT g.title,g.k,g.hosts,'Y','admin',NOW(),'空格或逗号分隔完整主机名，清空填 -。可信仅匹配本主机，跳过网页审核；拦截含子域且优先。仅影响下次发布。'
FROM (
 SELECT '发布外链-拦截' AS title, 'publish.links.blocked.custom' AS k, '-' AS hosts
 UNION ALL
 SELECT '发布外链-可信-LINUX DO' AS title, 'publish.links.trusted.linuxdo' AS k, 'linux.do' AS hosts
 UNION ALL
 SELECT '发布外链-可信-开发者社区' AS title, 'publish.links.trusted.dev' AS k, 'csdn.net www.csdn.net blog.csdn.net ask.csdn.net download.csdn.net juejin.cn www.cnblogs.com cnblogs.com segmentfault.com www.oschina.net my.oschina.net www.infoq.cn www.51cto.com blog.51cto.com www.v2ex.com www.runoob.com www.liaoxuefeng.com www.ruanyifeng.com www.w3school.com.cn geekbang.org time.geekbang.org leetcode.cn nowcoder.com www.nowcoder.com' AS hosts
 UNION ALL
 SELECT '发布外链-可信-知识与资讯' AS title, 'publish.links.trusted.knowledge' AS k, 'zhihu.com www.zhihu.com zhuanlan.zhihu.com daily.zhihu.com www.jianshu.com www.douban.com book.douban.com movie.douban.com www.guokr.com sspai.com 36kr.com www.36kr.com www.huxiu.com www.geekpark.net www.ithome.com www.ifanr.com www.thepaper.cn www.xinhuanet.com www.news.cn www.people.com.cn www.chinanews.com.cn www.cctv.com news.cctv.com www.chinadaily.com.cn' AS hosts
 UNION ALL
 SELECT '发布外链-可信-腾讯与微信' AS title, 'publish.links.trusted.tencent' AS k, 'www.tencent.com tencent.com www.qq.com news.qq.com new.qq.com v.qq.com m.v.qq.com sports.qq.com music.qq.com y.qq.com finance.qq.com weixin.qq.com mp.weixin.qq.com developers.weixin.qq.com work.weixin.qq.com open.weixin.qq.com pay.weixin.qq.com docs.qq.com meeting.tencent.com cloud.tencent.com intl.cloud.tencent.com developer.qq.com im.qq.com open.qq.com code.tencent.com tapd.cn www.tapd.cn' AS hosts
 UNION ALL
 SELECT '发布外链-可信-阿里与蚂蚁' AS title, 'publish.links.trusted.alibaba' AS k, 'www.alibaba.com www.alibabagroup.com www.aliyun.com aliyun.com help.aliyun.com developer.aliyun.com edu.aliyun.com yunqi.aliyun.com www.alibabacloud.com www.dingtalk.com open.dingtalk.com docs.dingtalk.com www.yuque.com yuque.com www.antgroup.com www.alipay.com open.alipay.com opendocs.alipay.com ant.design pro.ant.design mobile.ant.design www.taobao.com item.taobao.com www.tmall.com detail.tmall.com www.1688.com' AS hosts
 UNION ALL
 SELECT '发布外链-可信-百度与爱奇艺' AS title, 'publish.links.trusted.baidu' AS k, 'www.baidu.com baike.baidu.com zhidao.baidu.com wenku.baidu.com tieba.baidu.com jingyan.baidu.com baijiahao.baidu.com xueshu.baidu.com map.baidu.com ai.baidu.com cloud.baidu.com developer.baidu.com fanyi.baidu.com openapi.baidu.com www.paddlepaddle.org.cn www.iqiyi.com m.iqiyi.com' AS hosts
 UNION ALL
 SELECT '发布外链-可信-字节与飞书' AS title, 'publish.links.trusted.bytedance' AS k, 'www.bytedance.com www.douyin.com www.toutiao.com www.ixigua.com www.feishu.cn feishu.cn open.feishu.cn docs.feishu.cn www.larksuite.com open.larksuite.com www.volcengine.com developer.open-douyin.com www.doubao.com www.coze.cn www.coze.com www.capcut.com www.jianying.com' AS hosts
 UNION ALL
 SELECT '发布外链-可信-华为与荣耀' AS title, 'publish.links.trusted.huawei' AS k, 'www.huawei.com consumer.huawei.com developer.huawei.com support.huawei.com e.huawei.com www.huaweicloud.com support.huaweicloud.com bbs.huaweicloud.com developer.huaweicloud.com www.harmonyos.com developer.harmonyos.com www.openharmony.cn www.openeuler.org www.mindspore.cn www.honor.com developer.honor.com www.hihonor.com' AS hosts
 UNION ALL
 SELECT '发布外链-可信-小米与终端厂商' AS title, 'publish.links.trusted.devices' AS k, 'www.mi.com mi.com dev.mi.com hyperos.mi.com www.xiaomi.com www.oppo.com open.oppomobile.com www.vivo.com.cn dev.vivo.com.cn www.oneplus.com www.realme.com www.lenovo.com www.lenovo.com.cn support.lenovo.com www.asus.com www.dell.com www.hp.com support.hp.com www.samsung.com developer.samsung.com www.sony.com www.dji.com developer.dji.com' AS hosts
 UNION ALL
 SELECT '发布外链-可信-京东美团与互联网服务' AS title, 'publish.links.trusted.internet' AS k, 'www.jd.com item.jd.com www.jdcloud.com docs.jdcloud.com www.meituan.com tech.meituan.com www.dianping.com www.didiglobal.com www.ctrip.com www.12306.cn www.amap.com lbs.amap.com www.163.com news.163.com music.163.com www.youdao.com dict.youdao.com www.sina.com.cn finance.sina.com.cn www.sohu.com www.sogou.com www.360.cn www.qiniu.com developer.qiniu.com' AS hosts
 UNION ALL
 SELECT '发布外链-可信-视频与社交' AS title, 'publish.links.trusted.media' AS k, 'bilibili.com www.bilibili.com m.bilibili.com space.bilibili.com live.bilibili.com www.kuaishou.com www.xiaohongshu.com xiaohongshu.com weibo.com www.weibo.com m.weibo.cn www.youku.com v.youku.com www.mgtv.com www.ximalaya.com www.xiaoyuzhoufm.com www.youtube.com youtube.com m.youtube.com music.youtube.com www.instagram.com www.linkedin.com www.facebook.com x.com twitter.com www.reddit.com' AS hosts
 UNION ALL
 SELECT '发布外链-可信-协作与办公' AS title, 'publish.links.trusted.office' AS k, 'www.wps.cn www.kdocs.cn kdocs.cn open.wps.cn www.kingsoft.com shimo.im www.processon.com www.mubu.com mubu.com www.teambition.com www.notion.com www.notion.so notion.so developers.notion.com www.figma.com help.figma.com www.canva.com miro.com trello.com www.atlassian.com support.atlassian.com slack.com api.slack.com zoom.us www.zoom.com www.adobe.com helpx.adobe.com' AS hosts
 UNION ALL
 SELECT '发布外链-可信-微软' AS title, 'publish.links.trusted.microsoft' AS k, 'microsoft.com www.microsoft.com learn.microsoft.com support.microsoft.com developer.microsoft.com blogs.microsoft.com techcommunity.microsoft.com devblogs.microsoft.com azure.microsoft.com www.office.com www.microsoft365.com teams.microsoft.com www.bing.com code.visualstudio.com visualstudio.microsoft.com dotnet.microsoft.com www.typescriptlang.org www.nuget.org www.windows.com www.xbox.com' AS hosts
 UNION ALL
 SELECT '发布外链-可信-谷歌与安卓' AS title, 'publish.links.trusted.google' AS k, 'google.com www.google.com developers.google.com developers.google.cn developer.android.com developer.android.google.cn android.com www.android.com source.android.com developer.chrome.com web.dev cloud.google.com firebase.google.com ai.google.dev deepmind.google blog.google research.google support.google.com docs.google.com sheets.google.com slides.google.com play.google.com scholar.google.com maps.google.com translate.google.com' AS hosts
 UNION ALL
 SELECT '发布外链-可信-谷歌与安卓 2' AS title, 'publish.links.trusted.google2' AS k, 'fonts.google.com angular.dev flutter.dev docs.flutter.dev dart.dev pub.dev' AS hosts
 UNION ALL
 SELECT '发布外链-可信-苹果与芯片' AS title, 'publish.links.trusted.hardware' AS k, 'apple.com www.apple.com developer.apple.com support.apple.com apps.apple.com music.apple.com podcasts.apple.com www.swift.org www.nvidia.com developer.nvidia.com docs.nvidia.com blogs.nvidia.com www.intel.com www.intel.cn www.amd.com www.arm.com developer.arm.com www.qualcomm.com www.tsmc.com www.raspberrypi.com www.arduino.cc docs.arduino.cc' AS hosts
 UNION ALL
 SELECT '发布外链-可信-亚马逊与企业软件' AS title, 'publish.links.trusted.enterprise' AS k, 'www.amazon.com www.amazon.cn aws.amazon.com docs.aws.amazon.com www.amazonaws.cn docs.amazonaws.cn www.oracle.com docs.oracle.com dev.java www.java.com www.ibm.com developer.ibm.com www.redhat.com access.redhat.com www.sap.com help.sap.com www.salesforce.com developer.salesforce.com www.cisco.com www.vmware.com www.broadcom.com www.cloudflare.com developers.cloudflare.com blog.cloudflare.com www.digitalocean.com' AS hosts
 UNION ALL
 SELECT '发布外链-可信-人工智能' AS title, 'publish.links.trusted.ai' AS k, 'openai.com platform.openai.com developers.openai.com help.openai.com chatgpt.com www.anthropic.com docs.anthropic.com platform.claude.com claude.ai code.claude.com huggingface.co www.deepseek.com api-docs.deepseek.com chat.deepseek.com www.kimi.com platform.moonshot.cn www.minimaxi.com platform.minimaxi.com www.bigmodel.cn open.bigmodel.cn www.modelscope.cn modelscope.cn qwen.ai chat.qwen.ai www.perplexity.ai mistral.ai docs.mistral.ai' AS hosts
 UNION ALL
 SELECT '发布外链-可信-人工智能 2' AS title, 'publish.links.trusted.ai2' AS k, 'ollama.com pytorch.org www.tensorflow.org' AS hosts
 UNION ALL
 SELECT '发布外链-可信-代码托管与开源' AS title, 'publish.links.trusted.opensource' AS k, 'github.com docs.github.com github.blog skills.github.com cli.github.com gitlab.com about.gitlab.com docs.gitlab.com gitee.com help.gitee.com gitcode.com atomgit.com git-scm.com bitbucket.org stackoverflow.com stackexchange.com superuser.com serverfault.com askubuntu.com www.npmjs.com pypi.org crates.io docs.rs hub.docker.com www.docker.com docs.docker.com kubernetes.io helm.sh www.jetbrains.com blog.jetbrains.com plugins.jetbrains.com' AS hosts
 UNION ALL
 SELECT '发布外链-可信-开发文档与标准' AS title, 'publish.links.trusted.standards' AS k, 'developer.mozilla.org www.mozilla.org www.w3.org html.spec.whatwg.org www.ietf.org datatracker.ietf.org www.rfc-editor.org www.iana.org www.apache.org kafka.apache.org spark.apache.org flink.apache.org hadoop.apache.org www.linux.org kernel.org www.kernel.org www.debian.org ubuntu.com wiki.archlinux.org www.gnu.org www.python.org docs.python.org go.dev www.rust-lang.org doc.rust-lang.org nodejs.org react.dev vuejs.org cn.vuejs.org' AS hosts
 UNION ALL
 SELECT '发布外链-可信-开发文档与标准 2' AS title, 'publish.links.trusted.standards2' AS k, 'nextjs.org vite.dev webpack.js.org spring.io docs.spring.io' AS hosts
 UNION ALL
 SELECT '发布外链-可信-数据库与基础设施' AS title, 'publish.links.trusted.infra' AS k, 'www.mysql.com dev.mysql.com www.postgresql.org www.sqlite.org sqlite.org redis.io www.mongodb.com www.elastic.co elastic.co www.nginx.com nginx.org grafana.com prometheus.io www.rabbitmq.com www.hashicorp.com developer.hashicorp.com www.datadoghq.com www.splunk.com vercel.com www.postman.com learning.postman.com www.jetbrains.com.cn www.digitalchina.com www.pingcap.com docs.pingcap.com www.oceanbase.com' AS hosts
 UNION ALL
 SELECT '发布外链-可信-百科学术与课程' AS title, 'publish.links.trusted.education' AS k, 'www.wikipedia.org zh.wikipedia.org en.wikipedia.org ja.wikipedia.org commons.wikimedia.org www.wikidata.org www.britannica.com arxiv.org www.nature.com www.science.org www.sciencedirect.com link.springer.com ieeexplore.ieee.org dl.acm.org www.acm.org www.ieee.org www.cnki.net www.icourse163.org www.xuetangx.com www.coursera.org www.edx.org www.khanacademy.org ocw.mit.edu www.mit.edu www.stanford.edu www.tsinghua.edu.cn www.pku.edu.cn' AS hosts
 UNION ALL
 SELECT '发布外链-可信-百科学术与课程 2' AS title, 'publish.links.trusted.education2' AS k, 'www.zju.edu.cn www.sjtu.edu.cn' AS hosts
) g WHERE NOT EXISTS (SELECT 1 FROM sys_config c WHERE c.config_key=g.k);
COMMIT;
