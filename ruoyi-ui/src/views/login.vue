<template>
  <div class="login">
    <div class="login-shell">
      <!-- 左：品牌区 -->
      <aside class="login-brand">
        <div class="brand-head">
          <div class="brand-mark">
            <img src="@/assets/logo/mark.png" alt="小马笔记">
          </div>
          <div class="brand-text">
            <strong>小马笔记管理系统</strong>
            <span>ADMIN CONSOLE</span>
          </div>
        </div>

        <div class="brand-copy">
          <h2>运营管理后台</h2>
          <p>用户、会员、内容与订单，在一个控制台里统一管理。</p>
        </div>

        <ul class="brand-points">
          <li><i></i>用户与会员：账号体系、订阅套餐与到期状态</li>
          <li><i></i>内容与共享：发布内容、分享链接与处置记录</li>
          <li><i></i>资金与系统：充值订单、权限角色与操作日志</li>
        </ul>

        <div class="brand-foot">© {{ year }} PonyNotes</div>
      </aside>

      <!-- 右：登录表单 -->
      <main class="login-panel">
        <div class="panel-inner">
          <h3 class="title">欢迎回来</h3>
          <p class="subtitle">请使用管理员账号登录后台</p>
          <el-form ref="loginForm" :model="loginForm" :rules="loginRules" class="login-form">
      <el-form-item prop="username">
        <el-input
          v-model="loginForm.username"
          type="text"
          auto-complete="off"
          placeholder="账号"
        >
          <svg-icon slot="prefix" icon-class="user" class="el-input__icon input-icon" />
        </el-input>
      </el-form-item>
      <el-form-item prop="password">
        <el-input
          v-model="loginForm.password"
          type="password"
          auto-complete="off"
          placeholder="密码"
          @keyup.enter.native="handleLogin"
        >
          <svg-icon slot="prefix" icon-class="password" class="el-input__icon input-icon" />
        </el-input>
      </el-form-item>
      <el-form-item prop="code" v-if="captchaEnabled">
        <el-input
          v-model="loginForm.code"
          auto-complete="off"
          placeholder="验证码"
          style="width: 63%"
          @keyup.enter.native="handleLogin"
        >
          <svg-icon slot="prefix" icon-class="validCode" class="el-input__icon input-icon" />
        </el-input>
        <div class="login-code">
          <img :src="codeUrl" @click="getCode" class="login-code-img"/>
        </div>
      </el-form-item>
      <el-checkbox v-model="loginForm.rememberMe" style="margin:0px 0px 25px 0px;">记住密码</el-checkbox>
      <el-form-item style="width:100%;">
        <el-button
          :loading="loading"
          size="medium"
          type="primary"
          style="width:100%;"
          @click.native.prevent="handleLogin"
        >
          <span v-if="!loading">登 录</span>
          <span v-else>登 录 中...</span>
        </el-button>
        <div style="float: right;" v-if="register">
          <router-link class="link-type" :to="'/register'">立即注册</router-link>
        </div>
      </el-form-item>
          </el-form>
          <p class="panel-foot">小马笔记管理系统 · 仅限授权人员访问</p>
        </div>
      </main>
    </div>
  </div>
</template>

<script>
import { getCodeImg } from "@/api/login"
import Cookies from "js-cookie"
import { encrypt, decrypt } from '@/utils/jsencrypt'

export default {
  name: "Login",
  data() {
    return {
      title: process.env.VUE_APP_TITLE,
      year: new Date().getFullYear(),
      codeUrl: "",
      loginForm: {
        username: "admin",
        password: "admin123",
        rememberMe: false,
        code: "",
        uuid: ""
      },
      loginRules: {
        username: [
          { required: true, trigger: "blur", message: "请输入您的账号" }
        ],
        password: [
          { required: true, trigger: "blur", message: "请输入您的密码" }
        ],
        code: [{ required: true, trigger: "change", message: "请输入验证码" }]
      },
      loading: false,
      // 验证码开关
      captchaEnabled: true,
      // 注册开关
      register: false,
      redirect: undefined
    }
  },
  watch: {
    $route: {
      handler: function(route) {
        this.redirect = route.query && route.query.redirect
      },
      immediate: true
    }
  },
  created() {
    this.getCode()
    this.getCookie()
  },
  methods: {
    getCode() {
      getCodeImg().then(res => {
        this.captchaEnabled = res.captchaEnabled === undefined ? true : res.captchaEnabled
        if (this.captchaEnabled) {
          this.codeUrl = "data:image/gif;base64," + res.img
          this.loginForm.uuid = res.uuid
        }
      })
    },
    getCookie() {
      const username = Cookies.get("username")
      const password = Cookies.get("password")
      const rememberMe = Cookies.get('rememberMe')
      this.loginForm = {
        username: username === undefined ? this.loginForm.username : username,
        password: password === undefined ? this.loginForm.password : decrypt(password),
        rememberMe: rememberMe === undefined ? false : Boolean(rememberMe)
      }
    },
    handleLogin() {
      this.$refs.loginForm.validate(valid => {
        if (valid) {
          this.loading = true
          if (this.loginForm.rememberMe) {
            Cookies.set("username", this.loginForm.username, { expires: 30 })
            Cookies.set("password", encrypt(this.loginForm.password), { expires: 30 })
            Cookies.set('rememberMe', this.loginForm.rememberMe, { expires: 30 })
          } else {
            Cookies.remove("username")
            Cookies.remove("password")
            Cookies.remove('rememberMe')
          }
          this.$store.dispatch("Login", this.loginForm).then(() => {
            this.$router.push({ path: this.redirect || "/" }).catch(()=>{})
          }).catch(() => {
            this.loading = false
            if (this.captchaEnabled) {
              this.getCode()
            }
          })
        }
      })
    }
  }
}
</script>

<style rel="stylesheet/scss" lang="scss">
/* ============================================================
   登录页：左侧深色品牌区 + 右侧表单（与侧栏同一套配色）
   ============================================================ */
.login {
  display: flex;
  justify-content: center;
  align-items: center;
  height: 100%;
  background: #f4f6fb;
  background-image:
    radial-gradient(900px 520px at 12% 8%, rgba(47, 107, 255, .10), transparent 60%),
    radial-gradient(760px 480px at 92% 92%, rgba(47, 107, 255, .08), transparent 62%);
}

.login-shell {
  display: flex;
  width: 940px;
  max-width: 92vw;
  min-height: 540px;
  border-radius: 16px;
  overflow: hidden;
  background: #fff;
  border: 1px solid #e7ecf5;
  box-shadow: 0 24px 60px rgba(20, 28, 47, .12);
}

/* ---------- 左：品牌区 ---------- */
.login-brand {
  position: relative;
  width: 44%;
  padding: 36px 34px;
  display: flex;
  flex-direction: column;
  background: linear-gradient(165deg, #1b2545 0%, #141c2f 62%, #101728 100%);
  color: #fff;
  overflow: hidden;

  &::after {
    content: "";
    position: absolute;
    right: -70px;
    bottom: -90px;
    width: 260px;
    height: 260px;
    border-radius: 50%;
    background: radial-gradient(circle, rgba(47, 107, 255, .38), transparent 68%);
  }
}

.brand-head {
  display: flex;
  align-items: center;
  gap: 11px;
  position: relative;
  z-index: 1;
}

.brand-mark {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  overflow: hidden;
  background: #ff3b00;
  box-shadow: 0 6px 16px rgba(255, 59, 0, .42);
  line-height: 0;
  flex: none;

  img {
    display: block;
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
}

.brand-text {
  display: flex;
  flex-direction: column;
  min-width: 0;

  strong {
    font-size: 15px;
    font-weight: 600;
    letter-spacing: .3px;
  }

  span {
    font-size: 10px;
    letter-spacing: 1.6px;
    color: #7d8bab;
    text-transform: uppercase;
  }
}

.brand-copy {
  margin-top: 74px;
  position: relative;
  z-index: 1;

  h2 {
    margin: 0 0 10px;
    font-size: 23px;
    font-weight: 600;
    letter-spacing: .2px;
  }

  p {
    margin: 0;
    font-size: 13px;
    line-height: 1.7;
    color: #93a1bd;
  }
}

.brand-points {
  list-style: none;
  margin: 30px 0 0;
  padding: 0;
  position: relative;
  z-index: 1;

  li {
    display: flex;
    align-items: flex-start;
    gap: 9px;
    font-size: 12.5px;
    line-height: 1.7;
    color: #8d9ab7;
    margin-bottom: 9px;

    i {
      width: 5px;
      height: 5px;
      margin-top: 8px;
      border-radius: 50%;
      background: #2f6bff;
      box-shadow: 0 0 0 3px rgba(47, 107, 255, .18);
      flex: none;
    }
  }
}

.brand-foot {
  margin-top: auto;
  font-size: 11px;
  letter-spacing: .6px;
  color: #5d6a86;
  position: relative;
  z-index: 1;
}

/* ---------- 右：表单区 ---------- */
.login-panel {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px 52px;
  background: #fff;
}

.panel-inner {
  width: 100%;
  max-width: 320px;
}

.title {
  margin: 0 0 6px;
  font-size: 21px;
  font-weight: 600;
  color: #1b2437;
  text-align: left;
}

.subtitle {
  margin: 0 0 26px;
  font-size: 12.5px;
  color: #8a94a6;
}

.login-form {
  width: 100%;

  .el-form-item {
    margin-bottom: 18px;
  }

  .el-input {
    height: 38px;

    input {
      height: 38px;
      border-radius: 8px;
    }
  }

  .input-icon {
    height: 38px;
    width: 14px;
    margin-left: 2px;
  }

  .el-checkbox__label {
    font-size: 12.5px;
    color: #6b7688;
  }

  .el-button--primary {
    height: 40px;
    border-radius: 8px;
    font-size: 14px;
    letter-spacing: 1px;
    box-shadow: 0 8px 18px rgba(47, 107, 255, .24);
  }
}

.login-code {
  width: 33%;
  height: 38px;
  float: right;

  img {
    cursor: pointer;
    vertical-align: middle;
    border-radius: 8px;
  }
}

.login-code-img {
  height: 38px;
  border-radius: 8px;
}

.panel-foot {
  margin: 22px 0 0;
  font-size: 11.5px;
  color: #a8b0bf;
  text-align: center;
}

.login-tip {
  font-size: 13px;
  text-align: center;
  color: #bfbfbf;
}

/* 小屏：隐藏品牌区，表单居中 */
@media (max-width: 820px) {
  .login-brand {
    display: none;
  }

  .login-shell {
    width: 400px;
    min-height: 0;
  }

  .login-panel {
    padding: 34px 28px;
  }
}
</style>
