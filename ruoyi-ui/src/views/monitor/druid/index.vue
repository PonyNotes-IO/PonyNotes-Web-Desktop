<template>
  <pn-frame
    :src="url"
    title="数据监控"
    desc="Druid 连接池与 SQL 执行统计，用于排查慢查询和连接泄漏；默认账号 ruoyi / 123456"
    tip="若依内置工具"
  />
</template>
<script>
import PnFrame from "@/components/PnFrame/index"
export default {
  name: "Druid",
  components: { PnFrame },
  data() {
    return {
      url: process.env.VUE_APP_BASE_API + "/druid/login.html"
    }
  }
}
</script>
