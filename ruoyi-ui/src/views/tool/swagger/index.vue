<template>
  <pn-frame
    :src="url"
    title="系统接口"
    desc="后端 REST 接口文档，可直接在页面内调试接口，生产环境建议关闭此入口"
    tip="Swagger UI"
  />
</template>
<script>
import PnFrame from "@/components/PnFrame/index"
export default {
  name: "Swagger",
  components: { PnFrame },
  data() {
    return {
      url: process.env.VUE_APP_BASE_API + "/swagger-ui/index.html"
    }
  }
}
</script>
