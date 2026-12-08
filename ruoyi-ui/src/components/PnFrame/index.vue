<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>{{ title }}</h2>
        <p v-if="desc">{{ desc }}</p>
      </div>
      <div class="pn-head-ops">
        <span class="pn-updated" v-if="tip">{{ tip }}</span>
        <el-button size="small" icon="el-icon-refresh" @click="reload">刷新</el-button>
        <el-button size="small" icon="el-icon-top-right" @click="openExternal">新窗口打开</el-button>
      </div>
    </div>

    <div class="pn-card pn-frame" ref="wrap" :style="{ height: frameHeight + 'px' }">
      <iframe :key="reloadKey" :src="src" frameborder="no" scrolling="auto" />
    </div>
  </div>
</template>

<script>
/**
 * 内嵌工具页外壳：页头（标题/说明/操作）+ 卡片包裹的 iframe。
 * 高度按视口实时计算，避免出现「页面外层滚动条 + 内层滚动条」双滚动。
 */
export default {
  name: "PnFrame",
  props: {
    src: { type: String, required: true },
    title: { type: String, default: "" },
    desc: { type: String, default: "" },
    tip: { type: String, default: "" }
  },
  data() {
    return {
      reloadKey: 0,
      frameHeight: 560
    }
  },
  mounted() {
    this.resize()
    window.addEventListener("resize", this.resize)
  },
  activated() {
    this.resize()
  },
  beforeDestroy() {
    window.removeEventListener("resize", this.resize)
  },
  methods: {
    resize() {
      this.$nextTick(() => {
        const el = this.$refs.wrap
        if (!el) return
        // 卡片顶部到视口顶部的距离 + 底部预留（页面内边距 28 + 版权区 36）
        const top = el.getBoundingClientRect().top
        const height = Math.round(window.innerHeight - top - 64)
        this.frameHeight = Math.max(height, 360)
      })
    },
    reload() {
      this.reloadKey++
    },
    openExternal() {
      window.open(this.src, "_blank")
    }
  }
}
</script>
