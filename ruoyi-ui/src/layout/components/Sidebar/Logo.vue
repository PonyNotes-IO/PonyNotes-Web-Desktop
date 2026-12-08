<template>
  <div class="sidebar-logo-container" :class="{'collapse':collapse}">
    <router-link class="sidebar-logo-link" to="/">
      <div class="brand-logo">{{ badge }}</div>
      <div v-show="!collapse" class="brand-text">
        <span class="brand-title">{{ title }}</span>
        <span class="brand-sub">ADMIN CONSOLE</span>
      </div>
    </router-link>
  </div>
</template>

<script>
export default {
  name: 'SidebarLogo',
  props: {
    collapse: {
      type: Boolean,
      required: true
    }
  },
  data() {
    return {
      title: process.env.VUE_APP_TITLE,
      badge: '马'
    }
  }
}
</script>

<style lang="scss" scoped>
.sidebar-logo-container {
  position: relative;
  width: 100%;
  height: 64px;
  line-height: 64px;
  background: #141c2f !important;
  border-bottom: 1px solid rgba(255, 255, 255, .07);
  overflow: hidden;
  flex-shrink: 0;

  & .sidebar-logo-link {
    display: flex !important;
    align-items: center;
    gap: 10px;
    height: 100% !important;
    width: 100%;
    padding: 0 16px;
    overflow: hidden;
  }

  & .brand-logo {
    flex-shrink: 0;
    width: 28px;
    height: 28px;
    border-radius: 8px;
    background: linear-gradient(135deg, #4f86ff, #2f6bff);
    color: #fff;
    font-size: 14px;
    font-weight: 700;
    line-height: 28px;
    text-align: center;
  }

  & .brand-text {
    display: flex;
    flex-direction: column;
    line-height: 1.2;
    overflow: hidden;
  }

  & .brand-title {
    color: #fff;
    font-size: 15px;
    font-weight: 700;
    letter-spacing: .5px;
    white-space: nowrap;
  }

  & .brand-sub {
    margin-top: 3px;
    color: #7d8aa5;
    font-size: 10px;
    font-weight: 400;
    letter-spacing: 1.5px;
    white-space: nowrap;
  }

  &.collapse {
    .sidebar-logo-link {
      padding: 0;
      justify-content: center;
    }
  }
}
</style>
